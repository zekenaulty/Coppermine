"""#579. Offline top-face edge measurements. Reads only the 20 named static surfaces."""
import argparse
import csv
import hashlib
import io
import itertools
import json
import sys
from pathlib import Path
from zipfile import ZipFile

import numpy as np
import PIL
from PIL import Image

ROOT = Path(__file__).resolve().parent
SIZES = (64, 32, 16)
ARCHIVES = {
    "16": "e02402620766486a783b7395e44717f00bfdbc7a06599f20d619d73eec3a357a",
    "32": "94695ae69cbdd85f274c89ab03da73873232a3d081996e1f1170823e4308a442",
    "64": "5cd2b4fd093053594fda95f0e73ed3a4fa87ae35e461c33f593e376a0282f927"
}
ANGLES = (0, 90, 180, 270)
COLORS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black"
NAMES = sorted(["dirt", "rooted_dirt", "sand", "red_sand"] + [x+"_concrete_powder" for x in COLORS.split()])
ALL = {"minecraft:block/"+n for n in NAMES}
PREFIX = "assets/minecraft/"
TEXTURES = {PREFIX+"textures/block/"+n+".png" for n in NAMES}
LOOKUPS = (TEXTURES | {p+".mcmeta" for p in TEXTURES}
           | {PREFIX+"blockstates/"+n+".json" for n in NAMES}
           | {PREFIX+"models/block/"+n+".json" for n in NAMES + ["cube_all", "cube", "block"]})
PINS = {
    "client": "499f6897d1837516680f3114072d8106e11c9adcd933fe5cf051b551089b0c99",
    "mods": "b27c7dd6088f975b8c14e1b7a255e2d81cf2b47d0b90754642e87576de185668",
    "assets": "c2ed02345355fe6e81e608c72a12d7b2fba9bb6e2139efd820eb8c608724d3ce",
    "tiling": "ba032f13e849903df02d481387a9ef3c542918cde42e950d62e45857d5ba927a",
    "expectations": "1e9e91105ff358afacad0da97d9780552e5291364e47f4e59ed47783b783fec1",
    "axes": "856569964551e04bac1e6227638dc77f66fa3dfa9aee44cbe47388a161b005c5",
    "inventory": "1efe91347dd54fcd64444a85351879d2edaefcfb1ff093f153404231cb38e69f",
}


def need(ok, reason):
    if not ok:
        raise ValueError(reason)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def referenced(names):
    return {path for path in names if path in LOOKUPS or path.partition("/assets/")[2]
            and "assets/" + path.partition("/assets/")[2] in LOOKUPS}


def inputs(opts):
    lock = opts.producer / "coppermine/mods.lock.json"
    tiling = ROOT.parents[3] / "scripts/art/tiling.py"
    axes, inventory = [opts.controls / (t+".csv") for t in ("axes", "inventory")]
    for label, path in dict(client=opts.client, mods=lock, tiling=tiling, expectations=opts.expectations,
                            axes=axes, inventory=inventory).items():
        need(digest(path) == PINS[label], "wrong "+label)
    resources = opts.producer / "coppermine/src/main/resources"
    files = sorted(p for p in (resources/"assets").rglob("*") if p.is_file())
    manifest = "".join(f"{digest(p)}  {p.relative_to(resources).as_posix()}\n" for p in files)
    need(len(files) == 1605 and sha(manifest.encode()) == PINS["assets"], "wrong local assets")
    need(not any((resources/p).exists() for p in LOOKUPS), "local override")
    mods = json.loads(lock.read_bytes())["mods"]
    need(len(mods) == 22 and {r["filename"] for r in mods} == {p.name for p in opts.mods.glob("*.jar")},
         "unexpected mod set")
    for row in mods:
        path = opts.mods / row["filename"]
        need(digest(path) == row["sha256"], "mod mismatch "+path.name)
        with ZipFile(path) as z:
            need(not referenced(z.namelist()), "mod override "+path.name)
    # Import only this checkout's measured implementation, never code from the supplied pack or producer.
    sys.path.insert(0, str(tiling.parents[1]))
    try:
        from art import tiling as tool
    finally:
        sys.path.pop(0)
    need(Path(tool.__file__).resolve() == tiling, "unexpected tiling module")

    def table(path):
        with path.open(encoding="utf-8", newline="") as f:
            return [r for r in csv.DictReader(f) if r["texture"] in ALL]
    exp, ctl, inv = table(opts.expectations), table(axes), table(inventory)
    for rows in (exp, inv):
        need(len(rows) == 20 and {r["texture"] for r in rows} == ALL, "ID coverage")
    need(all(r["x"] == r["y"] == "continuous" for r in exp), "classification")
    need(all(r["packed"] == r["source"] == "opaque" and r["cohort"] == "yes" for r in inv), "opacity")
    need(len({(r["texture"], r["axis"]) for r in ctl}) == len(ctl) == 40, "axis coverage")
    return tool, {(r["texture"], r["axis"]): r for r in ctl}, {r["texture"]: r for r in inv}


