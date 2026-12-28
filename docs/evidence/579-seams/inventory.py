"""Reproduce the seven #579 Test 28 block tables locally. See inventory.md for input pins."""

import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import io
import json
from operator import itemgetter
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile

import numpy as np
from PIL import Image

TEST28 = "f59803ec59b2669362ad728771b82bac112e4b43"
ART = "1768af80bb2ef52b5fddf30041f21e68f72f2830"
TEST8 = "30c7d89e895ae22008a9f929fb92e166f3baa417"
FIRST_FIX = "a2466ee267020128a169f1b3b9b3524db220a110"
CLIENT = "499f6897d1837516680f3114072d8106e11c9adcd933fe5cf051b551089b0c99"
BLOCKS = "f319934796818634f883e8af0272070109981167b0dd66d8dda110d92561e895"
EXPECTED = {
    "inventory.csv": "1efe91347dd54fcd64444a85351879d2edaefcfb1ff093f153404231cb38e69f",
    "axes.csv": "856569964551e04bac1e6227638dc77f66fa3dfa9aee44cbe47388a161b005c5",
    "priorities.csv": "64e2c71d1bda03687de00253fcb566f732621d3566d697d9e60e54052906a3b1",
    "historical.csv": "8e6cf83e9d531443304c24a7b3d0c26b525f99fc515bf5a98cefd08be0bf6bbd",
    "model_refs.csv": "c88fc5bb62c5d836c60c8c44e281ddc57ca57300a277e9e1fba1bed40c8f5164",
    "state_refs.csv": "6fd5431fd9fdcecfeff26d8a72e0173dd58f2a32bc1bbd5c2955837b84983384",
    "model_gaps.csv": "862f37bfae20965eb851f464d357cd6ce851467e47e7cbc05c053941eae8906c",
}
ROOT = "art-and-assets/copper-canvas"
SCOPE = r"assets/(minecraft|create|coppermine)/"
TEXTURES = re.compile(SCOPE + r"textures/(block/.+)\.png")
STATES = re.compile(SCOPE + r"blockstates/(.+)\.json")
MODELS = re.compile(SCOPE + r"models/(block/.+)\.json")


def digest(data):
    return hashlib.sha256(data).hexdigest()


def file_hash(path):
    with path.open("rb") as handle:
        return hashlib.file_digest(handle, "sha256").hexdigest()


def git(root, *args):
    return subprocess.check_output(
        ["git", "-C", root, "--no-optional-locks", *args],
        env=dict(os.environ, GIT_NO_LAZY_FETCH="1", GIT_ALLOW_PROTOCOL=""),
    )


def require(condition, reason):
    if not condition:
        raise SystemExit(reason)


def index(paths, pattern):
    return {":".join(match.groups()): path for path in paths if (match := pattern.fullmatch(path))}


def verify(args, pack):
    for root, pin in ((args.code, TEST28), (args.art, ART)):
        require(git(root, "rev-parse", "HEAD").decode().strip() == pin, f"Expected checkout {pin}")
        require(not git(root, "status", "--porcelain"), f"Expected clean checkout {pin}")
    require(file_hash(args.client) == CLIENT, "Unexpected Minecraft client digest")
    jars = {p.name: p for p in args.mods.glob("*.jar")}
    lock = json.loads((args.code / "coppermine/mods.lock.json").read_bytes())["mods"]
    require(jars.keys() == {row["filename"] for row in lock}, "Mod cache differs from Test 28 lock")
    for row in lock:
        name = row["filename"]
        require(file_hash(jars[name]) == row["sha256"], f"Unexpected digest for {name}")

    # Independent builds can differ in ZIP timestamps and unrelated assets.
    names = pack.namelist()
    require(len(names) == len(set(names)), "Duplicate ZIP member")
    require(not index(names, MODELS) and not index(names, STATES), "Unexpected model or blockstate overrides")
    entries = [name for name in sorted(names) if TEXTURES.fullmatch(name.removesuffix(".mcmeta"))]
    manifest = "".join(f"{digest(pack.read(name))}  {name}\n" for name in entries)
    require(digest(manifest.encode()) == BLOCKS, "Block PNGs or metadata differ from the reference build")
    print(f"{file_hash(args.pack)}  input ZIP\n{BLOCKS}  block manifest ({len(entries)} entries)")


