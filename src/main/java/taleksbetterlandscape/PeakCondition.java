package taleksbetterlandscape;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.worldgen.lithostitched.duck.ContextAccessor;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.SurfaceRules;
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
 * Heights come from the noise router's preliminary_surface_level: a smooth estimate without the final jaggedness.
 * Peak and foot are measured once per 8x8 block cell, on rings around the cell centre, and blended between cell centres.
 * ponytail: nothing is cached across chunks, so cells on a chunk border are measured twice.
 */
public record PeakCondition(Mode mode, double min, double max, double iceOffset, double minRelief, int radius)
        implements SurfaceRules.ConditionSource {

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

    public static final KeyDispatchDataCodec<PeakCondition> CODEC = KeyDispatchDataCodec.of(
        RecordCodecBuilder.<PeakCondition>mapCodec(i -> i.group(
            MODE.fieldOf("mode").forGetter(PeakCondition::mode),
            Codec.DOUBLE.optionalFieldOf("min", 0.0).forGetter(PeakCondition::min),
            Codec.DOUBLE.optionalFieldOf("max", 1.0e9).forGetter(PeakCondition::max),
            Codec.DOUBLE.optionalFieldOf("ice_offset", 15.0).forGetter(PeakCondition::iceOffset),
            Codec.DOUBLE.optionalFieldOf("min_relief", 32.0).forGetter(PeakCondition::minRelief),
            Codec.intRange(3, 256).optionalFieldOf("radius", 48).forGetter(PeakCondition::radius)
        ).apply(i, PeakCondition::new)).validate(c -> c.min <= c.max
            ? DataResult.success(c)
            : DataResult.error(() -> "peak: min must be <= max, got " + c.min + " > " + c.max)));

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> codec() {
        return CODEC;
    }

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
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

    // One Context per chunk and rule, dropped with the Context. Chunks are built on several threads.
    private static final Map<SurfaceRules.Context, Shared> SHARED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    // the noise chunk gives the preliminary surface height (4x4 block resolution) and caches it.
    // Lithostitched's accessor exposes the fields of the surface rule context.
    private static double height(ContextAccessor ctx, int x, int z) {
        return HeightCache.get(ctx.lithostitched$getRandomState(), x, z, ctx.lithostitched$getNoiseChunk()::preliminarySurfaceLevel);
    }

    private static final class Condition extends SurfaceRules.LazyXZCondition {
        private final PeakCondition source;
        private final ContextAccessor ctx;
        private final Shared shared;
        private final java.util.function.IntBinaryOperator cached;

        private Condition(SurfaceRules.Context context, PeakCondition source) {
            super(context);
            this.source = source;
            this.ctx = (ContextAccessor) (Object) context;
            NoiseChunk noiseChunk = this.ctx.lithostitched$getNoiseChunk();
            java.util.function.IntBinaryOperator estimate = noiseChunk::preliminarySurfaceLevel;
            Object world = this.ctx.lithostitched$getRandomState();
            this.cached = (a, b) -> HeightCache.get(world, a, b, estimate);
            this.shared = SHARED.computeIfAbsent(context, c -> new Shared());
        }

        // called once per (x, z) column
        @Override
        public boolean compute() {
            try {
                ContextAccessor f = this.ctx;
                int x = f.lithostitched$getX();
                int z = f.lithostitched$getZ();
                if (this.source.mode == Mode.SURFACE) {
                    return PeakMath.inRange(PeakMath.surfaceSlope(
                        (a, b) -> f.lithostitched$getChunk().getHeight(Heightmap.Types.OCEAN_FLOOR_WG, a, b), x & 15, z & 15),
                        this.source.min, this.source.max);
                }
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
                        && !relief(f, x, z).tooLow(own, this.source.minRelief);
                }
                Relief relief = relief(f, x, z);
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
        private Relief relief(ContextAccessor f, int x, int z) {
            int i = Math.floorDiv(x - CELL / 2, CELL);
            int j = Math.floorDiv(z - CELL / 2, CELL);
            double fx = (x - CELL / 2 - i * CELL) / (double) CELL;
            double fz = (z - CELL / 2 - j * CELL) / (double) CELL;
            Relief r00 = cell(f, i, j);
            Relief r10 = cell(f, i + 1, j);
            Relief r01 = cell(f, i, j + 1);
            Relief r11 = cell(f, i + 1, j + 1);
            if (r00.peak() > 1.0e8 || r10.peak() > 1.0e8 || r01.peak() > 1.0e8 || r11.peak() > 1.0e8) {
                // a cell without a height estimate: do not spread its garbage into the neighbours, use the plain cell
                return cell(f, Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
            }
            double peak = (r00.peak() * (1 - fx) + r10.peak() * fx) * (1 - fz) + (r01.peak() * (1 - fx) + r11.peak() * fx) * fz;
            double foot = (r00.foot() * (1 - fx) + r10.foot() * fx) * (1 - fz) + (r01.foot() * (1 - fx) + r11.foot() * fx) * fz;
            return new Relief(peak, foot);
        }

        private Relief cell(ContextAccessor f, int cellX, int cellZ) {
            return this.shared.cells.computeIfAbsent(new CellKey(this.source.radius, cellX, cellZ), k -> measure(f, k));
        }

        private static Relief measure(ContextAccessor f, CellKey k) {
            int cx = k.cellX() * CELL + CELL / 2;
            int cz = k.cellZ() * CELL + CELL / 2;
            int[][] offsets = OFFSETS.computeIfAbsent(k.radius(), PeakMath::offsets);
            double[] heights = new double[offsets.length + 1];
            heights[0] = height(f, cx, cz);
            for (int i = 0; i < offsets.length; i++) {
                heights[i + 1] = height(f, cx + offsets[i][0], cz + offsets[i][1]);
            }
            return Relief.of(heights);
        }
    }
}