def check_state(name, state, model):
    tag = "minecraft:block/"+name
    choices = [{"model":tag}] + [{"model":tag, "y":a} for a in ANGLES[1:]]
    need(state == {"variants":{"":choices}}, "unrecognized variants / rotation / weight / UV lock "+name)
    need(model == {"parent":"minecraft:block/cube_all", "textures":{"all":tag}}, "unexpected model "+name)


def geometry(z):
    def read(part):
        return json.loads(z.read(PREFIX+part+".json"))
    for n in NAMES:
        check_state(n, read("blockstates/"+n), read("models/block/"+n))
    base, cube, root = [read("models/block/"+n) for n in ("cube_all", "cube", "block")]
    need(base["parent"] == "block/cube" and base["textures"]["up"] == "#all", "parent or alias")
    need(cube["parent"] == "block/block" and set(root) == {"gui_light", "display"}, "cube root")
    face, = cube["elements"]
    need(set(face) == {"from", "to", "faces"} and face["from"] == [0]*3 and face["to"] == [16]*3
         and face["faces"]["up"] == {"texture":"#up","cullface":"up"}, "top must be the full default UV")


def check_pack(z, size):
    names = z.namelist()
    need(len(names) == len(set(names)) == (3948 if size == 16 else 4511), "unexpected or duplicate entries")
    need(referenced(names) == TEXTURES, "missing texture, metadata, model or state override")
    need(json.loads(z.read("pack.mcmeta")) == {"pack":{"pack_format":34,
         "description":f"Copper & Canvas test 0030 ({size}x)"}}, "wrong edition, filter or overlay")


def grid_baseline(rgb, axis, tool):
    lines = np.moveaxis(rgb, axis, 0)
    steps = np.sqrt(np.mean((np.roll(lines, -1, axis=0)-lines)**2, axis=(1, 2)))
    grid = tool.texel_grid(steps)
    return max(tool.STEP_FLOOR, float(np.median(steps[grid-1:-1:grid])))


