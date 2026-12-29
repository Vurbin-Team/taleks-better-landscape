package taleksbetterlandscape;

import net.fabricmc.api.ModInitializer;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.BiomeKeys;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TalekSBetterLandscape implements ModInitializer {
	public static final String MOD_ID = "taleks-better-landscape";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		Registry.register(Registries.FEATURE, id("shore_shelf"), new ShoreShelfFeature());
		Registry.register(Registries.FEATURE, id("rocky_cove"), new RockyCoveFeature());
		Registry.register(Registries.FEATURE, id("pond"), new PondFeature());
		Registry.register(Registries.FEATURE, id("brook"), new BrookFeature());
		Registry.register(Registries.FEATURE, id("arch"), new ArchFeature());

		// height layers that are reused: walked and computed once (see SharedDensityFunction)
		Registry.register(Registries.DENSITY_FUNCTION_TYPE, id("shared"), SharedDensityFunction.CODEC_HOLDER.codec());

		Registry.register(Registries.PLACEMENT_MODIFIER_TYPE, id("flat_ground"), FlatGroundPlacement.TYPE);

		// surface rule condition for mountain snow, ice and the rock gradient (see mountain_blocks.json)
		Registry.register(Registries.MATERIAL_CONDITION, id("peak"), PeakCondition.CODEC.codec());

		// no cave/canyon carvers on beaches
		BiomeModifications.create(id("no_beach_carvers")).add(ModificationPhase.REMOVALS,
			BiomeSelectors.includeByKey(BiomeKeys.BEACH, BiomeKeys.SNOWY_BEACH),
			ctx -> {
				for (String n : new String[] {"cave", "cave_extra_underground", "canyon"}) {
					ctx.getGenerationSettings().removeCarver(RegistryKey.of(RegistryKeys.CONFIGURED_CARVER, Identifier.ofVanilla(n)));
				}
			});

		// no ravines anywhere: a carver takes the biome of the chunk it starts in and reaches up to 8 chunks away,
		// so removing it only in lowland biomes still let ravines from neighbouring biomes slice hills
		BiomeModifications.create(id("no_canyons")).add(ModificationPhase.REMOVALS, BiomeSelectors.foundInOverworld(),
			ctx -> ctx.getGenerationSettings().removeCarver(RegistryKey.of(RegistryKeys.CONFIGURED_CARVER, Identifier.ofVanilla("canyon"))));

		// no carver caves under open meadows: they break through the grass as holes and trenches (noise caves stay)
		BiomeModifications.create(id("no_meadow_cave_carvers")).add(ModificationPhase.REMOVALS,
			BiomeSelectors.includeByKey(BiomeKeys.PLAINS, BiomeKeys.SUNFLOWER_PLAINS, BiomeKeys.MEADOW),
			ctx -> ctx.getGenerationSettings().removeCarver(RegistryKey.of(RegistryKeys.CONFIGURED_CARVER, Identifier.ofVanilla("cave"))));
	}

	public static Identifier id(String path) {
		return Identifier.of(MOD_ID, path);
	}
}
