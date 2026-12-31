"""#893. Fit the approved honey oak to four Create 6.0.10 UV islands."""
from hashlib import sha256
from io import BytesIO

import numpy as np
from PIL import Image, ImageFilter

NAME = "create:block/cogwheel"
MASTER = "883762e50117817761899802d621f83f9055564dbff06dcddb52c2e6a19b65f3"
PROVIDER = "011591a34282037145fa38a5970b5b38e1c31d6b9f8a823b4598daa7e79c5b08"
MODELS = {
    NAME: "769dc2967e9e2bcee13ef570bbb31075aeaaf409860537eeaa94741634bf1f54",
    NAME + "_shaftless": "d39ab5c07216affd2edb55923e3baf8fdbe8d73c51d23bc9682e57e72a868225",
}
# SHA-256 of the ordinary and reviewed PNGs after clear-texel cleanup.
EDITIONS = {
    16: ("2a2aca91ffbf3a1d7812ecbe93e191e93b46621a92a6eded355084aec69a6ada",
         "a1caa12f6195aef679b903c73ac06ca85c56b2b9b4d73ae76c34a37f486ad0fa"),
    32: ("1b04ff745529fee773b97539c7cc293fde51d6a3c13e1265d7aa4d4aa744ad70",
         "3704ce6fe8748a6edb75a05cada5561b4cfbba894922ec63e68ff1d3178420dc"),
    64: ("aa1f2c0ef1fa0ecf2f30f7bbf642947c85294afe5d2b33a438e3f56f8aeba05b",
         "4b56bdcd2004544fa356f9d41e8c672c735b9ba81d24e9054d2a64f30c51d7c5"),
}
# Half-open coordinates in the provider's 32px sheet, then inset distances in
# the 1024px painting. The plate edge shows between teeth. Exclude the hub.
ISLANDS = {
    "broad": ((14, 12, 32, 15), (9, 17, 9, 8)),
    "side": ((14, 16, 32, 19), (9, 17, 9, 8)),
    "tip": ((10, 16, 13, 19), (13, 25, 13, 10)),
    "plate_edge": ((0, 12, 12, 15), (9, 17, 9, 8)),
}


def selected(record, path, sources, size):
    """Other paintings and unqualified editions, including 128, stay ordinary."""
    if record.get("style") != "copper-canvas" or size not in EDITIONS:
        return None
    master = path.read_bytes()
    actual = sha256(master).hexdigest()
    if MASTER not in (record.get("sha256"), actual):
        return None
    if (record.get("sha256") != MASTER or actual != MASTER
            or record.get("kind") != "guided" or record["resource"] != NAME):
        raise ValueError("Changed reviewed small cog master or record")
    if sha256(sources.read(NAME) or b"").hexdigest() != PROVIDER or sources.read(NAME, ".mcmeta") is not None:
        raise ValueError("Changed small cog provider or metadata")
    for name, expected in MODELS.items():
        key = sources.entry(name, "models", ".json")
        if key not in sources.index or sha256(sources.raw(key)).hexdigest() != expected:
            raise ValueError(f"Changed small cog model {name}")
    return master


def _extend(pixels, low, high):
    """Stretch just the outer bands of one axis. Leave the centre at 1:1."""
    last = len(pixels) - 1
    coords = np.interp(np.arange(len(pixels)), [0, 2*low, last-2*high, last],
                       [low, 2*low, last-2*high, last-high])
    index = coords.astype(int)
    return pixels[index] + (pixels[index+1] - pixels[index]) * (coords-index)[:, None, None]


def wood(atlas, image, size):
    out = image.copy()
    for rect, (left, top, right, bottom) in ISLANDS.values():
        x, y, end_x, end_y = (n * size // 16 for n in rect)
        face = atlas.crop(tuple(n * 32 for n in rect))
        rows = _extend(np.asarray(face, dtype=float), top, bottom)
        pixels = _extend(rows.swapaxes(0, 1), left, right).swapaxes(0, 1)
        # Keep both the reduction kernel and sharpening inside this island.
        surface = Image.fromarray(pixels.round().astype("uint8"))
        tile = surface.resize((end_x-x, end_y-y), Image.Resampling.LANCZOS, reducing_gap=3.0)
        sharpen = ImageFilter.UnsharpMask(radius=0.8 if size == 16 else 1, percent=70, threshold=1)
        out.paste(tile.filter(sharpen), (x, y))
    out.putalpha(image.getchannel("A"))
    return out


def finish(master, stock, size):
    before, after = EDITIONS[size]
    if sha256(stock).hexdigest() != before:
        raise ValueError("Unexpected small cog base edition")
    with Image.open(BytesIO(master)) as atlas, Image.open(BytesIO(stock)) as image:
        result = wood(atlas.convert("RGB"), image, size)
    stream = BytesIO()
    result.save(stream, "PNG")
    data = stream.getvalue()
    if sha256(data).hexdigest() != after:
        raise ValueError("Unreviewed small cog result")
    return data
