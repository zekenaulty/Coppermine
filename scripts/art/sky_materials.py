"""Register a paired solar and lunar painting inside the vanilla additive halo."""
from io import BytesIO

from PIL import Image, ImageChops

from .texture_sheets import digest
from . import square_sheets

PREFIX = "assets/minecraft/textures/environment/"
SUN, MOON = PREFIX + "sun.png", PREFIX + "moon_phases.png"
SOURCES = {
    SUN: ((32, 32), "c7188d5685ec66b0200d716e53161803c119f609d9b2a67f6a86b30bd96043eb"),
    MOON: ((128, 64), "8e9f0b66bc475f54c37e06f9a13215975263f35d0f030928fe552434211197ef"),
}
METHOD = "fitted sky"
NAMES = {SUN: "sun", MOON: "moon_phases"}
_SIDES = dict.fromkeys(NAMES, 8)


def load(folder):
    return square_sheets.load(folder, NAMES)


def verify(entries):
    square_sheets.verify(entries, METHOD, SOURCES, NAMES, _SIDES)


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


def render(work, key, row, data, meta, tiers=(16, 32, 64)):
    dims, sha = SOURCES[key]
    if (row["SHA-256"] != sha or digest(data) != sha or row["Animated"] != "False"
            or meta is not None or (int(row["Width"]), int(row["Height"])) != dims):
        raise ValueError(f"Changed sky geometry or light masks for {key}")
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        source = im.convert("RGB")
    return square_sheets.render(work, _SIDES[key], tiers,
                                lambda master, n: _register(master, source, key == MOON, n))
