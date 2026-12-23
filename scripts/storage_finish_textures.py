"""Draw the metal trim of every tiered chest and barrel look (#392, #426).

Run from anywhere: python scripts/storage_finish_textures.py [--check]

A look is a tier, or a tier with one of its finishes (read from StorageFinish.java), named `<tier>` or
`<tier>_<finish>`. Each look gets its own files, so a resource pack can repaint any one of them:

  textures/entity/chest/storage/<look>.png              trim laid over vanilla's chest (64 x 64, vanilla's chest UVs)
  textures/block/storage/<look>_barrel_<face>.png       hoops laid over vanilla's barrel (16 x 16, face = top/side/bottom)
  models/block/<tier>_barrel.json, <tier>_barrel_open.json, models/item/<tier>_barrel.json

Only the metal is drawn; the wood underneath is the active pack's vanilla chest and barrel. Every metal has a
five-tone ramp (border, shadow, face, light, glint): a border in a dark shade of the metal runs along its inside, so trim reads
against the wood whatever its hue. Tiers also differ in shape, so two metals of similar colour on different tiers
still look different: Copper has thin rims, Iron adds corner plates, Gold widens the rims, Diamond and Netherite
carry larger plates and rivets. Barrels keep two hoops on every tier. No image library is needed.
"""
import argparse
import json
import re
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "coppermine/src/main/resources/assets/coppermine"
FINISH_SOURCE = ROOT / "coppermine/src/main/java/dev/zythis/coppermine/StorageFinish.java"
TIERS = ("copper", "iron", "gold", "diamond", "netherite")

# Border, shadow, face, light, glint for each metal; the tier's own metal is named after the tier. The border is a
# dark shade of the same metal, drawn along the inside of the trim so it parts metal from wood.
PALETTES = {
    "copper": ("5c2614", "93452a", "c96c42", "eb9d72", "ffd5bd"),
    "zinc": ("34494a", "62817f", "93b2ae", "c3dcd8", "effcfa"),
    "tin": ("4d535c", "8a919c", "c2c9d3", "e5e9ef", "ffffff"),
    "iron": ("383838", "5e5e5e", "989898", "cfcfcf", "f6f6f6"),
    "bronze": ("4a3010", "7a5422", "b38a45", "dfbd7c", "fbeac2"),
    "brass": ("574310", "947320", "d4b14a", "f0d988", "fff7cc"),
    "gold": ("6b4300", "b0780c", "f0bd2a", "ffe26e", "fffbe0"),
    "rose_gold": ("6a3330", "a45a55", "e0978a", "f6c3b6", "fff0ea"),
    "steel": ("262c33", "47505a", "77828d", "a9b4bf", "dde7f0"),
    "diamond": ("0f514d", "1d8c86", "47d3c9", "9ef4ec", "eafffd"),
    "netherite": ("1a1517", "2c2629", "4b4246", "766b70", "a99ea2"),
}

# Shape by tier: rim = metal pixels on each face edge before the ink line; plate = corner plate size on side faces
# (0 for none); rivets = glint pixels along the chest's top and base edges and the barrel's hoops.
SHAPES = {
    "copper": dict(rim=1, plate=0, rivets=False),
    "iron": dict(rim=1, plate=3, rivets=False),
    "gold": dict(rim=2, plate=3, rivets=False),
    "diamond": dict(rim=2, plate=4, rivets=True),
    "netherite": dict(rim=2, plate=4, rivets=True),
}


def finishes():
    """(tier, finish) for every finish in StorageFinish.java, in declaration order."""
    text = FINISH_SOURCE.read_text(encoding="utf-8")
    return [(tier.lower(), name.lower()) for name, tier in re.findall(r"\b([A-Z_]+)\(StorageTier\.([A-Z]+), 0x", text)]


def looks():
    """Every look as (file name, tier, metal), tiers first."""
    out = [(tier, tier, tier) for tier in TIERS]
    out += [(f"{tier}_{finish}", tier, finish) for tier, finish in finishes()]
    return out


def rgba(hex_colour):
    return tuple(bytes.fromhex(hex_colour)) + (255,)


CLEAR = (0, 0, 0, 0)


