package taleksbetterlandscape;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/** Small stone arch (passage ~10) on fairly level dry ground. Placed in fantasy zones (arch) and rarely on plains and hills (arch_rare). */
public class ArchFeature extends Feature<NoneFeatureConfiguration> {
	public ArchFeature() {
		super(NoneFeatureConfiguration.CODEC);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
		WorldGenLevel level = ctx.level();
		RandomSource random = ctx.random();
		BlockPos o = ctx.origin();
		double angle = random.nextDouble() * Math.PI;
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		double a = 6 + random.nextDouble();
		double b = 6 + random.nextDouble() * 2;
		double phase = random.nextDouble() * Math.PI * 2;

		// ground under both feet and the middle: dry, and close enough in height
		int[] y = new int[3];
		for (int i = 0; i < 3; i++) {
			int x = o.getX() + (int) Math.round((i - 1) * a * cos);
			int z = o.getZ() + (int) Math.round((i - 1) * a * sin);
			y[i] = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
			if (!level.getBlockState(new BlockPos(x, y[i], z)).getFluidState().isEmpty()) return false;
		}
		int base = Math.min(y[0], y[2]);
		if (Math.abs(y[0] - y[2]) > 3 || y[1] > base + 2) return false;

		int e = ArchMath.E;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -e; dx <= e; dx++) {
			for (int dz = -e; dz <= e; dz++) {
				// world column -> arch coordinates
				int u = (int) Math.round(dx * cos + dz * sin);
				int w = (int) Math.round(dz * cos - dx * sin);
				if (Math.abs(w) > 4) continue;
				for (int v = -ArchMath.ROOT; v <= 12; v++) {
					if (!ArchMath.filled(u, v, w, a, b, phase)) continue;
					p.set(o.getX() + dx, base + v, o.getZ() + dz);
					BlockState old = level.getBlockState(p);
					if (old.isAir() || old.canBeReplaced() && old.getFluidState().isEmpty()) {
						setBlock(level, p, rock(random, v));
					}
				}
			}
		}
		return true;
	}

	private static BlockState rock(RandomSource random, int v) {
		int n = random.nextInt(10);
		if (v < 3 && n < 3) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
		return (n < 7 ? Blocks.STONE : Blocks.ANDESITE).defaultBlockState();
	}
}
