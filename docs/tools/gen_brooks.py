"""Mountain brooks (BrookFeature). Run from the repo root: python docs/tools/gen_brooks.py"""
import json

DATA = "src/main/resources/data/taleks-better-landscape/"
NS = "taleks-better-landscape:"
CHANCE = 40  # one try per this many chunks; only tries on a real slope succeed
BIOMES = ["meadow", "cherry_grove", "windswept_hills", "windswept_gravelly_hills", "windswept_forest", "stony_peaks",
          "taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga"]

def write(path, obj):
    json.dump(obj, open(DATA + path, "w"), indent=2)

write("worldgen/configured_feature/brook.json", {"type": NS + "brook", "config": {}})
write("worldgen/placed_feature/brook.json", {"feature": NS + "brook", "placement": [
    {"type": "minecraft:rarity_filter", "chance": CHANCE}, {"type": "minecraft:in_square"},
    {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
write("lithostitched/worldgen_modifier/add_brooks.json", {"type": "lithostitched:add_features",
    "biomes": ["minecraft:" + b for b in BIOMES], "features": NS + "brook", "step": "lakes"})
