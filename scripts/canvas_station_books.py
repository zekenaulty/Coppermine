"""Dry-run the station-book art briefs, optionally checking the actual pack providers.

The normal path reuses the native plates. A named proposal only constructs a
Canvas API job in memory. There is no submit, approve, cache or install step.
"""
import argparse
from io import BytesIO
import json
from pathlib import Path
import re
from zipfile import ZipFile

from PIL import Image
from art import canvas

ROOT = Path(__file__).resolve().parents[1]
BRIEF = ROOT / "art-and-assets/copper-canvas/notes/station-books.json"
ASSETS = ROOT / "coppermine/src/main/resources/assets/coppermine"
PLATES = "textures/gui/station/"
KIT = "textures/gui/sprites/station/"
PREFIX = "assets/coppermine/"
SPRITES = ("frame", "panel", "well", "paper", "wash", "rule", "button", "button_disabled",
           "button_highlighted", "button_primary", "button_primary_highlighted",
           "button_selected", "button_selected_highlighted", "button_selected_disabled")


def unique(pairs):
    result = dict(pairs)
    if len(result) != len(pairs):
        raise ValueError("Duplicate key in station brief")
    return result


def proposal(name, data, style, brief):
    prompt = " ".join((style, "Image 1 is the approved plate.", brief,
                       "One opaque edge-to-edge square. No lettering, symbols, frame, panels, "
                       "controls, costs, slots, grid or sheet of neighbouring illustrations. "
                       "Minecraft draws the parchment, widgets and live text separately."))
    return canvas.Job(prompt=prompt, images=[(name, data)], tags={"stage": "private proposal", "plate": name})


def plan(path=BRIEF, preview=None):
    spec = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique)
    plates = spec["plates"]
    if not isinstance(plates, dict) or not plates or "parchment" in plates:
        raise ValueError("Expected named station plates")
    if preview is not None and preview not in plates:
        raise ValueError("Select a plate in this brief")
    report = {"requests": 0, "brief_sha256": canvas.digest(canvas.encode(spec)),
              "layers": ["plate", "parchment", "station kit", "live client data"], "plates": {}}
    for name, entry in {**plates, "parchment": {"sha256": spec["parchment"]}}.items():
        if not re.fullmatch("[a-z][a-z0-9_]*", name):
            raise ValueError(f"Invalid plate name {name!r}")
        resource = PLATES + name + ".png"
        data = (ASSETS / resource).read_bytes()
        if canvas.digest(data) != entry["sha256"]:
            raise ValueError(f"Unreviewed change to {name}")
        with Image.open(BytesIO(data), formats=["PNG"]) as image:
            if image.width != image.height or image.is_animated:
                raise ValueError(f"Expected a square still for {name}")
        if name != "parchment" and not (entry["views"] and entry["checks"] and entry["brief"].strip()):
            raise ValueError(f"Missing station brief for {name}")
        report["plates"][PREFIX + resource] = entry
        if preview == name:
            job = proposal(name, data, spec["style"], entry["brief"])
            report["proposal"] = {"job": job.name(), **job.record()}
    return report


def providers(pack, tier, plates):
    """Trace the production ZIP without extraction. Scaling units are GUI pixels."""
    if tier not in (16, 32, 64):
        raise ValueError("Expected 16, 32 or 64")
    files = {}
    with ZipFile(pack) as archive:
        names = set(archive.namelist())
        if len(names) != len(archive.namelist()):
            raise ValueError("Duplicate ZIP entries")
        metadata = json.loads(archive.read("pack.mcmeta"), object_pairs_hook=unique)
        if "overlays" in metadata or "filter" in metadata:
            raise ValueError("Review pack overlays and filters before inferring inheritance")
        description = metadata["pack"]["description"]
        if not (description.startswith("Copper & Canvas ") and description.endswith(f"({tier}x)")):
            raise ValueError(f"Expected Copper & Canvas {tier}x")
        for path in plates:
            if path in names or path + ".mcmeta" in names:
                raise ValueError(f"Unexpected override of inherited plate {path}")

        def read(resource, optional=False):
            path = PREFIX + resource
            native = ASSETS / resource
            if tier == 16:
                if path in names:
                    raise ValueError(f"16x must inherit {path}")
                if optional and not native.exists():
                    return None
                data = native.read_bytes()
            elif path in names:
                data = archive.read(path)
            elif optional:
                return None
            else:
                raise ValueError(f"Missing station asset {path}")
            files[path] = canvas.digest(data)
            return data

        theme = json.loads(read("station_theme.json"))
        if not isinstance(theme.get("text"), dict):
            raise ValueError("Expected a station text palette")
        for name in SPRITES:
            resource = KIT + name + ".png"
            png = read(resource)
            meta = read(resource + ".mcmeta", optional=True)
            with Image.open(BytesIO(png), formats=["PNG"]) as image:
                image.load()
                if image.is_animated:
                    raise ValueError(f"Animated station control {name}")
                if meta:
                    scaling = json.loads(meta)["gui"]["scaling"]
                    units = (scaling["width"], scaling["height"])
                    expected = "tile" if name == "wash" else "nine_slice"
                    if expected == "nine_slice" and "border" not in scaling:
                        raise ValueError(f"Missing nine-slice border for {name}")
                    if (scaling["type"] != expected or tuple(v * (tier // 16) for v in units) != image.size
                            or (name.startswith("button") and units != (20, 18))):
                        raise ValueError(f"Unexpected GUI scale for {name}")
                elif name != "rule" and (tier != 16 or image.size != (1, 1)):
                    raise ValueError(f"Missing GUI scaling for {name}")
    return {"description": description, "kit": "mod" if tier == 16 else "pack", "files": files,
            "kit_sha256": canvas.digest(canvas.encode(files))}


def editions(packs, plates):
    result = {tier: providers(pack, tier, plates) for tier, pack in zip((16, 32, 64), packs, strict=True)}
    labels = {entry["description"].rsplit(" (", 1)[0] for entry in result.values()}
    if len(labels) != 1:
        raise ValueError("Mixed releases")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dry-run", action="store_true", required=True)
    parser.add_argument("--brief", type=Path, default=BRIEF)
    parser.add_argument("--preview", help="One named plate. Include the offline Images edit request record.")
    parser.add_argument("--packs", type=Path, nargs=3, metavar=("ZIP16", "ZIP32", "ZIP64"))
    args = parser.parse_args()
    report = plan(args.brief, args.preview)
    if args.packs:
        report["editions"] = editions(args.packs, report["plates"])
    print(canvas.encode(report).decode("utf-8"))


if __name__ == "__main__":
    main()
