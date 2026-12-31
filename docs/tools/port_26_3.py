#!/usr/bin/env python3
"""One-shot data port 26.2 -> 26.3 (vanilla formats + Lithostitched 2.0). Run from the project root, once.
The gen_*.py scripts still write 26.2 formats."""
import json, math, pathlib, struct, sys

DATA = pathlib.Path('src/main/resources/data/taleks-better-landscape')
UNARY = {'abs', 'square', 'cube', 'half_negative', 'quarter_negative', 'squeeze', 'invert',
         'blend_density', 'interpolated', 'flat_cache', 'cache_2d', 'cache_once'}
CACHES = {'minecraft:flat_cache', 'minecraft:cache_2d', 'minecraft:cache_once'}
SHARED = 'taleks-better-landscape:shared'


def next_float_up(v):
    bits = struct.unpack('<i', struct.pack('<f', v))[0]
    return struct.unpack('<f', struct.pack('<i', bits + 1 if v >= 0 else bits - 1))[0]


def state(d):
    out = {'id': d['Name']}
    if d.get('Properties'):
        out['properties'] = d['Properties']
    return out


def conv(o):
    if isinstance(o, list):
        return [conv(v) for v in o]
    if not isinstance(o, dict):
        return o
    o = {k: conv(v) for k, v in o.items()}
    if 'Name' in o:
        return state(o)
    t = o.get('type')
    if not isinstance(t, str):
        return o

    # features lost their "config" wrapper
    if isinstance(o.get('config'), dict):
        cfg = o.pop('config')
        o.update(cfg)

    ns, _, name = t.partition(':')
    if t == SHARED:
        # minecraft:cache covers volumes, our node covers single points and keeps the hash cheap
        return {'type': 'minecraft:cache', 'input': o}
    if t in CACHES:
        inner = o['argument']
        if isinstance(inner, dict) and inner.get('type') == 'minecraft:cache':
            return inner
        return {'type': 'minecraft:cache', 'input': inner}
    if ns == 'minecraft' and name in UNARY:
        o['type'] = 'minecraft:reciprocal' if name == 'invert' else t
        o['input'] = o.pop('argument')
    elif t in ('minecraft:add', 'minecraft:mul', 'minecraft:min', 'minecraft:max'):
        o['left'] = o.pop('argument1')
        o['right'] = o.pop('argument2')
    elif t == 'minecraft:constant':
        return o['value']
    elif t == 'minecraft:shifted_noise':
        o['type'] = 'minecraft:noise'
        for k in ('shift_x', 'shift_y', 'shift_z'):
            if o.get(k) == 0:
                del o[k]
    elif t == 'minecraft:y_clamped_gradient':
        return {'type': 'minecraft:gradient', 'axis': 'y',
                'from_coordinate': o['from_y'], 'from_value': o['from_value'],
                'to_coordinate': o['to_y'], 'to_value': o['to_value']}
    elif t == 'lithostitched:sin':
        o['input'] = o.pop('argument')
    elif t == 'lithostitched:floor':
        return {'type': 'minecraft:floor', 'input': o['argument']}
    elif t == 'lithostitched:axis':
        o['type'] = 'taleks-better-landscape:axis'
    elif t == 'lithostitched:mix':
        # Lithostitched clamped the alpha to [0, 1]; vanilla lerp is given the clamp explicitly
        return {'type': 'minecraft:lerp',
                'alpha': {'type': 'minecraft:clamp', 'input': o['input'], 'min': 0.0, 'max': 1.0},
                'first': o['argument1'], 'second': o['argument2']}
    elif t == 'lithostitched:select':
        out = o['fallback']
        for s in reversed(o['selections']):
            lo, hi = s['range']
            out = {'type': 'minecraft:range_choice', 'input': o['input'], 'min_inclusive': lo,
                   'max_exclusive': next_float_up(hi), 'when_in_range': s['function'], 'when_out_of_range': out}
        return out
    elif t == 'minecraft:simple_state_provider':
        return o['state']
    elif t == 'minecraft:weighted_state_provider':
        o['type'] = 'minecraft:weighted'
    elif t == 'lithostitched:weighted_selector':
        o['type'] = 'minecraft:weighted_random_selector'
    elif t == 'minecraft:random_offset':
        return {'type': 'minecraft:offset', 'x': o['xz_spread'], 'y': o['y_spread'], 'z': o['xz_spread']}
    elif t == 'lithostitched:offset':
        return {'type': 'minecraft:offset', 'x': o['x_offset'], 'y': o['y_offset'], 'z': o['z_offset']}
    return o


def noise(d):
    """amplitudes/firstOctave -> base_amplitude/base_octave; the formula reproduces every vanilla 26.3 noise."""
    amps = d['amplitudes']
    used = [i for i, a in enumerate(amps) if a]
    value_factor = (1 / 6) / (0.1 * (1 + 1 / (used[-1] - used[0] + 1)))
    weights = [a / 2 ** i for i, a in enumerate(amps)]
    k = 0.955388882960065 / (5 / 6)
    out = {'base_octave': d['firstOctave'], 'octave_count': len(amps),
           'base_amplitude': value_factor * k * math.sqrt(sum(w * w for w in weights)) / sum(weights)}
    if any(a != 1 for a in amps):
        out['amplitude_modifiers'] = amps
    return out


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + '\n')


def main():
    if (DATA / 'worldgen/feature').exists():
        sys.exit('already ported')
    surface = []
    for f in sorted(DATA.rglob('*.json')):
        rel = f.relative_to(DATA).parts
        d = json.loads(f.read_text())
        if rel[:2] == ('worldgen', 'noise'):
            write(f, noise(d))
            continue
        d = conv(d)
        if rel[:2] == ('worldgen', 'biome'):
            assert not d.pop('spawners', None) and not d.pop('spawn_costs', None)
        if d.get('type') == 'lithostitched:add_surface_rule':
            assert d.get('levels') == ['minecraft:overworld'] and set(d) <= {'type', 'priority', 'levels', 'surface_rule'}, f
            surface.append((d.get('priority', 1000), f.stem, d['surface_rule']))
            f.unlink()
        elif rel[:2] == ('worldgen', 'configured_feature'):
            write(DATA / 'worldgen/feature' / f.name, d)
            f.unlink()
        else:
            write(f, d)

    # one modifier instead of many: the order is explicit (lowest priority first = wins, as before)
    surface.sort()
    for _, name, rule in surface:
        write(DATA / 'worldgen/material_rule' / (name + '.json'), rule)
    write(DATA / 'worldgen/material_rule/surface.json', {
        'type': 'minecraft:sequence', 'sequence': ['taleks-better-landscape:' + n for _, n, _ in surface]})
    write(DATA / 'lithostitched/worldgen_modifier/surface.json', {
        'type': 'lithostitched:set_material_rule', 'target_rules': 'minecraft:overworld',
        'material_rule': 'taleks-better-landscape:surface', 'injection_type': 'prepend'})
    print('surface rules:', [(p, n) for p, n, _ in surface])


if __name__ == '__main__':
    main()
