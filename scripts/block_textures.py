"""Build an incremental 64x resource pack from Copperline block models. Default is a free plan."""
from __future__ import annotations

import argparse
from copy import copy
from collections import defaultdict
from contextlib import ExitStack
from dataclasses import dataclass
from fnmatch import fnmatchcase
import io
import json
import os
from pathlib import Path
import tempfile
import zipfile

from PIL import Image
from art.mod_sources import load_sources, mod_jars, resource
from art import door_sheets, tiling
from art.texture_sheets import Tile, digest, palette, png, prepare, request_image, split


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "coppermine/src/main/resources/assets/coppermine"
WORK = ROOT / ".local/copperline-64x"
PACK = "Copperline-64x.zip"


def encode(data):
    return json.dumps(data, sort_keys=True, indent=2).encode("utf-8")


def read(path):
    return json.loads(path.read_bytes())


def save(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as stream:
        stream.write(data)
    tmp = Path(stream.name)
    try:
        tmp.replace(path)
    finally:
        tmp.unlink(missing_ok=True)


def select(models, blocks, block, pattern, names):
    if block:
        if block not in blocks and block not in models:
            raise ValueError(f"No such block or model: {block}")
        names = blocks[block] if block in blocks else models[block]
    if pattern:
        names = {name for name in names if fnmatchcase(name, pattern)}
        if not names:
            raise ValueError(f"No custom textures match {pattern!r}")
    return names


def batches(missing, blocks, block):
    groups = defaultdict(list)
    for tile in sorted(missing, key=lambda t: t.name):
        if tile.frames > 1 or tile.source is None:
            yield [tile]
            continue
        # Keep variants together and give shared materials a single owner.
        owners = [b for b, textures in blocks.items() if tile.name in textures]
        family = block or ("metals" if tile.name.endswith("_block") else
                           max(owners, key=lambda b: len(os.path.commonprefix([b, tile.name])),
                               default=tile.name))
        groups[family].append(tile)
    for group in groups.values():
        for i in range(0, len(group), 6):
            yield group[i:i+6]


def validate(tile, data):
    with Image.open(io.BytesIO(data)) as image:
        if image.format != "PNG" or image.size != (64, 64 * tile.frames):
            raise ValueError(f"Wrong format or dimensions for {tile.name}")
        if image.convert("RGBA").getchannel("A").tobytes() != tile.alpha().tobytes():
            raise ValueError(f"Changed cutout mask for {tile.name}")


def tileable(tile):
    """One static, opaque, square face. Cutouts and animations keep the sheet workflow."""
    return tile.frames == 1 and tile.metadata is None and tile.alpha().getextrema() == (255, 255)


def tiling_reference(args, namespace, tile):
    """Earlier art to restyle, never a vanilla sprite. Returns PNG bytes and where they came from."""
    if args.tiling_reference:
        entry = f"assets/{namespace}/textures/block/{tile.name}.png"
        if args.tiling_reference.is_dir():
            path = args.tiling_reference / entry
            if path.is_file():
                return path.read_bytes(), "reference"
        else:
            with zipfile.ZipFile(args.tiling_reference) as pack:
                if entry in pack.namelist():
                    return pack.read(entry), "reference"
    if namespace != "minecraft" and tile.source is not None:
        return png(tile.source), "source"
    return None, None


def finish_tiling(folder, spec, tile):
    """Cut the seamless face from a saved response and record its 2x2 seam check."""
    final, master, info = tiling.finish((folder / "raw.png").read_bytes(), spec["tiling"]["mode"])
    final.putalpha(tile.alpha())
    data = png(final)
    save(folder / "seam.json", encode(info))
    save(folder / "master.png", png(master))
    save(folder / "preview.png", png(tiling.preview(final)))
    print(f"Seam check {tile.name}: {tiling.describe(info['seam'])}", flush=True)
    return data, info["seam"]["result"]


def publish(work, job, tiles):
    folder = work / "jobs" / job
    spec = read(folder / "request.json")
    seams = {}
    if "tiling" in spec:
        data, seams[tiles[0].name] = finish_tiling(folder, spec, tiles[0])
        outputs = [(tiles[0], data)]
    else:
        outputs = list(split((folder / "raw.png").read_bytes(), tiles))
    for tile, data in outputs:
        validate(tile, data)
    for tile, data in outputs:
        target = work / "textures" / (tile.name + ".png")
        if target.exists() and target.read_bytes() != data:
            raise ValueError(f"Keeping existing {target}. Resolve this conflict before continuing.")
        save(target, data)
        record = dict(source=tile.fingerprint, job=job, output=digest(data))
        if tile.name in seams:
            record["seam"] = seams[tile.name]
        save(target.with_suffix(".json"), encode(record))


def recover(work, root):
    pending = work / "pending.json"
    if not pending.exists():
        return
    job = read(pending)["job"]
    folder = work / "jobs" / job
    if not (folder / "raw.png").exists():
        raise ValueError(f"Unresolved request in {folder}. Check its status before moving {pending} "
                         "aside. No automatic retry.")
    inputs = read(folder / "request.json")["tiles"]
    tiles = [Tile.read(root, resource(t["name"])) for t in inputs]
    if [t.fingerprint for t in tiles] != [t["source"] for t in inputs]:
        raise ValueError(f"Sources changed during {job}. Review {pending} before continuing.")
    publish(work, job, tiles)
    pending.unlink()


def execute(work, tiles, args, colors, namespace):
    if args.tiling:
        tile = tiles[0]
        data, origin = tiling_reference(args, namespace, tile)
        reference = Image.open(io.BytesIO(data)) if data else None
        params, guide = tiling.request(tile.name.replace("_", " ").replace("/", " "), args.brief,
                                       args.model, args.quality, mode=args.tiling,
                                       reference=reference, seed=f"{namespace}:{tile.name}")
        extra = dict(tiling=dict(mode=args.tiling, version=tiling.VERSION, origin=origin,
                                 reference=digest(data) if data else None))
    else:
        params, guide = prepare(tiles, colors, args.brief, args.model, args.quality,
                                use_guide=namespace != "minecraft")
        extra = {}
    spec = dict(params=params, guide=digest(guide) if guide else None,
                tiles=[dict(name=t.name, source=t.fingerprint) for t in tiles], **extra)
    job = digest(encode(spec))
    folder = work / "jobs" / job
    raw = folder / "raw.png"
    key = os.environ.get("OPENAI_API_KEY", "").strip()
    if not raw.exists() and not key:
        raise ValueError("Set OPENAI_API_KEY in the environment for a paid build.")
    work.mkdir(parents=True, exist_ok=True)
    with (work / "pending.json").open("xb") as stream:
        stream.write(encode({"job": job}))
    save(folder / "request.json", encode(spec))
    if guide:
        save(folder / "guide.png", guide)
    paid = not raw.exists()
    if paid:
        print(f"Requesting {params['size']} {args.model} for {', '.join(t.name for t in tiles)}",
              flush=True)
        data, receipt = request_image(params, guide, key)
        save(raw, data)
        save(folder / "receipt.json", encode({**receipt, "sha256": digest(data)}))
    publish(work, job, tiles)
    (work / "pending.json").unlink()
    return paid


@dataclass
class Library:
    namespace: str
    work: Path
    models: dict
    blocks: dict
    tiles: dict
    covered: dict
    review: dict

    def target(self, name):
        return self.work / "textures" / (name + ".png")

    def status(self, name):
        if name in self.covered:
            return "Patch"
        if name in self.review:
            return "Review"
        target = self.target(name)
        if not target.exists():
            return "Gap"
        info = target.with_suffix(".json")
        if info.exists() and read(info)["source"] != self.tiles[name].fingerprint:
            return "Changed"
        return "Ready"


def inventory(args, work, packs, consumers):
    jars = mod_jars(args.client) if args.client else {}
    if args.mode == "original" and args.minecraft_jar:
        jars["minecraft"] = args.minecraft_jar
    libraries = {}
    # Collect consumers first. A texture can be used exclusively by a different mod.
    sources = {}
    with ExitStack() as stack:
        for ns, jar in [("coppermine", None), *sorted(jars.items())]:
            z = stack.enter_context(zipfile.ZipFile(jar)) if jar else None
            if ns == "minecraft" and ("version.json" not in z.namelist()
                                      or json.loads(z.read("version.json")).get("id") != "1.21.1"):
                raise ValueError("Expected a Minecraft 1.21.1 client JAR")
            sources[ns] = load_sources(args.assets, ns, z, packs, consumers)
        for ns, (models, blocks, root, covered) in sources.items():
            folder = work if ns == "coppermine" else work / "mods" / resource(ns)
            if args.action == "build" and args.namespace in ("all", ns):
                recover(folder, root)
            tiles, review = {}, {}
            names = set().union(*models.values())
            prefix = ns + ":block/"
            names.update(resource(ref[len(prefix):]) for ref in consumers if ref.startswith(prefix))
            if ns == "minecraft":
                # Destruction stages and fluids can be drawn directly by the game.
                # Inventory these without guessing their layout from a model.
                directory = "assets/minecraft/textures/block/"
                for path in root.root.namelist():
                    if path.startswith(directory) and path.endswith(".png"):
                        name = resource(path[len(directory):-4])
                        if name not in names:
                            review[name] = "No block model reference. Review renderer or atlas usage."
            covered = {name: p for name, p in covered.items() if name in names}
            for name in sorted(names - covered.keys()):
                try:
                    tile = Tile.read(root, name)
                except ValueError as exc:
                    review[name] = str(exc)
                    continue
                if ns != "coppermine" and tile.source is None:
                    # Mods can bind a dynamic sprite at runtime, e.g. Create's track overlay.
                    review[name] = "No static source in the mod JAR"
                else:
                    tiles[name] = tile
            libraries[ns] = Library(ns, folder, models, blocks, tiles, covered, review)
    return libraries


def collection_files(work, library):
    """Retain the full mod art during incremental block builds, even on older checkouts."""
    directory = work / "collection"
    manifest = directory / "manifest.json"
    if not manifest.exists():
        return
    info = read(manifest)

    def checked(path, expected):
        data = path.read_bytes()
        if digest(data) != expected:
            raise ValueError(f"Collection asset changed: {path}")
        return data

    if "icon" in info:
        yield "pack.png", checked(directory / "pack.png", info["icon"])
    for key, record in info["textures"].items():
        name = resource(key)
        if name.startswith("block/"):
            rel = name.removeprefix("block/")
            if rel in library.tiles:
                if not library.target(rel).is_file():
                    raise ValueError(f"Missing full-pack block: {rel}")
                continue
            if rel in library.covered:
                continue
            path = library.target(rel)
        else:
            path = directory / "textures" / (name + ".png")
        entry = f"assets/coppermine/textures/{name}.png"
        yield entry, checked(path, record["output"])
        if "metadata" in record:
            yield entry + ".mcmeta", checked(path.with_suffix(".png.mcmeta"), record["metadata"])


def package(work, libraries, filename, install):
    stream = io.BytesIO()
    packed = []
    with zipfile.ZipFile(stream, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        def write(name, data):
            # Fixed entry times keep a rebuild with unchanged pixels byte-identical.
            archive.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)

        description = "Copperline original collection" if "Original" in filename else "Copperline patch"
        if filename == PACK and (work / "collection/manifest.json").exists():
            description = "Copperline | Clockwork & copper"
        write("pack.mcmeta", encode({"pack": {"pack_format": 34, "description": description + " | 64x"}}))
        for entry, data in collection_files(work, libraries["coppermine"]):
            write(entry, data)
            if entry.startswith("assets/") and entry.endswith(".png"):
                packed.append(entry)
        for ns, lib in libraries.items():
            for name, tile in lib.tiles.items():
                path = lib.target(name)
                if not path.exists():
                    continue
                data = path.read_bytes()
                validate(tile, data)
                entry = f"assets/{ns}/textures/block/" + name + ".png"
                write(entry, data)
                if tile.metadata is not None:
                    write(entry + ".mcmeta", tile.metadata)
                packed.append(name)
    if not packed:
        print("No finished textures to package.")
        return
    data = stream.getvalue()
    # Repacking without one of the input archives must not silently drop a namespace.
    if (work / filename).exists():
        with zipfile.ZipFile(work / filename) as previous:
            missing = {n.split("/")[1] for n in previous.namelist() if n.startswith("assets/")} - libraries.keys()
            if missing:
                option = "--minecraft-jar" if "minecraft" in missing else "--client"
                raise ValueError(f"The existing pack includes other mods or vanilla {sorted(missing)}. "
                                 f"Pass {option} to retain them.")
    if install:
        target = install / "resourcepacks" / filename
        # Never silently replace another library or a pack with additional artwork.
        if target.exists() and target.read_bytes() != data:
            previous = work / "installed.sha256"
            if not previous.exists() or previous.read_text().strip() != digest(target.read_bytes()):
                raise ValueError(f"Another copy of {target} exists. Keep or move it before installing.")
        if not target.exists() or target.read_bytes() != data:
            save(target, data)
        if target.read_bytes() != data:
            raise ValueError(f"Could not verify installed bytes in {target}")
        save(work / "installed.sha256", digest(data).encode())
        print(f"Installed {target}. Selection and pack priority are unchanged.")
    save(work / filename, data)
    print(f"Packed {len(packed)} textures in {work / filename}")


def art_direction(args, packs):
    if args.mode == "original":
        return ("Copperline house palette. Dark petrol enamel #245454, warm sandstone #dcc6a1, "
                "aged brass #ca903e, ink #242d32 and oxidized turquoise #408e83. Keep the identity "
                "of each material. Use clipped octagonal corners, fine double pinstripes, and "
                "tiny diamond fasteners on crafted hardware. Design original ornament.")
    style = args.style_pack or next((p for p in packs if p.match("PureBDcraft*64x MC121.zip")), None)
    if style is None:
        style = next((Path.home() / "Downloads").glob("PureBDcraft*64x MC121.zip"), None)
    create = next((p for p in packs if "64x" in p.name and "Create 6 BDCraft" in p.name), None)
    print(f"Local color references: {style}, {create}")
    return palette(style) + " " + palette(create, machinery=True)


def import_sheet(args, work, libraries):
    """Describe or import a hand-authored sheet across namespaces. Never calls an API."""
    recipe = read(args.sheet_plan)
    if not isinstance(recipe, dict):
        raise ValueError("Expected a JSON material sheet recipe")
    names, brief = recipe.get("textures"), recipe.get("brief")
    if (not isinstance(names, list) or len(names) not in (1, 2, 3, 4, 5, 6, 9, 16)
            or not all(isinstance(n, str) for n in names) or len(set(names)) != len(names)
            or not isinstance(brief, str) or not brief.strip()):
        raise ValueError("Expected a brief and 1-6, 9 or 16 unique namespace:texture names")
    targets = []
    for name in names:
        ns, _, path = name.partition(":")
        lib = libraries.get(ns)
        tile = lib.tiles.get(path) if lib else None
        if (not tile or not tile.source or tile.metadata or tile.frames != 1
                or tile.alpha().getextrema() != (255, 255)):
            raise ValueError(f"Expected an opaque, static block texture: {name}")
        if lib.status(path) == "Changed" or (lib.work / "pending.json").exists():
            raise ValueError(f"Resolve changed artwork or pending requests for {name} first")
        targets.append((lib.target(path), tile))
    tiles = [t for _, t in targets]
    params, _ = prepare(tiles, art_direction(args, []), brief, args.model, args.quality, use_guide=False)
    if "doors" in recipe:
        leaves = door_sheets.pair_names(names)
        params["prompt"] = (brief + "\nPaint two whole 1:2 leaves, left to right: " + ", ".join(leaves)
                            + ". Continue the design across the waist. No horizontal divider.")
    print(f"{params['size']} PNG in reading order: {', '.join(names)}")
    print(params["prompt"])
    if args.action == "plan":
        return
    raw = args.sheet_art.read_bytes()
    with Image.open(io.BytesIO(raw), formats=["PNG"]) as image:
        if image.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("Expected an opaque texture sheet")
    spec = dict(recipe=recipe, prompt=params["prompt"], raw=digest(raw),
                sources={name: tile.fingerprint for name, tile in zip(names, tiles)})
    job = digest(encode(spec))
    folder = work / "sheets" / job
    files = {folder / "recipe.json": encode(spec), folder / "raw.png": raw}
    paintings = (door_sheets.split(raw, recipe, tiles) if "doors" in recipe
                 else split(raw, tiles, native_grid=True, cuts=recipe.get("cuts")))
    for (target, _), (tile, data) in zip(targets, paintings, strict=True):
        validate(tile, data)
        files[target] = data
        files[target.with_suffix(".json")] = encode(dict(source=tile.fingerprint, sheet=job,
                                                        output=digest(data)))
    save_import(files)


def save_import(files):
    # Check the entire batch first, including receipts. Repeating the same import is safe.
    for path, data in files.items():
        if path.exists() and path.read_bytes() != data:
            raise ValueError(f"Keeping existing {path}. Choose a new --out for this import.")
    for path, data in files.items():
        if not path.exists():
            save(path, data)


def import_workshop(args, work, library):
    from art.workshop_paintings import paintings

    originals = paintings(args.workshop)
    files, items = {}, {}
    for key, data in sorted(originals.items()):
        kind, name = key.split("/", 1)
        if kind == "item":
            base = args.assets / "textures" / (key + ".png")
            if not base.is_file() or base.with_suffix(".png.mcmeta").exists():
                raise ValueError(f"Expected a static Copperline item: {key}")
            items[key] = dict(source=digest(base.read_bytes()), output=digest(data))
            files[work / "collection/textures" / (key + ".png")] = data
        else:
            tile = library.tiles.get(name)
            if not tile or not tile.source or tile.metadata or library.status(name) == "Changed":
                raise ValueError(f"Expected a current static Copperline block: {key}")
            validate(tile, data)
            target = library.target(name)
            files[target] = data
            files[target.with_suffix(".json")] = encode(dict(source=tile.fingerprint, painting=key,
                                                            output=digest(data)))
    if items:
        files[work / "collection/manifest.json"] = encode(dict(textures=items))
    if (work / "pending.json").exists():
        raise ValueError("Resolve the pending Copperline request before importing paintings")
    save_import(files)
    print(f"Reused {len(originals)} Workshop paintings including {len(items)} items.")


def plan(args, libraries):
    jobs = []
    for ns, lib in libraries.items():
        if args.namespace not in ("all", ns):
            continue
        selected = select(lib.models, lib.blocks, args.block, args.texture,
                          lib.tiles.keys() | lib.covered.keys() | lib.review.keys())
        missing = []
        for name in sorted(selected):
            status = lib.status(name)
            if status == "Gap":
                missing.append(lib.tiles[name])
            elif status == "Changed":
                print(f"Source changed, preserving existing artwork: {ns}:{name}")
            elif status == "Review":
                print(f"Review {ns}:{name} - {lib.review[name]}")
        if args.tiling:
            for tile in [t for t in missing if not tileable(t)]:
                print(f"Not a static opaque face, left for sheets: {ns}:{tile.name}")
            missing = [t for t in missing if tileable(t)]
            if args.tiling == "periodic":
                for tile in [t for t in missing if not tiling_reference(args, ns, t)[0]]:
                    print(f"No reference to restyle, use --tiling-reference or cells: {ns}:{tile.name}")
                missing = [t for t in missing if tiling_reference(args, ns, t)[0]]
            sheets = [[tile] for tile in missing]
        else:
            sheets = list(batches(missing, lib.blocks, args.block))
        print(f"{ns}: {len(lib.models)} models, {len(selected)} selected, "
              f"{len(selected & lib.covered.keys())} patched, {len(missing)} missing "
              f"({sum(t.source is None for t in missing)} without art), {len(sheets)} sheet(s).")
        if (lib.work / "pending.json").exists():
            print("An unfinished request needs recovery before new work.")
        for tiles in sheets:
            jobs.append((lib, tiles))
            if args.action == "plan":
                mode = "edit" if ns != "minecraft" and tiles[0].source else "generate"
                if args.tiling:
                    origin = tiling_reference(args, ns, tiles[0])[1]
                    mode = f"tile {args.tiling}" + (f" from {origin}" if origin else "")
                print(f"  {mode}  " + ", ".join(t.name for t in tiles))
    return jobs


def gallery(args, libraries, consumers, work):
    from art.texture_report import report

    report(libraries, consumers, args, work)
    if args.minecraft_jar:
        # Do not replace the separate compatibility gallery during an original-only scan.
        return
    other = copy(args)
    other.mode = "original" if args.mode == "gaps" else "gaps"
    other.action = "scan"
    alternate = args.out.resolve() / ("original" if other.mode == "original" else "")
    if args.action == "scan" or not (alternate / "index.html").exists():
        users = defaultdict(set)
        print(f"\n{other.mode.capitalize()} collection")
        report(inventory(other, alternate, pack_paths(other), users), users, other, alternate)


def pack_paths(args):
    if not args.client or args.mode == "original":
        return []
    return sorted(p for p in (args.client / "resourcepacks").iterdir()
                  if p.name not in (PACK, "Copperline-Original-64x.zip"))


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", nargs="?", default="plan", choices=["plan", "build", "pack", "scan"])
    parser.add_argument("--client", type=Path, help="Client directory with resourcepacks and mods")
    parser.add_argument("--minecraft-jar", type=Path,
                        help="Include the Minecraft 1.21.1 client JAR in the original collection")
    parser.add_argument("--workshop", type=Path, help="Seed an original pack from verified Workshop paintings")
    parser.add_argument("--sheet-plan", type=Path, help="Original material sheet recipe for plan or pack")
    parser.add_argument("--sheet-art", type=Path, help="Local finished sheet to import with pack")
    parser.add_argument("--install", action="store_true", help="Copy/update this overlay in --client")
    parser.add_argument("--namespace", default="coppermine", help="Mod from scan, or all for a shared budget")
    parser.add_argument("--mode", choices=["gaps", "original"], default="gaps",
                        help="Respect installed patches or create a separate house collection")
    parser.add_argument("--block", help="Blockstate or model name, including inherited textures")
    parser.add_argument("--texture", help="Texture name or glob relative to the block texture folder")
    parser.add_argument("--brief", default="", help="Additional art direction for the selection")
    parser.add_argument("--max-requests", type=int, default=0, help="Maximum new paid calls, default 0")
    parser.add_argument("--model", default="gpt-image-2.6-sunburst")
    parser.add_argument("--quality", default="medium", choices=["low", "medium", "high"])
    parser.add_argument("--assets", type=Path, default=ASSETS, help="Root of the coppermine namespace")
    parser.add_argument("--out", type=Path, default=WORK, help="Local results, receipts and zip")
    parser.add_argument("--style-pack", type=Path, help="Local PureBDcraft 64x archive")
    parser.add_argument("--tiling", choices=["periodic", "cells"],
                        help="One seamless face per request: restyle a repeated reference, or "
                             "paint self-contained cells with mortar on every edge")
    parser.add_argument("--tiling-reference", type=Path,
                        help="Earlier pack ZIP or folder whose same-named faces periodic mode restyles")
    args = parser.parse_args(argv)
    if args.tiling and (args.action not in ("plan", "build") or args.sheet_plan or args.workshop):
        parser.error("Use --tiling with plan or build")
    if args.tiling_reference and args.tiling != "periodic":
        parser.error("--tiling-reference requires --tiling periodic")
    if args.workshop and (args.mode != "original" or args.action != "pack" or args.sheet_plan):
        parser.error("Use --workshop separately with pack --mode original")
    if args.sheet_plan or args.sheet_art:
        if (args.mode != "original" or not args.sheet_plan or args.action not in ("plan", "pack")
                or bool(args.sheet_art) != (args.action == "pack") or args.block or args.texture):
            parser.error("Use --mode original with plan --sheet-plan or pack --sheet-plan --sheet-art")
    if args.minecraft_jar and args.mode != "original":
        parser.error("--minecraft-jar requires --mode original")
    if args.max_requests < 0 or (args.max_requests and args.action != "build"):
        parser.error("Use a nonnegative --max-requests with build only")
    assets, work = args.assets.resolve(), args.out.resolve()
    if work.is_relative_to(assets) or assets.is_relative_to(work):
        raise ValueError("Choose a separate output folder outside the source assets")
    if args.install and (not args.client or args.action not in ("build", "pack")):
        parser.error("--install requires --client and build or pack")
    if (args.action == "scan" or args.namespace != "coppermine") and not args.client and not args.minecraft_jar:
        parser.error("Use --client to locate mods and resource packs")
    if args.namespace == "all" and (args.block or args.texture):
        parser.error("Select one namespace when filtering by block or texture")
    if args.mode == "original":
        work = work / "original"
    filename = "Copperline-Original-64x.zip" if args.mode == "original" else PACK
    packs = pack_paths(args)
    consumers = defaultdict(set)
    libraries = inventory(args, work, packs, consumers)
    if args.namespace not in libraries and args.namespace != "all":
        raise ValueError(f"No installed block models for {args.namespace!r}. Use scan to list mods.")
    if args.sheet_plan:
        import_sheet(args, work, libraries)
        if args.action == "plan":
            return
    if args.workshop:
        import_workshop(args, work, libraries["coppermine"])
    if args.action == "scan":
        gallery(args, libraries, consumers, work)
        return
    if args.action != "pack":
        jobs = plan(args, libraries)
        if args.action == "plan":
            return
        count = 0
        if jobs and args.max_requests:
            colors = art_direction(args, packs)
            for lib, tiles in jobs:
                if count >= args.max_requests:
                    break
                count += execute(lib.work, tiles, args, colors, lib.namespace)
        print(f"New image requests: {count}/{args.max_requests}")
    package(work, libraries, filename, args.client if args.install else None)
    if args.action == "build" and (args.client or args.minecraft_jar):
        gallery(args, libraries, consumers, work)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, RuntimeError, KeyError, zipfile.BadZipFile) as exc:
        raise SystemExit(str(exc)) from None
