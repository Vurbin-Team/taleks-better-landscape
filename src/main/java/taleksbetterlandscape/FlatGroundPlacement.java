package taleksbetterlandscape;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Passes when the 9 columns around the position (step 4) are within max_delta of its height. Reads the finished
 * WORLD_SURFACE_WG heightmap; Lithostitched's height_filter re-estimated each column from noise instead.
 */
public class FlatGroundPlacement extends PlacementFilter {
	public static final MapCodec<FlatGroundPlacement> CODEC =
		Codec.intRange(0, 64).fieldOf("max_delta").xmap(FlatGroundPlacement::new, p -> p.maxDelta);
	public static final PlacementModifierType<FlatGroundPlacement> TYPE = () -> CODEC;

	private final int maxDelta;

	private FlatGroundPlacement(int maxDelta) {
		this.maxDelta = maxDelta;
	}

	@Override
	protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
		for (int x = pos.getX() - 4; x <= pos.getX() + 4; x += 4) {
			for (int z = pos.getZ() - 4; z <= pos.getZ() + 4; z += 4) {
				if (Math.abs(pos.getY() - context.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z)) > this.maxDelta) return false;
			}
		}
		return true;
	}

	@Override
	public PlacementModifierType<?> type() {
		return TYPE;
	}
}
