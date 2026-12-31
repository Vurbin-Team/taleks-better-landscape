"""Общий гейт для правил поверхности (26.3): подземные блоки отсекаются одной проверкой.
Запуск из корня проекта. Падает, если правило в группе может сработать вне гейта (тогда вид мира изменился бы)."""
import json, pathlib

D = pathlib.Path("src/main/resources/data/taleks-better-landscape/worldgen/material_rule")
GATE_DEPTH = {"type": "minecraft:stone_depth", "offset": 3, "surface_type": "floor",
              "add_surface_depth": False, "secondary_depth_range": 0}
ABOVE = {"type": "minecraft:above_preliminary_surface"}
UNGATED = ["shore_sand_gravel", "steep_rock_gradient"]  # работают и глубже: остаются снаружи, в конце


def load(ref):
    return json.loads((D / (ref.split(":")[1] + ".json")).read_text(encoding="utf-8"))


def covered(rule, depth=False, above=False):
    """True, если каждый путь до блока уже требует оба условия гейта."""
    if isinstance(rule, str):
        return covered(load(rule), depth, above)
    kind = rule["type"].split(":")[-1]
    if kind == "sequence":
        return all(covered(r, depth, above) for r in rule["sequence"])
    if kind == "condition":
        c = rule["if_true"]
        if isinstance(c, dict):
            if c["type"] == GATE_DEPTH["type"]:
                depth |= (c["surface_type"] == "floor" and not c["add_surface_depth"]
                          and c["secondary_depth_range"] == 0 and c["offset"] <= GATE_DEPTH["offset"])
            above |= c["type"] == ABOVE["type"]
        return covered(rule["then_run"], depth, above)
    return depth and above


def cond(if_true, then_run):
    return {"type": "minecraft:condition", "if_true": if_true, "then_run": then_run}


def refs(rule):
    if isinstance(rule, str):
        return [rule]
    if "sequence" in rule:
        return [x for r in rule["sequence"] for x in refs(r)]
    return refs(rule["then_run"])


path = D / "surface.json"
order = refs(json.loads(path.read_text(encoding="utf-8")))
tail = ["taleks-better-landscape:" + n for n in UNGATED]
assert order[-len(tail):] == tail, "порядок правил изменился"
gated = order[:-len(tail)]
bad = [r for r in gated if not covered(r)]
assert not bad, f"нельзя под гейт: {bad}"
new = {"type": "minecraft:sequence",
       "sequence": [cond(GATE_DEPTH, cond(ABOVE, {"type": "minecraft:sequence", "sequence": gated}))] + tail}
path.write_text(json.dumps(new, indent=2) + "\n", encoding="utf-8")
assert refs(new) == order
print("под гейтом:", len(gated), "снаружи:", len(tail))
