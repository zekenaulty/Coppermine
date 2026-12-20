"""Prepare one layout-locked OpenAI image sheet and split it back into Minecraft sprites."""
from __future__ import annotations

import base64
import hashlib
import io
import json
import zipfile
from dataclasses import dataclass
from pathlib import Path

from PIL import Image


def digest(data):
    return hashlib.sha256(data).hexdigest()


def png(image):
    stream = io.BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


@dataclass
class Tile:
    name: str
    source: Image.Image | None
    metadata: bytes | None
    fingerprint: str

    @property
    def frames(self):
        return self.source.height // self.source.width if self.source else 1

    @classmethod
    def read(cls, root, name):
        path = root / (name + ".png")
        meta = root / (name + ".png.mcmeta")
        if not path.exists():
            if meta.exists():
                raise ValueError(f"{name} needs artwork for its animation")
            return cls(name, None, None, "no-source")
        data = path.read_bytes()
        source = Image.open(io.BytesIO(data)).convert("RGBA")
        metadata = meta.read_bytes() if meta.exists() else None
        if source.height % source.width or source.height > 16 * source.width:
            raise ValueError(f"{name} needs square frames in a vertical strip of 1 to 16")
        if metadata is not None:
            animation = json.loads(metadata).get("animation")
            if animation is None:
                raise ValueError(f"{name} has unsupported texture metadata")
            if any(animation.get(k, source.width) != source.width for k in ("width", "height")):
                raise ValueError(f"{name} has a custom frame layout")
        elif source.height != source.width:
            raise ValueError(f"{name} is non-square without animation metadata. Check static UV layout")
        return cls(name, source, metadata, digest(data + (metadata or b"")))

    def alpha(self):
        if self.source is None:
            return Image.new("L", (64, 64), 255)
        return self.source.getchannel("A").resize((64, 64 * self.frames), Image.Resampling.NEAREST)


def palette(path, *, machinery=False):
    """Only send representative colors. The reference archive stays local."""
    if path is None:
        return ""
    colors = []
    ns = "create" if machinery else "minecraft"
    names = (("brass_block", "industrial_iron_block", "zinc_block", "copper_casing", "andesite_casing")
             if machinery else ("copper_block", "iron_block", "gold_block", "oak_planks", "stone_bricks"))
    with zipfile.ZipFile(path) as pack:
        for name in names:
            data = pack.read(f"assets/{ns}/textures/block/{name}.png")
            im = Image.open(io.BytesIO(data)).convert("RGB")
            if im.size != (64, 64):
                raise ValueError(f"Expected the 64x reference pack, got {im.size} for {name}")
            swatches = im.quantize(4).convert("RGB").getcolors()
            tones = sorted((rgb for count, rgb in swatches), key=sum)
            colors.append(name.replace("_", " ") + " " +
                          " ".join("#%02x%02x%02x" % rgb for rgb in tones))
    return "Neighboring materials, for color harmony only: " + ", ".join(colors) + "."


STYLE = """Original flat, orthographic texture art for Copperline, a clockwork voxel world.
Paint a clean graphic European comic-book material, legible at 64 texels. Use confident
angular silhouettes, hand-cut facets, restrained dark local-color outlines, two or three
broad flat cel shadows, small bright bevels along the upper left, shadows on lower right.
Occasional angular nicks, tapered glints and broad diagonal reflections on metal. Rich
midtones, warm copper, cool steel, quiet areas. No photographic grain, busy noise, heavy
black lines, gradients, pixel stair-steps or pixelation. Each texture fills its entire
square edge to edge. Flat UV maps only. No cubes, scenes, perspective, margins, gaps,
labels, lettering, numbers, logos, watermarks, external cast shadows or presentation frames."""


def layout(count):
    columns = 1 if count == 1 else 2 if count <= 4 else 3 if count in (5, 6, 9) else 4
    rows = (count + columns - 1) // columns
    side = 1024 if count == 1 else 768 if count == 2 else 512
    return columns, rows, side


