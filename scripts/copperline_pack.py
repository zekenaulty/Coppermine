"""Produce the full Coppermine overlay from the installed or development texture tree.

Plan is offline. Paint requests the missing sheets. Assemble uses only saved artwork,
checks against the selected mod JAR, then builds the same ZIP as block_textures. Update
adds the sprites that are new since the last assembly and keeps every published texture.
"""
from __future__ import annotations

import argparse
from collections import Counter
from pathlib import Path
import zipfile

from PIL import Image

import block_textures as bt
from art.collection import block_sheets, fitted_sheets, initial_sheets, item_sheets, run_sheets, special_sheets
from art.collection_render import FILTER, NEAREST, active_strip, cells, fitted_layers, gui, icon, materialize, sprite
from art.texture_sheets import digest, png


def load(root, name):
    with Image.open(root / (name + ".png")) as im:
        return im.convert("RGBA")


def roster(root):
    return {p.relative_to(root).as_posix()[:-4]: p for p in sorted(root.rglob("*.png"))}


def compare_jar(root, jar):
    prefix = "assets/coppermine/textures/"
    local = {prefix + p.relative_to(root).as_posix(): p for p in root.rglob("*")
             if p.is_file() and p.name.endswith((".png", ".png.mcmeta"))}
    with zipfile.ZipFile(jar) as z:
        packaged = {n for n in z.namelist() if n.startswith(prefix) and n.endswith((".png", ".png.mcmeta"))}
        differences = local.keys() ^ packaged
        differences.update(k for k in local.keys() & packaged if local[k].read_bytes() != z.read(k))
    if differences:
        raise ValueError(f"Selected artwork differs from {jar} at {sorted(differences)[:6]}")
    print(f"Verified {len(local)} source files against {jar.name}")


def render(root, work, sheets):
    jobs = work / "collection/jobs"
    inputs = roster(root)
    results, painted, methods = {}, {}, {}
    manifest = work / "collection/manifest.json"
    previous = bt.read(manifest)["textures"] if manifest.exists() else {}
    for sheet in sheets:
        images = list(cells(sheet, jobs))
        if sheet.kind == "material":
            swatches = [im.convert("RGB") for im in images]
        elif sheet.kind == "icon":
            badge = icon(images[0])
        else:
            for name, im in zip(sheet.sources, images):
                if (sheet.name in {"metals", "kiln"} and
                        (work / "textures" / (name.removeprefix("block/") + ".png")).exists() and
                        previous.get(name, {}).get("method") != sheet.name):
                    continue
                if name in painted:
                    raise ValueError(f"Duplicate sheet slot for {name}")
                painted[name] = im
                methods[name] = sheet.name
    for name, cell in painted.items():
        src = load(root, name)
        if name.startswith("block/"):
            if name.startswith("block/flax_"):
                plant = sprite(cell, src, plant=True)
                art = materialize(src, (64, 64), swatches)
                art.alpha_composite(plant)
            elif "/battery_gauge_" in name:
                art = Image.new("RGBA", (64, 64), "#303d42")
                art.alpha_composite(cell.resize((64, 64), FILTER))
            else:
                art = cell.convert("RGB").resize((64, 64), FILTER)
            art.putalpha(src.getchannel("A").crop((0, 0, src.width, src.width)).resize((64, 64), NEAREST))
            results[name] = art
        elif name.startswith(("item/armor/", "item/omni/")):
            metal = name.removesuffix("_fixed") + "_metal"
            results[name], results[metal] = fitted_layers(cell, src, load(root, metal), swatches)
            methods[metal] = "tint mask + materials"
        else:
            results[name] = sprite(cell, src)

    results["block/crusher_flutes_west"] = results["block/crusher_flutes_east"].copy()
    methods["block/crusher_flutes_west"] = "crusher"
    for name, path in inputs.items():
        src = load(root, name)
        domain, rel = name.split("/", 1)
        if domain == "block" and src.height > src.width:
            art = results.get(name, results.get(name.removesuffix("_active")))
            if art is None:
                raise ValueError(f"Missing movement base for {name}")
            results[name] = active_strip(name, art, src)
            methods[name] = methods.get(name, methods.get(name.removesuffix("_active"))) + " + source motion"
        if name in results:
            continue
        if domain == "block":
            original = work / "textures" / (rel + ".png")
            if original.exists() and not rel.startswith("power/electric_"):
                bt.validate(bt.Tile.read(root / "block", rel), original.read_bytes())
                results[name] = load(work / "textures", rel)
                methods[name] = "existing block"
                continue
            if not rel.startswith(("power/electric_torch", "power/electric_lantern")):
                raise ValueError(f"No art direction yet for {name}. Run block_textures.py for new blocks.")
        if domain == "gui":
            results[name] = gui(src, swatches)
            methods[name] = "materials + registered UI"
            continue
        # These assets have independent component layers or packed UV regions. The small
        # item atlases are scaled by the same factor along both axes, including the tall one.
        scale = 64 // src.width if domain in ("block", "item") else 4
        size = (src.width*scale, src.height*scale)
        atlas = domain in ("models", "entity") or rel.endswith(("/atlas", "/chassis", "/hammer"))
        results[name] = materialize(src, size, swatches, neutral=rel.endswith("_metal"), atlas=atlas)
        methods[name] = "materials + source registration"
    if results.keys() != inputs.keys():
        raise ValueError(f"Mismatched source inventory {results.keys() ^ inputs.keys()}")
    return results, methods, badge


