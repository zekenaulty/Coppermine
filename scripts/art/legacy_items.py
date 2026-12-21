"""Recover the pre-bake Workshop items from verified local jobs, without repainting."""
from io import BytesIO
import json
import os
from pathlib import Path
import subprocess
from zipfile import ZipFile

import numpy as np
from PIL import Image

from .bake_collection import COPPERLINE, COPPERMINE
from .collection import fitted_sheets, item_sheets, special_sheets
from .collection_render import cells, fitted_layers, sprite
from .texture_sheets import digest, png
from .workshop_paintings import _unique
from texture_tiers import render


ROOT = Path(__file__).resolve().parents[2]
TEXTURES = "coppermine/src/main/resources/" + COPPERMINE
PREFIX = COPPERMINE
# Both the module directory and asset namespace predate the 0.41 rename.
PRE_BAKE_TEXTURES = "demo/src/main/resources/" + COPPERLINE
# Parent of the defaults bake (#160). Restore only the measured records from
# this snapshot. The later Order Ledger never baked to its shipped silhouette.
REVISION = "6c35fc094d4a11af1838fe3bead96669162aa009"
WORKSHOP = "a5804d1abc4f9b23abb27893eb49d9c83270e0e75c4e4c42be78f958abe723f9"
RECORDS = "eaa16ef725ad22917e14680097998d8201b8d08889ac5d74b89443f3f70d8e79"
JOBS = frozenset("items_armor_laminate items_components items_foundry items_gear items_impact_head "
                 "items_mesh items_minerals items_parts items_survey_receiver wardrobe_0 wardrobe_3 omni".split())
TINT = "tint mask + materials"


def _originals():
    # Older inputs include 32px armor masks. The shipped 16px defaults cannot
    # recover their alpha. Never check out the revision or fetch a missing object.
    result = subprocess.run(["git", "archive", "--format=zip", REVISION, "--", PRE_BAKE_TEXTURES + "item"],
                            cwd=ROOT, env=dict(os.environ, GIT_NO_LAZY_FETCH="1", GIT_TERMINAL_PROMPT="0"),
                            capture_output=True)
    if result.returncode:
        raise ValueError(f"Need the local pre-bake Git revision {REVISION} for Workshop replay")
    return ZipFile(BytesIO(result.stdout))


def _read(data):
    return json.loads(data, object_pairs_hook=_unique)


def _image(data):
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        if im.is_animated:
            raise ValueError("Animated Workshop item needs separate review")
        return im.convert("RGBA")


def _scope(collection):
    manifest = _read((collection / "manifest.json").read_bytes())["textures"]
    records = {k: r for k, r in manifest.items()
               if k.startswith("item/") and (r["method"] in JOBS or r["method"] == TINT)}
    # Bind the historical source, output, job ID and dimensions together. Ignore
    # unrelated future blocks, materials and items added to the local library.
    packed = json.dumps(records, sort_keys=True, separators=(",", ":")).encode()
    if digest(packed) != RECORDS:
        raise ValueError("Incomplete or changed Workshop item receipts")
    return records


def _job(sheet, jobs):
    folder = jobs / sheet.name
    request = (folder / "request.json").read_bytes()
    spec = _read(request)
    receipt = _read((folder / "receipt.json").read_bytes())
    # cells() checks source order, grid, image geometry and raw sheet digest.
    guide = digest((folder / "guide.png").read_bytes()) if sheet.sources else None
    if (spec["kind"] != sheet.kind or spec["guide"] != guide or receipt["http_status"] != 200
            or len(sheet.sources) > sheet.columns*sheet.rows):
        raise ValueError(f"Invalid Workshop job: {sheet.name}")
    details = dict(job=sheet.name, request=digest(request), guide=guide, sheet=receipt["sha256"])
    return details, cells(sheet, jobs)


