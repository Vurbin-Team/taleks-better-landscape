#!/usr/bin/env python3
"""Stage 5: rare 60-100 block cliffs, their rock, and snow on mountain summits.
Run from the repo root: python docs/tools/gen_cliffs.py"""
from gen_open_relief import ref, noise, mul, add, clamp, flat, lazy, smooth, neg, simplex, write

ZONE_T, ZONE_GAIN = 0.68, 4.0   # higher T = rarer. 0.68: cliff ground on ~6% of the area before the land filters
LINE_WIDTH = 0.03               # noise range of the wall, ~5 blocks across (bigger = less vertical)
HEIGHT, HEIGHT_VAR = 80.0, 20.0 # blocks: 60..100
WALL_SLOPE = 2.0                # real blocks climbing this much per block are bare rock

def ab(x): return {"type": "minecraft:abs", "argument": x}
def cond(c, r): return {"type": "minecraft:condition", "if_true": c, "then_run": r}
def seq(*r): return {"type": "minecraft:sequence", "sequence": list(r)}
def block(n): return {"type": "minecraft:block", "result_state": {"Name": "minecraft:" + n}}
def biomes(s): return {"type": "minecraft:biome", "biome_is": ["minecraft:" + b for b in s.split()]}
def nt(n, lo): return {"type": "minecraft:noise_threshold", "noise": ref(n), "min_threshold": lo, "max_threshold": 100.0}
def y_above(y): return {"type": "minecraft:y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 0, "add_stone_depth": False}
def not_(c): return {"type": "minecraft:not", "invert": c}
def peak(**kw): return {"type": ref("peak"), **kw}
def top_blocks(rule):
    """only the top 4 blocks of dry ground"""
    return cond({"type": "minecraft:above_preliminary_surface"},
        cond({"type": "minecraft:water", "offset": -1, "surface_depth_multiplier": 0, "add_stone_depth": False},
        cond({"type": "minecraft:stone_depth", "offset": 3, "surface_type": "floor", "add_surface_depth": False,
              "secondary_depth_range": 0}, rule)))
def surface(name, priority, rule):
    write("lithostitched/worldgen_modifier", name, {"type": "lithostitched:add_surface_rule",
        "priority": priority, "levels": ["minecraft:overworld"], "surface_rule": rule})

def main():
    write("lithostitched/fast_noise_config", "cliff_zone", simplex(0.0009, 811, 1, 0.5))
    write("lithostitched/fast_noise_config", "cliff_line", simplex(0.003, 812, 2, 0.3))

    # --- where: rare blobs, inland, away from mountains, windswept country and rivers
    env = smooth(clamp(mul(ZONE_GAIN, add(noise("cliff_zone"), -ZONE_T))))
    inland = clamp(mul(8, add("minecraft:overworld/continents", -0.03)))
    not_mountain = add(1, neg(clamp(mul(3, ref("mountain_mask")))))
    not_windswept = add(1, neg(ref("windswept_mask")))
    off_river = clamp(mul(5, add(ab("minecraft:overworld/ridges"), -0.15)))
    write("worldgen/density_function", "cliff_mask",
          flat(mul(env, mul(inland, mul(not_mountain, mul(not_windswept, off_river))))))
    # --- the wall: a near-vertical step along the zero line of cliff_line
    step = clamp(add(mul(1 / LINE_WIDTH, noise("cliff_line")), 0.5))
    height = add(HEIGHT / 128, mul(HEIGHT_VAR / 128, clamp(mul(2, noise("hill_kind")), -1, 1)))
    write("worldgen/density_function", "cliff_delta",
          flat(lazy(ref("cliff_mask"), mul(ref("cliff_mask"), mul(step, height)))))
    write("lithostitched/worldgen_modifier", "cliffs", {
        "type": "lithostitched:wrap_density_function", "priority": 1070,
        "target_function": "minecraft:overworld/offset",
        "wrapper_function": add({"type": "lithostitched:wrapped_marker"},
                                mul({"type": "minecraft:blend_alpha"}, ref("cliff_delta")))})

    # --- bare rock on very steep lowland walls (after snow, before the hill gradient)
    surface("cliff_rock", 915, cond(biomes("plains sunflower_plains forest flower_forest birch_forest "
        "old_growth_birch_forest dark_forest taiga old_growth_pine_taiga old_growth_spruce_taiga meadow savanna "
        "snowy_plains snowy_taiga grove snowy_slopes snowy_beach river frozen_river"),
        top_blocks(cond(peak(mode="surface_slope", min=WALL_SLOPE),
                        seq(cond(nt("peak_rock_tone", 0.3), block("andesite")), block("stone"))))))

    # --- snow on summits. Priority 870 = first in line: steep_rock_gradient painted everything above y125 grey
    snow = cond(not_(peak(mode="surface_slope", min=2.5)), block("snow_block"))   # walls stay rock
    surface("summit_snow", 870, cond(biomes("jagged_peaks frozen_peaks stony_peaks snowy_slopes grove meadow"),
        top_blocks(cond(y_above(140), seq(
            cond(y_above(185), snow),
            cond(peak(mode="drop", max=22.0, min_relief=48.0), snow),
            cond(peak(mode="drop", max=32.0, min_relief=48.0), cond(nt("forest_floor_dither", 0.0), snow)))))))

if __name__ == "__main__":
    main()