def validate(root, name, image, method):
    src = load(root, name)
    domain, rel = name.split("/", 1)
    factor = 64 // src.width if domain in ("block", "item") else 4
    if image.size != (src.width*factor, src.height*factor):
        raise ValueError(f"Changed sprite aspect or size: {name} {image.size}")
    if method.startswith("items_"):
        if not image.getbbox() or image.getextrema()[3] != (0, 255):
            raise ValueError(f"Missing inventory cutout: {name}")
    elif image.getchannel("A").tobytes() != src.getchannel("A").resize(image.size, NEAREST).tobytes():
        raise ValueError(f"Changed mask: {name}")
    meta = root / (name+".png.mcmeta")
    if meta.exists():
        def distinct(im):
            w = im.width
            return len({im.crop((0, y, w, y+w)).tobytes() for y in range(0, im.height, w)})
        if distinct(image) < distinct(src):
            raise ValueError(f"Lost animation frames: {name}")


def publish(root, work, results, methods, badge):
    directory = work / "collection"
    manifest = directory / "manifest.json"
    prior = bt.read(manifest)["textures"] if manifest.exists() else {}
    entries, writes = {}, {}
    for name, image in sorted(results.items()):
        validate(root, name, image, methods[name])
        is_block = name.startswith("block/")
        rel = name.removeprefix("block/")
        target = (work / "textures" / (rel + ".png") if is_block else
                  directory / "textures" / (name + ".png"))
        source = (root / (name + ".png")).read_bytes()
        sidecar = root / (name+".png.mcmeta")
        metadata = sidecar.read_bytes() if sidecar.exists() else b""
        data = target.read_bytes() if methods[name] == "existing block" else png(image)
        if target.exists() and target.read_bytes() != data:
            if digest(target.read_bytes()) != prior.get(name, {}).get("output"):
                raise ValueError(f"Retaining locally edited {target}, review before publishing")
        info = dict(source=digest(source+metadata), output=digest(data), method=methods[name],
                    size=list(image.size))
        entries[name] = info
        writes[target] = data
        if metadata:
            writes[target.with_suffix(".png.mcmeta")] = metadata
            info["metadata"] = digest(metadata)
        if is_block and methods[name] != "existing block":
            writes[target.with_suffix(".json")] = bt.encode(info)
    for path, data in writes.items():
        if not path.exists() or path.read_bytes() != data:
            bt.save(path, data)
    badge_data = png(badge)
    bt.save(directory/"pack.png", badge_data)
    bt.save(manifest, bt.encode(dict(textures=entries, icon=digest(badge_data))))
    print("Checked", dict(Counter(n.split("/")[0] for n in entries)))


def additions(root, work):
    """Sprites without collection art. New blocks belong to block_textures.py."""
    manifest = work / "collection/manifest.json"
    known = bt.read(manifest)["textures"] if manifest.exists() else {}
    return sorted(n for n in roster(root).keys() - known.keys() if not n.startswith("block/"))


FOUNDRY = "registered foundry materials"


