#!/usr/bin/env python3
"""Stage 1 of the landscape plan: base relief of open land (meadows + hills) and valley floors near sea level.

Run from the repo root:  python docs/tools/gen_open_relief.py
Writes JSON into src/main/resources/data/taleks-better-landscape/. All knobs are in P (blocks, not density units).
1 block of terrain height == 1/128 of `minecraft:overworld/offset`; sea level (y~63.5) == offset -0.50375.
"""
import json, math, os
from share import share

P = dict(
    MEADOW_AMP=8.0,        # blocks, 95th percentile of the meadow waves (guideline: +-8..12)
    MEADOW_FREQ=0.0145,    # simplex frequency; crest-to-crest spacing is about 1.5/freq (~100 blocks, tune in game)
    MEADOW_FLATTEN=0.6,    # how much meadow waves are suppressed inside hill zones (0..1)
    HILL_AMP=25.0,         # blocks above the valley floor (guideline: 20..30)
    HILL_FREQ=0.0068,      # hill crest spacing ~200 blocks (was ~160, +40 on request)
    HILL_ZONE_FREQ=0.0011, # size of the regions where hills appear (~1000 blocks)
    HILL_ZONE_SHIFT=0.02,  # larger = fewer hills (share of open land that is hilly)
    HILL_ZONE_GAIN=3.0,
    RIDGE_SPACING=190.0,   # blocks between parallel ridge folds
    RIDGE_ANGLE=25.0,      # degrees, same direction as the mountain ridges
    VALLEY_FLOOR_Y=66.0,   # open-land base is pulled toward this height
    VALLEY_PULL=0.6,       # 0 = vanilla inland height, 1 = everything squashed to VALLEY_FLOOR_Y
    # stage 3: big mirror lakes = bowls pulled below sea level in valleys (vanilla fills any dip with water up to y=62)
    LAKE_FREQ=0.0035,      # lake blobs ~300-400 blocks apart
    LAKE_T50=0.376,        # noise value at the shoreline contour: 0.376 ~ 10.8% of the area, ~7% of open land after the valley filter
    LAKE_WIDTH=0.2,        # noise range over which the bowl grows from nothing to full depth (bigger = gentler banks)
    LAKE_DEPTH=7.0,        # blocks below sea level at the centre of the biggest lakes
    LAKE_VALLEY_FULL_Y=68.0,  # lakes are full strength where the ground is at or below this height ...
    LAKE_VALLEY_ZERO_Y=78.0,  # ... and none where it is at or above this (no lakes on hills)
)

NS = "taleks-better-landscape"
ROOT = os.path.join("src", "main", "resources", "data", NS)
SEA_OFFSET = -0.50375

def ref(n): return f"{NS}:{n}"
def noise(cfg): return {"type": "lithostitched:fast_noise", "config": ref(cfg), "xz_scale": 1.0, "y_scale": 0.0}
def mul(a, b): return {"type": "minecraft:mul", "argument1": a, "argument2": b}
def add(a, b): return {"type": "minecraft:add", "argument1": a, "argument2": b}
def clamp(x, lo=0, hi=1): return {"type": "minecraft:clamp", "input": x, "min": lo, "max": hi}
def square(x): return {"type": "minecraft:square", "argument": x}
def mx(a, b): return {"type": "minecraft:max", "argument1": a, "argument2": b}
def neg(x): return mul(-1, x)
def lazy(inp, inside):
    """evaluate `inside` only where `inp` > 0, else 0 (skips the noises over mountains, oceans, flat meadows)"""
    return {"type": "minecraft:range_choice", "input": inp, "min_inclusive": 0.001, "max_exclusive": 2.0,
            "when_in_range": inside, "when_out_of_range": 0}
def flat(x): return {"type": "minecraft:flat_cache", "argument": x}
def smooth(p): return mul(square(p), add(3, mul(-2, p)))          # smoothstep on [0,1]
def mixf(t, a, b): return {"type": "lithostitched:mix", "input": t, "argument1": a, "argument2": b}
def floorf(x): return {"type": "lithostitched:floor", "argument": x}
def sinf(x): return {"type": "lithostitched:sin", "argument": x}
def axis(a): return {"type": "lithostitched:axis", "axis": a}

def simplex(freq, salt, octaves, gain):
    return {"type": "lithostitched:simplex", "frequency": freq, "salt": salt, "fractal_type": "fbm",
            "octaves": octaves, "lacunarity": 2.0, "gain": gain}

def write(folder, name, obj):
    obj = share(folder, obj)
    path = os.path.join(ROOT, folder, name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2); f.write("\n")

