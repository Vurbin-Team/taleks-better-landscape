package taleksbetterlandscape.mixin;

import com.mojang.datafixers.util.Either;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector.ClimateParameter;
import dev.worldgen.lithostitched.api.worldgen.util.DensityFunctionWrapper;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.ParameterMap;
import net.minecraft.world.gen.densityfunction.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lithostitched 1.7.x bug: ParameterMap.mapAll() puts into its own HashMap while iterating it,
 * so any force_placement injector that mixes a density function with other parameters
 * crashes the server with ConcurrentModificationException. Fixed upstream in 1.8.0 by building
 * a new map first (same code as below). Safe to delete once Lithostitched >= 1.8 is the minimum.
 */
@Mixin(value = ParameterMap.class, remap = false)
public abstract class ParameterMapMixin {
	@Shadow
	@Mutable
	private Map<Either<ClimateParameter, DensityFunction>, Object> parameters;

	@Inject(method = "mapAll", at = @At("HEAD"), cancellable = true)
	private void taleks$mapAllWithoutCme(DensityFunctionWrapper wrapper, CallbackInfo ci) {
		Map<Either<ClimateParameter, DensityFunction>, Object> mapped = new HashMap<>();
		for (Map.Entry<Either<ClimateParameter, DensityFunction>, Object> entry : this.parameters.entrySet()) {
			mapped.put(entry.getKey().mapRight(df -> df.apply(wrapper)), entry.getValue());
		}
		// climate values are already sampled, so check them first: a miss skips the density lookups.
		// A HashMap checked them in random order.
		Map<Either<ClimateParameter, DensityFunction>, Object> ordered = new LinkedHashMap<>();
		mapped.forEach((key, range) -> { if (key.left().isPresent()) ordered.put(key, range); });
		mapped.forEach(ordered::putIfAbsent);
		this.parameters = ordered;
		ci.cancel();
	}
}
