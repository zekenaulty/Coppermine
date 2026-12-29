"""Compare packed PNG coverage with the actual providers. Read only, no generation.

Example: python scripts/canvas_edge_audit.py --client CLIENT.jar --out review PACKS/*.zip
Inspect flagged entries against the rendered model. Use the matching mod lock.
"""
import argparse
from collections import Counter
import csv
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image

from art import canvas_guides, entity_uv
from canvas_patch import entries
from copper_canvas import Sources, MOD_CACHE

try:
    from scipy.ndimage import label
except ImportError:
    label = canvas_guides._components  # four-connected in either implementation


def shape(alpha):
    """Exterior air can continue around an edge, even if the artwork touches that edge."""
    solid = alpha >= 128
    return label(solid)[1], label(np.pad(~solid, 1, constant_values=True))[1] - 1


def inspect(image, reference=None, *, detail=False, animated=False):
    pixels = np.asarray(image)
    a = pixels[:, :, 3]
    state = "no provider"
    if not a.any():
        state = "empty"
    elif a.min() == 255:
        state = "opaque"
    elif reference is not None:
        mask = reference.getchannel("A").resize(image.size, Image.Resampling.NEAREST)
        state = "same" if np.array_equal(np.asarray(mask), a) else "independent"
    parts = holes = ""
    if detail and state not in ("empty", "opaque") and not animated:
        parts, holes = shape(a)
    pink = (pixels[:, :, 0] > 215) & (pixels[:, :, 1] < 42) & (pixels[:, :, 2] > 216) & (a >= 128)
    ratio = ""
    if reference is not None and not animated:
        ratio = "same" if reference.width * image.height == reference.height * image.width else "inspect"
    return dict(dimensions="%dx%d" % image.size, alpha=state, parts=parts, holes=holes,
                pink=int(pink.sum()), hidden=int(((a == 0) & (pixels[:, :, :3].max(-1) != 0)).sum()),
                ratio=ratio, strip=int(animated))


def report(path, sources, rigs):
    with ZipFile(path) as archive:
        names = entries(archive)
        bad = archive.testzip()
        if bad:
            raise ValueError(f"Damaged entry in {path.name}: {bad}")
        for member in sorted(names):
            if not member.endswith(".png"):
                continue
            resource = (member[7:-4].replace("/textures/", ":")
                        if member.startswith("assets/") and "/textures/" in member else member)
            kind = resource.partition(":")[2].partition("/")[0] or "other"
            if ":" in resource and entity_uv.is_entity(resource):
                kind = "entity"
            data = archive.read(member)
            image = Image.open(BytesIO(data), formats=["PNG"]).convert("RGBA")
            row = dict(id=resource, kind=kind, provider="", rig="", source="", sha256=sha256(data).hexdigest())
            ref = None
            meta = member + ".mcmeta"
            strip = meta in names and "animation" in json.loads(archive.read(meta))
            if ":" in resource and sources.has(resource):
                # Compare complete strips with complete strips. An initial animation frame is not a still atlas.
                ref = Image.open(BytesIO(sources.read(resource))).convert("RGBA")
                strip |= sources.animation(resource) is not None
                row.update(provider=sources.origin(resource), source="%dx%d" % ref.size)
                if kind == "entity":
                    row["rig"] = entity_uv.match(resource, ref, rigs)[-1]
            yield {**row, **inspect(image, ref, detail=kind in ("item", "entity"), animated=strip)}


def write(path, fields, rows):
    with path.open("x", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def missing(sources, ids):
    for key, (kind, _) in sorted(sources.index.items()):
        if kind != "file" or not key.startswith("assets/coppermine/textures/") or not key.endswith(".png"):
            continue
        name = key[7:-4].replace("/textures/", ":")
        if name.partition(":")[2].split("/")[0] in ("item", "entity", "block") and name not in ids:
            yield name


def scan(packs, sources, out):
    out.mkdir(exist_ok=False, parents=True)
    rigs = entity_uv.load()
    summary = {}
    for path in packs:
        rows = list(report(path, sources, rigs))
        if not rows:
            raise ValueError(f"No PNGs in {path.name}")
        ids = {r["id"] for r in rows}
        if len(ids) != len(rows):
            raise ValueError(f"Non-unique texture names in {path.name}")
        write(out / (path.stem + ".csv"), list(rows[0]), rows)
        counts = {kind: dict(Counter(r["alpha"] for r in rows if r["kind"] == kind))
                  for kind in sorted({r["kind"] for r in rows})}
        summary[path.name] = dict(pngs=len(rows), counts=counts, hidden=sum(r["hidden"] for r in rows),
                                  coppermine_fallbacks=list(missing(sources, ids)),
                                  aspect_review=[r["id"] for r in rows if r["ratio"] == "inspect"
                                                 and r["kind"] in ("item", "entity")])
    (out / "summary.json").write_text(json.dumps(summary, indent=2, sort_keys=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--client", type=Path, required=True)
    p.add_argument("--out", type=Path, required=True)
    p.add_argument("packs", type=Path, nargs="+")
    args = p.parse_args()
    if not args.client.is_file() or not any(Path(MOD_CACHE).glob("*.jar")):
        p.error("Supply the matching client and populate the mod cache before screening")
    scan(args.packs, Sources(client_jar=args.client), args.out)
