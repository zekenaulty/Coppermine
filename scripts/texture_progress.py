"""Compare an original pack or layered preview to texture_inventory and plan offline art batches."""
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
from art import wall_art
from art.inherited_materials import inherited_step
from art.texture_sheets import digest
from art.workshop_paintings import paintings
from texture_inventory import HEADER

PRIMARY = "Copperline-Original-64x.zip"
COLUMNS = ("Batch", "Family", "Series", "Resource", "Status", "Provenance", "NextStep",
           "Tier", "EffectiveTier", "Parent", "Reason", "SourceCopies",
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
        if ns in ("create", "coppermine"):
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
            sidecar = pack.read(meta) if meta in pack.NameToInfo else None
            animated = sidecar is not None and "animation" in json.loads(sidecar)
            meta_hash = digest(sidecar) if sidecar is not None else None
            textures[f"{ns}:{name}"] = digest(data), animated, meta_hash, image.size
    if not textures:
        raise ValueError("No texture PNGs in pack")
    return textures


def _unique(pairs):
    obj = dict(pairs)
    if len(obj) != len(pairs):
        raise ValueError("Duplicate key in layer manifest")
    return obj


def verify_workshop(name, entries):
    record = entries[name]
    method = record["method"]
    if method in {"restored workshop block", "restored workshop animation"}:
        if (not name.startswith("assets/coppermine/textures/block/")
                or record["legacy_output"] != record["output"]["64"]
                or ("metadata" in record) != (method == "restored workshop animation")):
            raise ValueError(f"Workshop block receipt mismatch: {name}")
        return
    if (not name.startswith("assets/coppermine/textures/item/")
            or method not in {"restored workshop item", "restored workshop tint"}
            or record["output"]["16"] != record["source"] or "metadata" in record):
        raise ValueError(f"Workshop item receipt mismatch: {name}")
    if method == "restored workshop tint" or "pair" in record:
        other = entries.get(record.get("pair"), {})
        if (other.get("pair") != name or {method, other.get("method")} !=
                {"restored workshop tint", "restored workshop item"} or
                any(record[key] != other[key] for key in ("cell", "sheet", "material", "revision", "request"))):
            raise ValueError(f"Broken Workshop tint pair: {name}")


def layers(source, pack, targets, actual):
    """Bind classifications to the selected preview ZIP. Larger tiers can contain 64x fallbacks."""
    manifest = pack.parent / "layer-manifest.json"
    if not manifest.is_file():
        return {}
    receipt = json.loads(manifest.read_bytes(), object_pairs_hook=_unique)
    if receipt["inventory"] != digest(source.read_bytes()):
        raise ValueError("Layer manifest inventory hash mismatch")
    archive = digest(pack.read_bytes())
    tiers = [int(t) for t, record in receipt["tiers"].items() if record["sha256"] == archive]
    if len(tiers) != 1 or tiers[0] not in (16, 32, 64, 256, 512):
        raise ValueError("No unique layer tier for this archive hash")
    size = tiers[0]
    label = re.fullmatch(r"Copperline-Original-([0-9]+)x\.zip", pack.name)
    if label and int(label[1]) != size:
        raise ValueError("Layer archive name does not match the recorded tier")
    tier = receipt["tiers"][str(size)]
    painted = receipt["painting_tiers"][str(size)]
    entries = receipt["entries"]
    names = {key: f"assets/{row['Namespace']}/textures/{row['Texture']}.png" for key, row in targets.items()}
    if entries.keys() != set(names.values()) or actual.keys() - targets.keys():
        raise ValueError("Layer manifest and pack paths do not match inventory")
    if dict(Counter(entry["method"] for entry in entries.values())) != receipt["counts"]:
        raise ValueError("Layer method counts do not match entries")
    dedicated = {name for name, entry in entries.items() if entry["method"] == "dedicated painting"}
    if painted["sizes"].keys() != dedicated:
        raise ValueError("Painting tier and layer methods disagree")

    from art import chart_materials, drafting, optics_materials, sky_materials, tidal_materials
    optics_materials.verify(entries)
    tidal_materials.verify(entries)
    sky_materials.verify(entries)
    chart_materials.verify(entries)
    drafting.verify(entries)

    result = {}
    fluids = {key: entries[name] for key, name in names.items() if entries[name]["method"] == "fitted fluid"}
    if fluids:
        from art import fluid_materials

        pairs = {(record["sheet"], record["selection"]) for record in fluids.values()}
        if fluids.keys() != fluid_materials.PROFILES.keys() or len(pairs) != 1:
            raise ValueError("Incomplete or inconsistent ripple sheet receipts")
        if not all(re.fullmatch("[0-9a-f]{64}", h) for h in next(iter(pairs))):
            raise ValueError("Invalid ripple receipt")
    for key, name in names.items():
        record = entries[name]
        method = record["method"]
        if record["source"] != targets[key]["SHA-256"]:
            raise ValueError(f"Layer source mismatch: {name}")
        if method == "inherited":
            if key in actual or "output" in record or not record.get("reason"):
                raise ValueError(f"Invalid inherited layer: {name}")
            result[key] = (method, size, "", "", record["reason"])
            continue
        if key not in actual:
            raise ValueError(f"Missing packed layer: {name}")
        output, animated, metadata, dimensions = actual[key]
        if record.get("metadata") != metadata or str(animated) != targets[key]["Animated"]:
            raise ValueError(f"Layer metadata mismatch: {name}")
        if method.startswith("native "):
            dims = [int(targets[key][k]) for k in ("Width", "Height")]
            if (record.get("native") != dims or list(dimensions) != dims or
                    any(record["output"][str(s)] != output for s in (16, 32, 64)) or
                    (method == "native station painting" and output != record["source"])):
                raise ValueError(f"Native material mismatch: {name}")
            result[key] = (method, size, "native", "", "")
            continue
        effective = painted["sizes"].get(name, min(size, 64))
        if method == optics_materials.METHOD and dimensions != (16*effective,)*2:
            raise ValueError(f"Changed spyglass dimensions: {name}")
        if method in (sky_materials.METHOD, tidal_materials.METHOD, chart_materials.METHOD):
            # Archives before measured face support always use 64x on the two high tiers.
            effective = size if record.get("pixels", 64) >= size else 64
        if method in (sky_materials.METHOD, tidal_materials.METHOD):
            material = sky_materials if method == sky_materials.METHOD else tidal_materials
            expected = tuple(n * effective // 16 for n in material.SOURCES[name][0])
            if dimensions != expected:
                raise ValueError(f"Changed {method} dimensions: {name}")
        if method == chart_materials.METHOD:
            side = chart_materials.SOURCES[name][0] * effective // 16
            if dimensions != (side, side):
                raise ValueError(f"Changed map dimensions: {name}")
        if method == drafting.BOARD_METHOD:
            effective = size if record["pixels"] >= size else 64
            side = drafting.BOARDS[name][0] * effective // 16
            if dimensions != (side, side):
                raise ValueError(f"Changed blueprint UV sheet: {name}")
        if method == "original wall art":
            w, h = (int(targets[key][k]) for k in ("Width", "Height"))
            cols, rows = w // 16, h // 16
            l, t, r, b = wall_art.measured_box(record["box"])
            if (not name.startswith("assets/minecraft/textures/painting/") or metadata is not None
                    or w not in (16, 32, 48, 64) or h not in (16, 32, 48, 64)
                    or record["blocks"] != [cols, rows]
                    or record["pixels"] != wall_art.detail_limit(r-l, b-t, cols, rows)
                    or not all(re.fullmatch("[0-9a-f]{64}", record[k]) for k in ("sheet", "selection"))):
                raise ValueError(f"Invalid gallery receipt: {name}")
            effective = size if record["pixels"] >= size else 64
            if dimensions != (cols*effective, rows*effective):
                raise ValueError(f"Changed wall painting dimensions: {name}")
        if effective not in {size, min(size, 64)} or (name in dedicated and dimensions[0] != effective):
            raise ValueError(f"Invalid effective tier: {name}")
        # The manifest gives individual PNG hashes only for the core three sizes.
        # Native high-resolution paintings are bound by the entire archive digest above.
        if effective <= 64 and record["output"][str(effective)] != output:
            raise ValueError(f"Layer output mismatch: {name}")
        parent = record.get("parent", "")
        if method in {"painted wood variant", "painted dye variant"}:
            ns, _, path = parent.partition(":")
            if ns != "minecraft" or f"assets/minecraft/textures/block/{path}.png" not in dedicated:
                raise ValueError(f"Missing variant painting: {name}")
        if method == "fitted fluid":
            width, frames = fluid_materials.layout(key)
            side = width * effective // 16
            if (dimensions != (side, side * frames) or animated != (frames > 1)
                    or (int(targets[key]["Width"]), int(targets[key]["Height"])) != (width, width*frames)):
                raise ValueError(f"Invalid fluid strip: {name}")
        if method.startswith("restored workshop "):
            verify_workshop(name, entries)
        if method == "fitted entity" and record["material"] != receipt["materials"]:
            raise ValueError(f"Fitted material mismatch: {name}")
        result[key] = (method, size, effective, parent, "")
    at_target = sum(row[2] == size for row in result.values())
    masters = sum(n == size for n in painted["sizes"].values())
    native = sum(row[2] == "native" for row in result.values())
    if (native != tier.get("native", 0)
            or (at_target, len(actual) - at_target - native) != (tier["at_target"], tier["fallback_64"])
            or (masters, len(dedicated) - masters) != (painted["at_target"], painted["fallback"])):
        raise ValueError("Layer tier totals do not match effective sizes")
    return result


def next_step(status, mismatch, method, layered):
    if mismatch:
        return "Review animation metadata"
    if layered and method == "original wall art":
        return "Review in-world painting"
    if layered and method.startswith("native "):
        return "Check native renderer"
    if layered and method.startswith("restored workshop "):
        return "Review restored Workshop sprite"
    if status == "Identical":
        return "Review unchanged source"
    if status == "Missing":
        return "Review inherited resource" if layered else "Plan artwork"
    if not layered or method == "dedicated painting":
        return ""
    if method in {"painted wood variant", "painted dye variant"}:
        return "Review painted variant"
    if method.startswith(("fitted ", "workshop-")):
        return "Review fitted artwork"
    return "Plan dedicated artwork"


def provenance(root, key, output, collection, workshop):
    """Receipts hint at origin only when the recorded output is actually in the ZIP."""
    ns, name = key.split(":")
    if ns == "coppermine" and workshop.get(name) == output:
        return "Workshop painting"
    record = collection.get(name, {}) if ns == "coppermine" else {}
    if name.startswith("block/"):
        folder = root if ns == "coppermine" else root / "mods" / ns
        path = folder / "textures" / (name[6:] + ".json")
        if path.is_file():
            record = json.loads(path.read_bytes())
    if not isinstance(record, dict) or record.get("output") != output:
        return "Unknown"
    if ns == "coppermine" and record.get("painting") == name:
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
    try:
        records = layers(source, pack, targets, actual)
    except (KeyError, AttributeError, TypeError) as exc:
        raise ValueError(f"Invalid layer manifest: {exc}") from exc
    manifest = root / "collection/manifest.json"
    collection = json.loads(manifest.read_bytes())["textures"] if not records and manifest.is_file() else {}
    originals = {key: digest(data) for key, data in paintings(workshop).items()} if not records and workshop else {}
    sources = Counter(row["SHA-256"] for row in targets.values())
    outputs = Counter(actual[key][0] for key in targets.keys() & actual.keys())
    rows = []
    for key, row in targets.items():
        group, series = family(row["Namespace"], row["Texture"])
        output, animated, _, _ = actual.get(key, ("", "", None, None))
        status = "Missing" if not output else "Identical" if output == row["SHA-256"] else "Different"
        if records:
            origin, tier, effective, parent, reason = records[key]
        else:
            tier = effective = parent = reason = ""
            origin = provenance(root, key, output, collection, originals) if output else ""
        check = "Mismatch" if output and str(animated) != row["Animated"] else ""
        step = next_step(status, check, origin, bool(records))
        if records and status == "Missing" and origin == "inherited":
            step = inherited_step(row["Namespace"], row["Texture"], reason)
        rows.append(dict(row, Resource=key, Family=group, Series=series, Status=status, Provenance=origin,
                         Tier=tier, EffectiveTier=effective, Parent=parent, Reason=reason,
                         NextStep=step,
                         SourceCopies=sources[row["SHA-256"]], PackCopies=outputs[output],
                         PackAnimated=animated, AnimationCheck=check, **{"PackSHA-256": output}))

    def order(row):
        return (not row["NextStep"], FAMILIES.index(row["Family"]),
                row["Namespace"] != "minecraft", row["Namespace"], row["Category"], row["Animated"],
                row["Review"], row["Series"], row["NextStep"], row["Reason"])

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
    if rows[0]["Tier"]:
        tier = rows[0]["Tier"]
        native = sum(r["EffectiveTier"] == "native" for r in matched)
        fallbacks = sum(r["EffectiveTier"] != tier for r in matched) - native
        print(f"Verified {tier}x archive: {len(matched)-fallbacks-native} at target, "
              f"{fallbacks} at 64x fallback, {native} native layouts")
        for method, n in sorted(Counter(r["Provenance"] for r in rows).items()):
            print(f"Layer: {method} {n}")
        inheritance = Counter(r["NextStep"] for r in rows if r["Provenance"] == "inherited")
        for step, n in sorted(inheritance.items()):
            print(f"Inherited action: {step} {n}")
    else:
        for method, n in sorted(Counter(r["Provenance"] for r in matched).items()):
            print(f"Receipt hint: {method} {n}")
    for group in FAMILIES:
        subset = [r for r in rows if r["Family"] == group]
        if subset:
            print(f"{group}: {sum(r['Status'] != 'Missing' for r in subset)}/{len(subset)} paths")
    pending = [r for r in rows if r["Batch"]]
    print(f"{len(pending)} paths in {len({r['Batch'] for r in pending})} art and review batches")
    print("Path and byte counts only. Review artwork, UVs, alpha and animation separately.")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inventory", type=Path, required=True, help="Input CSV from texture_inventory.py")
    parser.add_argument("--original", type=Path, required=True,
                        help="Workspace or layered preview directory (64x), or a specific tier ZIP")
    parser.add_argument("--workshop", type=Path, help="Verify painting hashes for workspaces without a layer manifest")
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
