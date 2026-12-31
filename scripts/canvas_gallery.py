"""Build and check contributor paintings from the pinned mod's finished 64x sprites."""
import argparse
import hashlib
import io
import json
from pathlib import Path
from uuid import RFC_4122, UUID
import zipfile

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
CATALOGUE = Path("art-and-assets/copper-canvas/gallery/contributors.json")
RESOURCES = Path("coppermine/src/main/resources")
VARIANTS = Path("data/coppermine/painting_variant/gallery")
PLACEABLE = Path("data/minecraft/tags/painting_variant/placeable.json")
ENGLISH = Path("assets/coppermine/lang/en_us.json")
TEXTURES = "assets/coppermine/textures/painting/gallery/"
PREFIX = "coppermine:gallery/"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read(path):
    return json.loads(path.read_bytes())


def catalogue(root=ROOT):
    """Check the data pack and vanilla tooltip keys against the contributor index."""
    data = root / RESOURCES
    tag = read(data / PLACEABLE)
    require(tag.get("replace", False) is False, "Gallery must append to vanilla placeables")
    lang = read(data / ENGLISH)
    entries = {}
    for work in read(root / CATALOGUE):
        key = work["id"]
        uid = UUID(key.removeprefix(PREFIX))
        require(uid.variant == RFC_4122 and uid.version == 4 and key == PREFIX + str(uid),
                f"Invalid gallery ID {key}")
        require(key not in entries, f"Duplicate gallery ID {key}")
        w, h = work["width"], work["height"]
        require(all(type(n) is int and 1 <= n <= 4 for n in (w, h)), f"Invalid dimensions for {key}")
        require(all(work[field].strip() for field in ("title", "concept", "execution"))
                and type(work["source"]) is int and work["source"] > 0, f"Missing credits or source for {key}")
        expected = {"asset_id": key, "width": w, "height": h}
        require(read(data / VARIANTS / f"{uid}.json") == expected, f"Variant mismatch for {key}")
        # HangingEntityItem uses ResourceLocation.toLanguageKey and keeps the slash.
        stem = f"painting.coppermine.gallery/{uid}"
        byline = f"Concept: {work['concept']} • Art: {work['execution']}"
        require(lang.get(stem + ".title") == work["title"] and lang.get(stem + ".author") == byline,
                f"Tooltip mismatch for {key}")
        entries[key] = work

    # This tag can also register unrelated paintings. Gallery registrations must be mandatory.
    placed = []
    for item in tag["values"]:
        name = item["id"] if isinstance(item, dict) else item
        if name.startswith(PREFIX):
            require(isinstance(item, str), f"Use a direct placeable entry for {name}")
            placed.append(name)
    require(entries and sorted(placed) == sorted(entries), "Gallery placeable inventory differs")
    stems = {key.removeprefix(PREFIX) for key in entries}
    for folder, ext in ((VARIANTS, ".json"), (TEXTURES, ".png")):
        paths = {p.relative_to(data / folder).as_posix() for p in (data / folder).rglob("*") if p.is_file()}
        require(paths == {uid + ext for uid in stems}, f"Unexpected or missing gallery file in {folder}")
    return entries


def sprites(size, only=None, root=ROOT):
    """Cap larger editions at 64 native pixels per block, without stretching."""
    selected = {name for name in only or () if name.startswith("coppermine:painting/gallery/")}
    if only and not selected:
        return {}
    require(type(size) is int and size > 0, "Invalid gallery edition")
    result = {}
    for key, work in catalogue(root).items():
        uid = key.removeprefix(PREFIX)
        name = f"coppermine:painting/gallery/{uid}"
        if only and name not in selected:
            continue
        selected.discard(name)
        path = TEXTURES + uid + ".png"
        raw = (root / RESOURCES / path).read_bytes()
        require(hashlib.sha256(raw).hexdigest() == work["sha256"], f"Changed painting {key}")
        w, h = work["width"], work["height"]
        with Image.open(io.BytesIO(raw), formats=["PNG"]) as image:
            require(not image.is_animated and image.size == (64*w, 64*h)
                    and image.convert("RGBA").getchannel("A").getextrema() == (255, 255),
                    f"Invalid static painting {key}")
            if size < 64:
                buf = io.BytesIO()
                image.resize((size*w, size*h), Image.Resampling.LANCZOS).save(buf, "PNG")
                raw = buf.getvalue()
        result[path] = raw
    require(not selected, f"Unknown gallery selection {sorted(selected)}")
    return result


def check_folder(out, expected):
    """Selective ZIPs may omit works, but must never include stale gallery files."""
    for path in (out / TEXTURES).rglob("*"):
        if path.is_file():
            member = path.relative_to(out).as_posix()
            require(member in expected and path.read_bytes() == expected[member],
                    f"Stale gallery file {member}. Use a fresh output folder.")


def verify(path, size, root=ROOT):
    expected = sprites(size, root=root)
    with zipfile.ZipFile(path) as archive:
        members = [n for n in archive.namelist() if n.startswith(TEXTURES) and not n.endswith("/")]
        require(sorted(members) == sorted(expected), "Unexpected, missing or repeated gallery member")
        for name, raw in expected.items():
            require(archive.read(name) == raw, f"Wrong gallery edition or content at {name}")
    print(f"Verified {len(expected)} contributor paintings at {size}x")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("zip", type=Path)
    parser.add_argument("size", type=int)
    args = parser.parse_args()
    verify(args.zip, args.size)