class Canvas:
    def __init__(self, width, height):
        self.width, self.height = width, height
        self.pixels = [[CLEAR] * width for _ in range(height)]

    def put(self, x, y, colour):
        if 0 <= x < self.width and 0 <= y < self.height:
            self.pixels[y][x] = colour

    def png(self):
        def chunk(tag, data):
            return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
        rows = b"".join(b"\0" + b"".join(bytes(p) for p in row) for row in self.pixels)
        return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", self.width, self.height, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


class Face:
    """One face of a box, addressed in world terms: wx from the left and wy from the top, seen from outside.

    Vanilla's chest stores its side faces turned half a turn, so world (0, 0) is the texture's bottom-right pixel.
    """
    def __init__(self, canvas, x0, y0, width, height, turned):
        self.canvas, self.x0, self.y0, self.width, self.height, self.turned = canvas, x0, y0, width, height, turned

    def put(self, wx, wy, colour):
        if not (0 <= wx < self.width and 0 <= wy < self.height):
            return
        if self.turned:
            wx, wy = self.width - 1 - wx, self.height - 1 - wy
        self.canvas.put(self.x0 + wx, self.y0 + wy, colour)


def tones(metal):
    border, shadow, face, light, glint = (rgba(c) for c in PALETTES[metal])
    return dict(ink=border, shadow=shadow, face=face, light=light, glint=glint)


def frame(face, t, **rims):
    """Rims along the named edges (top, bottom, left, right = width in pixels), lit from above, border inside.

    Metal wins where rims meet, so corners join without notches; the border runs only where no rim covers it.
    """
    w, h = face.width, face.height
    for wy in range(h):
        for wx in range(w):
            depth = {"top": wy, "bottom": h - 1 - wy, "left": wx, "right": w - 1 - wx}
            metal = [(depth[e], e) for e, width in rims.items() if width and depth[e] < width]
            if metal:
                d, side = min(metal)
                if side == "top":
                    tone = "light" if d == 0 else "face"
                elif side == "bottom":
                    tone = "shadow" if d == 0 else "face"
                else:
                    tone = "face" if side == "left" or d > 0 else "shadow"
                face.put(wx, wy, t[tone])
            elif any(width and depth[e] == width for e, width in rims.items()):
                face.put(wx, wy, t["ink"])


def plates(face, t, size, rows=("top", "bottom")):
    """Square plates in the corners of the named rows, with an ink edge and a glinting rivet; none under three pixels."""
    if size < 3:
        return
    w, h = face.width, face.height
    for cx, cy in [(x, y) for row, y in (("top", 0), ("bottom", h - size)) if row in rows for x in (0, w - size)]:
        for dy in range(size):
            for dx in range(size):
                inner_x = dx if cx == 0 else size - 1 - dx
                inner_y = dy if cy == 0 else size - 1 - dy
                edge = inner_x == size - 1 or inner_y == size - 1
                tone = "ink" if edge else ("light" if dy == 0 else "face")
                face.put(cx + dx, cy + dy, t[tone])
        rx = cx + (1 if cx == 0 else size - 2)
        ry = cy + (1 if cy == 0 else size - 2)
        if size >= 3:
            face.put(rx, ry, t["glint"])


