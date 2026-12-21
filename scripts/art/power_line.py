"""Draw the FE power line's own textures and point its models at them.

Covers the solar and glowstone core generators (all tiers), batteries (all tiers and charge levels), red alloy
wire, the four electric lights and the water dynamos' generator hatch. Run from the repository root:

    python scripts/art/power_line.py
"""
from pathlib import Path
import json
import random
import sys

ROOT = Path('coppermine/src/main/resources/assets/coppermine')
BLOCK = ROOT / 'textures/block/power'
ITEM = ROOT / 'textures/item'
MODELS = ROOT / 'models/block'
CLEAR = (0, 0, 0, 0)
INK = '#1d1b1a'
BRASS, BRASS_LIGHT, BRASS_DARK = '#c69341', '#f2d18b', '#8a5e22'
COPPER, COPPER_LIGHT, COPPER_DARK = '#bb744b', '#e2a27a', '#7a4a30'
STEEL, STEEL_LIGHT, STEEL_DARK = '#6c7e83', '#b7c5c9', '#3e4a4d'
ALLOY, ALLOY_LIGHT, ALLOY_DARK = '#b4402e', '#e2714f', '#6e1d1a'
TIERS = ['', 'concentrated_', 'radiant_', 'master_']


def rgb(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))


def shade(c, f):
    return '#%02x%02x%02x' % tuple(max(0, min(255, round(v * f))) for v in rgb(c))


def mix(a, b, t):
    return '#%02x%02x%02x' % tuple(round(x + (y - x) * t) for x, y in zip(rgb(a), rgb(b)))


def tex(fill=CLEAR):
    from PIL import Image, ImageDraw
    im = Image.new('RGBA', (16, 16), fill)
    return im, ImageDraw.Draw(im)


def grain(d, box, colour, spread, seed):
    """Fill a box with a colour and gentle per-pixel variation, the way vanilla metal and stone read."""
    r = random.Random(seed)
    x0, y0, x1, y1 = box
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            d.point((x, y), fill=shade(colour, 1 + r.uniform(-spread, spread)))


def bevel(d, box, colour, light=1.25, dark=0.65):
    x0, y0, x1, y1 = box
    d.line((x0, y0, x1, y0), fill=shade(colour, light))
    d.line((x0, y0, x0, y1), fill=shade(colour, light * 0.95))
    d.line((x0 + 1, y1, x1, y1), fill=shade(colour, dark))
    d.line((x1, y0 + 1, x1, y1), fill=shade(colour, dark))


def rivets(d, points, colour):
    for x, y in points:
        d.point((x, y), fill=shade(colour, 1.45))
        d.point((x + 1, y + 1), fill=shade(colour, 0.55))


# ---------------------------------------------------------------- shared metalwork

def power_trim():
    """Brass with a red alloy inlay: the line's signature trim."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), BRASS, 0.06, 11)
    for y in (0, 8):
        d.line((0, y, 15, y), fill=BRASS_LIGHT)
        d.line((0, y + 7, 15, y + 7), fill=BRASS_DARK)
    for y in (3, 11):
        d.line((0, y, 15, y), fill=ALLOY_DARK)
        d.line((0, y + 1, 15, y + 1), fill=ALLOY)
        for x in range(1, 16, 4):
            d.point((x, y + 1), fill=ALLOY_LIGHT)
    return im


def power_base():
    """The steel underside of a generator."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), STEEL_DARK, 0.08, 12)
    d.rectangle((0, 0, 15, 15), outline=shade(STEEL_DARK, 0.7))
    for x in range(3, 14, 5):
        d.line((x, 2, x, 13), fill=shade(STEEL_DARK, 0.8))
    rivets(d, [(1, 1), (13, 1), (1, 13), (13, 13)], STEEL)
    return im


# ---------------------------------------------------------------- solar generators

SOLAR_FRAMES = {'': BRASS, 'concentrated_': '#3b5fb0', 'radiant_': '#b8352c', 'master_': '#4fc9c4'}


