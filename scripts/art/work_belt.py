"""Build the Work Belt's linen pouch icon, worn material atlas and three U-shaped magnets.

Run from the repository root: python scripts/art/work_belt.py
"""
from pathlib import Path
import json
from PIL import Image, ImageDraw

ROOT = Path('coppermine/src/main/resources/assets/coppermine')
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


def work_belt():
    """Retain the exact linen Field Bag graphic on the single, surviving storage item."""
    return Image.open(ROOT / 'textures/item/field_bag.png').copy()


def belt_atlas():
    """Material cells for WorkBeltLayer: linen, leather, brass, steel and tintable magnet metal."""
    im = Image.new('RGBA', (128, 64), CLEAR)
    d = ImageDraw.Draw(im)
    cells = [
        (0, 0, '#a98555', '#b99664', '#927047'),
        (32, 0, LEATHER, LEATHER_LIGHT, LEATHER_DARK),
        (64, 0, BRASS, BRASS_LIGHT, BRASS_DARK),
        (96, 0, STEEL, STEEL_LIGHT, STEEL_DARK),
        (0, 32, '#302820', '#483d2f', '#241e19'),
        (32, 32, '#c3a576', '#d8bd8a', '#a9895c'),
        (64, 32, '#d1d1d1', '#ffffff', '#a3a3a3'),
        (96, 32, '#498f89', '#81cac0', '#2f5e5c'),
    ]
    for x, y, body, light, dark in cells:
        d.rectangle((x, y, x + 31, y + 31), fill=body)
        for row in range(32):
            for column in range(32):
                # Small, repeatable grain keeps neighboring UV faces coherent at Minecraft scale.
                if (column + row * 3) % 11 == 0:
                    d.point((x + column, y + row), fill=light)
                elif (column * 5 + row) % 17 == 0:
                    d.point((x + column, y + row), fill=dark)
        if x == 0 and y == 0 or x == 32 and y == 32:
            for row in range(1, 32, 4):
                for column in range(row % 3, 32, 4):
                    d.line((x + column, y + row, x + column + 1, y + row), fill=light)
        elif y == 0 and x >= 64 or x == 64 and y == 32:
            for row in range(0, 32, 8):
                d.line((x, y + row, x + 31, y + row), fill=light)
                d.line((x, y + row + 7, x + 31, y + row + 7), fill=dark)
    return im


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
    """An upright U with a generous open center, coloured poles and tier-specific field sparks."""
    im, d = canvas()
    d.polygon([(2, 1), (6, 1), (6, 9), (7, 10), (8, 10), (9, 9),
               (9, 1), (13, 1), (13, 10), (12, 12), (10, 14), (5, 14),
               (3, 12), (2, 10)], fill=INK)
    d.polygon([(3, 2), (5, 2), (5, 9), (6, 11), (9, 11), (10, 9),
               (10, 2), (12, 2), (12, 10), (11, 12), (9, 13), (6, 13),
               (4, 11), (3, 9)], fill=body)
    d.line((3, 5, 3, 9), fill=body_light)
    px(d, [(4, 10), (5, 11), (6, 12), (7, 12)], body_light)
    d.line((12, 5, 12, 9), fill=body_dark)
    px(d, [(11, 10), (11, 11), (10, 12), (9, 13), (8, 13)], body_dark)
    d.rectangle((3, 2, 5, 4), fill=tip)
    d.rectangle((10, 2, 12, 4), fill=tip)
    d.line((3, 2, 5, 2), fill=tip_light)
    d.line((10, 2, 12, 2), fill=tip_light)
    d.line((3, 5, 5, 5), fill=body_dark)
    d.line((10, 5, 12, 5), fill=body_dark)
    if spark:
        px(d, [(7, 1), (8, 3), (7, 5), (0, 3), (15, 3)], spark)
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
            {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'coppermine:item/{name}'}}, indent=2) + '\n')
    (ROOT / 'textures/entity').mkdir(parents=True, exist_ok=True)
    belt_atlas().save(ROOT / 'textures/entity/work_belt.png')
