"""#504's illustrated style guide: plates of the game's textures beside a pack's, drawn from a pack ZIP.

    python scripts/art/style_plates.py --zip Copper-and-Canvas-64x-Test-28.zip --out art-and-assets/copper-canvas/style-guide

Writes materials.png (one texture for each material file the paintings are written from) and studies.png (the six
studies Zeke approved on #504, then a row of items). Each pair is the game's texture on the left, enlarged texel for
texel, and the pack's on the right, both at TILE pixels; a texture the ZIP lacks is skipped.
"""
import argparse
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

TILE = 112
MATERIALS = [
    ("minecraft:block/oak_planks", "honey oak"), ("minecraft:block/iron_block", "forged iron"),
    ("minecraft:block/deepslate", "slate"), ("minecraft:block/copper_block", "copper"),
    ("create:block/brass_casing", "brass"), ("create:block/andesite_casing", "andesite alloy"),
    ("minecraft:block/stone_bricks", "stone brick"), ("minecraft:block/oak_log", "bark"),
    ("minecraft:block/white_wool", "wool"), ("minecraft:block/terracotta", "fired clay"),
    ("minecraft:block/gold_block", "gold"), ("minecraft:block/sand", "sand"),
    ("minecraft:block/netherrack", "netherrack"), ("minecraft:block/end_stone", "end stone"),
    ("minecraft:block/redstone_block", "redstone"), ("minecraft:block/blue_ice", "ice"),
]
STUDIES = [
    ("minecraft:block/oak_planks", "honey oak planks"), ("minecraft:block/oak_door_bottom", "banded oak door"),
    ("minecraft:block/deepslate_copper_ore", "deepslate copper ore"), ("create:block/gearbox", "copper gearbox"),
    ("create:block/cogwheel", "wooden cogwheel"), ("minecraft:block/furnace_front_on", "lit furnace"),
    ("minecraft:item/iron_pickaxe", "iron pickaxe"), ("minecraft:item/bread", "bread"),
    ("minecraft:item/apple", "apple"), ("create:item/wrench", "wrench"),
    ("minecraft:item/book", "book"), ("minecraft:item/diamond", "diamond"),
]


def square(image):
    """IMAGE's first square (an animation's first frame), on the plate's dark ground, at TILE pixels."""
    image = image.convert("RGBA")
    side = min(image.size)
    tile = Image.new("RGBA", (TILE, TILE), (34, 34, 34, 255))
    tile.alpha_composite(image.crop((0, 0, side, side)).resize((TILE, TILE), Image.NEAREST))
    return tile.convert("RGB")


def plate(pairs, columns=4):
    gap, label = 18, 18
    width = columns * (2 * TILE + gap) + gap
    rows = -(-len(pairs) // columns)
    out = Image.new("RGB", (width, rows * (TILE + label + gap) + gap), (22, 22, 22))
    draw = ImageDraw.Draw(out)
    for i, (game, pack, name) in enumerate(pairs):
        x = gap + (i % columns) * (2 * TILE + gap)
        y = gap + (i // columns) * (TILE + label + gap)
        out.paste(square(game), (x, y))
        out.paste(square(pack), (x + TILE, y))
        draw.text((x + 2, y + TILE + 3), name, fill=(220, 220, 220))
    return out


def pairs(names, sources, pack):
    found = []
    for resource, name in names:
        ns, path = resource.split(":", 1)
        entry = f"assets/{ns}/textures/{path}.png"
        if entry in pack.namelist():
            found.append((sources.image(resource), Image.open(io.BytesIO(pack.read(entry))), name))
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--zip", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    import copper_canvas
    sources, pack = copper_canvas.Sources(), zipfile.ZipFile(args.zip)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    for name, names in (("materials", MATERIALS), ("studies", STUDIES)):
        found = pairs(names, sources, pack)
        plate(found).save(out / f"{name}.png", optimize=True)
        print(f"{name}.png: {len(found)} of {len(names)}")


if __name__ == "__main__":
    main()