def pv_top(frame, lit):
    """A photovoltaic face: a 3 x 3 grid of cells behind silver busbars, inside the tier's frame."""
    im, d = tex()
    d.rectangle((0, 0, 15, 15), fill=frame)
    bevel(d, (0, 0, 15, 15), frame)
    cell, edge = ('#2c4f9e', '#3d67c4') if lit else ('#1a2a55', '#24396f')
    d.rectangle((1, 1, 14, 14), fill='#a8b3b8')
    for cy in range(3):
        for cx in range(3):
            x, y = 1 + cx * 5, 1 + cy * 5
            d.rectangle((x, y, x + 3, y + 3), fill=cell)
            d.line((x, y, x + 3, y), fill=edge)
            d.point((x + 1, y + 2), fill=shade(cell, 0.8))
    # A diagonal sheen across the glass; brighter when the panel is making power.
    for k in range(-2, 16):
        x, y = k, 13 - k
        if 1 <= x <= 14 and 1 <= y <= 14:
            d.point((x, y), fill='#8fb4f0' if lit else '#3c568f')
        if 1 <= x + 1 <= 14 and 1 <= y <= 14 and lit:
            d.point((x + 1, y), fill='#5d86d6')
    return im


def solar_side(frame):
    """Generator housing: frame rim on top, steel body with a red alloy junction band and rivets."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), STEEL, 0.07, 21)
    d.rectangle((0, 9, 15, 11), fill=frame)
    d.line((0, 9, 15, 9), fill=shade(frame, 1.3))
    d.line((0, 11, 15, 11), fill=shade(frame, 0.6))
    d.rectangle((0, 12, 15, 15), fill=STEEL_DARK)
    d.line((0, 13, 15, 13), fill=ALLOY)
    d.line((0, 14, 15, 14), fill=ALLOY_DARK)
    d.rectangle((6, 12, 9, 15), fill=BRASS)
    d.line((6, 12, 9, 12), fill=BRASS_LIGHT)
    d.point((7, 14), fill=INK)
    rivets(d, [(1, 12), (13, 12)], STEEL)
    return im


SOLAR_MODEL = {
    'parent': 'minecraft:block/block',
    'textures': {'particle': '#side'},
    'elements': [
        {'from': [0, 0, 0], 'to': [16, 4, 16], 'faces': {
            'down': {'texture': '#bottom', 'cullface': 'down'},
            'north': {'texture': '#side'}, 'south': {'texture': '#side'},
            'east': {'texture': '#side'}, 'west': {'texture': '#side'}}},
        {'from': [0, 4, 0], 'to': [16, 6, 16], 'faces': {
            'up': {'texture': '#top'},
            'north': {'texture': '#side'}, 'south': {'texture': '#side'},
            'east': {'texture': '#side'}, 'west': {'texture': '#side'}}},
        {'from': [6, 6, 6], 'to': [10, 7, 10], 'faces': {
            'up': {'texture': '#terminal'}, 'north': {'texture': '#terminal'}, 'south': {'texture': '#terminal'},
            'east': {'texture': '#terminal'}, 'west': {'texture': '#terminal'}}},
    ],
}


# ---------------------------------------------------------------- glowstone core generators

GLOW_SHELLS = {'': '#7a6f63', 'concentrated_': '#3f5794', 'radiant_': '#8c2d27', 'master_': '#2a1d3a'}
GLOW_BANDS = {'': COPPER, 'concentrated_': '#c8a24a', 'radiant_': '#e0b545', 'master_': '#4fc9c4'}


def plated_shell(colour, seed):
    """Riveted plates with a seam down the middle."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), colour, 0.07, seed)
    bevel(d, (0, 0, 7, 15), colour, 1.18, 0.72)
    bevel(d, (8, 0, 15, 15), colour, 1.18, 0.72)
    rivets(d, [(1, 1), (5, 1), (1, 13), (5, 13), (9, 1), (13, 1), (9, 13), (13, 13)], colour)
    return im