def write_csv(folder, name, rows):
    with (folder / name).open("x", newline="", encoding="utf-8") as handle:
        writer = csv.DictWriter(handle, rows[0].keys(), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    result = file_hash(folder / name)
    print(f"{result}  {name} ({len(rows)} rows)")
    require(result == EXPECTED[name], f"Table mismatch for {name}, expected {EXPECTED[name]}")


def model_targets(value):
    """In document order, including every weighted variant and multipart choice."""
    if isinstance(value, list):
        for part in value:
            yield from model_targets(part)
    elif isinstance(value, dict):
        if isinstance(value.get("model"), str):
            yield value
        else:
            for part in value.values():
                yield from model_targets(part)


def qualified(name):
    return name if ":" in name else "minecraft:" + name


def resolve(ref, slots):
    seen = set()
    while isinstance(ref, str) and ref.startswith("#") and ref not in seen:
        seen.add(ref)
        ref = slots.get(ref[1:])
    return qualified(ref) if ref and not ref.startswith("#") else None


def references(sources, scope, out):
    """Resolve JSON declarations only. Keep face counts and expanded state references separate."""
    states = index(sources.index, STATES)
    models = index(sources.index, MODELS)
    uses = defaultdict(list)
    for block, path in sorted(states.items()):
        for i, entry in enumerate(model_targets(json.loads(sources.raw(path)))):
            uses[qualified(entry["model"])].append(dict(
                block=block, index=i, x=entry.get("x", 0), y=entry.get("y", 0), uvlock=entry.get("uvlock", False)
            ))
    counts = {t: dict(static_models=0, static_faces=0, slot_models=0, states=0,
                      choices=0, choice_faces=0, cube_choice_faces=0) for t in scope}
    blocks = defaultdict(set)
    gaps, pairs, choices = [], [], []
    targets = models.keys() | uses.keys()
    print(f"{len(states)} blockstates, {sum(map(len, uses.values()))} model entries, {len(targets)} models")
    for model in sorted(targets):
        occurrences = uses[model]
        node = sources.json(model, "models")
        seen = {model}
        while node and node.get("parent"):
            parent = qualified(node["parent"])
            require(parent not in seen, f"Model cycle at {parent}")
            seen.add(parent)
            node = sources.json(parent, "models")
        if len(seen) > 1 and not node:
            gaps.append(dict(model=model, problem="parent missing or empty", uses=len(occurrences), instances=1))

        slots, elements = sources.model_textures(model)
        declared = {resolve(v, slots) for v in slots.values()}
        faces, cubes = Counter(), Counter()
        for element in elements:
            full = (element.get("from") == [0, 0, 0] and element.get("to") == [16, 16, 16]
                    and not element.get("rotation"))
            for face in element.get("faces", {}).values():
                texture = resolve(face.get("texture"), slots)
                faces[texture] += 1
                if full and face.get("uv", [0, 0, 16, 16]) == [0, 0, 16, 16]:
                    cubes[texture] += 1
        if None in faces:
            gaps.append(dict(model=model, problem="unresolved face slots",
                             uses=len(occurrences), instances=faces.pop(None)))
        for t in (declared | set(faces)) & scope:
            n, row = faces[t], counts[t]
            row["static_models"] += int(n > 0)
            row["static_faces"] += n
            row["slot_models"] += int(t in declared)
            pairs.append(dict(texture=t, model=model, slot=int(t in declared), faces=n,
                              cube_faces=cubes[t], model_occurrences=len(occurrences)))
            if not n:
                continue
            for use in occurrences:
                blocks[t].add(use["block"])
                row["choices"] += 1
                row["choice_faces"] += n
                row["cube_choice_faces"] += cubes[t]
                choices.append(dict(texture=t, block=use["block"], index=use["index"], model=model,
                                    x=use["x"], y=use["y"], uvlock=use["uvlock"], faces=n, cube_faces=cubes[t]))
    for t in blocks:
        counts[t]["states"] = len(blocks[t])
    write_csv(out, "model_refs.csv", sorted(pairs, key=itemgetter("texture", "model")))
    write_csv(out, "state_refs.csv", sorted(choices, key=itemgetter("texture", "block", "index")))
    write_csv(out, "model_gaps.csv", gaps)
    return counts


def appearance(image, animation):
    if animation is not None:
        return "animated"
    if image.width != image.height:
        return "rectangular"
    hist = image.getchannel("A").histogram()
    if not any(hist[:255]):
        return "opaque"
    return "partial-alpha" if any(hist[1:255]) else "cutout"


def luminance(image):
    return np.asarray(image, dtype=np.float64)[:, :, :3] @ np.array([0.299, 0.587, 0.114])


def gutter(image):
    """Only the detector from Test 28 canvas.trim_gutter, applied to the raw master."""
    pixels = luminance(image)
    median = float(np.median(pixels))
    reach = max(1, round(12 / 640 * image.width))

    def depth(lines):
        strip = lines[:2 * reach]
        means = strip.mean(axis=1)
        flat = (means < 0.6 * median) & (strip.std(axis=1) < 0.15 * median)
        dark = np.nonzero(flat[:reach])[0]
        if not len(dark) or means[:dark[-1] + 1].min() >= 0.35 * median:
            return 0
        stop = int(dark[-1]) + 1
        return 0 if flat[stop:].mean() > 0.5 else stop

    depths = [depth(lines) for lines in (pixels.T, pixels, pixels.T[::-1], pixels[::-1])]
    return " ".join(map(str, depths)) if any(depths) else ""


def edges(image, axis):
    profile = luminance(image).mean(axis=0 if axis == "x" else 1)
    center = np.median(profile[1:-1])
    return tuple(round(float(profile[i] - center), 3) for i in (0, -1))


def context(row, axis, paired):
    if not paired:
        return "source rectangle"
    if row["wrap"] == "x":
        return "horizontal" if axis == "x" else "directional top to bottom"
    if row["texture"] in ("minecraft:block/smooth_stone", "minecraft:block/polished_andesite"):
        return "reference border"
    if row["quilt_history"] == "both":
        return "current quilt"
    if row["quilt_history"] == "earlier":
        return "former quilt via layer"
    return "record wraps both" if row["wrap"] is True else "unclassified"


def axes(row, image, game, tiling):
    report = tiling.seam_report(image)
    source = tiling.seam_report(game) if game else None
    for axis in ("x", "y"):
        join, drift = (report["axes"][axis][k]["ratio"] for k in ("seam", "drift"))
        low, high = edges(image, axis)
        ratios = (("join", join, report["limit"]), ("drift", drift, report["drift_limit"]))
        absolute = [name for name, value, limit in ratios if value > limit]
        if source:
            original = [source["axes"][axis][k]["ratio"] for k in ("seam", "drift")]
            low0, high0 = edges(game, axis)
            thresholds = [(name, value, max(limit, 1.35 * base))
                          for (name, value, limit), base in zip(ratios, original)]
            flags = [name for name, value, limit in thresholds if value > limit]
            score = round(max(value / limit for _, value, limit in thresholds), 5)
        else:
            original = ["", ""]
            low0 = high0 = score = ""
            flags = ["unpaired"]
        yield dict(texture=row["texture"], axis=axis, route=row["route"], cohort=row["cohort"],
                   quilt_history=row["quilt_history"], priorities=" ".join(flags), score=score,
                   join=join, drift=drift, source_join=original[0], source_drift=original[1],
                   edge_first=low, edge_last=high, source_edge_first=low0, source_edge_last=high0,
                   over_abs=" ".join(absolute), context=context(row, axis, bool(source)),
                   cube_choice_faces=row["cube_choice_faces"], static_faces=row["static_faces"],
                   choices=row["choices"], earlier_repair=row["earlier_repair"])


def history(code):
    def read(revision, path):
        return git(code, "show", f"{revision}:{ROOT}/{path}")

    ledger = csv.DictReader(io.StringIO(read(TEST8, "coverage/status.csv").decode()))
    records = {row["texture"]: row for row in ledger}
    quilts = set(json.loads(read(FIRST_FIX, "seamless.json"))["quilt"])
    repairs = {}
    for event in map(json.loads, read(FIRST_FIX, "coverage/evidence.jsonl").splitlines()):
        for kind, prefix in (("quilt", "quilted against itself"), ("gutter", "sheet-gutter sliver trimmed")):
            if event["stage"] == "repair" and event["note"].startswith(prefix):
                for t, sha in event["textures"].items():
                    require(t not in repairs, f"Ambiguous repair for {t}")
                    repairs[t] = kind, sha
    require(quilts == {t for t, (kind, _) in repairs.items() if kind == "quilt"}, "Historical quilt mismatch")
    benchmark = defaultdict(dict)
    for entry in json.loads((code / ROOT / "benchmark/manifest.json").read_bytes())["entries"]:
        if entry["case"] == "seams-dec25" and entry.get("texture"):
            benchmark[entry["texture"]][entry["label"]] = entry["sha256"]
    return records, quilts, repairs, benchmark


def benchmark_fields(entries, game, master_hash):
    # The frozen manifest uses PNGs re-encoded from decoded game pixels. Encoders can differ.
    live = next((sha for label, sha in entries.items() if label.endswith("-live")), None)
    match = ""
    if entries.get("game"):
        buf = io.BytesIO()
        game.save(buf, format="PNG")
        match = "same" if digest(buf.getvalue()) == entries["game"] else "other"
    return dict(benchmark_game_match=match, benchmark_test8_packed=entries.get("packed-canvas-64-test8", ""),
                benchmark_master_match=("same" if live == master_hash else "other") if live else "")


def routes(c, library, variants, layers, quilts):
    """Map the dominant route for each ID from the pinned declarations. No rendering."""
    derived, recolored, states = (json.loads((library.root / f"{key}.json").read_bytes())
                                  for key in ("derived", "recolored", "states"))
    twins = c.twins()
    camp = c.campfire_logs.rebuild(lambda t: path.read_bytes() if (path := library.master_path(t)).exists() else None)
    fire = {**c.fire_family.SOUL_FROM, c.fire_family.CAMPFIRE: c.fire_family.FIRE,
            c.fire_family.SOUL_CAMPFIRE: c.fire_family.CAMPFIRE}

    def route(t, kind, master):
        if kind == "omitted":
            return "omitted", ""
        if kind == "animated":
            if t in camp:
                return "animated/campfire-log", c.campfire_logs.LOG
            if t in fire and not master:
                return "animated/fire", fire[t]
            for group, rows in (("frame-sheet", c.FRAME_SHEETS), ("rolling", c.ROLL_FRAMES),
                                ("from-lit", c.LIT_FROM), ("flow", c.FLOW_FROM), ("light", c.LIGHT_FRAMES)):
                if t in rows:
                    return "animated/" + group, rows[t] if isinstance(rows, dict) else ""
            return "animated/other", ""
        if t in camp:
            return "campfire", ""
        if t in derived:
            return "derived", derived[t]
        if master:
            if t in layers:
                return "layered", layers[t]["base"]
            if t in variants:
                return "variant", variants[t][0]
            if t in quilts:
                return "quilt", ""
            if master.get("wrap"):
                return ("wrap-x" if master["wrap"] == "x" else "wrap-xy"), ""
            return "direct", ""
        if t in states:
            return "state", states[t]
        if t in twins:
            return "twin", twins[t]
        if t in c.GRAFTS and t in recolored:
            return "graft", " ".join(c.GRAFTS[t])
        if t in recolored:
            return "recolored", recolored[t]
        return "unmapped", ""

    return route


def inventory(args, c, pack):
    library = c.canvas.Library(args.art)
    sources = c.Sources(args.client, args.mods, args.code / "coppermine/src/main/resources")
    originals = index(sources.index, TEXTURES)
    packed = index(pack.namelist(), TEXTURES)
    require(packed.keys() <= originals.keys(), "Unknown pack-only IDs")
    ledger, earlier, repairs, benchmark = history(args.code)
    layers, quilts = c.layer_graph(), c.seamless_faces()
    variants = c.variant_bases(library, sources)
    route = routes(c, library, variants, layers, quilts)
    refs = references(sources, originals.keys(), args.out)
    records, measurements = [], []
    for t, path in sorted(originals.items()):
        raw = sources.raw(path)
        data = pack.read(path) if t in packed else None
        game = Image.open(io.BytesIO(raw)).convert("RGBA")
        image = Image.open(io.BytesIO(data)).convert("RGBA") if data else None
        source = appearance(game, sources.animation(t))
        meta = json.loads(pack.read(path + ".mcmeta")) if path + ".mcmeta" in pack.NameToInfo else {}
        kind = appearance(image, meta.get("animation")) if image else "omitted"
        if image:
            require((kind == "animated") == (source == "animated"), f"Animation scope changed for {t}")
        paired = kind == source == "opaque" and game.width >= 16 and image.width >= 16
        png = library.master_path(t)
        master = json.loads(png.with_suffix(".json").read_bytes()) if png.exists() else {}
        sha = master.get("sha256", "")
        if master:
            require(sha == file_hash(png), f"Master digest mismatch for {t}")
        gutter_px = ""
        if paired and master:
            with Image.open(png) as art:
                gutter_px = gutter(art.convert("RGBA"))

        method, via = route(t, kind, master)
        quilt_history = "current" if t in quilts else "-"
        if t in earlier:
            quilt_history = "both" if t in quilts else "earlier"
        base = variants[t][0] if t in variants else ""
        effective = file_hash(library.master_path(base)) if base else sha
        old = ledger.get(t, {})
        repair, repaired = repairs.get(t, ("", None))
        provider = ("minecraft_1.21.1_client.jar" if sources.index[path] == ("jar", args.client)
                    else sources.origin(t))
        row = dict(
            texture=t, namespace=t.split(":")[0], packed=kind, source=source, provider=provider,
            size=f"{image.width}x{image.height}" if image else "", source_size=f"{game.width}x{game.height}",
            route=method, via=via, cohort="yes" if paired and master else "no", quilt_history=quilt_history,
            master_kind=master.get("kind", ""), wrap=master.get("wrap", ""), master_alpha=master.get("alpha", ""),
            raw_gutter_ltrb=gutter_px, variant_base=base, layer_base=layers.get(t, {}).get("base", ""),
            layers_family=layers.get(t, {}).get("family", ""), **refs[t], ledger_status=old.get("pack", ""),
            ledger_origin=old.get("origin", ""), ledger_base=old.get("base", ""),
            ledger_sha_match=("yes" if effective == old["sha"] else "no") if master and old.get("sha") else "",
            earlier_repair=repair, earlier_sha_match=("yes" if effective == repaired else "no") if repair else "",
            **benchmark_fields(benchmark[t], game, sha),
            sha256=digest(data) if data else "", rgba_sha256=digest(image.tobytes()) if image else "",
            provider_sha256=digest(raw), master_sha256=sha,
        )
        records.append(row)
        if kind == "opaque":
            measurements.extend(axes(row, image, game if paired else None, c.tiling))

    ranked = [r for r in measurements if r["priorities"] not in ("", "unpaired")]
    ranked.sort(key=lambda r: (-r["score"], r["texture"], r["axis"]))
    write_csv(args.out, "inventory.csv", records)
    write_csv(args.out, "axes.csv", measurements)
    write_csv(args.out, "priorities.csv", ranked)
    write_csv(args.out, "historical.csv", [r for r in records if r["earlier_repair"] or r["benchmark_test8_packed"]])
    print(f"Matched all seven tables. {len(packed)} packed IDs, {len({r['texture'] for r in ranked})} flagged IDs.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name, help_text in (("code", "Clean Test 28 checkout with history"), ("art", "Clean master checkout"),
                            ("client", "Minecraft 1.21.1 client JAR"), ("mods", "Directory of locked JARs"),
                            ("pack", "Test 28 64x base ZIP"), ("out", "New output directory")):
        parser.add_argument("--" + name, required=True, type=Path, help=help_text)
    args = parser.parse_args()
    with zipfile.ZipFile(args.pack) as pack:
        verify(args, pack)
        sys.dont_write_bytecode = True
        sys.path.insert(0, str(args.code.resolve() / "scripts"))
        import copper_canvas

        args.out.mkdir()
        inventory(args, copper_canvas, pack)


if __name__ == "__main__":
    main()
