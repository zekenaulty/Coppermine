"""Read the pinned village parents for offline replays."""
import gzip
import hashlib
from pathlib import Path
import zlib

from authoring_io import load

PARENTS = load(Path(__file__).with_name("village_parents.json"))


def payload_digest(path):
    try:
        return hashlib.sha256(gzip.decompress(path.read_bytes())).hexdigest()
    except (OSError, EOFError, zlib.error) as error:
        raise ValueError(f"Missing or unreadable NBT parent: {path}") from error


def check_sources(paths, expected, *, stairs=None):
    """Compare uncompressed payloads as one complete edition. A partial migration fails."""
    if set(paths) != set(expected):
        raise ValueError(f"Unexpected parent inventory: {sorted(set(paths) ^ set(expected))}")
    editions = {"mycraft", "coppermine"}
    if stairs is not None:
        if not stairs.keys() <= expected.keys():
            raise ValueError("Unknown stair parent")
        editions.add("stairs")
        expected = {key: dict(pins, stairs=stairs[key]["payload"] if key in stairs else pins["coppermine"])
                    for key, pins in expected.items()}
    # The sealed forge replaces a single workshop and its embedded copy.
    # Every other lot must still match the most recent complete edition.
    if any("sealed" in pins for pins in expected.values()):
        editions.add("sealed")
        previous = "stairs" if stairs is not None else "coppermine"
        expected = {key: dict(pins, sealed=pins.get("sealed", pins[previous]))
                    for key, pins in expected.items()}
    for key, path in paths.items():
        actual = payload_digest(path)
        editions = {edition for edition in editions if expected[key][edition] == actual}
        if not editions:
            raise ValueError(f"Changed or mixed parent. Recheck protected cells for {key}")
    if "sealed" in editions:
        return "sealed"
    if "stairs" in editions:
        return "stairs"
    return "coppermine" if "coppermine" in editions else "mycraft"
