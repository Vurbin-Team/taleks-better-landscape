#!/usr/bin/env python3
"""Stage 5: U-shaped valleys in mountains and foothills: flat floor, river, walls.
The valleys follow the ridges zero line: the terrain splines and mountain_mask already go down there, so we widen
an existing valley instead of cutting a new one across the ridges (v1 did that and left fins).
Run from the repo root: python docs/tools/gen_valleys.py"""
from gen_open_relief import ref, mul, add, clamp, mx, neg, flat, lazy, smooth, simplex, write, SEA_OFFSET
from gen_cliffs import ab

GRAD = 0.0041                  # |overworld/ridges| per block near its zero line (measured, without meanders)
FLOOR_HALF, WALL_RUN = 30, 60  # blocks: floor 60 wide, then walls climb back to the untouched mountain
FLOOR_Y, BROOK_Y = 66, 60      # river bed is below sea level (63), so vanilla water fills it
BROOK_HALF, BROOK_BANK = 2, 16  # blocks; wide BANK = gentle shore (owner: transitions must always be smooth)

def off(y): return SEA_OFFSET + (y - 63.5) / 128

def main():
    # --- where: mountains and foothills, not windswept, inland. NOT mountain_mask: it is 0 at the river itself
    rugged = clamp(mul(2.2222, add(mul(-1, "minecraft:overworld/erosion"), -0.15)))
    env = smooth(clamp(mul(8, add(rugged, -0.03))))
    inland = clamp(mul(8, add("minecraft:overworld/continents", -0.03)))
    not_windswept = add(1, neg(ref("windswept_mask")))
    write("worldgen/density_function", "valley_env", flat(mul(env, mul(inland, not_windswept))))
    # --- cross-section: 1 on the floor, rounded walls (U), 0 outside
    dist = mul(1 / GRAD, ab("minecraft:overworld/ridges"))                  # blocks from the valley axis
    wall = smooth(clamp(mul(1 / WALL_RUN, add(dist, -FLOOR_HALF))))  # no sharp foot or rim
    write("worldgen/density_function", "valley_mask",
          flat(lazy(ref("valley_env"), mul(ref("valley_env"), add(1, neg(wall))))))
    brook = clamp(mul(1 / BROOK_BANK, add(BROOK_HALF + BROOK_BANK, neg(dist))))
    write("worldgen/density_function", "valley_brook",
          flat(lazy(ref("valley_mask"), smooth(brook))))

    marker, alpha = {"type": "lithostitched:wrapped_marker"}, {"type": "minecraft:blend_alpha"}
    def wrap(name, target, fn, priority=1080):
        write("lithostitched/worldgen_modifier", name, {"type": "lithostitched:wrap_density_function",
              "priority": priority, "target_function": target, "wrapper_function": fn})
    # --- cut the terrain down toward the floor (and the brook bed)
    floor = add(off(FLOOR_Y), mul((BROOK_Y - FLOOR_Y) / 128, ref("valley_brook")))
    excess = mx(0, add(marker, neg(floor)))
    wrap("valleys", "minecraft:overworld/offset", add(marker, neg(mul(alpha,
         lazy(ref("valley_mask"), mul(ref("valley_mask"), excess))))))
    # --- keep the floor flat: no jagged spikes, almost no 3d noise
    wrap("valley_jaggedness", "minecraft:overworld/jaggedness", mul(marker, add(1, neg(ref("valley_mask")))))
    wrap("valley_smooth", "minecraft:overworld/base_3d_noise", mul(marker, add(1, mul(-0.95, ref("valley_mask")))))

    # --- one green biome on the whole floor, else a sharp taiga / snowy slopes edge runs along it.
    # force_placement: the LOWEST priority wins, so below the peaks (900) and slopes (1000+)
    write("lithostitched/biome_injector", "valley_taiga", {"type": "lithostitched:force_placement",
          "dimension": "minecraft:overworld", "priority": 800, "biome": "minecraft:taiga",
          "parameters": {ref("valley_mask"): {"min_inclusive": 0.9}, "depth": {"max_inclusive": 0.18}}})

if __name__ == "__main__":
    main()
