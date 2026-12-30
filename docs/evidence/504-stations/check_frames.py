"""Compare McBotty station screenshots with both real providers, offline."""
import json
from io import BytesIO
from pathlib import Path
import sys
from zipfile import ZipFile

import numpy as np
from PIL import Image

# Logical coordinates of the unobstructed inner squares at 2560 x 1440.
# Avoid the lower quarter on panels with a level meter.
VIEWS = {
    "belt": ("drawer", 83, 183), "reserve": ("drawer", 83, 183),
    "overflow": ("drawer", 83, 183), "table": ("table", 83, 183),
    "grid": ("grid", 83, 177), "tooling": ("tooling", 83, 183),
    "coord": ("coordinator", 83, 183), "ports": ("ports", 83, 183),
    "sides": ("ports", 83, 183), "water": ("ports", 83, 183),
    "channels": ("ports", 83, 180), "kiln": ("ports", 101, 198),
    "worker": ("watch", 85, 178),
}
BEFORE = {"belt": "first", "table": "table5", "reserve": "reserve5", "overflow": "overflow5",
          "ports": "base5ports", "coord": "base5coord", "tooling": "base5tooling", "grid": "base5grid"}


def sample(frame, directory, archives, key, x, y, side=60, meter=False):
    meta = json.loads((directory/f"{frame}.json").read_text())
    win = meta["window"]
    w, h = win["width"], win["height"]
    gw, gh = win["gui_width"], win["gui_height"]
    assert (w, h) == (2560, 1440)
    # GUI width is rounded up for layout. Pixel positions use the actual
    # scale factor, including the fractional last unit at 2560 / 6.
    factor = win["gui_scale"]
    assert (gw, gh) == (np.ceil(w/factor), np.ceil(h/factor))
    dx = (np.arange(w)+0.5)/factor-x
    dy = (np.arange(h)+0.5)/factor-y
    xx = np.where((dx >= 0) & (dx < side))[0]
    yy = np.where((dy >= 0) & (dy < side*(0.72 if meter else 1)))[0]
    box = (int(xx[0]), int(yy[0]), int(xx[-1]+1), int(yy[-1]+1))
    with Image.open(directory/f"{frame}.png") as screen:
        assert screen.size == (w, h)
        seen = np.asarray(screen.crop(box).convert("RGB"), dtype=np.int16)
    scores, retained, channels = compare(archives, key, seen, dx[xx]/side, dy[yy]/side)
    return dict(class_name=meta["screen"]["class"].split(".")[-1], scale=win["gui_scale"],
                plate=key, box=box, different_channels=channels,
                original=scores[0], candidate=scores[1], overall=retained)


def compare(archives, key, seen, x_samples, y_samples):
    predictions = []
    safe = np.ones(seen.shape[:2], dtype=bool)
    for archive in archives:
        tex = archive.read(f"assets/coppermine/textures/gui/station/{key}.png")
        with Image.open(BytesIO(tex)) as image:
            table = np.asarray(image.convert("RGB"), dtype=np.int16)
        # The GPU can round exact texel boundaries to either side.
        x = x_samples*table.shape[1]
        y = y_samples*table.shape[0]
        safe &= (np.abs(y-np.rint(y))[:, None] > 1e-6) & (np.abs(x-np.rint(x)) > 1e-6)
        u = np.floor(x).astype(int)
        v = np.floor(y).astype(int)
        expected = table[v[:, None], u]
        predictions.append(expected)
    # Use only RGB channels that actually distinguish the two providers.
    # The Project Table's level meter hides the changed rows entirely.
    change = (np.abs(predictions[0]-predictions[1]) >= 16) & safe[:, :, None]
    scores = [round(float(np.mean(np.abs(pred-seen)[change] < 8)), 4)
              if change.any() else None for pred in predictions]
    retained = [round(float(np.mean(np.abs(pred-seen) < 8)), 4) for pred in predictions]
    return scores, retained, int(change.sum())


def check_sheet(jar, overlays):
    """Re-check the public scale 5 crops without access to the private QA run."""
    root = Path(__file__).parent
    sheet = Image.open(root/"portraits.png").convert("RGB")
    assert sheet.size == (1408, 1164)
    frames = json.loads((root/"frames.json").read_text())
    xy = (np.arange(300)+0.5)/300
    with ZipFile(jar) as game, ZipFile(overlays/"CC-Station-64x.zip") as overlay:
        for index, name in enumerate(("belt", "coord", "grid", "tooling", "water", "worker")):
            for i, phase in enumerate(("undo5", "trial5")):
                x = 26 + 352*(2*(index%2)+i)
                y = 30 + 388*(index//2)
                seen = np.asarray(sheet.crop((x, y, x+300, y+300)), dtype=np.int16)
                scores, overall, count = compare([game, overlay], VIEWS[name][0], seen, xy, xy)
                rec = frames[phase+name]
                assert scores[i] > 0.85 and scores[1-i] < 0.10, (phase, name, scores)
                assert abs(scores[i]-rec[("original", "candidate")[i]]) < 0.002
                print(phase+name, scores[i])
    scales = Image.open(root/"scales.png").convert("RGB")
    assert scales.size == (1056, 1548)
    rows = [(32, 4, "belt", 240), (64, 5, "belt", 300),
            (16, 6, "belt", 216), (16, 6, "map", 276)]
    for row, (tier, scale, name, width) in enumerate(rows):
        with ZipFile(jar) as game, ZipFile(overlays/f"CC-Station-{tier}x.zip") as overlay:
            xy = (np.arange(width)+0.5)/width
            for col, phase in enumerate(("base", "trial", "undo")):
                label = "first" if scale == 5 and col == 0 else f"{phase}{scale}{name}"
                x = 6 + 352*col + (340-width)//2
                y = 10 + 387*row + (340-width)//2
                seen = np.asarray(scales.crop((x, y, x+width, y+width)), dtype=np.int16)
                rec = frames[label]
                scores, _, _ = compare([game, overlay], rec["plate"], seen, xy, xy)
                i = int(phase == "trial")
                assert scores[i] > 0.85 and scores[1-i] < 0.10, (label, scores)
                assert abs(scores[i]-rec[("original", "candidate")[i]]) < 0.002
                print(label, scores[i])


def verify(directory, jar, overlays):
    result = {}
    layouts = {5: VIEWS, 4: {"belt": ("drawer", 147, 219)},
               6: {"belt": ("drawer", 52, 171, 36), "map": ("ports", 75, 161, 46)}}
    for n, scale in ((64, 5), (32, 4), (16, 6)):
        with ZipFile(jar) as game, ZipFile(overlays/f"CC-Station-{n}x.zip") as pack:
            views = layouts[scale]
            for name, coords in views.items():
                base = BEFORE.get(name) if scale == 5 else f"base{scale}{name}"
                for label in (base, f"trial{scale}{name}", f"undo{scale}{name}"):
                    if not label:
                        continue
                    r = sample(label, directory, [game, pack], *coords, meter=name in ("table", "sides"))
                    assert r["scale"] == scale
                    a, b = r["original"], r["candidate"]
                    correct, other = (b, a) if label.startswith("trial") else (a, b)
                    assert max(r["overall"]) > 0.85, (label, r)
                    if name == "table":
                        assert r["different_channels"] == 0
                    else:
                        assert correct > 0.85 and other < 0.10, (label, r)
                    result[label] = r
    return result


if __name__ == "__main__":
    if sys.argv[1] == "--sheet":
        check_sheet(*map(Path, sys.argv[2:]))
    else:
        print(json.dumps(verify(*map(Path, sys.argv[1:])), indent=2))
