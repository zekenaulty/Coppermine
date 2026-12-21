"""Build private cross-mod previews, keeping dedicated paintings separate from fitted finishes."""
import argparse
from base64 import b64encode
from collections import Counter
from io import BytesIO
import json
from pathlib import Path
from zipfile import BadZipFile, ZipFile

from PIL import Image

from art import (armor_materials, chart_materials, coast_materials, create_plates, create_surfaces, crew_materials, drafting,
                 dyed_materials, entity_materials, expedition_materials, fish_materials, fluid_materials, furniture_materials,
                 interface_materials, livestock_materials, map_markers, navigation_materials,
                 nether_materials, optics_materials, overland_materials, pack_finishes, pottery_materials, raider_materials, reading_materials,
                 signal_materials, sky_materials, slot_materials, spectator_materials, station_surfaces,
                 status_materials, tidal_materials, twilight_materials, village_fixtures,
                 wall_art, wheel_materials, wildlife_materials, wood_species)
from art.texture_sheets import digest, png
from art.texture_sources import verified_sources
from block_textures import encode, read, save_import
from texture_tiers import CORE, EXTRA, PRIMARY, render, zip_bytes


def material_routes(modules):
    """Exact registrations precede the general GUI, block and item treatments."""
    routes = {}
    for module in modules:
        for key in module.SUPPORTED:
            if key in routes:
                raise ValueError(f"Multiple material renderers claim {key}")
            routes[key] = module
    return routes


ROUTES = material_routes((
    armor_materials, coast_materials, create_plates, create_surfaces, crew_materials, expedition_materials, fish_materials,
    furniture_materials, map_markers, navigation_materials, nether_materials, overland_materials, pottery_materials,
    raider_materials, reading_materials, signal_materials, slot_materials, spectator_materials,
    station_surfaces, status_materials, twilight_materials, village_fixtures, wildlife_materials,
))


def load_tiers(folder):
    """Load all tiers from one checked export. Never combine unrelated releases."""
    coverage = read(folder / "coverage.json")
    packs = {}
    for key, receipt in coverage["tiers"].items():
        if key not in {str(s) for s in CORE + EXTRA}:
            raise ValueError("Unrecognized painting tier")
        size = int(key)
        data = (folder / PRIMARY.replace("64x", key + "x")).read_bytes()
        if digest(data) != receipt["sha256"]:
            raise ValueError(f"Changed {size}x painting archive")
        with ZipFile(BytesIO(data)) as pack:
            if len(pack.namelist()) != len(pack.NameToInfo):
                raise ValueError("Duplicate painted entries")
            packs[size] = {name: pack.read(name) for name in pack.namelist()}
        names = {name for name in packs[size] if name.startswith("assets/") and name.endswith(".png")}
        if names != coverage["sources"].keys() or names != receipt["sizes"].keys():
            raise ValueError(f"Unmatched paintings in {size}x export")
        if any(k not in ("pack.mcmeta", "pack.png") and k not in names
               and not (k.endswith(".mcmeta") and k[:-7] in names) for k in packs[size]):
            raise ValueError("Unexpected painting archive entry")
    if not set(CORE).issubset(packs):
        raise ValueError("Missing core painting tier")
    if any(digest(packs[64][key]) != expected for key, expected in coverage["sources"].items()):
        raise ValueError("Primary painting digest mismatch")
    return packs, coverage


def merge_registered(packs, entry, outputs, meta):
    if entry in packs[64] or outputs.keys() != set(CORE):
        raise ValueError(f"Duplicate or incomplete material layer: {entry}")
    for size, pack in packs.items():
        pack[entry] = outputs[min(64, size)]
        if meta is not None:
            pack[entry + ".mcmeta"] = meta


def workshop_layers(library, workshop):
    """Opt in to local authoring jobs. A dated compatibility ZIP alone has insufficient evidence."""
    if library is None and workshop is None:
        return {}
    if library is None or workshop is None:
        raise ValueError("Provide both the Workshop job library and the dated Workshop archive")
    from art import legacy_items, legacy_workshop

    blocks = legacy_workshop.build(library, workshop)
    items = legacy_items.build(library, workshop)
    if blocks.keys() & items.keys():
        raise ValueError("Duplicate restored Workshop sprites")
    return {**blocks, **items}