def borders(data, axis, degrees):
    # Read-only coordinate views. Axis 0 goes from north to south, axis 1 west to east.
    need(degrees in ANGLES and axis in (0, 1), "unsupported orientation")
    view = np.rot90(data, -(degrees//90))
    return (view[0], view[-1]) if axis == 0 else (view[:, 0], view[:, -1])


def measure(rgb, tool):
    typical = [grid_baseline(rgb, k, tool) for k in (0,1)]
    pairs = {}
    for axis, a, b in itertools.product((0,1), ANGLES, ANGLES):
        first, second = borders(rgb, axis, a)[1], borders(rgb, axis, b)[0]
        denominator = max(typical[axis ^ ((r//90)%2)] for r in (a,b))
        rms = float(np.sqrt(np.mean((first-second)**2)))
        pairs[axis,a,b] = round(rms/denominator, 3)
    return pairs


def tile(z, name, size, tool, inventory, axes):
    path = PREFIX+"textures/block/"+name+".png"
    need(z.getinfo(path).file_size < 131072, "oversized PNG")
    data = z.read(path)
    tag = "minecraft:block/"+name
    with Image.open(io.BytesIO(data)) as image:
        n = size or 16
        need(image.format == "PNG" and image.size == (n,n) and image.n_frames == 1, "wrong static tile "+name)
        rgba = image.convert("RGBA")
        need(rgba.getchannel("A").getextrema() == (255,255), "alpha "+name)
        baseline = tool.seam_report(image)["axes"]
        values = measure(np.asarray(rgba, dtype=np.float64)[:, :, :3], tool)
        pixels = sha(rgba.tobytes())
    for k, angle in itertools.product((0,1), ANGLES):
        key = "yx"[k ^ ((angle//90)%2)]
        ratio = values[k,angle,angle]
        need(ratio == baseline[key]["seam"]["ratio"], "straight control "+name)
        if size in (0,64):
            source_key = "join" if size else "source_join"
            need(ratio == float(axes[tag,key][source_key]), "Test 28 straight control "+name)
    if size == 64:
        need(pixels == inventory[tag]["rgba_sha256"], "Test 28 pixel mismatch "+name)
    if not size:
        need(sha(data) == inventory[tag]["provider_sha256"], "provider mismatch "+name)
    return values, {"edition":size or "vanilla", "texture":tag, "png_sha256":sha(data), "rgba_sha256":pixels}


def ranked_rows(size, name, current, control):
    need(current.keys() == control.keys() and len(current) == 32, "missing pair")
    for key, ratio in current.items():
        k, a, b = key
        base = control[key]
        # Integer thresholds: units of 1/100000 avoid floating ambiguity at exactly 1.35 x.
        limit = max(160000, round(base*1000)*135)
        numerator = round(ratio*1000)*100
        yield dict(size=size, texture="minecraft:block/"+name, direction=("N-S", "W-E")[k],
                   first_y=a, second_y=b, pair="straight" if a == b else "mixed",
                   join=ratio, vanilla=base, limit=limit/100000, score=round(numerator/limit,6),
                   flag=int(numerator > limit))


def run(opts):
    tool, ctl, inv = inputs(opts)
    baseline, rows, members, packs = {}, [], [], {}
    with ZipFile(opts.client) as z:
        geometry(z)
        for n in NAMES:
            baseline[n], item = tile(z, n, 0, tool, inv, ctl)
            members.append(item)
    for size in SIZES:
        path = getattr(opts, "pack"+str(size))
        packs[str(size)] = digest(path)
        need(packs[str(size)] == ARCHIVES[str(size)], "wrong Test 30 archive")
        with ZipFile(path) as z:
            check_pack(z, size)
            for n in NAMES:
                current, item = tile(z, n, size, tool, inv, ctl)
                rows.extend(ranked_rows(size, n, current, baseline[n]))
                members.append(item)
    rows.sort(key=lambda r:(-r["size"], -r["score"], r["texture"], r["direction"], r["first_y"], r["second_y"]))
    rollup = []
    for size, tag in itertools.product(SIZES, sorted(ALL)):
        group = [r for r in rows if r["size"] == size and r["texture"] == tag]
        mixed = [r for r in group if r["pair"] == "mixed"]
        same = [r for r in group if r["pair"] == "straight"]
        need(len(mixed) == 24 and len(same) == 8, "pair count")
        best = mixed[0]
        rollup.append(dict(size=size, texture=tag, mixed_flags=sum(r["flag"] for r in mixed),
                           straight_flags=sum(r["flag"] for r in same), peak_score=best["score"],
                           direction=best["direction"], first_y=best["first_y"], second_y=best["second_y"],
                           join=best["join"], vanilla=best["vanilla"], max_straight=max(r["join"] for r in same)))
    rollup.sort(key=lambda r:(-r["size"],-r["peak_score"],r["texture"]))
    need(len(rows)==1920 and len(members)==80 and len(rollup)==60, "report length")
    files = {}
    for label, data in [("ranked.csv",rows), ("rollup.csv",rollup), ("members.csv",members)]:
        text = io.StringIO()
        csv_out = csv.DictWriter(text, fieldnames=list(data[0]), lineterminator="\n")
        csv_out.writeheader()
        csv_out.writerows(data)
        files[label] = text.getvalue().encode()
    if opts.compare:
        for label, content in files.items():
            need((opts.compare/label).read_bytes() == content, "comparison mismatch "+label)
    summary = dict(inputs=PINS, packs=packs, script=digest(Path(__file__)), python=sys.version.split()[0],
                   pillow=PIL.__version__, numpy=np.__version__, mixed=1440, straight=480,
                   hashes={label:sha(data) for label,data in files.items()})
    for s in SIZES:
        subset = [row for row in rollup if row["size"] == s]
        summary[str(s)] = dict(mixed_flags=sum(r["mixed_flags"] for r in subset),
                               mixed_ids=sum(r["mixed_flags"]>0 for r in subset),
                               straight_flags=sum(r["straight_flags"] for r in subset),
                               straight_ids=sum(r["straight_flags"]>0 for r in subset))
    opts.out.mkdir(mode=0o700)
    for label, data in files.items():
        (opts.out/label).write_bytes(data)
    (opts.out/"summary.json").write_text(json.dumps(summary,indent=2,sort_keys=True)+"\n")
    print("1920 rows (1440 mixed, 480 straight), 80 verified inputs, 640 straight calibration checks")
    for s in SIZES:
        print(s, summary[str(s)])
    if opts.compare:
        print("Exact comparison of ranked.csv, rollup.csv and members.csv passed.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--expectations", type=Path, default=ROOT.parent / "expectations.csv")
    for field in ("client", "producer", "mods", "controls", "pack16", "pack32", "pack64", "out"):
        parser.add_argument("--"+field, type=Path, required=True)
    parser.add_argument("--compare", type=Path)
    run(parser.parse_args())
