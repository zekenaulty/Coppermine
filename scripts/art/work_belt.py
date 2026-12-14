"""Draw the Work Belt, Belt Terminal and the three belt magnets as 16x16 item icons.

Run from the repository root: python scripts/art/work_belt.py
"""
from pathlib import Path
import json
from PIL import Image, ImageDraw

ROOT = Path('demo/src/main/resources/assets/mycraft')
CLEAR = (0, 0, 0, 0)
INK = '#2a1d14'
LEATHER, LEATHER_LIGHT, LEATHER_DARK = '#8a5530', '#b07444', '#5c351c'
BRASS, BRASS_LIGHT, BRASS_DARK = '#c69341', '#f2d18b', '#8a5e22'
COPPER, COPPER_LIGHT = '#bb744b', '#e2a27a'
STEEL, STEEL_DARK, STEEL_LIGHT = '#6c7e83', '#3e4a4d', '#b7c5c9'


def canvas():
    im = Image.new('RGBA', (16, 16), CLEAR)
    return im, ImageDraw.Draw(im)


def px(d, points, colour):
    for p in points:
        d.point(p, fill=colour)


def grid(rows, palette):
    """Paint a 16-row character grid; '.' is clear."""
    im, d = canvas()
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.':
                d.point((x, y), fill=palette[ch])
    return im


def work_belt():
    """A belt buckled in a loop as if worn: brass buckle at the front, a pouch and a wrench on its hips."""
    return grid([
        '................',
        '................',
        '....kkkkkkkk....',
        '..kkDDDDDDDDkk..',
        '.kDDkkkkkkkkDDk.',
        'kDDk........kDDk',
        'kLk..........kLk',
        'kLlk........klLk',
        'kLLlkkkkkkkklLLk',
        '.kLLllrbbrllLLk.',
        '.kLLLLbkSbLkkkkk',
        '.ksLLLbDsbLkPPPk',
        'kSskkkrrrrkkpCpk',
        'kSk...kkkk.kpppk',
        '.ss........kpppk',
        '.k..........kkk.',
    ], {'k': INK, 'D': LEATHER_DARK, 'L': LEATHER, 'l': LEATHER_LIGHT, 'r': BRASS_DARK, 'B': BRASS,
        'b': BRASS_LIGHT, 's': STEEL, 'S': STEEL_LIGHT, 'p': '#6b4024', 'P': LEATHER, 'C': COPPER_LIGHT})


def belt_terminal():
    """A brass handheld controller with a teal readout of the belt's stock."""
    im, d = canvas()
    d.rounded_rectangle((3, 1, 12, 15), radius=2, fill=INK)
    d.rounded_rectangle((4, 2, 11, 14), radius=1, fill=BRASS)
    d.line((4, 2, 4, 13), fill=BRASS_LIGHT)
    d.line((11, 3, 11, 14), fill=BRASS_DARK)
    d.rectangle((5, 3, 10, 8), fill='#1c2b2c')
    d.rectangle((6, 4, 9, 7), fill='#2f6d6a')
    px(d, [(6, 7), (7, 6), (8, 6), (9, 5)], '#8fe3d3')
    px(d, [(6, 4)], '#5fb7ab')
    d.rectangle((5, 10, 6, 11), fill=COPPER)
    d.point((5, 10), fill=COPPER_LIGHT)
    d.rectangle((9, 10, 10, 11), fill=STEEL)
    d.point((9, 10), fill=STEEL_LIGHT)
    d.line((6, 13, 9, 13), fill=BRASS_DARK)
    d.line((7, 0, 8, 0), fill=STEEL_DARK)
    return im


def magnet(body, body_light, body_dark, tip, tip_light, spark=None):
    """A horseshoe magnet, poles down, with coloured pole tips and an optional field spark."""
    im, d = canvas()
    # Outline of the U.
    d.pieslice((2, 1, 13, 12), 180, 360, fill=INK)
    d.rectangle((2, 6, 6, 14), fill=INK)
    d.rectangle((9, 6, 13, 14), fill=INK)
    d.pieslice((6, 5, 9, 8), 180, 360, fill=CLEAR)
    d.rectangle((7, 6, 8, 14), fill=CLEAR)
    # Body.
    d.pieslice((3, 2, 12, 11), 180, 360, fill=body)
    d.rectangle((3, 6, 5, 11), fill=body)
    d.rectangle((10, 6, 12, 11), fill=body)
    d.pieslice((6, 5, 9, 8), 180, 360, fill=INK)
    d.rectangle((6, 6, 9, 14), fill=CLEAR)
    d.line((6, 6, 6, 14), fill=INK)
    d.line((9, 6, 9, 14), fill=INK)
    # Shading: light on the left arc, dark on the right leg.
    px(d, [(4, 4), (5, 3), (6, 2), (3, 6), (3, 7), (3, 8)], body_light)
    d.line((12, 6, 12, 11), fill=body_dark)
    px(d, [(11, 4), (12, 5)], body_dark)
    # Pole tips.
    d.rectangle((3, 12, 5, 13), fill=tip)
    d.rectangle((10, 12, 12, 13), fill=tip)
    d.line((3, 12, 5, 12), fill=tip_light)
    d.line((10, 12, 12, 12), fill=tip_light)
    if spark:
        px(d, [(7, 13), (8, 11), (7, 9)], spark)
        px(d, [(1, 13), (14, 13)], spark)
    return im


