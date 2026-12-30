"""Generates wet_forest_moss.json: moss_block patches on the forest floor near water and in humid lowlands.
Same recipe as forest_floor.json (noise patches with dithered edges). Run from the repo root: python docs/tools/gen_wet_forest_moss.py"""
import json

DIR = "src/main/resources/data/taleks-better-landscape/lithostitched/worldgen_modifier/"
NS = "taleks-better-landscape:"
BIOMES = ["forest", "birch_forest", "old_growth_birch_forest", "taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga"]
SEA = 62  # y of the first band; sea level is 63
# (upper y of the band, noise value where the moss core starts). Lower value = more moss. Noise is ~N(0, 0.3).
BANDS = [(68, 0.467), (76, 0.613)]  # shore band: ~10% moss with the dithered edge, humid lowland band: ~4%
EDGE = 0.04  # width of one dithered edge step
DITHER = [-0.283, -0.086, 0.086, 0.284]  # 79% .. 21% of columns, as in forest_floor.json

def noise(name, lo):
    return {"type": "minecraft:noise_threshold", "noise": NS + name, "min_threshold": lo, "max_threshold": 100000000.0}

moss = {"type": "minecraft:block", "result_state": {"Name": "minecraft:moss_block"}}

def patches(core):
    steps = [{"type": "minecraft:condition", "if_true": noise("forest_wet", core), "then_run": moss}]
    for k, d in enumerate(DITHER, 1):
        steps.append({"type": "minecraft:condition", "if_true": noise("forest_wet", round(core - k * EDGE, 4)),
                      "then_run": {"type": "minecraft:condition", "if_true": noise("forest_floor_dither", d), "then_run": moss}})
    return {"type": "minecraft:sequence", "sequence": steps}

def y_above(y):
    return {"type": "minecraft:y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 0, "add_stone_depth": False}

bands, low = [], SEA
for top, core in BANDS:
    bands.append({"type": "minecraft:condition", "if_true": y_above(low), "then_run": {
        "type": "minecraft:condition", "if_true": {"type": "minecraft:not", "invert": y_above(top)}, "then_run": patches(core)}})
    low = top

rule = {"type": "lithostitched:add_surface_rule", "levels": ["minecraft:overworld"], "priority": 930, "surface_rule": {
    "type": "minecraft:condition", "if_true": {"type": "minecraft:biome", "biome_is": ["minecraft:" + b for b in BIOMES]},
    "then_run": {"type": "minecraft:condition", "if_true": {"type": "minecraft:above_preliminary_surface"},
    "then_run": {"type": "minecraft:condition", "if_true": {"type": "minecraft:water", "offset": -1, "surface_depth_multiplier": 0, "add_stone_depth": False},
    "then_run": {"type": "minecraft:condition", "if_true": {"type": "minecraft:stone_depth", "offset": 0, "surface_type": "floor", "add_surface_depth": False, "secondary_depth_range": 0},
    "then_run": {"type": "minecraft:sequence", "sequence": bands}}}}}}
json.dump(rule, open(DIR + "wet_forest_moss.json", "w"), indent=2)