def restore(entry, layer, data, meta):
    """Refuse drift in the shipped defaults, frame timings or renderer masks."""
    outputs, sidecar, details = layer
    if (not entry.startswith("assets/coppermine/textures/") or not details["method"].startswith("restored workshop ")
            or {"source", "metadata", "output", "reason"}.intersection(details)):
        raise ValueError(f"Unexpected restored layer {entry}")
    if (sidecar is None) != (meta is None) or (sidecar and
            sidecar.replace(b"\r\n", b"\n") != meta.replace(b"\r\n", b"\n")):
        raise ValueError(f"Workshop timing changed for {entry}")
    with Image.open(BytesIO(data), formats=["PNG"]) as source:
        original = source.convert("RGBA")
    for size in CORE:
        with Image.open(BytesIO(outputs[size]), formats=["PNG"]) as sprite:
            if sprite.is_animated or sprite.size != (size, original.height * size // 16):
                raise ValueError(f"Workshop frame layout changed for {entry}")
            rgba = sprite.convert("RGBA")
            if size == 16 and rgba.tobytes() != original.tobytes():
                raise ValueError(f"Workshop no longer matches the default for {entry}")
            if "/block/" in entry:
                mask = original.getchannel("A").resize(rgba.size, Image.Resampling.NEAREST)
                if mask.tobytes() != rgba.getchannel("A").tobytes():
                    raise ValueError(f"Workshop block mask changed for {entry}")
    return outputs, details


def build(args):
    root = args.out.resolve()
    if root.is_relative_to(args.painted.resolve()):
        raise ValueError("Choose a separate output folder for fitted artwork")
    packs, painted = load_tiers(args.painted)
    if digest((args.original / PRIMARY).read_bytes()) != painted["tiers"]["64"]["sha256"]:
        raise ValueError("Painting export belongs to a different original library")
    swatches, swatch_hash = entity_materials.materials(args.workshop_sources)
    entity, layers = entity_materials.build(args.minecraft_jar, args.workshop_sources, args.uv_csv)
    variants = wood_species.build(args.original)
    legacy = workshop_layers(getattr(args, "workshop_library", None), getattr(args, "workshop", None))
    gallery = wall_art.load(getattr(args, "gallery", None))
    if gallery.keys() & painted["sources"].keys():
        raise ValueError("Conflicting original art sources")
    liquids = fluid_materials.load(getattr(args, "liquids", None))
    papers = drafting.load(getattr(args, "drafting", None))
    charts = chart_materials.load(getattr(args, "charts", None))
    pending = set(gallery) | set(painted["sources"]) | set(layers) | set(variants) | set(legacy) | set(papers)
    sky = sky_materials.load(getattr(args, "sky", None))
    tidal = tidal_materials.load(getattr(args, "tidal", None))
    optics = optics_materials.load(getattr(args, "optics", None))
    pending.update(optics)
    faces = {key: (module, work)
             for module, jobs in ((sky_materials, sky), (tidal_materials, tidal), (chart_materials, charts))
             for key, work in jobs.items()}
    if len(faces) != len(sky) + len(tidal) + len(charts):
        raise ValueError("Competing measured face registrations")
    pending.update(faces)
    entries = {}
    counts = Counter()
    for row, data, meta in verified_sources(args.inventory, args.minecraft_jar, args.mod_cache):
        name, ns = row["Texture"], row["Namespace"]
        entry = f"assets/{ns}/textures/{name}.png"
        pending.discard(entry)
        record = {"source": row["SHA-256"]}
        if meta is not None:
            record["metadata"] = digest(meta)
        if entry in painted["sources"]:
            method = "dedicated painting"
            for pack in packs.values():
                if pack.get(entry + ".mcmeta") != meta:
                    raise ValueError(f"Painting metadata changed for {entry}")
        elif entry in optics:
            outputs, details = optics_materials.render(optics[entry], row, data, meta)
            merge_registered(packs, entry, outputs, meta)
            record.update(details)
            method = optics_materials.METHOD
        elif entry in faces:
            material, work = faces[entry]
            outputs, details = material.render(work, entry, row, data, meta, packs)
            if entry in packs[64] or outputs.keys() != packs.keys():
                raise ValueError(f"Duplicate or incomplete face registration: {entry}")
            for size, pack in packs.items():
                pack[entry] = outputs[size]
            record.update(details)
            method = material.METHOD
        elif entry in papers:
            outputs, details = drafting.render(papers[entry], entry, row, data, meta, packs)
            for size, pack in packs.items():
                pack[entry] = outputs[size]
            record.update(details)
            method = details["method"]
        elif entry in gallery:
            outputs, details = wall_art.render(gallery[entry], row, meta, packs)
            for size, pack in packs.items():
                pack[entry] = outputs[size]
            record.update(details)
            method = "original wall art"
        elif entry in legacy:
            outputs, details = restore(entry, legacy[entry], data, meta)
            merge_registered(packs, entry, outputs, meta)
            record.update(details)
            method = record["method"]
        elif ns + ":" + name in liquids:
            outputs, details = fluid_materials.render(liquids.pop(ns + ":" + name), row, data, meta)
            merge_registered(packs, entry, outputs, meta)
            record.update(details)
            method = "fitted fluid"
        elif entry in variants:
            master, parent = variants[entry]
            source_key = "assets/minecraft/textures/block/" + parent.split(":")[1] + ".png"
            if (meta or source_key not in packs[64] or
                    digest(packs[64][source_key]) != digest((args.original / "mods/minecraft/textures" /
                                                         (parent.split(":")[1] + ".png")).read_bytes())):
                raise ValueError(f"Wood variant input mismatch for {entry}")
            with Image.open(BytesIO(master)) as image:
                art = image.convert("RGBA")
                outputs = {s: png(render(art, s)) for s in CORE}
            merge_registered(packs, entry, outputs, meta)
            record["parent"] = parent
            method = "painted wood variant"
        elif entry in layers:
            record.update(layers[entry])
            if record["source"] != row["SHA-256"] or entity[64].get(entry + ".mcmeta") != meta:
                raise ValueError(f"Entity input changed for {entry}")
            merge_registered(packs, entry, {s: entity[s][entry] for s in CORE}, meta)
            method = "fitted entity"
        else:
            renderer = ROUTES.get((ns, name))
            if renderer is None:
                if row["Category"] == "gui":
                    renderer = interface_materials
                elif ns == "create" and name.startswith("block/") and name[6:] in wheel_materials.SUPPORTED:
                    renderer = wheel_materials
                elif ns == "minecraft" and name in livestock_materials.SUPPORTED:
                    renderer = livestock_materials
                else:
                    renderer = pack_finishes
            outputs = None
            if ns == "minecraft" and name in dyed_materials.SUPPORTED:
                outputs, parent = dyed_materials.render(row, data, meta, packs[64])
                if outputs:
                    method = "painted dye variant"
                    record["parent"] = parent
            if outputs is None:
                outputs, method = renderer.render(row, data, meta, swatches)
            if outputs:
                if method.startswith("native "):
                    dimensions = (int(row["Width"]), int(row["Height"]))
                    if len(set(outputs.values())) != 1:
                        raise ValueError(f"Inconsistent native layers for {entry}")
                    with Image.open(BytesIO(outputs[64])) as asset:
                        if asset.size != dimensions:
                            raise ValueError(f"Changed native layout for {entry}")
                    record["native"] = list(dimensions)
                merge_registered(packs, entry, outputs, meta)
            else:
                record["reason"] = method
                method = "inherited"
        record["method"] = method
        entries[entry] = record
        counts[method] += 1
    if optics:
        optics_materials.verify(entries)
    if tidal:
        tidal_materials.verify(entries)
    if sky:
        sky_materials.verify(entries)
    if charts:
        chart_materials.verify(entries)
    if papers:
        drafting.verify(entries)
        for pack in packs.values():
            pack[drafting.QUEST_THEME] = drafting.TASK_LABEL
    if liquids:
        raise ValueError(f"Unmatched fluid surfaces: {sorted(liquids)}")
    if pending:
        raise ValueError(f"Artwork outside current inventory: {sorted(pending)[:3]}")
    for entry, record in entries.items():
        if record["method"] != "inherited":
            record["output"] = {str(s): digest(packs[s][entry]) for s in CORE}
    native = sum(count for method, count in counts.items() if method.startswith("native "))
    files, tiers = {}, {}
    for size, pack in sorted(packs.items()):
        filename = PRIMARY.replace("64x", f"{size}x")
        pack["pack.mcmeta"] = encode({"pack": {"pack_format": 34,
            "description": f"Copperline | Workshop preview | {size}x"}})
        archive = zip_bytes(pack)
        files[root / filename] = archive
        large_works = sum(entries[k]["pixels"] >= size for k in gallery)
        large_works += sum(entries[k]["pixels"] >= size for k in faces)
        large_works += sum(entries[k]["pixels"] >= size for k in papers if k in drafting.BOARDS)
        at_target = (painted["tiers"][str(size)]["at_target"] + large_works if size > 64
                     else len(entries) - counts["inherited"] - native)
        fallback = len(entries) - counts["inherited"] - at_target - native
        tiers[str(size)] = dict(sha256=digest(archive), at_target=at_target, fallback_64=fallback,
                                native=native)
        print(f"{filename}: {at_target} at target, {fallback} at 64x fallback, {native} native layouts")
    files[root / "layer-manifest.json"] = encode(dict(counts=dict(counts), tiers=tiers, entries=entries,
        materials=swatch_hash, painting_tiers=painted["tiers"], inventory=digest(args.inventory.read_bytes())))
    previews = {k: [b64encode(packs[s][k]).decode("ascii") for s in CORE]
                for k in sorted(painted["sources"].keys() | gallery.keys())}
    summary = {s: [t["at_target"], t["fallback_64"], t["native"]] for s, t in tiers.items()}
    template = Path(__file__).with_name("art").joinpath("tier_preview.html").read_text(encoding="utf-8")
    page = template.replace("__TIERS__", json.dumps(summary)).replace("__PREVIEWS__", json.dumps(previews))
    restored = sum(n for method, n in counts.items() if method.startswith("restored workshop "))
    note = (f"Showing {len(painted['sources']):,} painted sprites and {len(gallery)} gallery textures. "
            "The private ZIPs below also contain "
            f"{restored:,} verified Workshop sprites and "
            f"{len(entries) - len(previews) - counts['inherited'] - restored - native:,} variants and fitted finishes. "
            f"{native:,} layers use fixed native dimensions. "
            f"{counts['inherited']:,} paths inherit game or mod art. See the "
            '<a href="layer-manifest.json">layer manifest</a> for every path.')
    files[root / "index.html"] = page.replace("<!-- collection -->", "<p>" + note + "</p>").encode("utf-8")
    save_import(files)
    print(f"Source paths: {len(entries)}. {dict(counts)}")
    return entries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ("inventory", "minecraft-jar", "mod-cache", "workshop-sources", "uv-csv", "original", "painted", "out"):
        parser.add_argument("--" + flag, required=True, type=Path)
    parser.add_argument("--optics", type=Path, help="Spyglass bezel and measured lens opening")
    parser.add_argument("--tidal", type=Path, help="Four paintings for the underwater Minecraft conduit")
    parser.add_argument("--sky", type=Path, help="Solar and lunar face sheet with two measured selections")
    parser.add_argument("--charts", type=Path, help="Original survey paper and selection for both map states")
    parser.add_argument("--drafting", type=Path, help="Original Create blueprint and tiled quest paper masters")
    parser.add_argument("--liquids", type=Path, help="Measured ripple sheet with source and playback hashes")
    parser.add_argument("--gallery", type=Path, help="Original paintings with measured sheet selections")
    parser.add_argument("--workshop-library", type=Path, help="Optional private Copperline 64x job library")
    parser.add_argument("--workshop", type=Path, help="Matching dated Copperline-64x.zip export")
    build(parser.parse_args())


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, KeyError, OSError, ValueError) as exc:
        raise SystemExit(str(exc)) from None
