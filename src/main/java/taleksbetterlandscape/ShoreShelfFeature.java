package taleksbetterlandscape;

import net.minecraft.util.RandomSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Sand shelf around ocean shores: 3 steps, each 3 blocks wide (horizontal distance to the nearest
 * non-water column), each 1 block lower: tops at y=62, 61, 60. One sand layer on 3 packed_mud layers.
 *
 * Where the sea floor is deeper than the ideal shelf the pedestal is limited to a few blocks above the
 * floor and thins out towards the outer edge (see {@link ShelfMath}), so it follows the relief instead of
 * standing on it as a tall flat-sided column.
 */
public class ShoreShelfFeature implements Feature {
	public static final MapCodec<ShoreShelfFeature> CODEC = MapCodec.unit(new ShoreShelfFeature());

	static final TagKey<Biome> OCEAN = TagKey.create(Registries.BIOME, Identifier.withDefaultNamespace("is_ocean"));
	private static final int SEA = ShelfMath.SEA;
	private static final int R = ShelfMath.R;
	private static final int W = 16 + 2 * R;

	public ShoreShelfFeature() {
	}

	@Override
	public MapCodec<ShoreShelfFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
		int ox = origin.getX() & ~15;
		int oz = origin.getZ() & ~15;

		// snapshot first: edits below must not change the distances we measure
		int[][] floor = new int[W][W];
		boolean[][] water = new boolean[W][W];
		boolean[][] known = new boolean[W][W];
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		// each chunk of the snapshot is looked up once, not once per column
		ChunkAccess[] chunks = new ChunkAccess[9];
		int baseX = (ox - R) >> 4;
		int baseZ = (oz - R) >> 4;
		boolean anyLand = false;
		for (int i = 0; i < W; i++) {
			for (int j = 0; j < W; j++) {
				int x = ox - R + i;
				int z = oz - R + j;
				int slot = ((x >> 4) - baseX) * 3 + ((z >> 4) - baseZ);
				ChunkAccess c = chunks[slot];
				if (c == null) {
					if (!level.hasChunk(x >> 4, z >> 4)) continue;
					chunks[slot] = c = level.getChunk(x >> 4, z >> 4);
				}
				int f = c.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
				int s = c.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
				floor[i][j] = f - 1;
				water[i][j] = s > f;
				known[i][j] = true;
				anyLand |= !water[i][j];
			}
		}
		if (!anyLand) return true; // open ocean: no shore within reach

		for (int i = R; i < R + 16; i++) {
			for (int j = R; j < R + 16; j++) {
				if (!water[i][j]) continue;
				int x = ox - R + i;
				int z = oz - R + j;
				if (!level.getBiome(p.set(x, SEA - 1, z)).is(OCEAN)) continue;

				int best = ShelfMath.nearestLandSq(water, known, i, j);
				if (best > R * R) continue;

				int top = ShelfMath.top(floor[i][j], best);
				for (int y = Math.min(floor[i][j] + 1, top - 3); y < top; y++) {
					level.setBlock(p.set(x, y, z), (y >= top - 3 ? Blocks.PACKED_MUD : Blocks.STONE).defaultBlockState(), 2);
				}
				level.setBlock(p.set(x, top, z), Blocks.SAND.defaultBlockState(), 2);
			}
		}
		return true;
	}
}
