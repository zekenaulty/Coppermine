"""Compare an original 64x ZIP to texture_inventory and plan offline review batches."""
import argparse
from collections import Counter
import csv
from io import BytesIO
import json
from pathlib import Path
import re
from zipfile import BadZipFile, ZipFile

from PIL import Image

from art.mod_sources import resource
from art.texture_sheets import digest
from art.workshop_paintings import paintings
from texture_inventory import HEADER

PRIMARY = "Copperline-Original-64x.zip"
COLUMNS = ("Batch", "Family", "Series", "Resource", "Status", "Provenance", "SourceCopies",
           "PackCopies", "PackSHA-256", "PackAnimated", "AnimationCheck", *HEADER)
FAMILIES = ("Terrain", "Timber", "Masonry", "Metals", "Agriculture", "Create", "Copperline",
            "Other blocks", "Items", "Entities and armor", "Interface", "Other")
# Planning hints only. A batch still needs model, alpha, UV and animation checks.
GROUPS = (
    ("Metals", "ore", "ore"),
    ("Metals", "metal", "copper iron gold diamond netherite emerald redstone lapis coal amethyst"),
    ("Masonry", "brickwork", "bricks brick tiles"),
    ("Masonry", "dressed stone", "cobblestone cobbled polished chiseled cut smooth pillar sandstone quartz"),
    ("Terrain", "suspicious gravel", "suspicious_gravel"),
    ("Terrain", "suspicious sand", "suspicious_sand"),
    ("Terrain", "earth", "dirt mud gravel clay"),
    ("Terrain", "grass", "grass_block podzol"),
    ("Terrain", "frost", "ice snow"),
    ("Terrain", "sand", "sand"),
    ("Terrain", "rock", "stone granite diorite andesite deepslate tuff calcite netherrack basalt bedrock"),
    ("Terrain", "surface", "moss_block mycelium"),
    ("Timber", "framing", "log wood stem hyphae planks bookshelf barrel fence door trapdoor"),
    ("Agriculture", "crops", "wheat carrots potatoes beetroots melon pumpkin farmland cocoa hay sweet_berry"),
    ("Agriculture", "foliage", "leaves sapling grass fern flower bush vine roots mushroom tulip azalea bamboo"),
)


def family(ns, path):
    kind, _, name = path.partition("/")
    stem = name.split("/")[0].split("_")[0] or kind
    if kind == "block":
        if ns in ("create", "mycraft"):
            return ("Create" if ns == "create" else "Copperline"), stem
        if ns == "minecraft":
            for species in "dark_oak oak birch spruce jungle acacia mangrove cherry crimson warped bamboo".split():
                if f"_{species}_" in f"_{name}_" and not name.endswith(("_leaves", "_sapling")):
                    return "Timber", species
        for group, series, terms in GROUPS:
            if any(f"_{term}_" in f"_{name}_" for term in terms.split()):
                return group, series
        return "Other blocks", stem
    if kind == "item":
        return "Items", stem
    if kind in ("entity", "models", "trims"):
        return "Entities and armor", name.split("/")[0]
    if kind in ("gui", "icons", "faces", "font", "slot", "tasks"):
        return "Interface", name.split("/")[0]
    return "Other", kind


def inventory(path):
    rows = {}
    with path.open(encoding="utf-8-sig", newline="") as source:
        reader = csv.DictReader(source)
        if reader.fieldnames != list(HEADER):
            raise ValueError("Expected a texture_inventory CSV")
        for row in reader:
            ns, name = row["Namespace"], row["Texture"]
            if (None in row or not all(row.values()) or "/" in ns or row["Category"] != name.split("/")[0]
                    or row["Animated"] not in ("True", "False") or not re.fullmatch("[a-f0-9]{64}", row["SHA-256"])):
                raise ValueError(f"Invalid inventory row {reader.line_num}")
            key = f"{resource(ns)}:{resource(name)}"
            if key in rows:
                raise ValueError(f"Duplicate inventory resource {key}")
            rows[key] = row
    if not rows:
        raise ValueError("Empty texture inventory")
    return rows


def packed(path):
    textures = {}
    with ZipFile(path) as pack:
        if len(pack.namelist()) != len(pack.NameToInfo):
            raise ValueError("Duplicate ZIP entry")
        if "pack.mcmeta" not in pack.NameToInfo or json.loads(pack.read("pack.mcmeta"))["pack"]["pack_format"] != 34:
            raise ValueError("Expected a Minecraft 1.21.1 resource pack")
        for entry in pack.namelist():
            match = re.fullmatch(r"assets/([^/]+)/textures/(.+)\.png", entry)
            if not match:
                continue
            ns, name = map(resource, match.groups())
            data = pack.read(entry)
            with Image.open(BytesIO(data), formats=["PNG"]) as image:
                image.verify()
            meta = entry + ".mcmeta"
            animated = meta in pack.NameToInfo and "animation" in json.loads(pack.read(meta))
            textures[f"{ns}:{name}"] = digest(data), animated
    if not textures:
        raise ValueError("No texture PNGs in pack")
    return textures