def band(colour, seed):
    """A heavy edge band with bolts and a dark lip."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), colour, 0.06, seed)
    for y in range(0, 16, 4):
        d.line((0, y, 15, y), fill=shade(colour, 1.25))
        d.line((0, y + 3, 15, y + 3), fill=shade(colour, 0.6))
        for x in range(2, 16, 6):
            d.point((x, y + 1), fill=shade(colour, 1.5))
            d.point((x, y + 2), fill=shade(colour, 0.5))
    return im


def glow_core(lit):
    """The sealed glowstone cells, seen through the top grille."""
    im, d = tex()
    base, hot, white = ('#ffcf5a', '#ffe9a0', '#fffbe8') if lit else ('#6b5326', '#8a6c34', '#a88a4a')
    d.rectangle((0, 0, 15, 15), fill=shade(base, 0.6))
    r = random.Random(31)
    for cy in range(4):
        for cx in range(4):
            x, y = cx * 4, cy * 4
            d.rectangle((x + 1, y + 1, x + 3, y + 3), fill=base)
            d.point((x + 2, y + 2), fill=white if r.random() < 0.6 else hot)
            d.point((x + 1, y + 1), fill=hot)
    return im


def glow_window(lit):
    """A side window onto the core: brass sash, glass and a coiled filament."""
    im, d = tex()
    glass, filament = ('#ffd86b', '#fff8d8') if lit else ('#4b3d26', '#8a6c34')
    d.rectangle((0, 0, 15, 15), fill=BRASS)
    d.rectangle((4, 5, 11, 10), fill=glass)
    d.rectangle((4, 5, 11, 10), outline=BRASS_DARK)
    for x in range(5, 11):
        d.point((x, 7 + (x % 2)), fill=filament)
    if lit:
        d.point((5, 6), fill='#fffbe8')
    return im


# ---------------------------------------------------------------- batteries

BATTERY_SHELLS = {'': '#5b5f63', 'reinforced_': '#45444f', 'industrial_': '#2e2a30', 'master_': '#1d1428'}
BATTERY_BANDS = {'': COPPER, 'reinforced_': '#a8322b', 'industrial_': '#3b5fb0', 'master_': '#4fc9c4'}


def battery_shell(colour, seed):
    """An insulated body with vertical cooling ribs."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), colour, 0.06, seed)
    for x in range(1, 16, 3):
        d.line((x, 0, x, 15), fill=shade(colour, 1.22))
        d.line((x + 1, 0, x + 1, 15), fill=shade(colour, 0.7))
    return im


def battery_coil():
    """Red alloy windings around the cell's core."""
    im, d = tex()
    for y in range(16):
        c = [ALLOY_DARK, ALLOY, ALLOY_LIGHT, ALLOY][y % 4]
        d.line((0, y, 15, y), fill=c)
    r = random.Random(41)
    for _ in range(10):
        d.point((r.randrange(16), r.randrange(0, 16, 4) + 2), fill='#f29a7a')
    return im


def battery_gauge(level):
    """A segmented charge meter: one more segment lights at each charge step."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), STEEL_DARK, 0.05, 51)
    d.rectangle((5, 3, 10, 12), fill=INK)
    colours = ['#d0453a', '#e0a23a', '#5fcf6a']
    for k in range(3):
        y = 10 - k * 3
        on = k < level
        c = colours[min(k, level - 1)] if on else '#2b2b2b'
        d.rectangle((6, y, 9, y + 1), fill=c)
        if on:
            d.point((6, y), fill=shade(c, 1.35))
    d.line((5, 3, 10, 3), fill=STEEL_LIGHT)
    return im


# ---------------------------------------------------------------- lights and wire

def lamp_side(lit):
    """Frosted glass in a brass cage with a filament grid."""
    im, d = tex()
    glass = '#fff1b8' if lit else '#b9b4a2'
    core = '#ffffff' if lit else '#d6d0bd'
    grain(d, (0, 0, 15, 15), glass, 0.04, 61)
    for r_, c in [(5, mix(glass, core, 0.4)), (3, core)]:
        d.ellipse((8 - r_, 8 - r_, 7 + r_, 7 + r_), fill=c)
    filament = '#ffd86b' if lit else '#7a6a4a'
    for x in range(5, 11):
        d.point((x, 7 + (x % 2)), fill=filament)
    d.rectangle((0, 0, 15, 15), outline=BRASS)
    d.rectangle((1, 1, 14, 14), outline=BRASS_DARK)
    for x in (5, 10):
        d.line((x, 1, x, 14), fill=BRASS)
    d.line((1, 8, 14, 8), fill=BRASS)
    d.line((0, 0, 15, 0), fill=BRASS_LIGHT)
    return im


def lamp_end():
    """The lamp's brass cap: vent slots around a red alloy terminal."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), BRASS, 0.06, 71)
    bevel(d, (0, 0, 15, 15), BRASS)
    for y in (3, 12):
        d.line((3, y, 12, y), fill=BRASS_DARK)
    d.rectangle((6, 6, 9, 9), fill=ALLOY)
    d.line((6, 6, 9, 6), fill=ALLOY_LIGHT)
    d.point((8, 8), fill=ALLOY_DARK)
    rivets(d, [(1, 1), (13, 1), (1, 13), (13, 13)], BRASS)
    return im


