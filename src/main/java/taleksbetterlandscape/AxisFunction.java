package taleksbetterlandscape;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** "taleks-better-landscape:axis": the block x or z coordinate (the hill ridges run at an angle across the world). */
public record AxisFunction(Direction.Axis axis) implements DensityFunction {
	public static final MapCodec<AxisFunction> CODEC = Direction.Axis.CODEC.fieldOf("axis").xmap(AxisFunction::new, AxisFunction::axis);

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		return new Sampler(this.axis);
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		return this;
	}

	@Override
	public Interval range() {
		return Interval.of(-3.0e7F, 3.0e7F);
	}

	@Override
	public @Axes int domainAxes() {
		return DensityFunction.axesFrom(this.axis);
	}

	@Override
	public MapCodec<AxisFunction> codec() {
		return CODEC;
	}

	private record Sampler(Direction.Axis axis) implements DensitySampler {
		@Override
		public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
			return this.axis.choose(blockX, blockY, blockZ);
		}

		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
			for (int x = 0; x < volume.sizeX(); x++) {
				for (int y = 0; y < volume.sizeY(); y++) {
					for (int z = 0; z < volume.sizeZ(); z++) {
						output.set(volume.indexUnchecked(x, y, z), this.axis.choose(
							volume.minBlockX() + x * volume.stepBlockX(),
							volume.minBlockY() + y * volume.stepBlockY(),
							volume.minBlockZ() + z * volume.stepBlockZ()));
					}
				}
			}
		}
	}
}
