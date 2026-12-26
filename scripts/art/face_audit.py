"""Find block sheets whose painting misread the texture's layout (#504).

Every element face with an explicit uv in a namespace's block models samples a rectangle of its texture. Here each
such rectangle of a pack's texture is shrunk to the game's size and compared with the game's rectangle (the mean
channel difference over the game's opaque texels), and so is the whole texture. A face much further from the game
than its texture is as a whole is a suspect: a painting that drew a picture where the game laid out a sheet of
cells (the campfire's log end, turtle eggs, the sea pickle, the bamboo stalk). Plants and other cut-outs that were
repainted on purpose differ everywhere, so they score high on both and are not suspects.

    python -m art.face_audit --pack PACK.zip --out DIR [--ratio 1.8] [--floor 45] [--entities]

With --entities, entity textures are audited instead, each by the faces of its rigs (art/entity_uv.py). That found
the double chest's right latch half painted near black (Dec 26), now rebuilt by art/chest_interior.py.

writes DIR/faces.json (every face: score, texture score, texture, rectangle in game texels) and DIR/suspects.png
(game and painting side by side, the face outlined), and prints the suspects.
"""
import argparse
import io
import json
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

RATIO = 1.8  # a suspect face is this many times further from the game than its texture as a whole
FLOOR = 45.0  # and at least this far (mean channel difference, 0-255)


def shrink(painting, k):
    """PAINTING (an RGBA array, k pixels a game texel) box-shrunk to game texels."""
    h, w = painting.shape[0] // k, painting.shape[1] // k
    return painting[:h * k, :w * k].reshape(h, k, w, k, 4).mean(axis=(1, 3))


def score(small, game):
    """The mean channel difference between SMALL and GAME (RGBA arrays of one size) over GAME's opaque texels."""
    opaque = game[..., 3] > 0
    if not opaque.any():
        return None
    return float(np.abs(small[..., :3] - game[..., :3]).mean(axis=-1)[opaque].mean())


def faces(sources, pack, namespaces=("minecraft", "create", "coppermine")):
    """[(face score, texture score, texture, (x0, y0, x1, y1))] for every block texture PACK (a zip) changes whose
    models give a face an explicit uv; each rectangle once. The first frame of an animated texture is compared."""
    names = set(pack.namelist())
    rows = []
    for namespace in namespaces:
        for texture, uses in sorted(sources.uses(namespace).items()):
            path = texture.split(":", 1)[1]
            member = f"assets/{namespace}/textures/{path}.png"
            if not path.startswith("block/") or member not in names or not sources.has(texture):
                continue
            game = np.asarray(sources.image(texture).convert("RGBA")).astype(float)
            painted = np.asarray(Image.open(io.BytesIO(pack.read(member))).convert("RGBA")).astype(float)
            width = game.shape[1]
            if width == 0 or painted.shape[1] % width:
                continue
            k = painted.shape[1] // width
            game, painted = game[:width], painted[:width * k]
            small = shrink(painted, k)
            if small.shape != game.shape:
                continue
            whole = score(small, game)
            seen = set()
            for _part, _side, uv in uses:
                u0, v0, u1, v1 = (round(c * width / 16) for c in uv)
                rect = (min(u0, u1), min(v0, v1), max(u0, u1), max(v0, v1))
                if rect in seen or rect[2] <= rect[0] or rect[3] <= rect[1]:
                    continue
                seen.add(rect)
                x0, y0, x1, y1 = rect
                face = score(small[y0:y1, x0:x1], game[y0:y1, x0:x1])
                if face is not None and whole is not None:
                    rows.append((round(face, 1), round(whole, 1), texture, rect))
    return sorted(rows, key=lambda row: (-row[0], row[2], row[3]))