def prepare(tiles, colors, brief, model, quality, *, use_guide=True):
    editing = use_guide and tiles[0].source is not None
    count = sum(t.frames for t in tiles)
    columns, rows, side = layout(count)
    sheet = Image.new("RGB", (columns * side, rows * side), "#737373")
    labels = []
    for tile in tiles:
        for frame in range(tile.frames):
            i = len(labels)
            label = tile.name.replace("_", " ").replace("/", " ")
            if tile.frames > 1:
                label += f", frame {frame + 1}"
            labels.append(label)
            if editing:
                w = tile.source.width
                sprite = tile.source.crop((0, frame*w, w, (frame+1)*w))
                sprite = sprite.resize((side, side), Image.Resampling.NEAREST)
                sheet.paste(sprite, (i % columns * side, i // columns * side), sprite)
    instructions = [STYLE, colors, brief]
    if not use_guide:
        instructions.append("Design original, edge-matching materials from the names alone. "
                            "Keep surfaces seamless on a repeating wall or floor. Use neutral "
                            "values for biome-tinted grass and leaves. No presentation frames.")
    if editing:
        instructions.append(
            "Redraw the supplied low resolution guide with smooth crisp illustrated shapes. "
            "Match the original color identities, large shapes, orientation, inset positions, "
            "openings, and scale exactly. Keep all boundaries registered. Regions of solid "
            "material must stay plain material. Preserve cutout silhouettes over neutral gray. "
            "Do not add objects or invent controls. Lit and unlit variants use identical "
            "hardware and differ only at the light source.")
    if tiles[0].frames > 1:
        instructions.append("These are consecutive animation frames. Lock the camera, edges and "
                            "static details across all frames. Preserve the depicted motion.")
    if all(t.name.endswith("_block") for t in tiles):
        instructions.append("Solid storage blocks. Make each a distinct single metal plate "
                            "with a shallow chamfered rim and simple inset field, a few large "
                            "diagonal glints. Maintain each alloy's specific hue.")
    if count == 1:
        instructions.append("One full-bleed square surface of " + labels[0] + ".")
    else:
        labels.extend(["blank neutral gray"] * (columns * rows - count))
        instructions.append(f"Exact grid of {columns} columns by {rows} rows of square textures. "
                            "Every cell has identical size, with no separators. No art crosses "
                            "a cell boundary. Reading left to right from the top row: " +
                            " | ".join(labels) + ".")
    params = dict(model=model, quality=quality, n=1, output_format="png",
                  size=f"{sheet.width}x{sheet.height}", prompt="\n".join(filter(None, instructions)))
    return params, png(sheet) if editing else None


def request_image(params, guide, key):
    """One request, with no SDK retries, redirects, secret logging or alternate hosts."""
    import requests

    if guide is None:
        endpoint, payload = "generations", {"json": params}
    else:
        endpoint = "edits"
        payload = dict(data=params, files={"image[]": ("guide.png", guide, "image/png")})
    try:
        response = requests.post("https://api.openai.com/v1/images/" + endpoint,
                                 headers={"Authorization": "Bearer " + key},
                                 timeout=(15, 300), allow_redirects=False, **payload)
    except requests.RequestException as exc:
        raise RuntimeError(f"Image request interrupted ({type(exc).__name__}), outcome unknown") from None
    receipt = {"http_status": response.status_code, "request_id": response.headers.get("x-request-id")}
    if response.status_code != 200:
        raise RuntimeError(f"Image API returned {receipt}")
    body = response.json()
    receipt["usage"] = body.get("usage")
    return base64.b64decode(body["data"][0]["b64_json"], validate=True), receipt


def cell_boxes(size, grid, cuts=None):
    """Half-open rectangles in reading order. Explicit boxes allow gutters and row-specific drift."""
    columns, rows = grid
    width, height = size
    if cuts is None:
        side = width // columns
        if side < 64 or size != (columns * side, rows * side):
            raise ValueError(f"Unexpected image sheet {size} for {grid} cells")
        return [(x*side, y*side, (x+1)*side, (y+1)*side)
                for y in range(rows) for x in range(columns)]
    if not isinstance(cuts, dict):
        raise ValueError("Expected material sheet cuts")
    if set(cuts) == {"boxes"}:
        boxes = cuts["boxes"]
        if (not isinstance(boxes, list) or len(boxes) != columns * rows
                or any(not isinstance(b, list) or len(b) != 4 or any(type(v) is not int for v in b)
                       for b in boxes)):
            raise ValueError("Expected four integer coordinates per material cell")
    else:
        if (set(cuts) - {"x", "y", "inset"} or not isinstance(cuts.get("x"), list)
                or not isinstance(cuts.get("y"), list)
                or len(cuts["x"]) != columns - 1 or len(cuts["y"]) != rows - 1):
            raise ValueError("Expected one x and y cut per interior grid line")
        xs, ys = [0, *cuts["x"], width], [0, *cuts["y"], height]
        inset = cuts.get("inset", 0)
        if any(type(v) is not int for v in [*xs, *ys, inset]) or inset < 0:
            raise ValueError("Invalid material sheet cuts")
        boxes = [(l+inset, t+inset, r-inset, b-inset)
                 for t, b in zip(ys, ys[1:]) for l, r in zip(xs, xs[1:])]
    for i, (left, top, right, bottom) in enumerate(boxes):
        w, h = right - left, bottom - top
        if (left < 0 or top < 0 or right > width or bottom > height or min(w, h) < 64
                or max(w, h) > 1.15 * min(w, h)
                or (i % columns and left < boxes[i-1][2])
                or (i >= columns and top < boxes[i-columns][3])
                or any(left < r and right > l and top < b and bottom > t for l, t, r, b in boxes[:i])):
            raise ValueError(f"Invalid, overlapping or out-of-order material cell {i}")
    return boxes


def grid_cells(sheet, grid, cuts=None):
    """Never let the downsampling filter see a neighboring face or a gutter."""
    for box in cell_boxes(sheet.size, grid, cuts):
        cell = sheet.crop(box)
        side = min(cell.size)
        if cell.width != cell.height:
            cell = cell.resize((side, side), Image.Resampling.LANCZOS)
        yield cell


def split(raw, tiles, *, native_grid=False, cuts=None):
    columns, rows, side = layout(sum(t.frames for t in tiles))
    sheet = Image.open(io.BytesIO(raw))
    if (sheet.format != "PNG" or sheet.is_animated
            or (not native_grid and sheet.size != (columns * side, rows * side))):
        raise ValueError(f"Unexpected image sheet {sheet.format} {sheet.size}, retained for review")
    cells = grid_cells(sheet.convert("RGB"), (columns, rows), cuts)
    for tile in tiles:
        strip = Image.new("RGB", (64, tile.frames * 64))
        for frame in range(tile.frames):
            cell = next(cells)
            strip.paste(cell.resize((64, 64), Image.Resampling.LANCZOS), (0, 64 * frame))
        strip.putalpha(tile.alpha())
        yield tile, png(strip)
