"""Share of land covered by each mask. Statistics only (not the world seed). pip: numpy pyfastnoiselite
python docs/tools/shares.py [mask[=threshold] ...]"""
import json, sys, pathlib, numpy as np
from pyfastnoiselite import pyfastnoiselite as fnl

RES = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/data"
MOD = "taleks-better-landscape"
# vanilla 1.21.1 climate noises: firstOctave, amplitudes
VANILLA = {"minecraft:temperature": (-10, [1.5, 0, 1, 0, 0, 0]), "minecraft:vegetation": (-8, [1, 1, 0, 0, 0, 0])}
WRAPPED = {f"minecraft:overworld/{n}": RES / MOD / f"lithostitched/worldgen_modifier/{n}.json"
           for n in ("continents", "erosion", "ridges")}


def load(p):
    return json.loads(p.read_text(encoding="utf-8"))


def perlin(x, y, z, seed):
    rng = np.random.default_rng(seed)
    perm = np.tile(rng.permutation(256), 3)
    off = rng.random(3) * 256
    p = [x + off[0], np.full_like(x, y + off[1]), z + off[2]]
    i = [np.floor(v).astype(np.int64) & 255 for v in p]
    f = [v - np.floor(v) for v in p]
    g = np.array([(1,1,0),(-1,1,0),(1,-1,0),(-1,-1,0),(1,0,1),(-1,0,1),(1,0,-1),(-1,0,-1),
                  (0,1,1),(0,-1,1),(0,1,-1),(0,-1,-1),(1,1,0),(0,-1,1),(-1,1,0),(0,-1,-1)], float)
    u, v, w = (t * t * t * (t * (t * 6 - 15) + 10) for t in f)

    def corner(a, b, c):
        h = perm[perm[perm[i[0] + a] + i[1] + b] + i[2] + c] & 15
        return g[h, 0] * (f[0] - a) + g[h, 1] * (f[1] - b) + g[h, 2] * (f[2] - c)

    lerp = lambda t, a, b: a + t * (b - a)
    return lerp(w, lerp(v, lerp(u, corner(0,0,0), corner(1,0,0)), lerp(u, corner(0,1,0), corner(1,1,0))),
                   lerp(v, lerp(u, corner(0,0,1), corner(1,0,1)), lerp(u, corner(0,1,1), corner(1,1,1))))


def normal_noise(name, x, z):
    if name in VANILLA:
        first, amps = VANILLA[name]
    else:
        ns, path = name.split(":")
        d = load(RES / ns / f"worldgen/noise/{path}.json")
        first, amps = d["firstOctave"], d["amplitudes"]
    used = [k for k, a in enumerate(amps) if a]
    factor = (1 / 6) / (0.1 * (1 + 1 / (used[-1] - used[0] + 1)))
    total = 0
    for k in used:
        scale = 2.0 ** (first + k)
        weight = amps[k] * 2 ** (len(amps) - 1) / (2 ** len(amps) - 1) / 2 ** k
        seed = sum(map(ord, name)) * 31 + k
        total = total + weight * (perlin(x * scale, 0, z * scale, seed)
                                  + perlin(x * scale * 1.0181268882175227, 0, z * scale * 1.0181268882175227, seed + 7919))
    return total * factor


def fast(name, x, y, z):
    ns, path = name.split(":")
    c = load(RES / ns / f"lithostitched/fast_noise_config/{path}.json")
    n = fnl.FastNoiseLite(1234 + c.get("salt", 0))
    n.frequency = c["frequency"]
    kind = c["type"].split(":")[1]
    n.noise_type = {"simplex": fnl.NoiseType.NoiseType_OpenSimplex2S, "perlin": fnl.NoiseType.NoiseType_Perlin,
                    "cellular": fnl.NoiseType.NoiseType_Cellular}[kind]
    if kind == "cellular":
        n.cellular_distance_function = {"euclidean": fnl.CellularDistanceFunction.CellularDistanceFunction_Euclidean}[c["distance_function"]]
        n.cellular_return_type = {"distance": fnl.CellularReturnType.CellularReturnType_Distance,
                                  "cell_value": fnl.CellularReturnType.CellularReturnType_CellValue}[c["return_type"]]
        n.cellular_jitter = c.get("jitter", 1.0)
    elif c.get("fractal_type", "none") != "none":
        n.fractal_type = {"fbm": fnl.FractalType.FractalType_FBm, "ridged": fnl.FractalType.FractalType_Ridged,
                          "ping_pong": fnl.FractalType.FractalType_PingPong}[c["fractal_type"]]
        n.fractal_octaves = c.get("octaves", 3)
        n.fractal_lacunarity = c.get("lacunarity", 2.0)
        n.fractal_gain = c.get("gain", 0.5)
    return n.gen_from_coords(np.array([x, y, z], np.float32)).astype(float)


