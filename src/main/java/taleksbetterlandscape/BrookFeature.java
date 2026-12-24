package taleksbetterlandscape;

import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/** Mountain brook with cascades, see {@link BrookPlan}. */
public class BrookFeature extends Feature<DefaultFeatureConfig> {
	public BrookFeature() {
		super(DefaultFeatureConfig.CODEC);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
		StructureWorldAccess level = ctx.getWorld();
		BlockPos o = ctx.getOrigin();
		// stay inside the 3x3 chunks a feature may write, with room for bowls and banks
		int cx = o.getX() & ~15, cz = o.getZ() & ~15;
		Map<Long, BrookPlan.Water> cells = BrookPlan.plan(
				(x, z) -> level.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z) - 1,
				o.getX(), o.getZ(), cx - 12, cz - 12, cx + 27, cz + 27,
				new java.util.Random(ctx.getRandom().nextLong()));
		if (cells.isEmpty()) return false;

		// never cut through water that is already there
		BlockPos.Mutable p = new BlockPos.Mutable();
		for (long k : cells.keySet()) {
			int x = BrookPlan.x(k), z = BrookPlan.z(k);
			if (level.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z) != level.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z)) return false;
		}

		for (Map.Entry<Long, BrookPlan.Water> e : cells.entrySet()) {
			int x = BrookPlan.x(e.getKey()), z = BrookPlan.z(e.getKey());
			int w = e.getValue().level(), d = e.getValue().depth();
			int ground = level.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, x, z) - 1;
			for (int y = w + 1; y <= ground + 1; y++) level.setBlockState(p.set(x, y, z), Blocks.AIR.getDefaultState(), 2);
			// solid bed, also over caves and low spots
			level.setBlockState(p.set(x, w - d, z), Blocks.GRAVEL.getDefaultState(), 2);
			level.setBlockState(p.set(x, w - d - 1, z), Blocks.STONE.getDefaultState(), 2);
			for (int y = w; y > w - d; y--) {
				level.setBlockState(p.set(x, y, z), Blocks.WATER.getDefaultState(), 2);
				level.scheduleFluidTick(p, Fluids.WATER, 0); // makes the steps and falls flow
			}
		}

		// banks: close low sides and put stones along the water
		for (Map.Entry<Long, BrookPlan.Water> e : cells.entrySet()) {
			int w = e.getValue().level(), d = e.getValue().depth();
			for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				int x = BrookPlan.x(e.getKey()) + side[0], z = BrookPlan.z(e.getKey()) + side[1];
				if (cells.containsKey(BrookPlan.key(x, z))) continue;
				for (int y = w - d + 1; y <= w; y++) {
					BlockState s = level.getBlockState(p.set(x, y, z));
					boolean hollow = !s.isSolidBlock(level, p);
					boolean stone = y == w && ctx.getRandom().nextInt(4) == 0;
					if (hollow || stone) {
						BlockState rock = ctx.getRandom().nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE.getDefaultState() : Blocks.STONE.getDefaultState();
						level.setBlockState(p, rock, 2);
					}
				}
			}
		}
		return true;
	}
}
