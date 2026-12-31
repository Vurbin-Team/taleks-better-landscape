package taleksbetterlandscape.mixin;

import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Lithostitched 2.0.8 samples every injector function over the whole chunk again for EVERY biome position
 * (46% of worldgen time in the profile). Fixed upstream after 2.0.8 (commit f9ff1e1); this keeps the last result,
 * so with a fixed Lithostitched it never has anything to reuse.
 */
@Mixin(value = InjectorBiomeSource.class, remap = false)
public abstract class InjectorBiomeSourceMixin {
	/** {samplers, volume, result} of the last call; the samplers are new for every chunk resolver */
	@Unique
	private static final ThreadLocal<Object[]> LAST = new ThreadLocal<>();

	@SuppressWarnings("unchecked")
	@Inject(method = "getDensitiesInChunk", at = @At("HEAD"), cancellable = true)
	private void reuse(DensitySamplerSet samplers, DensityVolume volume,
			CallbackInfoReturnable<Map<DensityFunction, InjectorBiomeSource.DensityGetter>> cir) {
		Object[] last = LAST.get();
		if (volume != null && last != null && last[0] == samplers && last[1] == volume) {
			cir.setReturnValue((Map<DensityFunction, InjectorBiomeSource.DensityGetter>) last[2]);
		}
	}

	@Inject(method = "getDensitiesInChunk", at = @At("RETURN"))
	private void remember(DensitySamplerSet samplers, DensityVolume volume,
			CallbackInfoReturnable<Map<DensityFunction, InjectorBiomeSource.DensityGetter>> cir) {
		if (volume != null) {
			LAST.set(new Object[] {samplers, volume, cir.getReturnValue()});
		}
	}
}
