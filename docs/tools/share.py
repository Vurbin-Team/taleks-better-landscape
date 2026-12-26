#!/usr/bin/env python3
"""Generation speed: mark reused terrain parts with taleks-better-landscape:shared (SharedDensityFunction).
The generators call share() on everything they write; run this file to apply it to hand-written JSON too.
Run from the repo root: python docs/tools/share.py"""
import glob, json, os

SHARED = "taleks-better-landscape:shared"
MARKER = {"type": "lithostitched:wrapped_marker"}
TARGETS_2D = ("minecraft:overworld/offset", "minecraft:overworld/factor", "minecraft:overworld/jaggedness")

def markers(e):
    if e == MARKER: return 1
    if isinstance(e, dict): return 0 if e.get("type") == SHARED else sum(map(markers, e.values()))
    return sum(map(markers, e)) if isinstance(e, list) else 0

def wrap_markers(e):
    if e == MARKER: return {"type": SHARED, "argument": dict(MARKER)}
    if isinstance(e, dict): return e if e.get("type") == SHARED else {k: wrap_markers(v) for k, v in e.items()}
    return [wrap_markers(v) for v in e] if isinstance(e, list) else e

def share(folder, obj):
    """Every density function of this mod is 2D, which is what the column cache needs: keep it that way."""
    if folder == "worldgen/density_function" and not (isinstance(obj, dict) and obj.get("type") == SHARED):
        return {"type": SHARED, "argument": obj}
    if folder == "lithostitched/worldgen_modifier" and obj.get("target_function") in TARGETS_2D \
            and markers(obj["wrapper_function"]) > 1:
        return {**obj, "wrapper_function": wrap_markers(obj["wrapper_function"])}
    return obj

def main():
    root = "src/main/resources/data/taleks-better-landscape"
    for folder in ("worldgen/density_function", "lithostitched/worldgen_modifier"):
        for path in glob.glob(f"{root}/{folder}/*.json"):
            with open(path, encoding="utf-8") as f: old = json.load(f)
            new = share(folder, old)
            if new != old:
                with open(path, "w", encoding="utf-8", newline="\n") as f:
                    json.dump(new, f, indent=2); f.write("\n")
    # the finished height (and factor, jaggedness): one cached value per column on top of all layers
    for name in ("offset", "factor", "jaggedness"):
        path = f"{root}/lithostitched/worldgen_modifier/cache_{name}.json"
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump({"type": "lithostitched:wrap_density_function", "priority": 2000,
                       "target_function": f"minecraft:overworld/{name}", "wrapper_function": {
                           "type": "minecraft:flat_cache", "argument": {"type": SHARED, "argument": MARKER}}}, f, indent=2)
            f.write("\n")

if __name__ == "__main__":
    main()
