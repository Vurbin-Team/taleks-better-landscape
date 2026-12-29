package taleksbetterlandscape.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every chunk rebuilds the density function tree and puts each node into a HashMap. A record recomputes hashCode
 * over its whole subtree every time (30% of worldgen CPU in the 2026-12-25 profile), so each instance remembers it.
 * All targets are immutable records; the unsynchronised write is safe because every thread computes the same int.
 */
@Mixin(targets = {
    "net.minecraft.world.level.levelgen.DensityFunctions$Ap2",
    "net.minecraft.world.level.levelgen.DensityFunctions$BlendDensity",
    "net.minecraft.world.level.levelgen.DensityFunctions$Clamp",
    "net.minecraft.world.level.levelgen.DensityFunctions$MulOrAdd",
    "net.minecraft.world.level.levelgen.DensityFunctions$RangeChoice",
    "net.minecraft.world.level.levelgen.DensityFunctions$HolderHolder",
    "net.minecraft.world.level.levelgen.DensityFunctions$Spline",
    "net.minecraft.world.level.levelgen.DensityFunctions$Spline$Coordinate",
    "net.minecraft.world.level.levelgen.DensityFunctions$Mapped",
    "net.minecraft.world.level.levelgen.DensityFunctions$WeirdScaledSampler",
    "net.minecraft.world.level.levelgen.DensityFunctions$Marker",
    "net.minecraft.util.CubicSpline$Multipoint",
    "dev.worldgen.lithostitched.impl.worldgen.densityfunction.MixDensityFunction",
    "dev.worldgen.lithostitched.impl.worldgen.densityfunction.SelectDensityFunction",
    "dev.worldgen.lithostitched.impl.worldgen.densityfunction.ShiftDensityFunction",
    "dev.worldgen.lithostitched.impl.worldgen.densityfunction.FastNoiseDensityFunction"
})
public class DensityHashMixin {
    @Unique
    private int taleks$hash;

    @Inject(method = "hashCode()I", at = @At("HEAD"), cancellable = true, remap = false)
    private void taleks$cached(CallbackInfoReturnable<Integer> cir) {
        if (this.taleks$hash != 0) {
            cir.setReturnValue(this.taleks$hash);
        }
    }

    @Inject(method = "hashCode()I", at = @At("RETURN"), remap = false)
    private void taleks$remember(CallbackInfoReturnable<Integer> cir) {
        this.taleks$hash = cir.getReturnValueI();
    }
}
