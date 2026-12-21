"""Restore audited block exports from the private, pre-Workshop painting library."""
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile

from PIL import Image

from .bake_collection import COPPERLINE, COPPERMINE
from .mod_sources import resource
from .texture_sheets import digest, layout, png
from texture_tiers import CORE, render

# Freeze the Dec 19 mask reference and only the 125 approved sprite receipts.
# This pins the participating requests, sheets, exports and metadata, not the entire library.
WORKSHOP_SHA = "a5804d1abc4f9b23abb27893eb49d9c83270e0e75c4e4c42be78f958abe723f9"
APPROVED = "05d65e001e9667dd934e360a7f3c33740fc097a7da30970759671872734bc655"
JOBS = set("""advanced_mills batteries battery cobbleforge crops crucible crusher generators
              hardware hydraulic_washing_chamber indicators industrial_mills lights mills
              refinery solar station thermal_exchanger""".split())
# The crusher sheet paints one flute. The legacy renderer copies the west face and
# derives the four motion strips from these same three source cells.
DERIVED = {
    "crusher_flutes_west": "crusher_flutes_east",
    "crusher_flutes_west_active": "crusher_flutes_east",
    "crusher_flutes_east_active": "crusher_flutes_east",
    "quarry_millstone_active": "quarry_millstone",
    "quarry_roll_active": "quarry_roll",
}


def _job(folder, loose):
    ticket = (folder / "request.json").read_bytes()
    request = json.loads(ticket)
    raw = (folder / "raw.png").read_bytes()
    sheet = digest(raw)
    if (sheet != json.loads((folder / "receipt.json").read_bytes())["sha256"]
            or digest((folder / "guide.png").read_bytes()) != request["guide"]):
        raise ValueError(f"Changed painting or guide for {folder.name}")
    if loose:
        if digest(ticket) != folder.name:
            raise ValueError("Changed legacy block ticket")
        names = ["block/" + tile["name"] for tile in request["tiles"]]
        columns, rows = layout(len(names))[:2]
    else:
        names = request["sources"]
        columns, rows = request["grid"]
    with Image.open(BytesIO(raw), formats=["PNG"]) as im:
        if (len(set(names)) != len(names) or not 0 < len(names) <= columns * rows
                or im.width % columns or im.width * rows != im.height * columns or im.is_animated):
            raise ValueError(f"Invalid source grid for {folder.name}")
        im.verify()
    return digest(ticket), sheet, names


def _outputs(data, reference, size, animated):
    with Image.open(BytesIO(data), formats=["PNG"]) as im, Image.open(BytesIO(reference)) as ref:
        if (im.width != 64 or im.height % 64 or (im.height > 64) != animated or im.is_animated
                or list(im.size) != size or im.size != ref.size):
            raise ValueError("Changed Workshop sprite layout")
        art = im.convert("RGBA")
        mask = ref.convert("RGBA").getchannel("A")
    outputs = {64: data}
    for tier in CORE:
        tile = render(art, tier)
        if tile.getchannel("A").tobytes() != mask.resize(tile.size, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Changed Workshop mask at {tier}x")
        if tier != 64:
            outputs[tier] = png(tile)
    return outputs


def build(library: Path, workshop: Path):
    """Return verified tier bytes, original metadata and painting provenance by resource path."""
    archive = workshop.read_bytes()
    if digest(archive) != WORKSHOP_SHA:
        raise ValueError("Expected the dated December 19 Workshop archive")
    collection = library / "collection"
    manifest = json.loads((collection / "manifest.json").read_bytes())["textures"]
    jobs, restored, audit = {}, {}, {}
    with ZipFile(BytesIO(archive)) as dated, ZipFile(library / "Copperline-64x.zip") as exported:
        if len(exported.namelist()) != len(exported.NameToInfo):
            raise ValueError("Duplicate private export entry")
        baseline = json.loads(dated.read("copperline-overlay.json"))
        for name, entry in sorted(manifest.items()):
            if (not name.startswith("block/") or name in baseline["paintings"]
                    or name == "block/project_table_copper"):  # Already has a dedicated current painting.
                continue
            method = entry["method"].removesuffix(" + source motion")
            loose = method == "existing block"
            if not loose and method not in JOBS:
                continue
            rel = resource(name[6:])
            archived = COPPERLINE + name + ".png"
            path = library / "textures" / (rel + ".png")
            receipt = json.loads(path.with_suffix(".json").read_bytes())
            if loose:
                job = receipt["job"]
                if len(job) != 64 or any(ch not in "0123456789abcdef" for ch in job):
                    raise ValueError("Invalid legacy block job ID")
                folder = library / "jobs" / job
            else:
                if receipt != entry:
                    raise ValueError(f"Changed block receipt for {name}")
                folder = collection / "jobs" / method
            if folder not in jobs:
                jobs[folder] = _job(folder, loose)
            ticket, sheet, names = jobs[folder]
            parent = DERIVED.get(rel, rel)
            cell = names.index("block/" + parent)
            data = path.read_bytes()
            if (digest(data) != entry["output"] or data != exported.read(archived)
                    or receipt["output"] != entry["output"] or receipt["source"] != entry["source"]):
                raise ValueError(f"Changed block export for {name}")
            sidecar = archived + ".mcmeta"
            animated = entry["method"].endswith(" + source motion")
            meta = path.with_suffix(".png.mcmeta")
            if any(flag != animated for flag in (meta.exists(), sidecar in exported.NameToInfo,
                                                 sidecar in dated.NameToInfo, "metadata" in entry)):
                raise ValueError(f"Missing or unexpected metadata for {name}")
            metadata = meta.read_bytes() if animated else None
            if animated and (digest(metadata) != entry["metadata"] or exported.read(sidecar) != metadata
                             or metadata.replace(b"\r\n", b"\n") != dated.read(sidecar).replace(b"\r\n", b"\n")):
                raise ValueError(f"Changed animation timing for {name}")
            outputs = _outputs(data, dated.read(archived), entry["size"], animated)
            record = dict(method="restored workshop animation" if animated else "restored workshop block",
                          parent="coppermine:" + parent, job=ticket, sheet=sheet, cell=cell, legacy_output=entry["output"])
            restored[COPPERMINE + name + ".png"] = outputs, metadata, record
            audit[name] = [ticket, sheet, entry["output"], entry.get("metadata")]
    if digest(json.dumps(audit, sort_keys=True).encode()) != APPROVED:
        raise ValueError("Legacy Workshop receipts differ from the audited selection")
    return restored
