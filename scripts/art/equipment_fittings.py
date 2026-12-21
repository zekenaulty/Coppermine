"""Rebuild the clockwork fitting icons from their editable pixel geometry.

Run from the repository root: python scripts/art/equipment_fittings.py
"""
from pathlib import Path
import json
from PIL import Image, ImageDraw

ROOT = Path('coppermine/src/main/resources/assets/coppermine')
INK = '#17252b'
STEEL, EDGE, SHADOW = '#788f98', '#d7e6df', '#344a55'
COPPER, COPPER_LIGHT, COPPER_DARK = '#b9653e', '#eda36a', '#703d2c'
BRASS, LIGHT, DARK = '#c49c48', '#ffe0a0', '#795322'
TEAL = '#6ed4cf'


def canvas():
    image = Image.new('RGBA', (32, 32))
    return image, ImageDraw.Draw(image)


def rivet(draw, x, y):
    draw.rectangle((x - 1, y - 1, x + 1, y + 1), fill=INK)
    draw.point((x, y - 1), fill=LIGHT)
    draw.point((x, y), fill=BRASS)


def laminate():
    image, d = canvas()
    d.polygon([(4, 12), (19, 6), (28, 14), (23, 29), (8, 28), (2, 20)], fill=INK)
    d.polygon([(5, 13), (19, 8), (26, 15), (22, 27), (9, 26), (4, 20)], fill=STEEL)
    d.line([(5, 15), (10, 25), (22, 26)], fill=EDGE, width=1)
    d.polygon([(10, 2), (24, 4), (29, 17), (18, 25), (5, 21), (3, 9)], fill=INK)
    d.polygon([(11, 4), (23, 6), (27, 16), (18, 22), (7, 19), (5, 10)], fill=COPPER_DARK)
    d.polygon([(11, 4), (23, 6), (24, 15), (17, 20), (8, 18), (5, 10)], fill=COPPER)
    d.line([(6, 10), (11, 5), (22, 7)], fill=COPPER_LIGHT, width=1)
    d.polygon([(11, 9), (19, 9), (22, 14), (17, 18), (10, 16)], fill=SHADOW)
    d.line([(11, 10), (18, 10), (20, 13)], fill=STEEL, width=1)
    for x, y in [(9, 8), (22, 10), (9, 17), (18, 20)]:
        rivet(d, x, y)
    return image


def damper():
    image, d = canvas()
    d.rectangle((11, 1, 20, 6), fill=INK)
    d.rectangle((13, 2, 18, 5), fill=STEEL)
    d.rectangle((14, 2, 15, 4), fill=EDGE)
    d.rectangle((14, 6, 17, 25), fill=SHADOW)
    d.line((15, 6, 15, 25), fill=EDGE, width=1)
    d.rectangle((8, 7, 23, 10), fill=INK)
    d.rectangle((9, 7, 22, 9), fill=BRASS)
    d.line((10, 7, 21, 7), fill=LIGHT)
    for y in range(11, 23, 3):
        d.line((10, y + 2, 21, y - 1), fill=INK, width=3)
        d.line((11, y + 2, 20, y), fill=STEEL, width=2)
        d.point((11, y + 1), fill=EDGE)
    d.rectangle((8, 24, 23, 27), fill=INK)
    d.rectangle((9, 24, 22, 26), fill=COPPER)
    d.line((10, 24, 21, 24), fill=COPPER_LIGHT)
    d.rectangle((11, 27, 20, 30), fill=INK)
    d.rectangle((13, 28, 18, 29), fill=STEEL)
    d.rectangle((23, 12, 26, 23), fill=INK)
    d.line((24, 13, 24, 21), fill=TEAL)
    return image


def lining():
    image, d = canvas()
    d.polygon([(7, 3), (25, 3), (29, 9), (28, 25), (21, 29), (3, 26), (2, 9)], fill=INK)
    d.polygon([(8, 5), (24, 5), (27, 10), (26, 24), (20, 27), (5, 24), (4, 10)], fill='#a78c68')
    d.polygon([(8, 5), (24, 5), (25, 20), (19, 24), (5, 22), (4, 10)], fill='#dcc69a')
    d.line([(5, 10), (9, 6), (23, 6)], fill='#fff0c3', width=1)
    for y in range(10, 21, 5):
        d.line((6, y, 23, y + 2), fill='#b39770', width=1)
    for x in range(9, 24, 5):
        d.line((x, 8, x - 2, 22), fill='#b39770', width=1)
    for x in range(7, 23, 3):
        d.point((x, 24), fill='#fff0c3')
    d.polygon([(19, 18), (27, 17), (26, 24), (20, 27)], fill=SHADOW)
    d.line([(20, 19), (25, 19), (24, 23)], fill=TEAL, width=1)
    rivet(d, 22, 22)
    return image


def governor():
    image, d = canvas()
    d.rectangle((13, 2, 18, 24), fill=INK)
    d.rectangle((14, 3, 16, 23), fill=STEEL)
    d.line((14, 4, 14, 21), fill=EDGE)
    d.line([(7, 12), (15, 5), (24, 12)], fill=INK, width=4)
    d.line([(7, 12), (15, 6), (24, 12)], fill=BRASS, width=2)
    d.line([(7, 13), (15, 21), (24, 13)], fill=SHADOW, width=3)
    for x in (6, 24):
        d.ellipse((x - 4, 9, x + 4, 17), fill=INK)
        d.ellipse((x - 3, 10, x + 2, 15), fill=BRASS)
        d.rectangle((x - 2, 10, x, 11), fill=LIGHT)
    d.rectangle((10, 23, 21, 26), fill=INK)
    d.rectangle((11, 23, 20, 25), fill=COPPER)
    d.rectangle((6, 27, 25, 30), fill=INK)
    d.rectangle((8, 27, 23, 28), fill=BRASS)
    d.line((9, 27, 22, 27), fill=LIGHT)
    return image


def expander():
    image, d = canvas()
    for x, y in [(3, 5), (17, 2)]:
        d.rectangle((x, y, x + 11, y + 24), fill=INK)
        d.rectangle((x + 1, y + 2, x + 10, y + 22), fill=COPPER_DARK)
        d.rectangle((x + 2, y + 3, x + 8, y + 21), fill=SHADOW)
        for coil in range(y + 6, y + 20, 4):
            d.line((x + 3, coil + 2, x + 8, coil), fill=EDGE, width=1)
        d.rectangle((x + 1, y + 1, x + 10, y + 3), fill=BRASS)
        d.line((x + 2, y + 1, x + 9, y + 1), fill=LIGHT)
        d.rectangle((x + 1, y + 21, x + 10, y + 23), fill=COPPER)
        d.point((x + 2, y + 21), fill=COPPER_LIGHT)
    d.rectangle((12, 12, 18, 17), fill=INK)
    d.rectangle((13, 13, 17, 16), fill=STEEL)
    d.line((13, 13, 17, 13), fill=TEAL)
    return image


def generate():
    for name, make in [('armor_laminate', laminate), ('impact_damper', damper),
                       ('service_lining', lining), ('flight_governor', governor), ('spring_expander', expander)]:
        texture = ROOT / 'textures/item' / f'{name}.png'
        texture.parent.mkdir(parents=True, exist_ok=True)
        make().save(texture)
        model = ROOT / 'models/item' / f'{name}.json'
        model.parent.mkdir(parents=True, exist_ok=True)
        model.write_text(json.dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'coppermine:item/{name}'}}, indent=2) + '\n')


if __name__ == '__main__':
    generate()