def provenance(root, key, output, collection, workshop):
    """Receipts hint at origin only when the recorded output is actually in the ZIP."""
    ns, name = key.split(":")
    if ns == "mycraft" and workshop.get(name) == output:
        return "Workshop painting"
    record = collection.get(name, {}) if ns == "mycraft" else {}
    if name.startswith("block/"):
        folder = root if ns == "mycraft" else root / "mods" / ns
        path = folder / "textures" / (name[6:] + ".json")
        if path.is_file():
            record = json.loads(path.read_bytes())
    if not isinstance(record, dict) or record.get("output") != output:
        return "Unknown"
    if ns == "mycraft" and record.get("painting") == name:
        return "Workshop painting"
    if record.get("sheet"):
        return "Imported sheet"
    if record.get("job"):
        return "Generated"
    return "Inherited/other"


def checklist(source, original, workshop=None):
    pack = original / PRIMARY if original.is_dir() else original
    root = pack.parent
    targets, actual = inventory(source), packed(pack)
    manifest = root / "collection/manifest.json"
    collection = json.loads(manifest.read_bytes())["textures"] if manifest.is_file() else {}
    originals = {key: digest(data) for key, data in paintings(workshop).items()} if workshop else {}
    sources = Counter(row["SHA-256"] for row in targets.values())
    outputs = Counter(actual[key][0] for key in targets.keys() & actual.keys())
    rows = []
    for key, row in targets.items():
        group, series = family(row["Namespace"], row["Texture"])
        output, animated = actual.get(key, ("", ""))
        status = "Missing" if not output else "Identical" if output == row["SHA-256"] else "Different"
        origin = provenance(root, key, output, collection, originals) if output else ""
        check = "Mismatch" if output and str(animated) != row["Animated"] else ""
        rows.append(dict(row, Resource=key, Family=group, Series=series, Status=status, Provenance=origin,
                         SourceCopies=sources[row["SHA-256"]], PackCopies=outputs[output],
                         PackAnimated=animated, AnimationCheck=check, **{"PackSHA-256": output}))

    def order(row):
        return (row["Status"] == "Different" and not row["AnimationCheck"], FAMILIES.index(row["Family"]),
                row["Namespace"] != "minecraft", row["Namespace"], row["Category"], row["Animated"],
                row["Review"], row["Series"])

    rows.sort(key=lambda row: (order(row), row["Resource"]))
    batch, count, previous = 0, 0, None
    for row in rows:
        group = order(row)
        if group[0]:
            row["Batch"] = ""
            continue
        if group != previous or count == 6:
            batch += 1
            previous, count = group, 0
        count += 1
        row["Batch"] = batch
    return rows, sorted(actual.keys() - targets.keys())


def summary(rows, extras):
    matched = [r for r in rows if r["Status"] != "Missing"]
    identities = sum(r["Status"] == "Identical" for r in matched)
    print(f"{len(matched)}/{len(rows)} exact paths, {len(rows)-len(matched)} missing, {len(extras)} outside inventory")
    print(f"{identities} byte-identical to source, {len(matched)-identities} different PNG bytes, "
          f"{sum(bool(r['AnimationCheck']) for r in matched)} animation flag mismatches")
    for label, key, subset in (("Source", "SHA-256", rows), ("Matched pack", "PackSHA-256", matched)):
        counts = Counter(r[key] for r in subset)
        print(f"{label}: {len(counts)} distinct PNG hashes, {sum(n > 1 for n in counts.values())} shared groups")
    for method, n in sorted(Counter(r["Provenance"] for r in matched).items()):
        print(f"Receipt hint: {method} {n}")
    for group in FAMILIES:
        subset = [r for r in rows if r["Family"] == group]
        if subset:
            print(f"{group}: {sum(r['Status'] != 'Missing' for r in subset)}/{len(subset)} paths")
    print(f"{len({r['Batch'] for r in rows if r['Batch']})} review batches for missing, unchanged or mismatched paths")
    print("Path and byte counts only. Review artwork, UVs, alpha and animation separately.")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inventory", type=Path, required=True, help="Input CSV from texture_inventory.py")
    parser.add_argument("--original", type=Path, required=True, help="Original workspace directory or built ZIP")
    parser.add_argument("--workshop", type=Path, help="Optional Workshop ZIP to verify painting hashes")
    parser.add_argument("--out", type=Path, help="New checklist CSV. Numbered groups are review batches of up to six.")
    args = parser.parse_args(argv)
    rows, extras = checklist(args.inventory, args.original, args.workshop)
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        with args.out.open("x", encoding="utf-8-sig", newline="") as output:
            writer = csv.DictWriter(output, fieldnames=COLUMNS)
            writer.writeheader()
            writer.writerows(rows)
    summary(rows, extras)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, BadZipFile, csv.Error, KeyError) as error:
        raise SystemExit(str(error)) from None
