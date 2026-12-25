package taleksbetterlandscape;

import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Sand shelf around ocean shores: 3 steps, each 3 blocks wide (horizontal distance to the nearest
 * non-water column), each 1 block lower: tops at y=62, 61, 60. One sand layer on 3 packed_mud layers.
 *
 * Where the sea floor is deeper than the ideal shelf the pedestal is limited to a few blocks above the
 * floor and thins out towards the outer edge (see {@link ShelfMath}), so it follows the relief instead of
 * standing on it as a tall flat-sided column.
 */
public class ShoreShelfFeature extends Feature<DefaultFeatureConfig> {
	static final TagKey<Biome> OCEAN = TagKey.of(RegistryKeys.BIOME, Identifier.ofVanilla("is_ocean"));
	private static final int SEA = ShelfMath.SEA;
	private static final int R = ShelfMath.R;
	private static final int W = 16 + 2 * R;

	public ShoreShelfFeature() {
		super(DefaultFeatureConfig.CODEC);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
		StructureWorldAccess level = ctx.getWorld();
		int ox = ctx.getOrigin().getX() & ~15;
		int oz = ctx.getOrigin().getZ() & ~15;

		// snapshot first: edits below must not change the distances we measure
		int[][] floor = new int[W][W];
		boolean[][] water = new boolean[W][W];
		boolean[][] known = new boolean[W][W];
		BlockPos.Mutable p = new BlockPos.Mutable();
		// each chunk of the snapshot is looked up once, not once per column
		Chunk[] chunks = new Chunk[9];
		int baseX = (ox - R) >> 4;
		int baseZ = (oz - R) >> 4;
		boolean anyLand = false;
		for (int i = 0; i < W; i++) {
			for (int j = 0; j < W; j++) {
				int x = ox - R + i;
				int z = oz - R + j;
				int slot = ((x >> 4) - baseX) * 3 + ((z >> 4) - baseZ);
				Chunk c = chunks[slot];
				if (c == null) {
					if (!level.isChunkLoaded(x >> 4, z >> 4)) continue;
					chunks[slot] = c = level.getChunk(x >> 4, z >> 4);
				}
				int f = c.sampleHeightmap(Heightmap.Type.OCEAN_FLOOR_WG, x, z);
				int s = c.sampleHeightmap(Heightmap.Type.WORLD_SURFACE_WG, x, z);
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
				if (!level.getBiome(p.set(x, SEA - 1, z)).isIn(OCEAN)) continue;

				int best = ShelfMath.nearestLandSq(water, known, i, j);
				if (best > R * R) continue;

				int top = ShelfMath.top(floor[i][j], best);
				for (int y = Math.min(floor[i][j] + 1, top - 3); y < top; y++) {
					level.setBlockState(p.set(x, y, z), (y >= top - 3 ? Blocks.PACKED_MUD : Blocks.STONE).getDefaultState(), 2);
				}
				level.setBlockState(p.set(x, top, z), Blocks.SAND.getDefaultState(), 2);
			}
		}
		return true;
	}
}
