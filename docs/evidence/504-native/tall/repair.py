"""Test 0033 only. Rebuild four static 64x128 UVs without changing the animation importer."""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import numpy as np
from PIL import Image
from art import canvas_guides as guides
import canvas_patch

BASE = "assets/minecraft/textures/entity/"
PROVIDERS = {
    "witch": "d42d8dd0f1dbafcce3535304180b0f6d22c6277cb551cf190aaa54e18ef5282a",
    "strider/strider": "7d7e1dfe5c52bddcd007ee85007cb06275fd07fb84ecb6d8e624fd9b10eeec72",
    "strider/strider_cold": "e852521de141a9134186757a8406bd5f3e4c47ba7cac99af85bd13c3fe54b0cb",
    "strider/strider_saddle": "f91e96254173c1bbf055479207d9406d96e47f8da9fe67ca5fc4813bc522daf4",
}
MASTER = "e9bed9b30c772a5a3f4e01d48162e9ccc0c5acac3314500da2b96e830fe33299"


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


def build(client, art, packs, output):
    master = (art / "masters/minecraft/entity/witch.png").read_bytes()
    pins = json.loads((Path(__file__).parent/"inputs.json").read_bytes())
    summary = {}
    with ZipFile(client) as game:
        for n in (16,32,64):
            folder = output/str(n)
            folder.mkdir(parents=True)
            archive = packs/f"Copper-and-Canvas-{n}x-0033.zip"
            dest = output/f"CC-Tall-UV-{n}x.zip"
            entries = {}
            with ZipFile(archive) as original:
                (folder/"pack.mcmeta").write_bytes(original.read("pack.mcmeta"))
                for key in PROVIDERS:
                    path = BASE+key+".png"
                    require(all(path+".mcmeta" not in z.namelist() for z in (game, original)), "Unexpected metadata")
                    packed = original.read(path)
                    require(digest(packed) == pins[str(n)][key], "Unexpected 0033 artwork")
                    target = folder/path
                    target.parent.mkdir(parents=True,exist_ok=True)
                    image = restore(key, game.read(path), packed, master, n//16)
                    if key == "strider/strider_cold":
                        warm = BASE+"strider/strider.png"
                        image = winter(Image.open(folder/warm).convert("RGBA"), game.read(warm), game.read(path))
                    image.save(target)
                    entries[path] = digest(target.read_bytes())
            canvas_patch.build(archive, folder, dest, list(entries), overlay=True)
            with ZipFile(dest) as trial:
                require(set(trial.namelist()) == set(entries) | {"pack.mcmeta"}, "Unexpected files")
                for path in entries:
                    png = trial.read(path)
                    require(digest(png) == entries[path], "Different packaged pixels")
                    img = Image.open(BytesIO(png))
                    ref = Image.open(BytesIO(game.read(path))).convert("RGBA")
                    mask = ref.getchannel("A").resize(img.size, Image.Resampling.NEAREST)
                    require(img.size == (4*n,8*n) and img.getchannel("A").tobytes() == mask.tobytes(), "UV mismatch")
            summary[n] = dict(pngs=entries, overlay=digest(dest.read_bytes()))
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    build(*map(Path,sys.argv[1:]))