def main():
    b = 1 / 128.0
    # --- noise configs ------------------------------------------------------------------------------------
    cfgs = {
        "meadow_waves": simplex(P["MEADOW_FREQ"], 801, 2, 0.15),
        "hill_zone":    simplex(P["HILL_ZONE_FREQ"], 802, 2, 0.5),
        "hill_domes":   simplex(P["HILL_FREQ"], 803, 2, 0.25),
        "hill_warp":    simplex(0.004, 804, 2, 0.5),
        "hill_envelope": simplex(0.006, 805, 1, 0.5),
        "hill_kind":    simplex(0.0016, 806, 1, 0.5),
        "lake_zone":    simplex(P["LAKE_FREQ"], 807, 2, 0.35),
    }
    for n, c in cfgs.items(): write("lithostitched/fast_noise_config", n, c)

    # --- mask: where meadows/hills apply (same window as the old forest_hills_mask, but any humidity) -----
    erosion_lo = clamp(mul(10, add("minecraft:overworld/erosion", 0.45)))
    erosion_hi = clamp(mul(10, add(neg("minecraft:overworld/erosion"), 0.7)))
    inland = clamp(mul(1 / 0.15, add("minecraft:overworld/continents", 0.05)))
    not_mountain = add(1, neg(clamp(mul(3, ref("mountain_mask")))))
    not_windswept = add(1, neg(ref("windswept_mask")))
    mask = mul(mul(mul(erosion_lo, erosion_hi), inland), mul(not_mountain, not_windswept))
    write("worldgen/density_function", "open_land_mask", flat(mask))

    # --- hills ---------------------------------------------------------------------------------------------
    zone = clamp(mul(P["HILL_ZONE_GAIN"], add(noise("hill_zone"), P["HILL_ZONE_SHIFT"])))
    write("worldgen/density_function", "hill_zone", flat(zone))
    dome = smooth(clamp(add(mul(1.4, noise("hill_domes")), 0.25)))
    write("worldgen/density_function", "hill_dome", flat(dome))
    th = math.radians(P["RIDGE_ANGLE"])
    u = add(mul(axis("x"), math.cos(th)), mul(axis("z"), math.sin(th)))
    phase = add(mul(2 * math.pi / P["RIDGE_SPACING"], u), mul(3.0, noise("hill_warp")))
    fold = smooth(add(0.5, mul(0.5, sinf(phase))))
    envelope = clamp(add(mul(2.2, noise("hill_envelope")), 0.9))
    write("worldgen/density_function", "hill_ridge", flat(mul(fold, envelope)))
    # gentle terraces: 80% smooth dome + 20% soft steps (~1 block risers at HILL_AMP=25); hard steps looked like cut slopes
    q = mul(ref("hill_dome"), 4)
    frac = add(q, neg(floorf(q)))
    riser = smooth(clamp(add(mul(2, frac), -1)))
    steps = mul(0.25, add(floorf(q), riser))
    write("worldgen/density_function", "hill_terrace", flat(add(mul(0.8, ref("hill_dome")), mul(0.2, steps))))
    kind = noise("hill_kind")
    t1 = clamp(mul(5, add(kind, 0.3)))   # dome -> ridge
    t2 = clamp(mul(5, add(kind, -0.1)))  # ridge -> terraces
    shape = mixf(t2, mixf(t1, ref("hill_dome"), ref("hill_ridge")), ref("hill_terrace"))
    write("worldgen/density_function", "hill_shape", flat(shape))

    # --- combined relief delta, in offset units ---------------------------------------------------------------
    meadow = mul(P["MEADOW_AMP"] / 0.54 * b, mul(noise("meadow_waves"), add(1, mul(-P["MEADOW_FLATTEN"], ref("hill_zone")))))
    hills = lazy(ref("hill_zone"), mul(P["HILL_AMP"] * b, mul(ref("hill_zone"), ref("hill_shape"))))
    write("worldgen/density_function", "open_relief", flat(lazy(ref("open_land_mask"), mul(ref("open_land_mask"), add(meadow, hills)))))

    # --- lakes: where the bowl applies (before the valley filter, which needs the terrain height) -------------
    t0 = P["LAKE_T50"] - P["LAKE_WIDTH"] / 2
    lake = smooth(clamp(mul(1 / P["LAKE_WIDTH"], add(noise("lake_zone"), -t0))))
    write("worldgen/density_function", "lake_zone", flat(lazy(ref("open_land_mask"), mul(ref("open_land_mask"), lake))))

    # --- modifiers ---------------------------------------------------------------------------------------------
    marker = {"type": "lithostitched:wrapped_marker"}
    alpha = {"type": "minecraft:blend_alpha"}
    write("lithostitched/worldgen_modifier", "open_relief", {
        "type": "lithostitched:wrap_density_function", "priority": 1050,
        "target_function": "minecraft:overworld/offset",
        "wrapper_function": add(marker, mul(alpha, ref("open_relief")))})
    floor_offset = SEA_OFFSET + (P["VALLEY_FLOOR_Y"] - 63.5) * b
    excess = mx(0, add(marker, -floor_offset))
    write("lithostitched/worldgen_modifier", "valley_floor", {
        "type": "lithostitched:wrap_density_function", "priority": 900,
        "target_function": "minecraft:overworld/offset",
        "wrapper_function": add(marker, neg(mul(alpha, mul(mul(P["VALLEY_PULL"], ref("open_land_mask")), excess))))})

    # lake bowls, after the meadows and hills (priority 1050): pull the terrain toward a floor below sea level
    zero_off = SEA_OFFSET + (P["LAKE_VALLEY_ZERO_Y"] - 63.5) * b
    valley = clamp(mul(1 / ((P["LAKE_VALLEY_ZERO_Y"] - P["LAKE_VALLEY_FULL_Y"]) * b), add(zero_off, neg(marker))))
    m = mul(ref("lake_zone"), valley)
    floor_off = add(SEA_OFFSET, mul(-P["LAKE_DEPTH"] * b, m))
    write("lithostitched/worldgen_modifier", "lake_bowls", {
        "type": "lithostitched:wrap_density_function", "priority": 1060,
        "target_function": "minecraft:overworld/offset",
        "wrapper_function": add(marker, neg(mul(alpha, lazy(ref("lake_zone"), mul(m, mx(0, add(marker, neg(floor_off))))))))})

if __name__ == "__main__":
    main()