def ev(o, x, z, memo):
    if isinstance(o, (int, float)):
        return np.full_like(x, o)
    if isinstance(o, str):
        if o == "minecraft:overworld/ridges_folded":
            return -3 * (-1 / 3 + np.abs(-2 / 3 + np.abs(ev("minecraft:overworld/ridges", x, z, memo))))
        if o.startswith("minecraft:shift_"):
            return np.zeros_like(x)
        key = (o, x.ctypes.data, z.ctypes.data)
        if key not in memo:
            ns, path = o.split(":")
            tree = load(WRAPPED[o])["wrapper_function"] if o in WRAPPED else load(RES / ns / f"worldgen/density_function/{path}.json")
            memo[key] = (ev(tree, x, z, memo), x, z)  # x, z kept alive so their addresses stay unique
        return memo[key][0]
    t = o["type"].split(":")[1]
    e = lambda k: ev(o[k], x, z, memo)
    if t in ("flat_cache", "cache_2d", "cache_once", "interpolated", "shared"):
        return e("argument")
    if t == "add": return e("argument1") + e("argument2")
    if t == "mul": return e("argument1") * e("argument2")
    if t == "min": return np.minimum(e("argument1"), e("argument2"))
    if t == "max": return np.maximum(e("argument1"), e("argument2"))
    if t == "abs": return np.abs(e("argument"))
    if t == "square": return e("argument") ** 2
    if t == "floor": return np.floor(e("argument"))
    if t == "sin": return np.sin(e("argument"))
    if t == "clamp": return np.clip(e("input"), o["min"], o["max"])
    if t == "axis": return {"x": x, "y": np.zeros_like(x), "z": z}[o["axis"]]
    if t == "mix":
        k = np.clip(e("input"), 0, 1)
        return e("argument1") * (1 - k) + e("argument2") * k
    if t == "range_choice":
        v = e("input")
        return np.where((v >= o["min_inclusive"]) & (v < o["max_exclusive"]), e("when_in_range"), e("when_out_of_range"))
    if t == "noise":
        return normal_noise(o["noise"], x * o.get("xz_scale", 1), z * o.get("xz_scale", 1))
    if t == "shifted_noise":
        return normal_noise(o["noise"], x * o.get("xz_scale", 1), z * o.get("xz_scale", 1))  # offset shift ignored
    if t == "fast_noise":
        s = lambda k: ev(o.get(k, 0), x, z, memo)
        k = o.get("xz_scale", 1.0)
        return fast(o["config"], x * k + s("shift_x"), s("shift_y"), z * k + s("shift_z"))
    if t == "shift":
        nx = x + ev(o.get("shift_x", 0), x, z, memo)
        nz = z + ev(o.get("shift_z", 0), x, z, memo)
        memo[("keep", id(o), x.ctypes.data)] = (nx, nz)
        return ev(o["input"], nx, nz, memo)
    raise ValueError(t)


if __name__ == "__main__":
    rng = np.random.default_rng(1)
    x, z = rng.uniform(-400_000, 400_000, (2, 400_000))
    memo = {}
    land = ev("minecraft:overworld/continents", x, z, memo) >= -0.11
    names = sys.argv[1:] or sorted(p.stem for p in (RES / MOD / "worldgen/density_function").glob("*_mask.json"))
    for spec in names:
        name, _, th = spec.partition("=")
        v = ev(f"{MOD}:{name}", x, z, memo)[land]
        print(f"{name:20s} >={th or 0.5}: {100 * np.mean(v >= float(th or 0.5)):6.2f}%   >0: {100 * np.mean(v > 0):6.2f}%")
