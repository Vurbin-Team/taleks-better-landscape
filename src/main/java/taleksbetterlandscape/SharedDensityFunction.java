package taleksbetterlandscape;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.Interval;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * "taleks-better-landscape:shared": a part of the terrain that is used in several places.
 * <p>
 * Our height layers use the layer below 2-4 times, so the graph as a tree has about 300 000 nodes per point.
 * This node keeps its hash (a record would walk the whole tree on every map lookup), is compiled once per compiler,
 * and computes single points once per column. In JSON it sits inside minecraft:cache, which covers volumes.
 */
public final class SharedDensityFunction implements DensityFunction {
	public static final MapCodec<SharedDensityFunction> CODEC =
		DensityFunction.CODEC.fieldOf("argument").xmap(SharedDensityFunction::new, f -> f.argument);

	private static final Map<CompileContext, Map<SharedDensityFunction, DensitySampler>> SAMPLERS = new WeakHashMap<>();
	private static final ThreadLocal<Memo> REWRITES = new ThreadLocal<>();

	private record Memo(DfRewriteRule rule, Map<DensityFunction, SharedDensityFunction> done) {
	}

	private final DensityFunction argument;
	private int hash;

	public SharedDensityFunction(DensityFunction argument) {
		this.argument = argument;
	}

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		synchronized (SAMPLERS) {
			Map<SharedDensityFunction, DensitySampler> done = SAMPLERS.computeIfAbsent(context, k -> new HashMap<>());
			DensitySampler sampler = done.get(this);
			if (sampler == null) {
				// not computeIfAbsent: compiling the argument adds the layers below to the same map
				sampler = this.argument.compileSampler(context);
				// only a function that does not depend on y may be cached by column
				if ((this.argument.domainAxes() & DensityFunction.axesFrom(Direction.Axis.Y)) == 0) {
					sampler = new ColumnSampler(sampler);
				}
				done.put(this, sampler);
			}
			return sampler;
		}
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		Memo memo = REWRITES.get();
		if (memo == null || memo.rule != rule) {
			REWRITES.set(memo = new Memo(rule, new IdentityHashMap<>()));
		}
		SharedDensityFunction done = memo.done.get(this.argument);
		if (done == null) {
			DensityFunction rewritten = rule.rewrite(this.argument);
			done = rewritten == this.argument ? this : new SharedDensityFunction(rewritten);
			memo.done.put(this.argument, done);
		}
		return done;
	}

	@Override
	public Interval range() {
		return this.argument.range();
	}

	@Override
	public @Axes int domainAxes() {
		return this.argument.domainAxes();
	}

	@Override
	public MapCodec<SharedDensityFunction> codec() {
		return CODEC;
	}

	@Override
	public int hashCode() {
		int h = this.hash;
		if (h == 0) {
			this.hash = h = 31 * this.argument.hashCode() + 1;
		}
		return h;
	}

	@Override
	public boolean equals(Object o) {
		return this == o || o instanceof SharedDensityFunction s
			&& (this.argument == s.argument || hashCode() == s.hashCode() && this.argument.equals(s.argument));
	}

	/** immutable, so threads that share one sampler can only miss, never read a wrong value */
	private record Column(SamplerContext context, int x, int z, float value) {
	}

	private static final class ColumnSampler implements DensitySampler {
		private final DensitySampler input;
		private final Column[] columns = new Column[1024];

		private ColumnSampler(DensitySampler input) {
			this.input = input;
		}

		@Override
		public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
			int i = (blockX * 31 + blockZ) & 1023;
			Column c = this.columns[i];
			// the context carries the chunk's blending data, so it is part of the key
			if (c == null || c.x != blockX || c.z != blockZ || c.context != context) {
				this.columns[i] = c = new Column(context, blockX, blockZ,
					this.input.sampleValue(context, blockX, blockY, blockZ));
			}
			return c.value;
		}

		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
			this.input.sampleVolume(context, output, volume);
		}
	}
}
