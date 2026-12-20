"""Register a paired solar and lunar painting inside the vanilla additive halo."""
from io import BytesIO
import json
import re

from PIL import Image, ImageChops

from .texture_sheets import digest, png
from .wall_art import measured_box

PREFIX = "assets/minecraft/textures/environment/"
SUN, MOON = PREFIX + "sun.png", PREFIX + "moon_phases.png"
SOURCES = {
    SUN: ((32, 32), "c7188d5685ec66b0200d716e53161803c119f609d9b2a67f6a86b30bd96043eb"),
    MOON: ((128, 64), "8e9f0b66bc475f54c37e06f9a13215975263f35d0f030928fe552434211197ef"),
}
METHOD = "fitted sky"


def _unique(pairs):
    if len(dict(pairs)) != len(pairs):
        raise ValueError("Repeated sky field")
    return dict(pairs)


def _boxes(boxes, dims):
    if not isinstance(boxes, dict) or boxes.keys() != {"sun", "moon_phases"}:
        raise ValueError("Supply one sun and one moon")
    bounds = []
    for name in ("sun", "moon_phases"):
        l, t, r, b = measured_box(boxes[name])
        if (r > dims[0] or b > dims[1] or r-l != b-t or r-l < 256
                or any(l < x2 and r > x1 and t < y2 and b > y1 for x1, y1, x2, y2 in bounds)):
            raise ValueError("Invalid or overlapping sky selections")
        bounds.append((l, t, r, b))
    return bounds


def load(folder):
    if folder is None:
        return {}
    raw = (folder / "sheet.png").read_bytes()
    selection = (folder / "selection.json").read_bytes()
    recipe = json.loads(selection, object_pairs_hook=_unique)
    if (not isinstance(recipe, dict) or recipe.get("sha256") != digest(raw)
            or not isinstance(recipe.get("prompt"), str) or not recipe["prompt"].strip()):
        raise ValueError("Changed or undocumented sky sheet")
    with Image.open(BytesIO(raw), formats=["PNG"]) as im:
        if im.is_animated or im.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("Sky master must be opaque and static")
        boxes = _boxes(recipe["boxes"], im.size)
        info = dict(sheet=digest(raw), selection=digest(selection), dimensions=list(im.size))
        return {key: (im.crop(box).convert("RGB"), dict(info, box=list(box)))
                for key, box in zip((SUN, MOON), boxes, strict=True)}


def _solar_light(face):
    # SRC_ALPHA, ONE adds our RGB to a sky around (129, 171, 255) at noon.
    # The painting's red is nearly constant. Map its gold-to-ivory relief
    # into emitted light before the addition clips even the darkest rays.
    value = face.convert("L")
    def channel(floor, ceiling, start, end):
        return value.point([round(floor + (ceiling-floor) * min(1, max(0, (v-start)/(end-start))))
                            for v in range(256)])
    return Image.merge("RGB", (channel(68, 233, 142, 252), channel(8, 114, 145, 252),
                               channel(0, 63, 191, 252)))


def _register(master, source, moon, size):
    # LevelRenderer draws one 32px sun or one of eight 32px phases in a 4x2 atlas.
    # Only the inner 8px square emits the painted face. The remaining pixels
    # are an additive halo on black, not an alpha cutout.
    k = size // 16
    dims = source.width*k, source.height*k
    output = source.resize(dims, Image.Resampling.NEAREST)
    face = master.resize((8*k, 8*k), Image.Resampling.LANCZOS)
    for i in range(8 if moon else 1):
        x, y = 12 + (i % 4)*32, 12 + (i // 4)*32
        if not moon:
            output.paste(_solar_light(face), (x*k, y*k))
            continue
        values = source.crop((x, y, x+8, y+8)).convert("L")
        # The two dark lunar values (18 and 47) are the earthshine and
        # shadow rim. Leave them alone. Apply the same crater coordinates
        # in every illuminated phase, including the narrow crescents.
        mask = values.point([255 if v > 47 else 0 for v in range(256)])
        light = values.point([min(255, round(117 + .6*v)) for v in range(256)])
        shade = light.resize(face.size, Image.Resampling.NEAREST).convert("RGB")
        output.paste(ImageChops.multiply(face, shade), (x*k, y*k),
                     mask.resize(face.size, Image.Resampling.NEAREST))
    return output


def render(work, key, row, data, meta):
    master, info = work
    dims, sha = SOURCES[key]
    if (row["SHA-256"] != sha or digest(data) != sha or row["Animated"] != "False"
            or meta is not None or (int(row["Width"]), int(row["Height"])) != dims):
        raise ValueError(f"Changed sky geometry or light masks for {key}")
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        source = im.convert("RGB")
    return {n: png(_register(master, source, key == MOON, n)) for n in (16, 32, 64)}, info


def verify(entries):
    sky = {k: rec for k, rec in entries.items() if rec["method"] == METHOD}
    if not sky:
        return
    if (sky.keys() != SOURCES.keys() or sky[SUN]["dimensions"] != sky[MOON]["dimensions"]
            or len({(p["sheet"], p["selection"]) for p in sky.values()}) != 1
            or any(rec["source"] != SOURCES[k][1] or "metadata" in rec
                   or not all(re.fullmatch("[a-f0-9]{64}", rec[f]) for f in ("sheet", "selection"))
                   for k, rec in sky.items())):
        raise ValueError("Incomplete or inconsistent sky receipt")
    dims = sky[SUN]["dimensions"]
    if not isinstance(dims, list) or len(dims) != 2 or any(type(d) is not int for d in dims):
        raise ValueError("Invalid sky sheet dimensions")
    _boxes({"sun": sky[SUN]["box"], "moon_phases": sky[MOON]["box"]}, dims)
