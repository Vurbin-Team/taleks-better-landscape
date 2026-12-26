package taleksbetterlandscape;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.util.dynamic.CodecHolder;
import net.minecraft.world.gen.densityfunction.DensityFunction;

/**
 * "taleks-better-landscape:shared": a part of the terrain that is used in several places. Only for 2D functions.
 * <p>
 * Minecraft rebuilds the density tree for every chunk and walks each use separately. Our height layers use the
 * layer below 2-4 times, so that multiplied into a final_density of a million nodes (vanilla: ten thousand).
 * This node maps its argument once per visitor, and computes it once per column (biome injectors and height
 * estimates ask again and again without any vanilla cache).
 */
public final class SharedDensityFunction implements DensityFunction {
	public static final CodecHolder<SharedDensityFunction> CODEC_HOLDER = CodecHolder.of(
		DensityFunction.FUNCTION_CODEC.fieldOf("argument").xmap(SharedDensityFunction::new, f -> f.argument));

	private static final ThreadLocal<Memo> MEMO = new ThreadLocal<>();

	private record Memo(DensityFunctionVisitor visitor, Map<DensityFunction, DensityFunction> done) {
	}

	/** immutable, so threads that share one function can only miss, never read a wrong value */
	private record Column(int x, int z, double value) {
	}

	private final DensityFunction argument;
	private final Column[] columns = new Column[256];

	public SharedDensityFunction(DensityFunction argument) {
		this.argument = argument;
	}

	@Override
	public double sample(NoisePos pos) {
		int x = pos.blockX();
		int z = pos.blockZ();
		int i = (x >> 2 & 15) << 4 | z >> 2 & 15;
		Column c = this.columns[i];
		if (c == null || c.x != x || c.z != z) {
			this.columns[i] = c = new Column(x, z, this.argument.sample(pos));
		}
		return c.value;
	}

	@Override
	public void fill(double[] densities, EachApplier applier) {
		applier.fill(densities, this);
	}

	@Override
	public DensityFunction apply(DensityFunctionVisitor visitor) {
		Memo memo = MEMO.get();
		if (memo == null || memo.visitor != visitor) {
			MEMO.set(memo = new Memo(visitor, new IdentityHashMap<>()));
		}
		DensityFunction done = memo.done.get(this.argument);
		if (done == null) {
			done = visitor.apply(new SharedDensityFunction(this.argument.apply(visitor)));
			memo.done.put(this.argument, done);
		}
		return done;
	}

	@Override
	public double minValue() {
		return this.argument.minValue();
	}

	@Override
	public double maxValue() {
		return this.argument.maxValue();
	}

	@Override
	public CodecHolder<? extends DensityFunction> getCodecHolder() {
		return CODEC_HOLDER;
	}
}
