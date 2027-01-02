"""Lossless, provider-bound Copper & Canvas repairs for selected icons, UVs and strips.

Keep these plates separate from the painting they refine. A legacy library or
another edition continues to use the painter. No inference from filenames, color
keys or vanilla silhouettes. The plan pins each approved plate record.
"""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path

from PIL import Image


PLAN = Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas/plans/native-repairs.json"
DIRECTORY = "masters/copper_canvas/repairs"
KIND = "native_repair"
SIZES = (16, 32, 64)
# Coordinates measured in units of the original provider's entire texture.
ORIGINS = {16: (4, 2), 32: (4, 0), 64: (0, 0)}


def digest(data):
    return sha256(data).hexdigest() if data is not None else None


def encode(image):
    buffer = BytesIO()
    image.save(buffer, "PNG")
    return buffer.getvalue()


def decode(data, size):
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.mode != "RGBA" or image.size != size or image.is_animated:
            raise ValueError(f"Expected a single RGBA image of size {size}")
        plain = Image.frombytes("RGBA", size, image.tobytes())
    if encode(plain) != data:
        raise ValueError("Expected a plain PNG from the pinned encoder")
    return plain


def box(width, height, size):
    x, y = ORIGINS[size]
    scale = size // 16
    return x * width, y * height, (x + scale) * width, (y + scale) * height


def bundle(resource, provider, metadata, editions):
    """Assemble the three accepted, unscaled cells into one checkpoint master."""
    if editions.keys() != set(SIZES):
        raise ValueError(f"Expected {SIZES} for {resource}")
    with Image.open(BytesIO(provider), formats=["PNG"]) as source:
        w, h = source.size
    sheet = Image.new("RGBA", (6 * w, 4 * h))
    for size in SIZES:
        scale = size // 16
        cell = decode(editions[size], (w * scale, h * scale))
        colors = cell.getcolors(cell.width * cell.height)
        if {a for _, (_, _, _, a) in colors} not in ({255}, {0, 255}):
            raise ValueError(f"Expected nonempty binary alpha for {resource} at {size}")
        if any(a == 0 and (r or g or b) for _, (r, g, b, a) in colors):
            raise ValueError(f"Hidden color in {resource} at {size}")
        sheet.paste(cell, box(w, h, size))
    data = encode(sheet)
    record = dict(kind=KIND, layout="repair-1", resource="copper_canvas:repairs/" + resource.replace(":", "/"),
                  target=resource, provider=digest(provider), metadata=digest(metadata),
                  size=list(sheet.size), sha256=digest(data),
                  editions={str(n): digest(editions[n]) for n in SIZES})
    return data, record


def read(resource, provider, metadata, data, record, size):
    """Require a lossless round trip, including empty padding and unselected cells."""
    if not provider or digest(provider) != record["provider"] or digest(metadata) != record["metadata"]:
        raise ValueError(f"Provider or metadata changed for {resource}")
    if digest(data) != record["sha256"]:
        raise ValueError(f"Repair sheet changed for {resource}")
    with Image.open(BytesIO(provider), formats=["PNG"]) as source:
        w, h = source.size
    sheet = decode(data, (6 * w, 4 * h))
    cells = {n: encode(sheet.crop(box(w, h, n))) for n in SIZES}
    if bundle(resource, provider, metadata, cells) != (data, record):
        raise ValueError(f"Invalid repair plate, padding or edition for {resource}")
    return cells[size]


def selected(library, sources, size, only, *, replacements=()):
    """Validate the complete approved set before selecting targets for a partial build."""
    root = library.root / DIRECTORY
    if size not in SIZES or not root.exists():
        return {}
    plan = json.loads(PLAN.read_text(encoding="utf-8"))
    paths = {key: root / (key.replace(":", "/") + ".json") for key in plan}
    expected = set(paths.values()) | {path.with_suffix(".png") for path in paths.values()}
    if {path for path in root.rglob("*") if path.is_file()} != expected:
        raise ValueError("Incomplete or unexpected native repair set")
    result = {}
    for resource, path in paths.items():
        raw = path.read_bytes()
        if digest(raw) != plan[resource]["record"]:
            raise ValueError(f"Unreviewed repair record for {resource}")
        record = json.loads(raw)
        data = path.with_suffix(".png").read_bytes()
        if digest(data) != record["sha256"]:
            raise ValueError(f"Unreviewed repair sheet for {resource}")
        # Keep checking archived records and sheets. A newer, byte-pinned output takes
        # precedence only for its exact member, before consulting the obsolete provider.
        if replacements and sources.entry(resource) in replacements:
            continue
        if not only or resource in only:
            cell = read(resource, sources.read(resource), sources.read(resource, ".mcmeta"), data, record, size)
            result[resource] = cell, plan[resource]["base"][str(size)]
    return result


def fingerprint(image):
    """Hash visible dimensions and RGBA, independent of PNG compression and mode."""
    return digest(f"{image.width}x{image.height}:".encode() + image.convert("RGBA").tobytes())


def check_base(out, sources, resource, expected):
    """Refuse to hide a newer painting or change an animation's frame schedule."""
    target = out / sources.entry(resource)
    actual = None
    if target.exists():
        with Image.open(target) as image:
            actual = fingerprint(image)
    if actual != expected:
        raise ValueError(f"Recheck {resource} against the changed underlying artwork")
    sidecar = target.with_suffix(".png.mcmeta")
    meta = sources.read(resource, ".mcmeta")
    if (sidecar.exists() != (meta is not None)
            or (meta is not None and json.loads(sidecar.read_bytes()) != json.loads(meta))):
        raise ValueError(f"Unexpected packed metadata for {resource}")
