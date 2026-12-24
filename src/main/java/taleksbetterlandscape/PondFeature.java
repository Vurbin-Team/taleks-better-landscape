package taleksbetterlandscape;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/** Small pond on flat grassland or forest floor. Gives up unless the water is fully held by the ground. */
public class PondFeature extends Feature<DefaultFeatureConfig> {
	/** widest outline (MAX_R * 1.5) plus the graded bank, stays inside the 3x3 chunks a feature may write */
	private static final int E = 15;
	/** how far from the water the bank is graded */
	private static final int BANK = 4;

	public PondFeature() {
		super(DefaultFeatureConfig.CODEC);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
		StructureWorldAccess level = ctx.getWorld();
		Random random = ctx.getRandom();
		BlockPos o = ctx.getOrigin();
		int r = PondMath.MIN_R + random.nextInt(PondMath.MAX_R - PondMath.MIN_R + 1);
		double p1 = random.nextDouble() * Math.PI * 2;
		double p2 = random.nextDouble() * Math.PI * 2;

		int n = 2 * E + 1;
		int[][] depth = new int[n][n];
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < n; j++) depth[i][j] = PondMath.depth(i - E, j - E, r, p1, p2);
		}

		// the water level is the lowest ground on the pond and its 1-block rim
		int[][] ground = new int[n][n];
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		BlockPos.Mutable p = new BlockPos.Mutable();
		for (int i = 1; i < n - 1; i++) {
			for (int j = 1; j < n - 1; j++) {
				if (!near(depth, i, j)) continue;
				int x = o.getX() + i - E;
				int z = o.getZ() + j - E;
				int y = level.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z) - 1;
				if (level.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z) - 1 != y) return false; // water already here
				if (!level.getBlockState(p.set(x, y, z)).isIn(BlockTags.DIRT)) return false; // no sand, stone, paths
				ground[i][j] = y;
				low = Math.min(low, y);
				high = Math.max(high, y);
			}
		}
		if (low < level.getSeaLevel() || high - low > 2) return false;

		// nothing hollow under or around the water
		for (int i = 1; i < n - 1; i++) {
			for (int j = 1; j < n - 1; j++) {
				if (!near(depth, i, j)) continue;
				for (int y = low - 4; y <= low; y++) {
					BlockState s = level.getBlockState(p.set(o.getX() + i - E, y, o.getZ() + j - E));
					if (s.isAir() || !s.getFluidState().isEmpty()) return false;
				}
			}
		}

		for (int i = 1; i < n - 1; i++) {
			for (int j = 1; j < n - 1; j++) {
				int d = depth[i][j];
				if (d == 0) continue;
				int x = o.getX() + i - E;
				int z = o.getZ() + j - E;
				for (int y = low + 1; y <= ground[i][j] + 1; y++) {
					level.setBlockState(p.set(x, y, z), Blocks.AIR.getDefaultState(), 2);
				}
				for (int y = low; y > low - d; y--) {
					level.setBlockState(p.set(x, y, z), Blocks.WATER.getDefaultState(), 2);
				}
				level.setBlockState(p.set(x, low - d, z), (d > 1 ? Blocks.MUD : Blocks.DIRT).getDefaultState(), 2);
			}
		}

		shape(level, random, o, depth, low);
		return true;
	}

	/** cuts the ground around the water into gentle steps, then plants moss, sugar cane and lily pads */
	private static void shape(StructureWorldAccess level, Random random, BlockPos o, int[][] depth, int low) {
		BlockPos.Mutable p = new BlockPos.Mutable();
		double phase = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < depth.length; i++) {
			for (int j = 0; j < depth.length; j++) {
				int x = o.getX() + i - E;
				int z = o.getZ() + j - E;
				if (depth[i][j] > 0) {
					if (depth[i][j] <= 2 && random.nextInt(10) == 0) {
						level.setBlockState(p.set(x, low + 1, z), Blocks.LILY_PAD.getDefaultState(), 2);
					}
					continue;
				}
				double dist = distance(depth, i, j);
				if (dist > BANK) continue;
				int y = level.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z) - 1;
				if (level.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z) - 1 != y) continue; // another pond or a river
				BlockState top = level.getBlockState(p.set(x, y, z));
				if (!top.isIn(BlockTags.DIRT)) continue;
				int cap = low + PondMath.bankHeight(dist);
				if (y > cap && y - cap <= 2) {
					for (int a = y + 1; a > cap; a--) level.setBlockState(p.set(x, a, z), Blocks.AIR.getDefaultState(), 2);
					level.setBlockState(p.set(x, cap, z), top, 2);
					y = cap;
				}
				if (y != low || dist >= 1.5) continue; // only the flush rim gets plants
				if (random.nextInt(4) == 0) {
					level.setBlockState(p.set(x, y, z), Blocks.MOSS_BLOCK.getDefaultState(), 2);
				}
				// sugar cane in a few clumps; it needs water right beside the block it stands on
				boolean wet = depth[i - 1][j] > 0 || depth[i + 1][j] > 0 || depth[i][j - 1] > 0 || depth[i][j + 1] > 0;
				if (wet && Math.sin(3 * Math.atan2(j - E, i - E) + phase) > 0.6 && random.nextInt(2) == 0) {
					int h = 1 + random.nextInt(3);
					for (int a = 1; a <= h; a++) level.setBlockState(p.set(x, y + a, z), Blocks.SUGAR_CANE.getDefaultState(), 2);
				}
			}
		}
	}

	/** distance to the nearest water cell, searched up to BANK */
	private static double distance(int[][] depth, int i, int j) {
		int best = Integer.MAX_VALUE;
		for (int a = -BANK; a <= BANK; a++) {
			for (int b = -BANK; b <= BANK; b++) {
				int u = i + a;
				int v = j + b;
				if (u >= 0 && v >= 0 && u < depth.length && v < depth.length && depth[u][v] > 0) best = Math.min(best, a * a + b * b);
			}
		}
		return Math.sqrt(best);
	}

	/** pond cell or its rim */
	private static boolean near(int[][] depth, int i, int j) {
		for (int a = -1; a <= 1; a++) {
			for (int b = -1; b <= 1; b++) {
				if (depth[i + a][j + b] > 0) return true;
			}
		}
		return false;
	}
}
