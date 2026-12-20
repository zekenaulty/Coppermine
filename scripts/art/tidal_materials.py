"""Map the nautilus plates and eye pair to Minecraft's ConduitRenderer."""
from io import BytesIO

from PIL import Image

from . import square_sheets
from .texture_sheets import digest

PREFIX = "assets/minecraft/textures/entity/conduit/"
BASE, CHIPS, CAGE, CLOSED, OPEN = (PREFIX + n + ".png" for n in (
    "base", "break_particle", "cage", "closed_eye", "open_eye"))
SOURCES = {
    BASE: ((32, 16), "437ab3a3921b47c717233817afb6d09ba5e7a1050fdcc0133c29363015e909e6"),
    CHIPS: ((16, 16), "63c97527a4d9539d180593eeb90ea82ef8fee46e409e09d18c2d3f4d2bf8a8f3"),
    CAGE: ((32, 16), "6d5ce74bd1de832150a55db4c76916996b6880a73c3354661bbfbe33f8ae9b5f"),
    CLOSED: ((16, 16), "02d164276308001c85fb137a29b5d1d7e74f848bc2ac03a6b803f0597dabb25c"),
    OPEN: ((16, 16), "ac7202ae34958f1e2d6e22ff91705e49d85f2adbbbd9f93028abd818aaf75842"),
}
NAMES = {BASE: "base", CHIPS: "base", CAGE: "cage", CLOSED: "closed_eye", OPEN: "open_eye"}
_SIDES = {BASE: 6, CHIPS: 6, CAGE: 8, CLOSED: 8, OPEN: 8}
METHOD = "fitted tidal"


def load(folder):
    return square_sheets.load(folder, NAMES)


def verify(entries):
    square_sheets.verify(entries, METHOD, SOURCES, NAMES, _SIDES)


def _register(master, source, key, size):
    k = size // 16
    output = source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST)
    n = _SIDES[key]
    face = master.resize((n*k, n*k), Image.Resampling.LANCZOS)
    if key == CHIPS:
        # The particle's four squares are the middle two columns of the base UV.
        offsets = ((2, 2), (8, 2), (2, 8), (8, 8))
    elif key in (BASE, CAGE):
        offsets = ((n, 0), (2*n, 0), (0, n), (n, n), (2*n, n), (3*n, n))
    else:
        offsets = ((0, 0),)
    for x, y in offsets:
        mask = output.getchannel("A").crop((x*k, y*k, (x+n)*k, (y+n)*k))
        output.paste(face, (x*k, y*k), mask)
    return output


def render(work, key, row, data, meta, tiers=(16, 32, 64)):
    dims, sha = SOURCES[key]
    if (row["SHA-256"] != sha or digest(data) != sha or row["Animated"] != "False"
            or meta is not None or (int(row["Width"]), int(row["Height"])) != dims):
        raise ValueError(f"Changed conduit geometry or cutout for {key}")
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        source = im.convert("RGBA")
    return square_sheets.render(work, _SIDES[key], tiers,
                                lambda master, n: _register(master, source, key, n))
