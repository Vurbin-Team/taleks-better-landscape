"""Wet patches on low meadows: moss with mud cores (surface rule) and tall grass on them.
Run from the repo root: python docs/tools/gen_wet_meadow.py"""
import json
import os

DATA = "src/main/resources/data/taleks-better-landscape/"
NS = "taleks-better-landscape:"
BIOMES = ["plains", "sunflower_plains", "meadow"]
LOW, TOP = 62, 72          # only low ground
MOSS, MUD = 0.50, 0.66     # noise thresholds, noise ~N(0, 0.3): about 5% wet, 1.5% mud
EDGE = 0.04
DITHER = [-0.283, -0.086, 0.086, 0.284]

def write(path, obj):
    os.makedirs(os.path.dirname(DATA + path), exist_ok=True)
    json.dump(obj, open(DATA + path, "w"), indent=2)

def cond(if_true, then_run):
    return {"type": "minecraft:condition", "if_true": if_true, "then_run": then_run}

def noise(name, lo):
    return {"type": "minecraft:noise_threshold", "noise": NS + name, "min_threshold": lo, "max_threshold": 100000000.0}

def block(name):
    return {"type": "minecraft:block", "result_state": {"Name": "minecraft:" + name}}

def y_above(y):
    return {"type": "minecraft:y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 0, "add_stone_depth": False}

steps = [cond(noise("wet_meadow", MUD), block("mud")), cond(noise("wet_meadow", MOSS), block("moss_block"))]
steps += [cond(noise("wet_meadow", round(MOSS - k * EDGE, 4)), cond(noise("forest_floor_dither", d), block("moss_block")))
          for k, d in enumerate(DITHER, 1)]
rule = {"type": "minecraft:sequence", "sequence": steps}
for c in reversed([
        {"type": "minecraft:biome", "biome_is": ["minecraft:" + b for b in BIOMES]},
        {"type": "minecraft:above_preliminary_surface"},
        {"type": "minecraft:water", "offset": -1, "surface_depth_multiplier": 0, "add_stone_depth": False},
        {"type": "minecraft:stone_depth", "offset": 0, "surface_type": "floor", "add_surface_depth": False, "secondary_depth_range": 0},
        y_above(LOW),
        {"type": "minecraft:not", "invert": y_above(TOP)}]):
    rule = cond(c, rule)

write("worldgen/noise/wet_meadow.json", {"firstOctave": -4, "amplitudes": [1.0, 0.7, 0.5, 0.3]})
write("lithostitched/worldgen_modifier/wet_meadow.json",
      {"type": "lithostitched:add_surface_rule", "levels": ["minecraft:overworld"], "priority": 930, "surface_rule": rule})

matching = lambda blocks, **kw: {"type": "minecraft:matching_blocks", "blocks": blocks, **kw}
# 26.1 removed random_patch: the feature places one plant, the placed feature makes the 64 tries around the spot
write("worldgen/configured_feature/wet_tall_grass.json", {"type": "minecraft:simple_block", "config": {"to_place": {
    "type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:tall_grass", "Properties": {"half": "lower"}}}}})
spread = lambda v: {"type": "minecraft:trapezoid", "max": v, "min": -v, "plateau": 0}
write("worldgen/placed_feature/wet_tall_grass.json", {"feature": NS + "wet_tall_grass", "placement": [
    {"type": "minecraft:count", "count": 6}, {"type": "minecraft:in_square"},
    {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"},
    {"type": "minecraft:count", "count": 64},
    {"type": "minecraft:random_offset", "xz_spread": spread(7), "y_spread": spread(3)},
    {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        matching("minecraft:air"), matching(["minecraft:moss_block", "minecraft:mud"], offset=[0, -1, 0])]}}]})
write("lithostitched/worldgen_modifier/wet_meadow_grass.json", {"type": "lithostitched:add_features",
    "biomes": ["minecraft:" + b for b in BIOMES], "features": NS + "wet_tall_grass", "step": "vegetal_decoration"})

write("worldgen/configured_feature/pond.json", {"type": NS + "pond", "config": {}})
write("worldgen/placed_feature/pond.json", {"feature": NS + "pond", "placement": [
    {"type": "minecraft:rarity_filter", "chance": 100}, {"type": "minecraft:in_square"},
    {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
write("lithostitched/worldgen_modifier/add_ponds.json", {"type": "lithostitched:add_features",
    "biomes": ["minecraft:" + b for b in ["plains", "sunflower_plains", "forest", "flower_forest", "birch_forest",
        "old_growth_birch_forest", "dark_forest", "taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga"]],
    "features": NS + "pond", "step": "lakes"})
