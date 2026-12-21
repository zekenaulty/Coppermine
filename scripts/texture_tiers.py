"""Export a verified original block and item pack at several resolutions, offline."""
from __future__ import annotations

from argparse import ArgumentParser
from base64 import b64encode
from io import BytesIO
import json
from pathlib import Path
from zipfile import BadZipFile, ZipFile, ZipInfo, ZIP_DEFLATED

from PIL import Image

from art import door_sheets
from art.bake_collection import bake
from art.mod_sources import resource
from art.texture_sheets import cell_boxes, digest, grid_cells, layout, png
from block_textures import encode, read, save_import

CORE = (16, 32, 64)
EXTRA = (256, 512)
PRIMARY = "Copperline-Original-64x.zip"


def checked_cells(raw, grid, names, reference, masters, provenance, cuts=None):
    """Require an exact 64x pixel match for each larger cell before it can replace a master."""
    columns, rows = grid
    with Image.open(BytesIO(raw), formats=["PNG"]) as sheet:
        if (min(columns, rows) < 1 or len(names) > columns * rows
                or len(set(names)) != len(names) or sheet.is_animated):
            raise ValueError("Unexpected material sheet layout")
        boxes = cell_boxes(sheet.size, grid, cuts)
        cells = grid_cells(sheet.convert("RGBA"), grid, cuts)
        for i, name in enumerate(names):
            cell = next(cells)
            side = cell.width
            if name not in reference:
                continue
            if name in masters:
                raise ValueError(f"Multiple masters for {name}")
            art = cell.resize((64, 64), Image.Resampling.LANCZOS)
            if (side < 64 or cell.getchannel("A").getextrema() != (255, 255)
                    or art.tobytes() != reference[name].tobytes()):
                raise ValueError(f"Master does not reproduce the original painting: {name}")
            masters[name] = cell
            provenance[name] = dict(sheet=digest(raw), grid=grid, cell=i, pixels=side,
                                    extraction="cell-v1", filter="lanczos", box=boxes[i],
                                    nominal=[sheet.width*(i % columns)//columns, sheet.height*(i//columns)//rows,
                                             sheet.width*(i % columns+1)//columns, sheet.height*(i//columns+1)//rows])


def load_masters(original, workshop_sources, reference):
    masters, provenance = {}, {}
    if workshop_sources:
        with ZipFile(workshop_sources) as source:
            for job in ("metals", "workshop"):
                folder = f"jobs/{job}/"
                spec = json.loads(source.read(folder + "request.json"))
                raw = source.read(folder + "raw.png")
                if digest(raw) != json.loads(source.read(folder + "receipt.json"))["sha256"]:
                    raise ValueError(f"Workshop sheet changed: {job}")
                names = ["assets/coppermine/textures/" + resource(key) + ".png" for key in spec["sources"]]
                checked_cells(raw, spec["grid"], names, reference, masters, provenance)
    for path in sorted((original / "sheets").glob("*/recipe.json")):
        spec = read(path)
        raw = (path.parent / "raw.png").read_bytes()
        if digest(raw) != spec["raw"] or digest(encode(spec)) != path.parent.name:
            raise ValueError(f"Imported sheet or recipe changed: {path}")
        keys = spec["recipe"]["textures"]
        names = []
        for key in keys:
            ns, name = key.split(":", 1)
            names.append(f"assets/{resource(ns)}/textures/block/{resource(name)}.png")
        if "doors" in spec["recipe"]:
            door_sheets.verify(raw, spec["recipe"], names, reference, masters, provenance)
            continue
        checked_cells(raw, layout(len(keys))[:2], names, reference, masters, provenance,
                      spec["recipe"].get("cuts"))
    return masters, provenance


def textures(files):
    """Only square sprites and ordinary vertical strips have an automatic layout here."""
    images = {}
    for name, data in files.items():
        if name in ("pack.mcmeta", "pack.png"):
            continue
        if name.endswith(".png.mcmeta") and name[:-7] in files and name.startswith("assets/"):
            continue
        parts = resource(name).split("/")
        if (len(parts) < 5 or parts[0] != "assets" or parts[2] != "textures"
                or parts[3] not in ("item", "block") or not name.endswith(".png")):
            raise ValueError(f"Needs an explicit layout before tier export: {name}")
        with Image.open(BytesIO(data), formats=["PNG"]) as im:
            meta = files.get(name + ".mcmeta")
            if (im.width != 64 or im.height % 64 or im.is_animated or (im.height != 64 and not meta)):
                raise ValueError(f"Unsupported sprite dimensions: {name}")
            if meta:
                animation = json.loads(meta).get("animation")
                if not isinstance(animation, dict) or {"width", "height"} & animation.keys():
                    raise ValueError(f"Review custom frame layout: {name}")
            images[name] = im.convert("RGBA")
    if not images:
        raise ValueError("The primary pack contains no finished textures")
    return images


def render(image, size):
    if image.width == size:
        return image
    if image.width < size:
        raise ValueError("Cannot enlarge a master")
    frames = image.height // image.width
    if size > 64:
        if frames != 1:
            raise ValueError("High-resolution exports require a single verified cell")
        return image.resize((size, size), Image.Resampling.LANCZOS)
    result = bake(image, (size, frames * size))
    for i in range(frames):
        side = image.width
        alpha = image.crop((0, i*side, side, (i+1)*side)).getchannel("A")
        # The native baker thresholds masks for binary cutouts. Translucent frames
        # and antialiased edges need their actual opacity, averaged per frame.
        frame = result.crop((0, i*size, size, (i+1)*size))
        if any(alpha.histogram()[1:-1]):
            frame.putalpha(alpha.resize((size, size), Image.Resampling.BOX))
            result.paste(frame, (0, i*size))
        if bool(alpha.getbbox()) != bool(frame.getchannel("A").getbbox()):
            raise ValueError(f"Lost cutout coverage in frame {i} at {size}x")
    return result


def zip_bytes(files):
    out = BytesIO()
    with ZipFile(out, "w") as pack:
        for name, data in sorted(files.items()):
            pack.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    return out.getvalue()


def export(original, out, workshop_sources=None):
    if out.resolve().is_relative_to(original.resolve()):
        raise ValueError("Keep tier exports separate from the original library")
    primary = (original / PRIMARY).read_bytes()
    with ZipFile(BytesIO(primary)) as pack:
        if len(pack.namelist()) != len(pack.NameToInfo):
            raise ValueError("Duplicate primary pack entry")
        files = {key: pack.read(key) for key in pack.namelist()}
    if json.loads(files["pack.mcmeta"])["pack"]["pack_format"] != 34:
        raise ValueError("Expected a Minecraft 1.21.1 pack")
    images = textures(files)
    masters, provenance = load_masters(original, workshop_sources, images)
    outputs, coverage, previews = {}, {}, {}
    for size in CORE + EXTRA:
        if size > 64 and not any(r["pixels"] >= size for r in provenance.values()):
            continue
        tier = files.copy()
        tier["pack.mcmeta"] = encode(dict(pack=dict(pack_format=34,
                                      description=f"Copperline | Original collection | {size}x")))
        actual = {}
        for name, image in sorted(images.items()):
            master = masters.get(name, image)
            details = provenance.get(name, {})
            effective = size if details.get("pixels", master.width) >= size else 64
            actual[name] = effective
            if effective != 64:
                if details.get("extraction") == "joined-door-v1":
                    tier[name] = png(door_sheets.slice_leaf(master, effective, details["half"]))
                else:
                    tier[name] = png(render(master, effective))
            if size in CORE:
                previews.setdefault(name, []).append(b64encode(tier[name]).decode("ascii"))
        archive = primary if size == 64 else zip_bytes(tier)
        outputs[out / PRIMARY.replace("64x", f"{size}x")] = archive
        count = sum(v == size for v in actual.values())
        coverage[str(size)] = dict(sha256=digest(archive), at_target=count,
                                   fallback=len(actual) - count, sizes=actual)
        print(f"{size}x: {count} at target, {len(actual) - count} at 64x fallback")
    outputs[out / "coverage.json"] = encode(dict(tiers=coverage, masters=provenance,
        sources={name: digest(files[name]) for name in images}))
    template = Path(__file__).with_name("art").joinpath("tier_preview.html").read_text(encoding="utf-8")
    summary = {k: [r["at_target"], r["fallback"]] for k, r in coverage.items()}
    page = template.replace("__TIERS__", json.dumps(summary)).replace("__PREVIEWS__", json.dumps(previews))
    outputs[out / "index.html"] = page.encode()
    save_import(outputs)
    return coverage


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--original", type=Path, required=True, help="Original library containing the packed 64x ZIP")
    parser.add_argument("--out", type=Path, required=True, help="Separate directory for preview, ZIPs and coverage")
    parser.add_argument("--workshop-sources", type=Path, help="Optional dated Copperline-art-sources.zip")
    try:
        args = parser.parse_args()
        export(args.original, args.out, args.workshop_sources)
    except (BadZipFile, OSError, ValueError, KeyError) as exc:
        raise SystemExit(str(exc)) from None