def strap(face, t, wy, rivets):
    """A one-pixel strap across the face at row wy, its border underneath."""
    for wx in range(face.width):
        face.put(wx, wy, t["light"])
        face.put(wx, wy + 1, t["ink"])
    if rivets:
        for wx in (2, face.width // 2, face.width - 3):
            face.put(wx, wy, t["glint"])


def chest(tier, metal):
    """Trim on vanilla's 64 x 64 chest sheet: lid box at (0, 0), body box at (0, 19), latch at (0, 0)."""
    canvas, t, shape = Canvas(64, 64), tones(metal), SHAPES[tier]
    rim = shape["rim"]
    # Lid (14 x 5 x 14) and body (14 x 10 x 14): two horizontal faces, then four sides.
    for top, height in ((0, 5), (19, 10)):
        lid = top == 0
        for x0 in (14, 28):
            face = Face(canvas, x0, top, 14, 14, False)
            frame(face, t, top=rim, bottom=rim, left=rim, right=rim)
            plates(face, t, min(shape["plate"], 4))
        for x0 in (0, 14, 28, 42):
            face = Face(canvas, x0, top + 14, 14, height, True)
            # Vanilla's lid (y 9..14) overlaps its body (y 0..10) by a row, in the same plane on all four sides, so
            # neither trim paints that row: two different colours there flicker. It shows the pack's own seam line.
            # Plates and rivets go only on the chest's outer corners and edges, so lid and body read as one box.
            seam, edge = (height - 1, 0) if lid else (0, height - 1)
            frame(face, t, top=1 if lid else 0, bottom=0 if lid else 1, left=rim, right=rim)
            plates(face, t, min(shape["plate"], 3), rows=("top",) if lid else ("bottom",))
            if shape["rivets"]:
                for wx in (4, face.width - 5):
                    face.put(wx, edge, t["glint"])
            for wx in range(face.width):
                face.put(wx, seam, CLEAR)
    latch(canvas, t)
    return canvas


def latch(canvas, t):
    """The 2 x 4 x 1 latch at (0, 0): solid metal, inked, with a keyhole on its two broad faces."""
    for x0, y0, w, h in ((1, 0, 2, 1), (3, 0, 2, 1), (0, 1, 1, 4), (3, 1, 1, 4)):
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                canvas.put(x, y, t["shadow"])
    for x0 in (1, 4):
        face = Face(canvas, x0, 1, 2, 4, True)
        for wy in range(4):
            for wx in range(2):
                face.put(wx, wy, t["light"] if wy == 0 else t["face"])
        face.put(0, 2, t["ink"])
        face.put(1, 2, t["ink"])
        face.put(0, 3, t["shadow"])
        face.put(1, 3, t["shadow"])


def barrel(tier, metal, which):
    """Hoops over vanilla's barrel: rims round every face, two hoops round the sides, plates on higher tiers."""
    canvas, t, shape = Canvas(16, 16), tones(metal), SHAPES[tier]
    face = Face(canvas, 0, 0, 16, 16, False)
    rim = shape["rim"]
    if which == "side":
        side_rim = 1 if shape["plate"] else 0
        frame(face, t, top=rim, bottom=rim, left=side_rim, right=side_rim)
        for wy in (4, 11):
            strap(face, t, wy, shape["rivets"])
        plates(face, t, min(shape["plate"], 4))
    else:
        frame(face, t, top=rim, bottom=rim, left=rim, right=rim)
        plates(face, t, min(shape["plate"], 4))
    return canvas


def barrel_models(tier):
    textures = {f"{face}_trim": f"coppermine:block/storage/{tier}_barrel_{face}" for face in ("top", "side", "bottom")}
    return {
        f"models/block/{tier}_barrel.json": {"parent": "coppermine:block/tiered_barrel", "textures": textures},
        f"models/block/{tier}_barrel_open.json": {"parent": "coppermine:block/tiered_barrel_open", "textures": textures},
        f"models/item/{tier}_barrel.json": {"parent": f"coppermine:block/{tier}_barrel"},
    }


def files():
    out = {}
    for name, tier, metal in looks():
        out[f"textures/entity/chest/storage/{name}.png"] = chest(tier, metal).png()
        for which in ("top", "side", "bottom"):
            out[f"textures/block/storage/{name}_barrel_{which}.png"] = barrel(tier, metal, which).png()
    for tier in TIERS:
        for path, model in barrel_models(tier).items():
            out[path] = (json.dumps(model, indent=2) + "\n").encode("utf-8")
    return out


def current(target, data):
    """Whether a file already holds this content; a Windows checkout may have turned the JSON's line ends into CRLF."""
    if not target.is_file():
        return False
    held = target.read_bytes()
    return held == data or (target.suffix == ".json" and held.replace(b"\r\n", b"\n") == data)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="report missing or stale trim files instead of writing")
    args = parser.parse_args()
    missing = [metal for _, _, metal in looks() if metal not in PALETTES]
    if missing:
        sys.exit(f"no palette for {', '.join(missing)}: add one to PALETTES")
    stale = []
    for path, data in files().items():
        target = ASSETS / path
        if current(target, data):
            continue
        if args.check:
            stale.append(path)
        else:
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
    if stale:
        sys.exit("stale storage trim files; run python scripts/storage_finish_textures.py:\n  " + "\n  ".join(stale))
    print("storage trims are current" if args.check else f"wrote {len(files())} storage trim files")


if __name__ == "__main__":
    main()