def update(root, work, sheets):
    """Render only new sprites. The 16x sources are drawn from this collection, so an edited
    source keeps its published texture, as block_textures does for blocks. A block painted from
    the material swatches is redrawn when its source cutout changes, since packing checks it."""
    directory = work / "collection"
    manifest = directory / "manifest.json"
    if not manifest.exists():
        raise ValueError("Assemble the full collection once before updating it")
    info = bt.read(manifest)
    jobs = directory / "jobs"
    slots = {name: sheet for sheet in sheets for name in sheet.sources}
    material = next(s for s in sheets if s.kind == "material")
    swatches = [im.convert("RGB") for im in cells(material, jobs)]
    writes = {}
    for name, record in sorted(info["textures"].items()):
        rel = name.removeprefix("block/")
        target = work / "textures" / (rel + ".png")
        if not name.startswith("block/") or record["method"] != FOUNDRY or not target.is_file():
            continue
        try:
            tile = bt.Tile.read(root / "block", rel)
        except ValueError:
            continue  # A strip without animation metadata is packed from the collection only.
        try:
            bt.validate(tile, target.read_bytes())
            continue
        except ValueError:
            pass
        src = load(root, name)
        image = materialize(src, (64, 64 * src.height // src.width), swatches)
        validate(root, name, image, FOUNDRY)
        data = png(image)
        record = dict(source=tile.fingerprint, output=digest(data), method=FOUNDRY, size=list(image.size))
        if tile.metadata:
            record["metadata"] = digest(tile.metadata)
        writes[target] = data
        writes[target.with_suffix(".json")] = bt.encode(record)
        info["textures"][name] = record
        print("Redrew", name, "for its changed cutout")
    for name in additions(root, work):
        src = load(root, name)
        sheet = slots.get(name)
        if sheet is not None:
            if sheet.kind != "item" or not name.startswith("item/") or name.startswith(("item/armor/", "item/omni/")):
                raise ValueError(f"{name} shares the {sheet.name} layout. Run assemble.")
            if not (jobs / sheet.name / "raw.png").is_file():
                raise ValueError(f"Paint {sheet.name} before updating")
            image = sprite(dict(zip(sheet.sources, cells(sheet, jobs)))[name], src)
            method = sheet.name
        elif name.startswith("gui/"):
            image, method = gui(src, swatches), "materials + registered UI"
        else:
            raise ValueError(f"No art direction yet for {name}. Add it to a sheet in art/collection.py.")
        validate(root, name, image, method)
        target = directory / "textures" / (name + ".png")
        data = png(image)
        if target.exists() and target.read_bytes() != data:
            raise ValueError(f"Retaining locally edited {target}, review before publishing")
        sidecar = root / (name + ".png.mcmeta")
        metadata = sidecar.read_bytes() if sidecar.exists() else b""
        record = dict(source=digest((root / (name + ".png")).read_bytes() + metadata),
                      output=digest(data), method=method, size=list(image.size))
        writes[target] = data
        if metadata:
            writes[target.with_suffix(".png.mcmeta")] = metadata
            record["metadata"] = digest(metadata)
        info["textures"][name] = record
        print("Added", name, "from", method)
    if not writes:
        print("Nothing new since the last assembly")
        return
    for path, data in writes.items():
        bt.save(path, data)
    bt.save(manifest, bt.encode(info))


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", nargs="?", choices=("plan", "paint", "assemble", "update"), default="plan")
    parser.add_argument("--out", default=bt.WORK, type=Path)
    parser.add_argument("--assets", default=bt.ASSETS, type=Path)
    parser.add_argument("--client", type=Path)
    parser.add_argument("--jar", type=Path, help="Compare all source textures with this Coppermine JAR")
    parser.add_argument("--max-requests", type=int, default=0)
    parser.add_argument("--install", action="store_true")
    parser.add_argument("--style-pack", type=Path)
    args = parser.parse_args(argv)
    args.mode = "gaps"
    if args.install and (args.action not in ("assemble", "update") or not args.client):
        parser.error("Use --install with assemble or update, and --client")
    root, work = args.assets.resolve()/"textures", args.out.resolve()
    if work.is_relative_to(root.parent) or root.parent.is_relative_to(work):
        raise ValueError("Use separate directories for source and output")
    if args.jar:
        compare_jar(root, args.jar)
    inputs = roster(root)
    jobs = work / "collection/jobs"
    sheets = [*special_sheets(), *initial_sheets(work),
              *(s for s in block_sheets() if s.name != "cobbleforge" or "block/cobbleforge" in inputs),
              *item_sheets(root, jobs), *fitted_sheets()]
    required = {name for sheet in sheets for name in sheet.sources}
    manifest = work / "collection/manifest.json"
    if manifest.exists():
        required.update(bt.read(manifest)["textures"])
    absent = required - inputs.keys()
    if absent:
        message = f"Missing source art {sorted(absent)[:6]}. Point --assets at the matching mod source."
        if args.action != "plan":
            raise ValueError(message)
        print(message)
    missing = [s.name for s in sheets if not (jobs/s.name/"raw.png").is_file()]
    print(f"{len(inputs)} source PNGs. {len(sheets)} sheets, {len(missing)} outstanding.", flush=True)
    if args.action == "plan":
        print(" ".join(missing))
        added = additions(root, work) if manifest.exists() else []
        if added:
            print(f"{len(added)} new since the last assembly, for update: " + " ".join(added))
    elif args.action == "paint":
        run_sheets(sheets, root, bt.art_direction(args, bt.pack_paths(args)), jobs, args.max_requests)
    else:
        if args.action == "update":
            update(root, work, sheets)
        else:
            if missing:
                raise ValueError("Missing sheets: " + ", ".join(missing))
            results, methods, badge = render(root, work, sheets)
            publish(root, work, results, methods, badge)
        argv = ["pack", "--assets", str(root.parent), "--out", str(work)]
        if args.client:
            argv.extend(["--client", str(args.client)])
        if args.install:
            argv.append("--install")
        bt.main(argv)


if __name__ == "__main__":
    main()