def simple_lamp(lit):
    """A small glass dome; the visible window is columns 5-10."""
    im, d = tex()
    glass = '#ffe89a' if lit else '#a9a493'
    grain(d, (0, 0, 15, 15), glass, 0.05, 81)
    hot = '#ffffff' if lit else '#cfc9b4'
    d.rectangle((7, 6, 8, 12), fill=hot)
    d.rectangle((6, 8, 9, 10), fill=mix(glass, hot, 0.6))
    for x in (5, 10):
        d.line((x, 0, x, 15), fill=BRASS)
    d.line((0, 9, 15, 9), fill=BRASS_LIGHT)
    d.line((0, 14, 15, 14), fill=BRASS_DARK)
    return im


def torch(lit):
    """A copper rod with a glass bulb, laid out like the vanilla torch template."""
    im, d = tex()
    d.rectangle((7, 8, 8, 15), fill=COPPER)
    d.line((7, 8, 7, 15), fill=COPPER_LIGHT)
    d.point((8, 12), fill=COPPER_DARK)
    d.rectangle((7, 11, 8, 11), fill=BRASS)
    bulb, hot = ('#ffe27a', '#fffbe8') if lit else ('#5d6266', '#8a9196')
    d.rectangle((7, 6, 8, 7), fill=bulb)
    d.point((7, 6), fill=hot)
    # Base and head caps for the template's up and down faces.
    d.rectangle((7, 13, 8, 14), fill=COPPER_DARK)
    return im


def lantern():
    """An electric lantern in the vanilla lantern template layout."""
    im, d = tex()
    # Sides: x 0-5, y 2-8.
    d.rectangle((0, 2, 5, 8), fill=COPPER_DARK)
    d.rectangle((1, 3, 4, 7), fill='#ffe9a8')
    d.rectangle((2, 4, 3, 6), fill='#fffbe8')
    d.line((0, 2, 5, 2), fill=COPPER_LIGHT)
    d.line((0, 8, 5, 8), fill=COPPER)
    # Top and bottom: x 0-5, y 9-14.
    d.rectangle((0, 9, 5, 14), fill=COPPER)
    d.rectangle((1, 10, 4, 13), fill=COPPER_DARK)
    d.rectangle((2, 11, 3, 12), fill=ALLOY)
    # Cap sides: x 1-4, y 0-1.
    d.rectangle((1, 0, 4, 1), fill=BRASS)
    d.line((1, 0, 4, 0), fill=BRASS_LIGHT)
    # Handle: x 11-13, y 1-2 and 10-11.
    for y in (1, 10):
        d.rectangle((11, y, 13, y + 1), fill=STEEL_DARK)
        d.point((12, y), fill=STEEL_LIGHT)
    return im


def lantern_item():
    im, d = tex()
    d.rectangle((5, 1, 10, 2), fill=STEEL_DARK)
    d.point((7, 1), fill=STEEL_LIGHT)
    d.rectangle((5, 3, 10, 4), fill=BRASS)
    d.line((5, 3, 10, 3), fill=BRASS_LIGHT)
    d.rectangle((4, 5, 11, 13), fill=COPPER_DARK)
    d.rectangle((5, 6, 10, 12), fill='#ffe9a8')
    d.rectangle((7, 7, 8, 11), fill='#fffbe8')
    d.line((4, 5, 4, 13), fill=COPPER_LIGHT)
    d.rectangle((4, 14, 11, 14), fill=COPPER)
    d.rectangle((5, 15, 10, 15), fill=INK)
    return im


