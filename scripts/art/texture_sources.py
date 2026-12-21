"""Read only original sources matching the entire locked, offline CSV inventory."""
import csv

import guidance
from texture_inventory import ASSETS, HEADER, source_records


def verified_sources(inventory_path, minecraft_jar, mod_cache, assets=ASSETS):
    """Yield (CSV row of strings, original PNG bytes, original .mcmeta bytes or None).

    Check the complete snapshot before yielding any art. CSV hashes cover the PNG
    only. For sidecars the CSV records animation presence, not the original timing.
    """
    expected = {}
    with inventory_path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        if reader.fieldnames != list(HEADER):
            raise ValueError("Expected a texture_inventory CSV")
        for row in reader:
            key = f"{row['Namespace']}:{row['Texture']}"
            if key in expected:
                raise ValueError(f"Duplicate inventory resource {key}")
            expected[key] = row

    base, mods = guidance.lock_data("coppermine")
    records = source_records(minecraft_jar, mod_cache, assets, base["minecraft"], mods)
    if len(records) != len(expected):
        raise ValueError(f"Inventory has {len(expected)} rows but sources contain {len(records)} textures")
    for row, _, _ in records:
        key = f"{row[0]}:{row[2]}"
        if key not in expected:
            raise ValueError(f"Missing inventory resource {key}")
        if None in expected[key]:
            raise ValueError(f"Extra inventory fields for {key}")
        for column, value in zip(HEADER, row, strict=True):
            if expected[key][column] != str(value):
                raise ValueError(f"Inventory {column} mismatch for {key}")
    for row, data, metadata in records:
        yield expected[f"{row[0]}:{row[2]}"], data, metadata
