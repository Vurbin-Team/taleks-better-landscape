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

		// no ravines slicing open slopes and meadows (regular caves stay)
		BiomeModifications.create(id("no_lowland_canyons")).add(ModificationPhase.REMOVALS,
			BiomeSelectors.includeByKey(BiomeKeys.PLAINS, BiomeKeys.SUNFLOWER_PLAINS, BiomeKeys.MEADOW, BiomeKeys.CHERRY_GROVE,
				BiomeKeys.FOREST, BiomeKeys.FLOWER_FOREST, BiomeKeys.BIRCH_FOREST, BiomeKeys.OLD_GROWTH_BIRCH_FOREST,
				BiomeKeys.TAIGA, BiomeKeys.SAVANNA),
			ctx -> ctx.getGenerationSettings().removeCarver(RegistryKey.of(RegistryKeys.CONFIGURED_CARVER, Identifier.ofVanilla("canyon"))));
	}

	public static Identifier id(String path) {
		return Identifier.of(MOD_ID, path);
	}
}