def wire_block():
    """Red alloy: a warm, slightly streaked metal."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), ALLOY, 0.08, 91)
    r = random.Random(92)
    for _ in range(14):
        x, y = r.randrange(16), r.randrange(16)
        d.point((x, y), fill=ALLOY_LIGHT)
        d.point(((x + 1) % 16, y), fill=shade(ALLOY_LIGHT, 0.9))
    for _ in range(8):
        d.point((r.randrange(16), r.randrange(16)), fill=ALLOY_DARK)
    return im


def wire_item():
    """A spool of red alloy wire."""
    im, d = tex()
    d.rectangle((2, 3, 13, 12), fill=INK)
    for y in range(4, 12):
        c = [ALLOY_DARK, ALLOY, ALLOY_LIGHT, ALLOY][y % 4]
        d.line((4, y, 11, y), fill=c)
    for x0 in (2, 12):
        d.rectangle((x0, 2, x0 + 1, 13), fill=BRASS)
        d.line((x0, 2, x0, 13), fill=BRASS_LIGHT)
    d.line((11, 7, 14, 11), fill=ALLOY_LIGHT)
    d.point((14, 12), fill=ALLOY)
    d.point((15, 13), fill=COPPER_LIGHT)
    return im


def dynamo_lid():
    """The dynamo's brass generator hatch: a copper coil ring around a red alloy terminal."""
    im, d = tex()
    grain(d, (0, 0, 15, 15), BRASS, 0.06, 101)
    bevel(d, (3, 3, 12, 12), BRASS)
    d.ellipse((4, 4, 11, 11), fill=COPPER_DARK)
    d.ellipse((5, 5, 10, 10), fill=COPPER)
    for x, y in [(5, 7), (7, 5), (10, 8), (8, 10)]:
        d.point((x, y), fill=COPPER_LIGHT)
    d.rectangle((7, 7, 8, 8), fill=ALLOY)
    d.point((7, 7), fill=ALLOY_LIGHT)
    d.line((0, 0, 15, 0), fill=BRASS_LIGHT)
    d.line((0, 1, 15, 1), fill=ALLOY)
    return im


# ---------------------------------------------------------------- output