# Storage matrix tiers: frame, frame shadow, accent, glow. Colours follow the earlier flat icons.
MATRICES = {
    'storage_matrix': ('#b8945f', '#5c4325', '#d9b77a', '#f2deb0'),
    'andesite_storage_matrix': ('#a4aaa5', '#4a4f4d', '#e7965c', '#ffd2ad'),
    'brass_storage_matrix': ('#e8c065', '#7a5512', '#c69341', '#fff1a8'),
    'precision_storage_matrix': ('#8a93a3', '#2c3038', '#3caaa8', '#7ff5f0'),
    'steel_storage_matrix': ('#8a93a3', '#2c3038', '#9db5bc', '#d9eeec'),
    'rose_gold_storage_matrix': ('#d39981', '#5c3a33', '#e8b48f', '#fbd9aa'),
    'resonant_storage_matrix': ('#8a93a3', '#2c3038', '#a984cc', '#e4d8f7'),
    'crystalline_storage_matrix': ('#8a93a3', '#2c3038', '#69b8d1', '#cef4ff'),
    'industrial_storage_matrix': ('#4f5660', '#1c1f24', '#d39d42', '#ffe091'),
}


def shade(colour, f):
    c = tuple(int(colour[i:i + 2], 16) for i in (1, 3, 5))
    return '#%02x%02x%02x' % tuple(max(0, min(255, round(v * f))) for v in c)


def matrix(frame, shadow, accent, glow):
    """A bevelled storage cartridge: a tier-coloured frame, a label strip and four lit stock cells."""
    im, d = canvas()
    d.rounded_rectangle((1, 1, 14, 14), radius=2, fill=INK)
    d.rectangle((2, 2, 13, 13), fill=frame)
    d.line((2, 2, 13, 2), fill=shade(frame, 1.25))
    d.line((2, 2, 2, 13), fill=shade(frame, 1.15))
    d.line((3, 13, 13, 13), fill=shadow)
    d.line((13, 3, 13, 13), fill=shadow)
    # Label strip and screws.
    d.line((5, 3, 10, 3), fill=accent)
    px(d, [(3, 3), (12, 3), (3, 12), (12, 12)], shade(frame, 0.7))
    # Recess with four cells.
    d.rectangle((4, 5, 11, 11), fill='#1f2226')
    for cx, cy in [(5, 6), (8, 6), (5, 9), (8, 9)]:
        d.rectangle((cx, cy, cx + 1, cy + 1), fill=accent)
        d.point((cx, cy), fill=glow)
    d.line((4, 11, 11, 11), fill=shade(frame, 0.6))
    return im


ICONS = {
    'work_belt': work_belt,
    'belt_terminal': belt_terminal,
    'belt_magnet': lambda: magnet(STEEL, STEEL_LIGHT, STEEL_DARK, '#b8332e', '#e2665b'),
    'focused_belt_magnet': lambda: magnet(BRASS, BRASS_LIGHT, BRASS_DARK, '#3d7fc4', '#8cc4f2', spark='#d9f1ff'),
    'resonant_belt_magnet': lambda: magnet('#7b54b8', '#b48ae6', '#4a2f78', '#2bb3a3', '#8ef0e0', spark='#f3d8ff'),
    **{name: (lambda c=colours: matrix(*c)) for name, colours in MATRICES.items()},
}

if __name__ == '__main__':
    (ROOT / 'textures/item').mkdir(parents=True, exist_ok=True)
    for name, draw in ICONS.items():
        draw().save(ROOT / 'textures/item' / f'{name}.png')
        (ROOT / 'models/item' / f'{name}.json').write_text(json.dumps(
            {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'mycraft:item/{name}'}}, indent=2) + '\n')
