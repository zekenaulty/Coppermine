#!/usr/bin/env python3
"""Build six small industrial items with pack-resolved metal and ceramic faces."""

from gearboxes import box, write

MATERIALS = {
    "iron": "minecraft:block/iron_block",
    "copper": "minecraft:block/copper_block",
    "dark": "minecraft:block/polished_deepslate",
    "seal": "minecraft:block/quartz_block_side",
    "gold": "minecraft:block/gold_block",
    "teal": "minecraft:block/oxidized_copper",
    "hot": "minecraft:block/redstone_block",
    "cold": "minecraft:block/diamond_block",
}


def save(name, pieces, scale, tilt=22):
    used = {face["texture"][1:] for element in pieces for face in element["faces"].values()}
    write("models/item", name, {
        "parent": "minecraft:block/block",
        "display": {"gui": {"rotation": [tilt, 207, 0], "scale": [scale] * 3}},
        "textures": {"particle": MATERIALS["copper"],
                     **{key: value for key, value in MATERIALS.items() if key in used}},
        "elements": pieces,
    })


def frame(depth, thickness):
    return [
        box("Rail", [1, y, depth], [15, y + 2, depth + thickness], "#iron")
        for y in (1, 13)
    ] + [
        box("Lined post", [x, 3, depth], [x + 2, 13, depth + thickness], "#copper")
        for x in (1, 13)
    ]


def frames():
    for bank in (False, True):
        pieces = frame(6, 4) if not bank else [
            part for z in (2, 5.5, 9, 12.5) for part in frame(z, 1.5)
        ]
        for x in (1, 12):
            for y in (1, 12):
                for z in ((1, 14) if bank else (5, 10)):
                    pieces.append(box("Cleat", [x, y, z], [x + 3, y + 3, z + 1], "#dark"))
                    bolt = z - .5 if z < 8 else z + 1
                    pieces.append(box("Rivet", [x+.75, y+.75, bolt], [x+2.25, y+2.25, bolt+.5], "#gold"))
        if bank:
            for x in (0, 15):
                pieces.append(box("Spine", [x, 6, 1], [x+1, 10, 15], "#teal"))
        save("frame_bank" if bank else "pressure_frame", pieces, .69 if bank else .84)


def rings():
    for seal in (False, True):
        pieces = []
        # Stepped octagonal rings leave a clear bore through both flanges.
        sections = [(6, 7, "teal", 0), (7, 9, "seal", 1), (9, 10, "teal", 0)] if seal else [
            (3, 4.5, "gold", 1), (4.5, 7, "copper", 0), (7, 9, "dark", 0),
            (9, 11.5, "copper", 0), (11.5, 13, "gold", 1)]
        for z, end, material, lip in sections:
            for y, height, radius, bore in [(2-lip, 2+lip, 4, 0), (4, 1, 6+lip, 0),
                                             (5, 6, 6+lip, 3), (11, 1, 6+lip, 0), (12, 2+lip, 4, 0)]:
                spans = [(8-radius, 8-bore), (8+bore, 8+radius)] if bore else [(8-radius, 8+radius)]
                for left, right in spans:
                    pieces.append(box("Sleeve", [left, y, z], [right, y+height, end], "#"+material))
        save("ceramic_seal" if seal else "mill_bushing", pieces, .91 if seal else .78)


def regulators():
    # The blue and red ends are visible even at the smallest GUI scale.
    for bank in (False, True):
        pieces = [box("Valve body", [2, 3, 4], [14, 13, 12], "#dark")]
        for y in (1, 13):
            pieces.append(box("Manifold", [1, y, 3], [15, y+2, 13], "#copper"))
        for x in ((2, 5, 8, 11) if bank else (6,)):
            w = 2.5 if bank else 4
            for z in (2, 12):
                for y, high, face in [(3, 5, "cold"), (5, 10, "seal"), (10, 13, "hot")]:
                    pieces.append(box("Gauge", [x, y, z], [x+w, high, z+2], "#"+face))
        if not bank:
            for x in (2, 11):
                for z in (2, 12):
                    pieces.append(box("Feed", [x, 3, z], [x+3, 13, z+2], "#teal"))
            pieces.append(box("Stopcock", [6, 15, 6], [10, 16, 10], "#gold"))
        else:
            for x in (0, 14):
                pieces.append(box("End plate", [x, 3, 3], [x+2, 13, 13], "#iron"))
        save("regulator_bank" if bank else "thermal_regulator", pieces, .79, 15)


if __name__ == "__main__":
    frames()
    rings()
    regulators()