def save(im, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def write_model(name, value):
    (MODELS / f'{name}.json').parent.mkdir(parents=True, exist_ok=True)
    (MODELS / f'{name}.json').write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')


def textures():
    """Every texture this script draws, by path under textures/."""
    out = {
        'block/power/power_trim': power_trim(),
        'block/power/power_base': power_base(),
        'block/power/battery_coil': battery_coil(),
        'block/power/glow_core': glow_core(False), 'block/power/glow_core_lit': glow_core(True),
        'block/power/glow_window': glow_window(False), 'block/power/glow_window_lit': glow_window(True),
        'block/power/electric_lamp': lamp_side(False), 'block/power/electric_lamp_lit': lamp_side(True),
        'block/power/electric_lamp_end': lamp_end(),
        'block/power/simple_lamp': simple_lamp(False), 'block/power/simple_lamp_lit': simple_lamp(True),
        'block/power/electric_torch': torch(False), 'block/power/electric_torch_lit': torch(True),
        'block/power/electric_lantern': lantern(),
        'block/power/red_alloy_wire': wire_block(),
        'block/power/dynamo_lid': dynamo_lid(),
        'item/electric_lantern': lantern_item(),
        'item/red_alloy_wire': wire_item(),
    }
    for level in range(4):
        out[f'block/power/battery_gauge_{level}'] = battery_gauge(level)
    for k, tier in enumerate(TIERS):
        frame = SOLAR_FRAMES[tier]
        out[f'block/power/{tier}solar_generator_top'] = pv_top(frame, False)
        out[f'block/power/{tier}solar_generator_top_lit'] = pv_top(frame, True)
        out[f'block/power/{tier}solar_generator_side'] = solar_side(frame)
        out[f'block/power/{tier}glowstone_core_generator_shell'] = plated_shell(GLOW_SHELLS[tier], 200 + k)
        out[f'block/power/{tier}glowstone_core_generator_band'] = band(GLOW_BANDS[tier], 210 + k)
    for k, tier in enumerate(['', 'reinforced_', 'industrial_', 'master_']):
        out[f'block/power/{tier}battery_shell'] = battery_shell(BATTERY_SHELLS[tier], 300 + k)
        out[f'block/power/{tier}battery_band'] = band(BATTERY_BANDS[tier], 310 + k)
    return out


def wire_models():
    """Smooth 2x1 red alloy wire ribbons across all 6 faces; terminal nodes appear only at FE/conduit connection points."""
    p = 'coppermine:block/power/'
    wire_tex = {'particle': f'{p}red_alloy_wire', 'wire': f'{p}red_alloy_wire'}
    node_tex = {'particle': f'{p}red_alloy_wire', 'wire': f'{p}red_alloy_wire', 'terminal': f'{p}power_trim'}
    all_faces = {'down': {'texture': '#wire'}, 'up': {'texture': '#wire'},
                 'north': {'texture': '#wire'}, 'south': {'texture': '#wire'},
                 'west': {'texture': '#wire'}, 'east': {'texture': '#wire'}}
    term_faces = {'down': {'texture': '#terminal'}, 'up': {'texture': '#terminal'},
                  'north': {'texture': '#terminal'}, 'south': {'texture': '#terminal'},
                  'west': {'texture': '#terminal'}, 'east': {'texture': '#terminal'}}

    axis_of = {'west': 0, 'east': 0, 'down': 1, 'up': 1, 'north': 2, 'south': 2}
    pos_dir = {'west': False, 'east': True, 'down': False, 'up': True, 'north': False, 'south': True}
    tangents = {
        'down': ('north', 'south', 'west', 'east'),
        'up': ('north', 'south', 'west', 'east'),
        'north': ('down', 'up', 'west', 'east'),
        'south': ('down', 'up', 'west', 'east'),
        'west': ('down', 'up', 'north', 'south'),
        'east': ('down', 'up', 'north', 'south'),
    }

    def span_box(face, h0, h1, ranges):
        lo, hi = [0.0, 0.0, 0.0], [16.0, 16.0, 16.0]
        fa = axis_of[face]
        if pos_dir[face]:
            lo[fa], hi[fa] = 16.0 - h1, 16.0 - h0
        else:
            lo[fa], hi[fa] = h0, h1
        for ax, (a0, a1) in ranges.items():
            lo[ax], hi[ax] = a0, a1
        return {'from': lo, 'to': hi}

    multipart = []
    for face, dirs in tangents.items():
        fa = axis_of[face]
        other_axes = [a for a in (0, 1, 2) if a != fa]
        # 1. Flush 2x1x2 center ribbon (same 2px width and 1px thickness as arms: zero join dot).
        center = span_box(face, 0.0, 1.0, {other_axes[0]: (7.0, 9.0), other_axes[1]: (7.0, 9.0)})
        write_model(f'red_alloy_wire_{face}', {
            'parent': 'minecraft:block/block',
            'textures': wire_tex,
            'elements': [{**center, 'faces': all_faces}],
        })
        multipart.append({'when': {f'face_{face}': 'true'},
                          'apply': {'model': f'coppermine:block/red_alloy_wire_{face}'}})

        # 2. Support-face terminal node: shown only when the block behind this support face is an FE endpoint/conduit.
        pad = span_box(face, 0.0, 1.75, {other_axes[0]: (5.5, 10.5), other_axes[1]: (5.5, 10.5)})
        cap = span_box(face, 1.75, 2.05, {other_axes[0]: (6.5, 9.5), other_axes[1]: (6.5, 9.5)})
        write_model(f'red_alloy_wire_{face}_node', {
            'parent': 'minecraft:block/block',
            'textures': node_tex,
            'elements': [
                {**pad, 'faces': term_faces},
                {**cap, 'faces': all_faces},
            ],
        })
        multipart.append({'when': {f'face_{face}': 'true', face: 'node'},
                          'apply': {'model': f'coppermine:block/red_alloy_wire_{face}_node'}})

        # 3. Smooth tangential arms + edge terminal nodes only at external FE/conduit connections.
        for d in dirs:
            da = axis_of[d]
            pa = [a for a in other_axes if a != da][0]
            arm_range = (9.0, 16.0) if pos_dir[d] else (0.0, 7.0)
            arm = span_box(face, 0.0, 1.0, {da: arm_range, pa: (7.0, 9.0)})
            write_model(f'red_alloy_wire_{face}_{d}', {
                'parent': 'minecraft:block/block',
                'textures': wire_tex,
                'elements': [{**arm, 'faces': all_faces}],
            })
            multipart.append({
                'when': {'OR': [
                    {f'face_{face}': 'true', d: 'wire|node'},
                    {f'face_{face}': 'true', f'face_{d}': 'true'},
                ]},
                'apply': {'model': f'coppermine:block/red_alloy_wire_{face}_{d}'},
            })

            lug_range = (14.6, 16.0) if pos_dir[d] else (0.0, 1.4)
            neck_range = (13.8, 14.6) if pos_dir[d] else (1.4, 2.2)
            lug = span_box(face, 0.0, 1.75, {da: lug_range, pa: (5.5, 10.5)})
            neck = span_box(face, 0.0, 1.35, {da: neck_range, pa: (6.25, 9.75)})
            write_model(f'red_alloy_wire_{face}_{d}_node', {
                'parent': 'minecraft:block/block',
                'textures': node_tex,
                'elements': [
                    {**lug, 'faces': term_faces},
                    {**neck, 'faces': all_faces},
                ],
            })
            multipart.append({
                'when': {f'face_{face}': 'true', d: 'node'},
                'apply': {'model': f'coppermine:block/red_alloy_wire_{face}_{d}_node'},
            })

    blockstates = ROOT / 'blockstates'
    blockstates.mkdir(parents=True, exist_ok=True)
    (blockstates / 'red_alloy_wire.json').write_text(
        json.dumps({'multipart': multipart}, indent=2) + '\n', encoding='utf-8')


def models():
    p = 'coppermine:block/power/'
    write_model('power/solar_generator_base', SOLAR_MODEL)
    for tier in TIERS:
        name = f'{tier}solar_generator'
        write_model(name, {'parent': 'coppermine:block/power/solar_generator_base', 'textures': {
            'top': f'{p}{name}_top', 'side': f'{p}{name}_side', 'bottom': f'{p}power_base',
            'terminal': f'{p}power_trim', 'particle': f'{p}{name}_side'}})
        write_model(f'{name}_lit', {'parent': f'coppermine:block/{name}', 'textures': {'top': f'{p}{name}_top_lit'}})
        name = f'{tier}glowstone_core_generator'
        write_model(name, {'parent': 'coppermine:block/solar_hearth_base', 'textures': {
            'shell': f'{p}{name}_shell', 'band': f'{p}{name}_band', 'mirror': f'{p}power_trim',
            'trim': f'{p}power_trim', 'core': f'{p}glow_core', 'glow': f'{p}glow_window',
            'particle': f'{p}{name}_shell'}})
        write_model(f'{name}_lit', {'parent': f'coppermine:block/{name}', 'textures': {
            'core': f'{p}glow_core_lit', 'glow': f'{p}glow_window_lit'}})
    cells = {'': 'insulated', 'reinforced_': 'reinforced', 'industrial_': 'industrial', 'master_': 'master'}
    for tier, cell in cells.items():
        for level in range(4):
            write_model(f'{tier}battery_{level}', {'parent': f'coppermine:block/{cell}_thermal_cell_0', 'textures': {
                'shell': f'{p}{tier}battery_shell', 'band': f'{p}{tier}battery_band', 'copper': f'{p}battery_coil',
                'detail_copper': f'{p}power_trim', 'detail_iron': f'{p}power_trim',
                'gauge': f'{p}battery_gauge_{level}', 'particle': f'{p}{tier}battery_shell'}})
    for lit in (False, True):
        s = '_lit' if lit else ''
        write_model(f'electric_lamp{s}', {'parent': 'minecraft:block/cube_column', 'textures': {
            'end': f'{p}electric_lamp_end', 'side': f'{p}electric_lamp{s}', 'particle': f'{p}electric_lamp{s}'}})
        model = json.loads((MODELS / f'simple_lamp{s}.json').read_text(encoding='utf-8'))
        model['textures'] = {'particle': f'{p}simple_lamp{s}', 'side': f'{p}simple_lamp{s}', 'base': f'{p}power_trim'}
        write_model(f'simple_lamp{s}', model)
        write_model(f'electric_torch{s}', {'parent': 'minecraft:block/template_torch', 'textures': {'torch': f'{p}electric_torch{s}'}})
    write_model('electric_lantern', {'parent': 'minecraft:block/template_lantern', 'textures': {'lantern': f'{p}electric_lantern'}})
    write_model('electric_lantern_hanging', {'parent': 'minecraft:block/template_hanging_lantern', 'textures': {'lantern': f'{p}electric_lantern'}})
    wire_models()
    for f in sorted(MODELS.glob('*water_dynamo.json')):
        model = json.loads(f.read_text(encoding='utf-8'))
        model['textures'] = {**model['textures'], 'lid': f'{p}dynamo_lid', 'detail_copper': f'{p}power_trim'}
        f.write_text(json.dumps(model, indent=2) + '\n', encoding='utf-8')
    items = ROOT / 'models/item'
    for name, layer in [('electric_torch', 'coppermine:block/power/electric_torch_lit'),
                        ('electric_lantern', 'coppermine:item/electric_lantern'),
                        ('red_alloy_wire', 'coppermine:item/red_alloy_wire')]:
        (items / f'{name}.json').write_text(json.dumps(
            {'parent': 'minecraft:item/generated', 'textures': {'layer0': layer}}, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    if '--wire-models' in sys.argv:
        wire_models()
    else:
        for path, im in textures().items():
            save(im, ROOT / 'textures' / f'{path}.png')
        models()
