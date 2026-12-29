#!/usr/bin/env python3
"""Sky marker biomes, so /locate biome finds the mod's landforms. They exist only at Y 256+ (above all terrain):
ground biomes, vegetation, surface rules and features stay exactly as they were.
Run from the repo root: python docs/tools/gen_markers.py"""
import json, os
from share import share

MOD = "taleks-better-landscape"
DATA = f"src/main/resources/data/{MOD}"
# name: ({density function: (min, max)}, English, Russian)
MARKERS = {
    "stone_spires": ({"fantasy_mask": (0.5, None), "fantasy_kind": (None, -0.1)}, "Stone Spires", "Каменные шпили"),
    "tepui": ({"fantasy_mask": (0.5, None), "fantasy_kind": (0.1, None)}, "Tepui", "Тепуи"),
    "forest_spires": ({"forest_spire_mask": (0.5, None)}, "Forest Spires", "Лесные шпили"),
    "cliffs": ({"cliff_mask": (0.5, None)}, "Sheer Cliffs", "Обрывы"),
    "fjord": ({"fjord_mask": (0.5, None)}, "Fjord", "Фьорд"),
    "u_valley": ({"valley_mask": (0.9, None)}, "U-shaped Valley", "U-образная долина"),
    "valley_lake": ({"lake_zone": (0.5, None)}, "Valley Lake", "Долинное озеро"),
}
BIOME = {
    "has_precipitation": True, "temperature": 0.8, "downfall": 0.4,
    # 1.21.11+: sky colour is an environment attribute (fog and water fog equal the dimension defaults), carvers is a list
    "attributes": {"minecraft:visual/sky_color": "#78a7ff"},
    "effects": {"water_color": "#3f76e4"},
    "spawners": {}, "spawn_costs": {}, "carvers": [], "features": [],
}

def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False); f.write("\n")

write(f"{DATA}/worldgen/density_function/fantasy_kind.json", share("worldgen/density_function",
      {"type": "minecraft:flat_cache", "argument": {"type": "lithostitched:fast_noise",
       "config": f"{MOD}:fantasy_kind", "xz_scale": 1.0, "y_scale": 0.0}}))

for priority, (name, (masks, _, _)) in enumerate(MARKERS.items(), 100):
    # depth is checked first (ParameterMapMixin) and rejects everything near or under the ground at once
    parameters = {"depth": {"max_inclusive": -0.1}, "minecraft:y": {"min_inclusive": 256}}
    for mask, (lo, hi) in masks.items():
        parameters[f"{MOD}:{mask}"] = {k: v for k, v in (("min_inclusive", lo), ("max_inclusive", hi)) if v is not None}
    write(f"{DATA}/worldgen/biome/{name}.json", BIOME)
    write(f"{DATA}/lithostitched/biome_injector/marker_{name}.json", {
        "type": "lithostitched:force_placement", "dimension": "minecraft:overworld", "priority": priority,
        "biome": f"{MOD}:{name}", "parameters": parameters})

for lang, i in (("en_us", 1), ("ru_ru", 2)):
    write(f"src/main/resources/assets/{MOD}/lang/{lang}.json",
          {f"biome.{MOD}.{name}": v[i] for name, v in MARKERS.items()})
