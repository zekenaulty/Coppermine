"""Pinned Copper & Canvas paintings only. Rebuild four static 64x128 UVs without changing the animation importer."""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path

import numpy as np
from PIL import Image
from art import canvas_guides as guides


PREFIX = "minecraft:entity/"
PROVIDERS = {
    "witch": "d42d8dd0f1dbafcce3535304180b0f6d22c6277cb551cf190aaa54e18ef5282a",
    "strider/strider": "7d7e1dfe5c52bddcd007ee85007cb06275fd07fb84ecb6d8e624fd9b10eeec72",
    "strider/strider_cold": "e852521de141a9134186757a8406bd5f3e4c47ba7cac99af85bd13c3fe54b0cb",
    "strider/strider_saddle": "f91e96254173c1bbf055479207d9406d96e47f8da9fe67ca5fc4813bc522daf4",
}
MASTER = "e9bed9b30c772a5a3f4e01d48162e9ccc0c5acac3314500da2b96e830fe33299"


WARM = "strider/strider"
COLD = "strider/strider_cold"
MASTERS = {
    "witch": MASTER,
    WARM: "8e137e2441ab3ad59a93050f16b9fd6c56b45dbc360d786a724240bf71c3f6d1",
    "strider/strider_saddle": "2d3d5c8729d63d42c8392524a82fc9c1aba2623562e28c150860e4fcbde7637a",
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(data):
    return sha256(data).hexdigest()


def witch(master, alpha, dimensions):
    # Face-sheet painting retained the full atlas squeezed to a square. Its
    # alpha was subsequently set using only the upper half. Read RGB first.
    require(digest(master) == MASTER, "Unexpected face sheet")
    paint = Image.open(BytesIO(master)).convert("RGB")
    paint.putalpha(alpha.resize(paint.size, Image.Resampling.NEAREST))
    paint = guides.despill(paint)
    require(not guides.spill_mask(np.asarray(paint)).any(), "Unfilled guide")
    return paint.convert("RGBa").resize(dimensions, Image.Resampling.LANCZOS).convert("RGBA")


def strider(square, alpha, scale):
    # Traced paintings instead cover only the first square. Keep it intact,
    # including the saddle. The cold dye needs the completed grid below.
    out = Image.new("RGBA", (64 * scale, 128 * scale))
    out.paste(square, (0, 0))
    if not alpha.crop((0,64,64,128)).getbbox():
        return out
    # Both legs have the same local UVs, including the extra row below the foot.
    require(alpha.crop((0,32,16,53)).tobytes() == alpha.crop((0,55,16,76)).tobytes(), "Different leg layout")
    out.paste(square.crop((0,41*scale,16*scale,53*scale)), (0,64*scale))
    # The two missing tufts are shorter than the painted middle tufts.
    # Project each occupied row separately. Never sample a transparent gap.
    for y, source_y in zip((68,69,70,73,74,75), (50,51,52,55,56,57)):
        def span(row):
            return alpha.crop((32,row,48,row+1)).getbbox()
        a, b = span(source_y), span(y)
        require(a and b, "Missing tuft")
        src = ((32+a[0])*scale, source_y*scale, (32+a[2])*scale, (source_y+1)*scale)
        row = square.crop(src)
        require(row.getchannel("A").getextrema()[0] == 255, "Unpainted tuft")
        piece = row.resize(((b[2]-b[0])*scale, scale), Image.Resampling.LANCZOS)
        out.paste(piece, ((32+b[0])*scale, y*scale))
    return out


def restore(key, provider, packed, master, scale):
    require(digest(provider) == PROVIDERS[key], "Provider changed")
    source = Image.open(BytesIO(provider)).convert("RGBA")
    square = Image.open(BytesIO(packed)).convert("RGBA")
    require(source.size == (64,128) and square.size == (64*scale,)*2, "Layout changed")
    alpha = source.getchannel("A")
    old = alpha.crop((0,0,64,64)).resize(square.size, Image.Resampling.NEAREST)
    require(old.tobytes() == square.getchannel("A").tobytes(), "Recheck the original crop")
    dimensions = (64*scale,128*scale)
    out = witch(master, alpha, dimensions) if key == "witch" else strider(square, alpha, scale)
    need = alpha.resize(dimensions, Image.Resampling.NEAREST)
    require(np.all((np.asarray(need)==0) | (np.asarray(out.getchannel("A"))>0)), "Missing paint")
    out.putalpha(need)
    out.paste((0,0,0,0), mask=need.point(lambda a: 255 if a == 0 else 0))
    require(not guides.spill_mask(np.asarray(out)).any(), "Guide color")
    return out


def winter(warm, base, target):
    # Reuse the production recolour only after both the brushwork and the dye
    # mask occupy the same full-height coordinates. Keep undyed areas exact.
    ref, goal = [Image.open(BytesIO(data)).convert("RGBA") for data in (base, target)]
    require(ref.getchannel("A").tobytes() == goal.getchannel("A").tobytes(), "Cold mask changed")
    dye = guides.recolor(warm, ref, goal, masked=True)
    zone = guides.dyed_region(ref, goal)
    require(zone.sum() == 1655, "Different cold zone")
    mask = Image.fromarray(zone).resize(warm.size, Image.Resampling.NEAREST)
    out = Image.composite(dye, warm.convert("RGB"), mask)
    out.putalpha(warm.getchannel("A"))
    diff = np.any(np.asarray(out) != np.asarray(warm), axis=-1)
    require(np.array_equal(diff, np.asarray(mask)), "Cold dye changed unrelated pixels or missed a texel")
    require(not guides.spill_mask(np.asarray(out)).any(), "Guide color")
    return out


PLAN = Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas/plans/model-sheet-repairs.json"
_raw = PLAN.read_bytes()
require(digest(_raw) == "3327828efb3c2db71c360c7054a99562f65b8f7c4ceb68bd30ed1bcf9781b1b6", "Unexpected model repair plan")
PINS = json.loads(_raw)


def finish(key, size, provider, packed, master, warm=None):
    require(key in PROVIDERS and str(size) in PINS, "Unexpected model role or edition")
    pins = PINS[str(size)][key]
    require(digest(packed) == pins["before"], "Unexpected square sheet")
    image = restore(key, provider, packed, master, size // 16)
    if key == COLD:
        require(warm is not None, "Missing completed warm grid")
        image = winter(*warm, provider)
    require(image.size == (4 * size, 8 * size), "Wrong UV dimensions")
    alpha = Image.open(BytesIO(provider)).convert("RGBA").getchannel("A")
    require(image.getchannel("A").tobytes() == alpha.resize(image.size, Image.Resampling.NEAREST).tobytes(),
            "Incorrect model coverage")
    stream = BytesIO()
    image.save(stream, "PNG")
    data = stream.getvalue()
    require(digest(data) == pins["after"], "Unreviewed model output")
    return data


def selected(library, sources, size, only):
    """Cold and warm must be built together even on a cold-only request."""
    if str(size) not in PINS:
        return {}
    chosen = {}
    for key, pin in MASTERS.items():
        name = PREFIX + key
        if only and name not in only and not (key == WARM and PREFIX + COLD in only):
            continue
        path = library.master_path(name)
        if not path.with_suffix(".json").is_file():
            continue
        record = json.loads(path.with_suffix(".json").read_bytes())
        if record.get("style") != "copper-canvas":
            continue
        master = path.read_bytes()
        require(record.get("kind") == "guided" and record.get("resource") == name
                and record.get("sha256") == pin == digest(master), "Unexpected model master or role")
        chosen[key] = master
        if key == WARM:
            mapping = json.loads((library.root / "recolored.json").read_bytes())
            require(mapping.get(PREFIX + COLD) == name and not library.master_path(PREFIX + COLD).exists(),
                    "Unexpected cold variant")
            chosen[COLD] = master
    for key in chosen:
        name = PREFIX + key
        require(sources.read(name, ".mcmeta") is None, "Unexpected model metadata")
        provider = sources.read(name)
        require(provider and digest(provider) == PROVIDERS[key], "Model provider changed")
    return chosen


def complete(chosen, out, sources, size, written):
    result = {}
    warm = None
    for key, master in chosen.items():
        name = PREFIX + key
        path = out / sources.entry(name)
        require(name in written and not path.with_suffix(".png.mcmeta").exists(), "Missing or animated sheet")
        provider = sources.read(name)
        data = finish(key, size, provider, path.read_bytes(), master, warm)
        if key == WARM:
            warm = Image.open(BytesIO(data)).convert("RGBA"), provider
        result[name] = data
    return result
