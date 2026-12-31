"""#900. Fit one stone lip to the actual end of each Create 6.0.10 gear tooth."""
from hashlib import sha256
from io import BytesIO

import numpy as np
from PIL import Image

NAME = "create:block/millstone"
MASTER = "12a5e38ed9476651cbddf6ae2ca806b8216c3d7442aa87c8305cae1c0618365d"
PROVIDER = "ffe5d934c4749f628a22dd8e3f57ac705a02a250dd5b48388eabf16cc4a194a3"
MODELS = {
    NAME + "/block": "3f89721be47d1c11825074b8a36baf80acc1bf7737b3bf55e1978370558a411c",
    NAME + "/inner": "bda2da531800443cdaa976e61a13984f6dd8c80df193f837b8d7bc366e97753c",
    NAME + "/item": "dbf604f0504bb1f426c3d95c435f5469d966e216cfef198dc5f31506a3973c4a",
}
# Clean ordinary PNG, owner-approved PNG, adjustments for the lip, sides and foot.
EDITIONS = {
    16: ("0daf337cfccafbec0104295b96e1dba89e8d846c52c5d4533ef2c778c0351ff6",
         "dfe8e7f319b05238bc360ef753d7cf4a04043601a64398911809d1fb2b31df28", (39, -13, -23)),
    32: ("92f89451e7459f306270340684929cf594eb55f8bd595bfed183479ea8e08c19",
         "5fb3817aa713733a3b53bde43b293f349cd40277097bdc88d7baa16b0e89994b", (57, -27, -36)),
    64: ("4e2bd22a2dacdab1abc994c9025c5032ee4f79b866fc99d3343d0900ff778446",
         "1462f52758685bb89324a41dd7192ee13e872de8381b1e670e53d818abcb372d", (66, -39, -51)),
}


def selected(record, path, sources, size):
    """New paintings, other styles and 128× keep their ordinary editions."""
    if record.get("style") != "copper-canvas" or size not in EDITIONS:
        return None
    master = path.read_bytes()
    actual = sha256(master).hexdigest()
    if MASTER not in (actual, record.get("sha256")):
        return None
    if (actual != MASTER or record.get("sha256") != MASTER or record.get("resource") != NAME
            or record.get("kind") != "guided" or not record.get("alpha") or record.get("wrap")):
        raise ValueError("Changed millstone master or record")
    if sha256(sources.read(NAME) or b"").hexdigest() != PROVIDER or sources.read(NAME, ".mcmeta") is not None:
        raise ValueError("Changed millstone provider or metadata")
    for name, expected in MODELS.items():
        key = sources.entry(name, "models", ".json")
        if key not in sources.index or sha256(sources.raw(key)).hexdigest() != expected:
            raise ValueError(f"Changed millstone model {name}")
    return master


def single_rim(atlas, image, size):
    # Sample flecks inside this same painted cap, away from the false bevel.
    n = size // 16
    face = atlas.crop((362, 443, 387, 510)).resize((3*n, 6*n), Image.Resampling.LANCZOS)
    stone = (np.asarray(face, float) - 146) * 1.35 + 146
    top, side, foot = EDITIONS[size][2]
    stone[0] += [top+3, top, top-5]
    stone[-1] += foot
    stone[1:-1, [0, -1]] += side
    result = image.copy()
    # Half-open UV [9,10,10.5,13] on the native 32px sheet. Keep both adjoining strips.
    result.paste(Image.fromarray(np.rint(stone).clip(0, 255).astype("uint8")), (18*n, 20*n))
    result.putalpha(image.getchannel("A"))
    return result


def finish(master, stock, size):
    before, after, _ = EDITIONS[size]
    if sha256(stock).hexdigest() != before:
        raise ValueError("Unexpected millstone base edition")
    with Image.open(BytesIO(master)) as atlas, Image.open(BytesIO(stock)) as image:
        result = single_rim(atlas.convert("RGB"), image, size)
    stream = BytesIO()
    result.save(stream, "PNG")
    data = stream.getvalue()
    if sha256(data).hexdigest() != after:
        raise ValueError("Unreviewed millstone result")
    return data
