package taleksbetterlandscape;

import net.minecraft.util.RandomSource;
import net.minecraft.util.RandomSource;
import java.util.Map;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Mountain brook with cascades, see {@link BrookPlan}. */
public class BrookFeature implements Feature {
	public static final MapCodec<BrookFeature> CODEC = MapCodec.unit(new BrookFeature());

	public BrookFeature() {
	}

	@Override
	public MapCodec<BrookFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
		BlockPos o = origin;
		// stay inside the 3x3 chunks a feature may write, with room for bowls and banks
		int cx = o.getX() & ~15, cz = o.getZ() & ~15;
		Map<Long, BrookPlan.Water> cells = BrookPlan.plan(
				(x, z) -> level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1,
				o.getX(), o.getZ(), cx - 12, cz - 12, cx + 27, cz + 27,
				new java.util.Random(random.nextLong()));
		if (cells.isEmpty()) return false;

		// never cut through water that is already there
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (long k : cells.keySet()) {
			int x = BrookPlan.x(k), z = BrookPlan.z(k);
			if (level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) != level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z)) return false;
		}

		for (Map.Entry<Long, BrookPlan.Water> e : cells.entrySet()) {
			int x = BrookPlan.x(e.getKey()), z = BrookPlan.z(e.getKey());
			int w = e.getValue().level(), d = e.getValue().depth();
			int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
			for (int y = w + 1; y <= ground + 1; y++) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
			// solid bed, also over caves and low spots
			level.setBlock(p.set(x, w - d, z), Blocks.GRAVEL.defaultBlockState(), 2);
			level.setBlock(p.set(x, w - d - 1, z), Blocks.STONE.defaultBlockState(), 2);
			for (int y = w; y > w - d; y--) {
				level.setBlock(p.set(x, y, z), Blocks.WATER.defaultBlockState(), 2);
				level.scheduleTick(p, Fluids.WATER, 0); // makes the steps and falls flow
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
					boolean hollow = !s.isRedstoneConductor(level, p);
					boolean stone = y == w && random.nextInt(4) == 0;
					if (hollow || stone) {
						BlockState rock = random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState();
						level.setBlock(p, rock, 2);
					}
				}
			}
		}
		return true;
	}
}