def entity_faces(sources, pack, rigs):
    """As faces, for entity textures: each texture's rigs (art/entity_uv.match, by name only) give its faces."""
    from art import entity_uv
    rows = []
    for member in sorted(pack.namelist()):
        if "/textures/entity/" not in member or not member.endswith(".png"):
            continue
        namespace = member.split("/")[1]
        texture = f"{namespace}:" + member.split("/textures/", 1)[1][:-4]
        if not sources.has(texture):
            continue
        image = sources.image(texture).convert("RGBA")
        rig_list, _recall, _precision, how = entity_uv.match(texture, image, rigs)
        if not rig_list or how != "name":
            continue
        game = np.asarray(image).astype(float)
        painted = np.asarray(Image.open(io.BytesIO(pack.read(member))).convert("RGBA")).astype(float)
        if painted.shape[1] % game.shape[1] or painted.shape[0] != game.shape[0] * (painted.shape[1] // game.shape[1]):
            continue
        small = shrink(painted, painted.shape[1] // game.shape[1])
        whole = score(small, game)
        seen = set()
        for rig in rig_list:
            width, height = rigs[rig]["size"]
            sx, sy = game.shape[1] / width, game.shape[0] / height
            for _part, _cube, _face, (x0, y0, x1, y1) in rigs[rig]["faces"]:
                rect = (round(min(x0, x1) * sx), round(min(y0, y1) * sy), round(max(x0, x1) * sx), round(max(y0, y1) * sy))
                if rect in seen or rect[2] <= rect[0] or rect[3] <= rect[1]:
                    continue
                seen.add(rect)
                region = game[rect[1]:rect[3], rect[0]:rect[2]]
                face = score(small[rect[1]:rect[3], rect[0]:rect[2]], region)
                if face is not None and whole is not None and (region[..., 3] > 0).sum() >= 4:
                    rows.append((round(face, 1), round(whole, 1), texture, rect))
    return sorted(rows, key=lambda row: (-row[0], row[2], row[3]))


def suspects(rows, ratio=RATIO, floor=FLOOR):
    """Each texture's worst face, where that face is at least FLOOR from the game and RATIO times its texture."""
    found, seen = [], set()
    for face, whole, texture, rect in rows:
        if texture not in seen and face >= floor and face >= ratio * whole:
            seen.add(texture)
            found.append((face, whole, texture, rect))
    return found


def sheet(sources, pack, found, out, tile=128):
    """A contact sheet of FOUND: the game's texture and the pack's, side by side, the face outlined."""
    cells = []
    for face, whole, texture, rect in found:
        namespace, path = texture.split(":", 1)
        game = sources.image(texture).convert("RGBA")
        game = game.crop((0, 0, game.width, game.width))
        painted = Image.open(io.BytesIO(pack.read(f"assets/{namespace}/textures/{path}.png"))).convert("RGBA")
        painted = painted.crop((0, 0, painted.width, painted.width))
        cell = Image.new("RGBA", (2 * tile + 14, tile + 22), (40, 40, 40, 255))
        for n, image in enumerate((game, painted)):
            shown = image.resize((tile, tile), Image.NEAREST)
            x0, y0, x1, y1 = (v * tile / game.width for v in rect)
            ImageDraw.Draw(shown).rectangle((x0, y0, x1 - 1, y1 - 1), outline=(255, 0, 255, 255))
            cell.paste(shown, (4 + n * (tile + 6), 4))
        ImageDraw.Draw(cell).text((4, tile + 6), f"{path.rsplit('/', 1)[-1][:28]} {face:.0f}/{whole:.0f}",
                                  fill=(255, 255, 255, 255))
        cells.append(cell)
    if not cells:
        return
    columns = 4
    w, h = cells[0].size
    contact = Image.new("RGBA", (columns * (w + 4), -(-len(cells) // columns) * (h + 4)), (20, 20, 20, 255))
    for n, cell in enumerate(cells):
        contact.paste(cell, ((n % columns) * (w + 4), (n // columns) * (h + 4)))
    contact.save(out)


def main():
    import copper_canvas
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--pack", required=True, help="a built pack's zip")
    parser.add_argument("--out", required=True)
    parser.add_argument("--ratio", type=float, default=RATIO)
    parser.add_argument("--floor", type=float, default=FLOOR)
    parser.add_argument("--entities", action="store_true", help="audit entity textures by their rigs instead")
    args = parser.parse_args()
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    sources = copper_canvas.Sources()
    with zipfile.ZipFile(args.pack) as pack:
        if args.entities:
            from art import entity_uv
            rows = entity_faces(sources, pack, entity_uv.load())
        else:
            rows = faces(sources, pack)
        (out / "faces.json").write_text(json.dumps(rows), encoding="utf-8")
        found = suspects(rows, args.ratio, args.floor)
        sheet(sources, pack, found, out / "suspects.png")
    print(f"{len(rows)} faces; {len(found)} suspects (face >= {args.floor:g} and >= {args.ratio:g} x its texture)")
    for face, whole, texture, rect in found:
        print(f"  {face:6.1f} {whole:6.1f}  {texture} {rect}")


if __name__ == "__main__":
    main()
