"""Generates hill_slope_rock.json from hill_terraces.json: same gradient stone, but triggered by the `peak` slope mode
(real steepness) and a lower relief gate (22), so the new 25-35 block hills get painted too.
Run from the repo root: python docs/tools/gen_hill_slope_rock.py"""
import copy, json

DIR = "src/main/resources/data/taleks-better-landscape/lithostitched/worldgen_modifier/"
SLOPE_SOLID, SLOPE_MAX, MIN_RELIEF = 0.47, 4.0, 22.0  # blocks per block (smooth slope, see HeightCache.smooth); tune in game
# soft edge: (min slope, noise threshold). The noise is ~N(0, 0.35), so thresholds 0.36 .. -0.36 give 15% .. 85% stone.
# Coverage matches the first approved version (solid 0.5 / half-scattered from 0.28 on the old blocky slope, which was ~0.05 higher)
RAMP = [(0.42, -0.36), (0.38, -0.18), (0.35, 0.0), (0.31, 0.18), (0.27, 0.36)]

rule = json.load(open(DIR + "hill_terraces.json"))
gate = rule["surface_rule"]["then_run"]["then_run"]["then_run"]["then_run"]  # not(relief>=56) condition
branch_a = gate["then_run"]["sequence"][0]["then_run"]["sequence"][0]  # lithostitched:slope [1,256]
assert branch_a["if_true"]["type"] == "lithostitched:slope"
gradient = copy.deepcopy(branch_a["then_run"])

def lower_relief(node):  # inner fraction checks use min_relief 32; hills here only reach ~22-35
    if isinstance(node, dict):
        if node.get("type") == "taleks-better-landscape:peak":
            node["min_relief"] = MIN_RELIEF
        for v in node.values():
            lower_relief(v)
    elif isinstance(node, list):
        for v in node:
            lower_relief(v)

lower_relief(gradient)

def slope(min_):
    return {"type": "taleks-better-landscape:peak", "mode": "slope", "min": min_, "max": SLOPE_MAX, "min_relief": MIN_RELIEF}

def dithered(min_, t):
    return {"type": "minecraft:condition", "if_true": slope(min_), "then_run": {
        "type": "minecraft:condition",
        "if_true": {"type": "minecraft:noise_threshold", "noise": "taleks-better-landscape:hill_slope_dither",
                    "min_threshold": t, "max_threshold": 10.0},
        "then_run": copy.deepcopy(gradient)}}

gate["then_run"] = {"type": "minecraft:sequence", "sequence": [
    {"type": "minecraft:condition", "if_true": slope(SLOPE_SOLID), "then_run": gradient},
    *[dithered(m, t) for m, t in RAMP]]}
rule["priority"] = 925
json.dump(rule, open(DIR + "hill_slope_rock.json", "w"), indent=2)
