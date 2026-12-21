"""Inventory original PNGs in Minecraft, Copperline source and the locked game mods, offline."""
import argparse
import csv
from io import BytesIO
import json
from pathlib import Path
import re
from zipfile import BadZipFile, ZipFile

from PIL import Image

import guidance
from art.mod_sources import resource
from art.texture_sheets import digest

HEADER = ("Namespace", "Category", "Texture", "Width", "Height", "Animated", "Review", "Source", "SHA-256")
ASSETS = guidance.ROOT / "coppermine/src/main/resources/assets/coppermine/textures"


def review(category, width, height, animated):
    if category in {"gui", "entity", "models", "font", "trims", "faces"} or (width != height and not animated):
        return "Check UV layout"
    if animated:
        return "Preserve animation"
    if category == "block":
        return "Inspect in model and tile"
    if category == "item":
        return "Check inventory silhouette"
    return "Check in context"


def source_records(minecraft_jar, mod_cache, assets, version, mods):
    """Read each PNG once. Keep original compressed bytes and sidecars with the checked row."""
    rows = {}

    def add(namespace, name, origin, data, metadata):
        key = f"{namespace}:{resource(name)}"
        if key in rows:
            raise ValueError(f"Duplicate texture {key} in {origin} and {rows[key][0][-2]}")
        category = name.split("/", 1)[0]
        info = json.loads(metadata) if metadata is not None else {}
        if not isinstance(info, dict) or not isinstance(info.get("animation", {}), dict):
            raise ValueError(f"Invalid texture metadata for {key}")
        animated = "animation" in info
        with Image.open(BytesIO(data), formats=["PNG"]) as image:
            width, height = image.size
            image.verify()
        row = (namespace, category, name, width, height, animated,
               review(category, width, height, animated), origin, digest(data))
        rows[key] = row, data, metadata

    def scan(jar, origin):
        if len(jar.infolist()) != len(jar.NameToInfo):
            raise ValueError(f"Duplicate archive member in {origin}")
        for entry in jar.infolist():
            match = re.fullmatch(r"assets/([a-z0-9_.-]+)/textures/(.+)\.png", entry.filename)
            if match:
                sidecar = entry.filename + ".mcmeta"
                add(*match.groups(), origin, jar.read(entry), jar.read(sidecar) if sidecar in jar.NameToInfo else None)

    with ZipFile(minecraft_jar) as jar:
        if "version.json" not in jar.NameToInfo or json.loads(jar.read("version.json")).get("id") != version:
            raise ValueError(f"Expected the Minecraft {version} client JAR")
        scan(jar, minecraft_jar.name)
        if not any(key.startswith("minecraft:") for key in rows):
            raise ValueError(f"No Minecraft client textures in {minecraft_jar}")

    # Never enumerate every cached JAR. Old releases and local overrides are not pack inputs.
    for mod in mods:
        path = mod_cache / mod["filename"]
        if guidance.digest(path) != mod["sha256"]:
            raise ValueError(f"SHA-256 mismatch: {path}")
        with ZipFile(path) as jar:
            scan(jar, path.name)

    sources = sorted(assets.rglob("*.png"))
    if not sources:
        raise ValueError(f"No Copperline source textures in {assets}")
    for path in sources:
        sidecar = path.with_suffix(".png.mcmeta")
        name = path.relative_to(assets).with_suffix("").as_posix()
        add("coppermine", name, "Coppermine source", path.read_bytes(), sidecar.read_bytes() if sidecar.exists() else None)
    return [rows[key] for key in sorted(rows)]


def inventory(minecraft_jar, mod_cache, assets, version, mods):
    return [row for row, _, _ in source_records(minecraft_jar, mod_cache, assets, version, mods)]


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft-jar", required=True, type=Path, help="Minecraft Java client JAR for the locked version")
    parser.add_argument("--mod-cache", type=Path, default=guidance.ROOT / ".local/mod-cache/coppermine",
                        help="Folder containing the JARs named by coppermine/mods.lock.json")
    parser.add_argument("--out", type=Path, required=True, help="New CSV path. Existing files are preserved.")
    args = parser.parse_args(argv)
    base, mods = guidance.lock_data("coppermine")
    rows = inventory(args.minecraft_jar, args.mod_cache, ASSETS, base["minecraft"], mods)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with args.out.open("x", encoding="utf-8-sig", newline="") as output:
        writer = csv.writer(output)
        writer.writerow(HEADER)
        writer.writerows(rows)
    print(f"{len(rows)} PNG paths, {len({row[-1] for row in rows})} distinct PNG hashes in {args.out}")


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, OSError, ValueError, SyntaxError) as error:
        raise SystemExit(str(error)) from None
