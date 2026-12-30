package taleksbetterlandscape.mixin;

import com.mojang.datafixers.util.Either;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector.ClimateParameter;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.ParameterMap;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Speed only: climate values are already sampled, so ParameterMap checks them before the density functions,
 * and a miss skips the density lookups. Lithostitched keeps the entries in a HashMap (random order).
 */
@Mixin(value = ParameterMap.class, remap = false)
public abstract class ParameterMapMixin {
	@Shadow
	private Map<Either<ClimateParameter, DensityFunction>, InclusiveRange<Float>> parameters;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void taleks$climateFirst(CallbackInfo ci) {
		Map<Either<ClimateParameter, DensityFunction>, InclusiveRange<Float>> ordered = new LinkedHashMap<>();
		this.parameters.forEach((key, range) -> { if (key.left().isPresent()) ordered.put(key, range); });
		this.parameters.forEach(ordered::putIfAbsent);
		this.parameters = ordered;
	}
}
