#!/usr/bin/env python3
"""Stage 3: meandering rivers.
The mod already replaces `minecraft:overworld/ridges` with its own simplex noise (lithostitched/worldgen_modifier/ridges.json,
noise `fast_noise_config/ridges`). Rivers are the zero line of that function, and it feeds both the biome parameter `weirdness`
(river biome) and the terrain splines, so bending the zero line moves water, banks and biome together.

This script wraps the ridges noise node in `lithostitched:shift`: it is read at coordinates pushed sideways by two slow noises,
so the river's zero line gets smooth S-bends. Rivers in the mod are already wide (~40 blocks), so no widening by default.
Re-runnable: it unwraps an earlier shift first. `docs/tools/ridges.original.json` is the file as it was before this script.
Do NOT make the shift depend on mountain_mask / open_land_mask: they read ridges_folded -> a cycle.

Run from the repo root:  python docs/tools/gen_rivers.py
Turn meanders off: MEANDER = 0 and run again (or copy ridges.original.json back over ridges.json).
"""
import json, os

P = dict(
    MEANDER=80.0,        # blocks, ~ the sideways push at its strongest (typical push is about a third of it). 0 = off
    MEANDER_FREQ=0.004,  # simplex frequency; bends repeat every ~250-400 blocks. Higher = tighter bends, lower = lazy curves
)
NS = "taleks-better-landscape"
ROOT = os.path.join("src", "main", "resources", "data", NS)
RIDGES = os.path.join(ROOT, "lithostitched", "worldgen_modifier", "ridges.json")

def ref(n): return f"{NS}:{n}"
def mul(a, b): return {"type": "minecraft:mul", "argument1": a, "argument2": b}

def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2); f.write("\n")

def is_ridge_noise(n):
    return isinstance(n, dict) and n.get("type") == "lithostitched:fast_noise" and n.get("config") == ref("ridges")

def rewrite(n, wrap):
    """replace the ridges noise node (bare or already inside a shift) by wrap(bare node)"""
    if isinstance(n, dict):
        if n.get("type") == "lithostitched:shift" and is_ridge_noise(n.get("input")):
            return rewrite(n["input"], wrap)
        if is_ridge_noise(n):
            return wrap(n)
        return {k: rewrite(v, wrap) for k, v in n.items()}
    if isinstance(n, list):
        return [rewrite(v, wrap) for v in n]
    return n

def main():
    for axis, salt in (("x", 911), ("z", 912)):
        write(os.path.join(ROOT, "lithostitched", "fast_noise_config", f"river_meander_{axis}.json"), {
            "type": "lithostitched:simplex", "frequency": P["MEANDER_FREQ"], "salt": salt,
            "fractal_type": "fbm", "octaves": 1, "lacunarity": 2.0, "gain": 0.5})
    def push(axis):
        return mul(P["MEANDER"] * 2.0, {"type": "lithostitched:fast_noise", "config": ref(f"river_meander_{axis}"), "xz_scale": 1.0, "y_scale": 0.0})
    def wrap(node):
        if P["MEANDER"] <= 0:
            return node
        return {"type": "lithostitched:shift", "input": node, "shift_x": push("x"), "shift_y": 0, "shift_z": push("z")}
    with open(RIDGES, encoding="utf-8") as f:
        rule = json.load(f)
    write(RIDGES, rewrite(rule, wrap))

if __name__ == "__main__":
    main()
