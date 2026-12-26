package taleksbetterlandscape;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/** Small stone arch (passage ~10) on fairly level dry ground. Placed in fantasy zones (arch) and rarely on plains and hills (arch_rare). */
public class ArchFeature extends Feature<DefaultFeatureConfig> {
	public ArchFeature() {
		super(DefaultFeatureConfig.CODEC);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
		StructureWorldAccess level = ctx.getWorld();
		Random random = ctx.getRandom();
		BlockPos o = ctx.getOrigin();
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
			y[i] = level.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z);
			if (!level.getBlockState(new BlockPos(x, y[i], z)).getFluidState().isEmpty()) return false;
		}
		int base = Math.min(y[0], y[2]);
		if (Math.abs(y[0] - y[2]) > 3 || y[1] > base + 2) return false;

		int e = ArchMath.E;
		BlockPos.Mutable p = new BlockPos.Mutable();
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
					if (old.isAir() || old.isReplaceable() && old.getFluidState().isEmpty()) {
						setBlockState(level, p, rock(random, v));
					}
				}
			}
		}
		return true;
	}

	private static BlockState rock(Random random, int v) {
		int n = random.nextInt(10);
		if (v < 3 && n < 3) return Blocks.MOSSY_COBBLESTONE.getDefaultState();
		return (n < 7 ? Blocks.STONE : Blocks.ANDESITE).getDefaultState();
	}
}
