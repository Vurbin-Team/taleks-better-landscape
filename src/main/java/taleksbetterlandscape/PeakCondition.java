package taleksbetterlandscape;

import java.util.function.IntBinaryOperator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.ConditionEvaluator;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import taleksbetterlandscape.PeakMath.Mode;
import taleksbetterlandscape.PeakMath.Relief;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Surface rule condition "taleks-better-landscape:peak": is this column in [min, max] blocks below its
 * mountain's peak (mode "drop"), or in [min, max] of the way from the foot to the ice line (mode "fraction")?
 * The maths lives in {@link PeakMath}; this class only feeds it heights from the vanilla noise router.
 *
 * Heights come from the aquifers' surface_level (preliminary surface): a smooth estimate without the final jaggedness.
 * Peak and foot are measured once per 8x8 block cell, on rings around the cell centre, and blended between cell centres.
 * ponytail: nothing is cached across chunks, so cells on a chunk border are measured twice.
 */
public record PeakCondition(Mode mode, double min, double max, double iceOffset, double minRelief, int radius)
        implements MaterialCondition {

    private static final int CELL = 8;
    // ring offsets per radius (only the radii written in the JSON rules), read-only once built
    private static final Map<Integer, int[][]> OFFSETS = new java.util.concurrent.ConcurrentHashMap<>();

    private static final Codec<Mode> MODE = Codec.STRING.comapFlatMap(s -> {
        try {
            return DataResult.success(Mode.parse(s));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }, Mode::id);

    public static final MapCodec<PeakCondition> CODEC =
        RecordCodecBuilder.<PeakCondition>mapCodec(i -> i.group(
            MODE.fieldOf("mode").forGetter(PeakCondition::mode),
            Codec.DOUBLE.optionalFieldOf("min", 0.0).forGetter(PeakCondition::min),
            Codec.DOUBLE.optionalFieldOf("max", 1.0e9).forGetter(PeakCondition::max),
            Codec.DOUBLE.optionalFieldOf("ice_offset", 15.0).forGetter(PeakCondition::iceOffset),
            Codec.DOUBLE.optionalFieldOf("min_relief", 32.0).forGetter(PeakCondition::minRelief),
            Codec.intRange(3, 256).optionalFieldOf("radius", 48).forGetter(PeakCondition::radius)
        ).apply(i, PeakCondition::new)).validate(c -> c.min <= c.max
            ? DataResult.success(c)
            : DataResult.error(() -> "peak: min must be <= max, got " + c.min + " > " + c.max));

    @Override
    public MapCodec<? extends MaterialCondition> codec() {
        return CODEC;
    }

    @Override
    public ConditionEvaluator compile(MaterialRuleContext context) {
        return new Condition(context, this);
    }

    private record CellKey(int radius, int cellX, int cellZ) {
    }

    /** What every peak condition of one chunk shares, so a rule with many peak checks measures each spot once. */
    private static final class Shared {
        final double[] own = new double[256];
        final double[] slope = new double[256];
        final Map<CellKey, Relief> cells = new HashMap<>();

        Shared() {
            Arrays.fill(own, Double.NaN);
            Arrays.fill(slope, Double.NaN);
        }
    }

    // One context per chunk and rule, dropped with the context. Chunks are built on several threads.
    private static final Map<MaterialRuleContext, Shared> SHARED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    /** The overworld's terrain: where the heights around a column come from. */
    private record Terrain(RandomState randomState, DensityFunction surfaceLevel) {
    }

    private static volatile Terrain terrain;

    static void unbind() {
        terrain = null;
    }

    static void bind(ServerLevel level) {
        terrain = null;
        if (level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator) {
            generator.generatorSettings().value().aquifers().ifPresent(aquifers ->
                terrain = new Terrain(level.getChunkSource().randomState(), aquifers.surfaceLevel()));
        }
    }

    private static final class Condition extends MaterialRuleContext.LazyXZCondition {
        private final PeakCondition source;
        private final Shared shared;
        private final IntBinaryOperator cached;
        // one per condition (so per chunk and thread), made on the first height that is not cached yet
        private DensitySampler sampler;
        private SamplerContext samplerContext;

        private Condition(MaterialRuleContext context, PeakCondition source) {
            super(context);
            this.source = source;
            Terrain world = terrain;
            this.cached = world == null ? null : (a, b) -> HeightCache.get(world.randomState(), a, b, (x, z) -> {
                if (this.sampler == null) {
                    this.sampler = world.randomState().getSampler(world.surfaceLevel());
                    this.samplerContext = SamplerContext.builder().enableCaches().build();
                }
                // the estimate has 4x4 block resolution, like the vanilla one before 26.3
                return (int) Math.floor(this.sampler.sampleValue(this.samplerContext, x >> 2 << 2, 0, z >> 2 << 2));
            });
            this.shared = SHARED.computeIfAbsent(context, c -> new Shared());
        }

        // called once per (x, z) column
        @Override
        protected boolean compute() {
            try {
                if (this.source.mode == Mode.SURFACE) {
                    // ponytail: 26.3 exposes only the height difference of the two neighbours, not the heights, so a
                    // ledge beside a drop now counts too (PeakMath.surfaceSlope needs the chunk, which is hidden)
                    double slope = Math.max(Math.abs(this.context.surfaceGradientX()), Math.abs(this.context.surfaceGradientZ())) / 2.0;
                    return PeakMath.inRange(slope, this.source.min, this.source.max);
                }
                if (this.cached == null) {
                    // no exception here: one per column would be far slower than the rule itself
                    if (WARNED.compareAndSet(false, true)) {
                        TalekSBetterLandscape.LOGGER.warn("no overworld aquifer surface level, mountain blocks are skipped");
                    }
                    return false;
                }
                int x = this.context.blockX();
                int z = this.context.blockZ();
                int slot = (x & 15) + (z & 15) * 16;
                double own = this.shared.own[slot];
                if (Double.isNaN(own)) {
                    own = HeightCache.smooth(this.cached, x, z);
                    this.shared.own[slot] = own;
                }
                if (this.source.mode == Mode.SLOPE) {
                    // 4 smoothed heights first: cheap, and most columns are too flat. Only the rest measure the rings.
                    double s = this.shared.slope[slot];
                    if (Double.isNaN(s)) {
                        s = PeakMath.slope(HeightCache.smooth(this.cached, x - 4, z), HeightCache.smooth(this.cached, x + 4, z),
                            HeightCache.smooth(this.cached, x, z - 4), HeightCache.smooth(this.cached, x, z + 4));
                        this.shared.slope[slot] = s;
                    }
                    return PeakMath.inRange(s, this.source.min, this.source.max)
                        && !relief(x, z).tooLow(own, this.source.minRelief);
                }
                Relief relief = relief(x, z);
                return PeakMath.matches(relief, own, this.source.mode, this.source.min, this.source.max,
                    this.source.iceOffset, this.source.minRelief);
            } catch (RuntimeException e) {
                // leave the surface vanilla instead of crashing world generation
                if (WARNED.compareAndSet(false, true)) {
                    TalekSBetterLandscape.LOGGER.error("peak condition failed, mountain blocks are skipped", e);
                }
                return false;
            }
        }

        /**
         * Peak and foot of this column: the four nearest 8x8 cells' measurements blended by distance to their centres.
         * One cell's value for the whole cell turned every relief gate and gradient line into 8x8 squares.
         */
        private Relief relief(int x, int z) {
            int i = Math.floorDiv(x - CELL / 2, CELL);
            int j = Math.floorDiv(z - CELL / 2, CELL);
            double fx = (x - CELL / 2 - i * CELL) / (double) CELL;
            double fz = (z - CELL / 2 - j * CELL) / (double) CELL;
            Relief r00 = cell(i, j);
            Relief r10 = cell(i + 1, j);
            Relief r01 = cell(i, j + 1);
            Relief r11 = cell(i + 1, j + 1);
            if (r00.peak() > 1.0e8 || r10.peak() > 1.0e8 || r01.peak() > 1.0e8 || r11.peak() > 1.0e8) {
                // a cell without a height estimate: do not spread its garbage into the neighbours, use the plain cell
                return cell(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
            }
            double peak = (r00.peak() * (1 - fx) + r10.peak() * fx) * (1 - fz) + (r01.peak() * (1 - fx) + r11.peak() * fx) * fz;
            double foot = (r00.foot() * (1 - fx) + r10.foot() * fx) * (1 - fz) + (r01.foot() * (1 - fx) + r11.foot() * fx) * fz;
            return new Relief(peak, foot);
        }

        private Relief cell(int cellX, int cellZ) {
            return this.shared.cells.computeIfAbsent(new CellKey(this.source.radius, cellX, cellZ), this::measure);
        }

        private Relief measure(CellKey k) {
            int cx = k.cellX() * CELL + CELL / 2;
            int cz = k.cellZ() * CELL + CELL / 2;
            int[][] offsets = OFFSETS.computeIfAbsent(k.radius(), PeakMath::offsets);
            double[] heights = new double[offsets.length + 1];
            heights[0] = this.cached.applyAsInt(cx, cz);
            for (int i = 0; i < offsets.length; i++) {
                heights[i + 1] = this.cached.applyAsInt(cx + offsets[i][0], cz + offsets[i][1]);
            }
            return Relief.of(heights);
        }
    }
}
