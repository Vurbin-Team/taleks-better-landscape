#!/usr/bin/env python3
"""Stage 6: fjords. On cold mountainous coasts the river valley (ridges zero line) is cut below sea level,
so the sea floods it. Water ~60 wide, stone walls 40-60 blocks, rounded rim and shore.
Run from the repo root: python docs/tools/gen_fjords.py   (rock on the walls: cliff_rock in gen_cliffs.py)"""
from gen_open_relief import ref, mul, add, clamp, mx, neg, square, flat, lazy, smooth, write, SEA_OFFSET
from gen_cliffs import ab
from gen_valleys import GRAD

BED_Y, RISE = 48, 62          # sea bed on the axis, then the wall climbs RISE blocks ...
RISE_FROM, RISE_TO = 18, 52   # ... between these distances from the axis (water edge ~30, so ~60 wide)
OUTER_FROM, OUTER_SLOPE = 45, 1.0  # past the rim the cap keeps climbing until it meets the mountain
ROUND = 8                     # blocks: how much the rim is rounded

def off(y): return SEA_OFFSET + (y - 63.5) / 128
def ramp(x, start, width): return smooth(clamp(mul(1 / width, add(x, -start))))

def main():
    temperature = {"type": "minecraft:shifted_noise", "noise": "minecraft:temperature", "xz_scale": 0.25,
                   "y_scale": 0.0, "shift_x": "minecraft:shift_x", "shift_y": 0.0, "shift_z": "minecraft:shift_z"}
    c, erosion = "minecraft:overworld/continents", "minecraft:overworld/erosion"
    # --- where: coast (fades out inland = fjord head), mountains, cold
    coast = mul(ramp(c, -0.4, 0.15), add(1, neg(ramp(c, 0.2, 0.15))))
    rugged = ramp(mul(-1, erosion), 0.35, 0.15)
    cold = ramp(mul(-1, temperature), 0.15, 0.1)
    not_windswept = add(1, neg(ref("windswept_mask")))
    write("worldgen/density_function", "fjord_env", flat(mul(coast, mul(rugged, mul(cold, not_windswept)))))
    write("worldgen/density_function", "fjord_dist",
          flat(mul(1 / GRAD, ab("minecraft:overworld/ridges"))))   # blocks from the fjord axis
    dist = ref("fjord_dist")
    cap = add(off(BED_Y), add(mul(RISE / 128, ramp(dist, RISE_FROM, RISE_TO - RISE_FROM)),
                              mul(OUTER_SLOPE / 128, mx(0, add(dist, -OUTER_FROM)))))
    write("worldgen/density_function", "fjord_mask", flat(lazy(ref("fjord_env"),
          mul(ref("fjord_env"), add(1, neg(ramp(dist, OUTER_FROM, 30)))))))

    marker, alpha = {"type": "lithostitched:wrapped_marker"}, {"type": "minecraft:blend_alpha"}
    def wrap(name, target, fn):
        write("lithostitched/worldgen_modifier", name, {"type": "lithostitched:wrap_density_function",
              "priority": 1090, "target_function": target, "wrapper_function": fn})
    # --- smooth max(0, terrain - cap): no sharp corner where the wall meets the mountain
    k = ROUND / 128
    e = add(marker, neg(cap))
    q = clamp(mul(1 / (2 * k), add(e, k)))
    cut = add(mul(k, square(q)), mx(0, add(e, -k)))
    wrap("fjords", "minecraft:overworld/offset",
         add(marker, neg(mul(alpha, lazy(ref("fjord_env"), mul(ref("fjord_env"), cut))))))
    wrap("fjord_jaggedness", "minecraft:overworld/jaggedness", mul(marker, add(1, neg(ref("fjord_mask")))))
    wrap("fjord_smooth", "minecraft:overworld/base_3d_noise", mul(marker, add(1, mul(-0.85, ref("fjord_mask")))))

if __name__ == "__main__":
    main()
