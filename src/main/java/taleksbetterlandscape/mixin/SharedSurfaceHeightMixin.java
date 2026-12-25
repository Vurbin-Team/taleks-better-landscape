package taleksbetterlandscape.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.gen.chunk.Blender;
import net.minecraft.world.gen.chunk.ChunkNoiseSampler;
import net.minecraft.world.gen.noise.NoiseConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import taleksbetterlandscape.HeightCache;

/**
 * Vanilla remembers surface height estimates per chunk, but the aquifers look several chunks around, so
 * neighbouring chunks estimate the same columns again (32% of worldgen CPU in the 2026-12-26 profile).
 * The estimate is a pure function of the world and the column, so all chunks share it through {@link HeightCache}.
 */
@Mixin(ChunkNoiseSampler.class)
public class SharedSurfaceHeightMixin {
    @Shadow
    @Final
    private Blender blender;

    @Unique
    private NoiseConfig taleks$world;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void taleks$rememberWorld(CallbackInfo ci, @Local(argsOnly = true) NoiseConfig noiseConfig) {
        this.taleks$world = noiseConfig;
    }

    @WrapMethod(method = "calculateSurfaceHeightEstimate")
    private int taleks$shared(long columnPos, Operation<Integer> original) {
        // next to old chunks the blender changes the estimate, so those stay per chunk
        if (this.taleks$world == null || this.blender != Blender.getNoBlending()) {
            return original.call(columnPos);
        }
        // ColumnPos: x in the low half, z in the high half; both already rounded to the 4x4 grid
        return HeightCache.get(this.taleks$world, (int) columnPos, (int) (columnPos >>> 32),
            (x, z) -> original.call(columnPos));
    }
}
