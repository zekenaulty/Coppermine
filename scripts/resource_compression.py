"""Build Copperline's storage blocks from the same manifest used by the registry.

Only the nine enamel frames are new pixels. The model resolves the material through
the active Minecraft atlas, including resource-pack overrides and animated sprites.
"""
import argparse
import json
from pathlib import Path
import re
import struct
import zlib


# Rim colours and the three-pixel-wide numeral on each corner plate.
FRAMES = [
    ("a5afbb", "010110010010111"), ("da8056", "111001111100111"),
    ("61b5a9", "111001111001111"), ("6a9ddd", "101101111001001"),
    ("efbe54", "111100111001111"), ("67cd69", "111100111101111"),
    ("3ce4ff", "111001010010010"), ("be79ef", "111101111101111"),
    ("f55a63", "111101111001111"),
]
TIERS = len(FRAMES)
FACES = ["north", "east", "south", "west", "up", "down"]


def frame_png(colour, glyph):
    """Hand-pixelled trim, four corner fasteners and inset grade plate. No image dependencies."""
    def shade(factor):
        return bytes(min(255, int(c * factor)) for c in bytes.fromhex(colour)) + b'\xff'

    ink, light, face, shadow = shade(.21), shade(1.38), shade(1), shade(.55)
    white = bytes.fromhex("fff4d5ff")

    def pixel(x, y):
        if x >= 21 and y >= 17:
            if 23 <= x < 29 and 19 <= y < 29 and glyph[(y-19)//2*3 + (x-23)//2] == "1":
                return white
            if min(x-21, y-17, 31-x, 31-y) == 0:
                return face
            return ink
        w, h = min(x, 31-x), min(y, 31-y)
        if max(w, h) <= 4:
            return (white if w == h == 2 else shadow if max(abs(w-2), abs(h-2)) == 1
                    else face if w * h else ink)
        d = min(w, h)
        if d > 2:
            return b'\x00' * 4
        return (ink, light if x == 1 or y == 1 else face, shadow)[d]

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    rows = b''.join(b'\0' + b''.join(pixel(x, y) for x in range(32)) for y in range(32))
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack(">IIBBBBB", 32, 32, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(rows, 9)) + chunk(b'IEND', b''))


def shell(texture, offset, inset=0):
    # Separate the face layers in depth. Culled inner faces stay hidden in bulk storage walls.
    faces = {}
    for face in FACES:
        low, high = [inset]*3, [16-inset]*3
        normal = {"east": 0, "west": 0, "up": 1, "down": 1, "north": 2, "south": 2}[face]
        low[normal] = -offset
        high[normal] = 16 + offset
        key = (tuple(low), tuple(high))
        faces.setdefault(key, {})[face] = {"uv": [0, 0, 16, 16], "texture": texture, "cullface": face}
    return [{"from": start, "to": end, "faces": side} for (start, end), side in faces.items()]


def model(item):
    # Keep the pack's item silhouette visible against an opaque backing.
    elements = shell("#backing" if item else "#material", 0)
    if item:
        elements += shell("#material", .02, 2)
    elements += shell("#frame", .04)
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": "#material", "backing": "minecraft:block/polished_deepslate"}, "elements": elements}


def plain(item):
    # Strict comparison with the default stack protects named items and custom components.
    return {"type": "neoforge:components", "items": item, "components": {}, "strict": True}


def validate_id(value):
    if not re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_./-]+", value) or ".." in value or ":/" in value:
        raise ValueError(f"Invalid resource location: {value}")


def unique(pairs):
    result = dict(pairs)
    if len(result) != len(pairs):
        raise ValueError("Duplicate compression key")
    return result


def generate(manifest, out):
    resources = json.loads(manifest.read_text(encoding="utf-8"), object_pairs_hook=unique)
    assets, data = out / "assets/coppermine", out / "data/coppermine"

    def write(key, obj):
        path = key.parent / (key.name + ".json")
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_text(json.dumps(obj, separators=(",", ":")) + "\n", encoding="utf-8")

    for item in [True, False]:
        write(assets / "models/block/compression" / ("item" if item else "block"), model(item))
    frames = assets / "textures/block/compression"
    frames.mkdir(exist_ok=True, parents=True)
    for grade, pattern in enumerate(FRAMES, 1):
        (frames / f"frame_{grade}.png").write_bytes(frame_png(*pattern))

    families, blocks, occupied = [], [], set()
    for source, config in resources.items():
        extra = config.keys() - {"from", "texture", "item", "name"}
        if extra:
            raise ValueError(f"Unknown settings for {source}: {extra}")
        validate_id(source)
        namespace, path = source.split(":")
        kind = "item" if config.get("item") else "block"
        texture = config.get("texture", f"{namespace}:{kind}/{path}")
        validate_id(texture)
        stem = "compressed_" + config.get("name", path)
        names = [f"{stem}_{i}" for i in range(1, TIERS+1)]
        upper = ["coppermine:" + name for name in names]
        lower = config.get("from", []) + [source]
        for entry in lower + upper:
            validate_id(entry)
            if entry in occupied:
                raise ValueError(f"Ambiguous compression chain at {entry}")
            occupied.add(entry)
        blocks.extend(upper)
        families.append({"base": lower, "tiers": names})
        recipes = []
        previous = source
        for tier, (name, block) in enumerate(zip(names, upper), 1):
            write(assets / "blockstates" / name, {"variants": {"": {"model": "coppermine:block/" + name}}})
            write(assets / "models/item" / name, {"parent": "coppermine:block/" + name})
            write(assets / "models/block" / name, {
                "parent": "coppermine:block/compression/" + kind,
                "textures": {"material": texture, "frame": f"coppermine:block/compression/frame_{tier}"}})
            write(data / "loot_table/blocks" / name, {"type": "minecraft:block", "pools": [{
                "rolls": 1, "entries": [{"type": "minecraft:item", "name": block}],
                "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
            # Create checks this ID suffix before turning a 3x3 craft into a basin press job.
            # Loose dust, flint and other process inputs must stay available to the actual production line.
            pack_name = name + "_manual_only"
            write(data / "recipe/compression/pack" / pack_name, {
                "type": "minecraft:crafting_shaped", "category": "building", "pattern": ["###"]*3,
                "key": {"#": plain(previous)}, "result": {"id": block}})
            write(data / "recipe/compression/unpack" / name, {
                "type": "minecraft:crafting_shapeless", "category": "misc",
                "ingredients": [plain(block)], "result": {"id": previous, "count": 9}})
            recipes += ["coppermine:compression/pack/" + pack_name, "coppermine:compression/unpack/" + name]
            previous = block
        write(data / "advancement/recipes/compression" / stem, {
            "parent": "minecraft:recipes/root",
            "criteria": {"material": {"trigger": "minecraft:inventory_changed",
                                      "conditions": {"items": [{"items": lower + upper}]}}},
            "rewards": {"recipes": recipes}})
    write(data / "tags/block/compressed_resources", {"values": blocks})
    write(data / "copperline/compression", families)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    generate(Path(__file__).resolve().parents[1] / "coppermine/content/compression.json", args.output)