def _restore(name, replay, historical, local, current, published, receipt, tint):
    if receipt["source"] != digest(historical) or receipt["output"] != digest(local):
        raise ValueError(f"Changed pre-bake sprite or artwork: {name}")
    if (published["source"] != digest(current) or published["method"] != "registered materials"):
        raise ValueError(f"Changed Workshop source or superseding painting: {name}")
    art, native = _image(local), _image(current)
    if (art.size != (64, 64) or native.size != (16, 16) or replay.size != art.size
            or replay.tobytes() != art.tobytes()):
        raise ValueError(f"Workshop job no longer reproduces {name}")
    if render(art, 16).tobytes() != native.tobytes():
        raise ValueError(f"Workshop bake differs from shipped pixels: {name}")
    outputs = {16: current, 32: png(render(art, 32)), 64: local}
    if tint:
        for data in outputs.values():
            rgba = np.asarray(_image(data))
            if np.any(np.ptp(rgba[..., :3], axis=2)[rgba[..., 3] > 0]):
                raise ValueError(f"Non-neutral Workshop tint: {name}")
        if not art.getbbox() and name != "item/omni/broken_metal":
            raise ValueError(f"Empty Workshop tint: {name}")
    elif not art.getbbox():
        raise ValueError(f"Empty Workshop painting: {name}")
    return outputs


def _pair(name, models):
    base = name.removesuffix("_fixed")
    mask = base + "_metal"
    model = base + ("_gui" if name.startswith("item/omni/") else "") + ".json"
    layers = _read((models / model).read_bytes())["textures"]
    if (layers.get("layer0"), layers.get("layer1")) != ("coppermine:" + name, "coppermine:" + mask):
        raise ValueError(f"Changed fixed and tint assignment: {name}")
    return mask


def build(library: Path, workshop: Path):
    """Return 158 restored items plus their 26 separately identified tint masks."""
    collection = library / "collection"
    jobs = collection / "jobs"
    records = _scope(collection)
    if digest(workshop.read_bytes()) != WORKSHOP:
        raise ValueError("Expected the dated 2026-12-19 Copperline-64x.zip")
    material = next(s for s in special_sheets() if s.kind == "material")
    info, samples = _job(material, jobs)
    swatches = [im.convert("RGB") for im in samples]
    result = {}
    with ZipFile(workshop) as archive, _originals() as old:
        overlay = _read(archive.read("copperline-overlay.json"))
        source = ROOT / TEXTURES
        sheets = [*item_sheets(source, jobs), *fitted_sheets()]
        for sheet in sheets:
            if sheet.name not in JOBS:
                continue
            details, images = _job(sheet, jobs)
            for index, (name, cell) in enumerate(zip(sheet.sources, images)):
                if name not in records or records[name]["method"] != sheet.name:
                    raise ValueError(f"Unverified sheet slot: {name}")
                fixed = _image(old.read(PRE_BAKE_TEXTURES + name + ".png"))
                if sheet.kind == "fitted":
                    metal = _pair(name, source.parent / "models")
                    mask = _image(old.read(PRE_BAKE_TEXTURES + metal + ".png"))
                    painted, tint = fitted_layers(cell, fixed, mask, swatches)
                    layers = [(name, painted, metal), (metal, tint, name)]
                else:
                    layers = [(name, sprite(cell, fixed), None)]
                for key, replay, other in layers:
                    archived = COPPERLINE + key + ".png"
                    entry = PREFIX + key + ".png"
                    native = source / (key + ".png")
                    local = collection / "textures" / (key + ".png")
                    record = records[key]
                    published = overlay["textures"][key]
                    is_mask = key != name
                    if (entry in result or key in overlay["paintings"] or (record["method"] == TINT) != is_mask
                            or any(p.with_suffix(".png.mcmeta").exists() for p in (native, local))
                            or archived + ".mcmeta" in archive.NameToInfo
                            or published["output"] != digest(archive.read(archived))):
                        raise ValueError(f"Conflicting Workshop layer: {key}")
                    outputs = _restore(key, replay, old.read(PRE_BAKE_TEXTURES + key + ".png"), local.read_bytes(),
                                       native.read_bytes(), published, record, is_mask)
                    audit = dict(details, cell=index, legacy_source=record["source"],
                                 revision=REVISION, workshop=WORKSHOP, workshop_output=published["output"],
                                 method="restored workshop tint" if is_mask else "restored workshop item")
                    if other:
                        audit.update(pair=PREFIX + other + ".png", material=info["sheet"])
                    result[entry] = outputs, None, audit
    if result.keys() != {PREFIX + key + ".png" for key in records}:
        raise ValueError("Incomplete Workshop replay, including fixed and tint pairs")
    return result
