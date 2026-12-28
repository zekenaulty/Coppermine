"""Store four approved item cutouts in one lossless master. No scaling or color changes.

Edition hashes cover the final PNG files. Use the packer's pinned Pillow encoder
for both assembly and extraction. Check the full set before selecting any items.
"""
from hashlib import sha256
from io import BytesIO
import re

from PIL import Image


KIND = "approved_item"
SIZES = (16, 32, 64, 128)
_LAYOUT = "native-1"
_SIZE = (192, 128)
_ORIGIN = {128: (0, 0), 64: (128, 0), 32: (128, 64), 16: (160, 64)}
_KIT = ("field_bag", "spring_anklet", "stone_hammer", "survey_lens", "survey_receiver")
_PIECES = ("helmet", "chestplate", "leggings", "boots")
_LAYERS = (tuple(f"base_{tier}{suffix}" for tier in range(5) for suffix in ("", "_metal"))
           + tuple(f"{part}_{n}" for part in ("laminate", "lining", "damper") for n in (1, 2, 3))
           + ("worn",))
RESOURCES = (frozenset(f"coppermine:item/{name}" for name in _KIT)
             | frozenset(f"coppermine:item/armor/{piece}/{layer}" for piece in _PIECES for layer in _LAYERS))


def _encode(image):
    out = BytesIO()
    image.save(out, "PNG")
    return out.getvalue()


def _decode(data, size):
    if not isinstance(data, bytes) or len(data) > 128 * 1024:
        raise ValueError("Expected a small PNG")
    try:
        with Image.open(BytesIO(data), formats=["PNG"]) as image:
            if image.size != size or image.mode != "RGBA" or image.is_animated:
                raise ValueError(f"Expected a static RGBA PNG of size {size}")
            plain = Image.frombytes("RGBA", size, image.tobytes())
    except (OSError, SyntaxError, Image.DecompressionBombError) as exc:
        raise ValueError("Invalid item PNG") from exc
    # A fresh buffer drops ancillary data. Reject it and any other bytes
    # that the packer's ordinary PNG writer cannot reproduce exactly.
    if _encode(plain) != data:
        raise ValueError("Expected a plain PNG from the pinned encoder")
    return plain


def _check_cutout(resource, image):
    colors = image.getcolors(image.width * image.height)
    if {a for _, (_, _, _, a) in colors} != {0, 255}:
        raise ValueError(f"{resource} needs both opaque and transparent pixels and no partial alpha")
    metal = resource.endswith("_metal")
    for _, (r, g, b, a) in colors:
        if a == 0 and (r or g or b):
            raise ValueError(f"{resource} has color under clear pixels")
        if r >= 200 and b >= 200 and g <= 80:
            raise ValueError(f"{resource} has guide magenta")
        if metal and (r != g or g != b):
            raise ValueError(f"{resource} needs a grayscale metal plane")


def bundle(resource, editions):
    """Return master PNG bytes and a JSON record for {integer size: approved PNG bytes}."""
    if not isinstance(resource, str) or resource not in RESOURCES:
        raise ValueError(f"Unexpected approved item {resource!r}")
    if (not isinstance(editions, dict) or editions.keys() != set(SIZES)
            or any(type(key) is not int for key in editions)):
        raise ValueError(f"{resource} needs the four editions {SIZES}")
    sheet = Image.new("RGBA", _SIZE)
    for size in SIZES:
        cell = _decode(editions[size], (size, size))
        _check_cutout(resource, cell)
        sheet.paste(cell, _ORIGIN[size])
    png = _encode(sheet)
    return png, dict(resource=resource, kind=KIND, layout=_LAYOUT, size=list(_SIZE), alpha=True, wrap=False,
                     sha256=sha256(png).hexdigest(),
                     editions={str(s): sha256(editions[s]).hexdigest() for s in SIZES})


def _check_record(resource, record):
    if (not isinstance(resource, str) or resource not in RESOURCES or not isinstance(record, dict)
            or record.get("resource") != resource or record.get("kind") != KIND or record.get("layout") != _LAYOUT
            or record.get("size") != list(_SIZE) or any(type(n) is not int for n in record["size"])
            or record.get("alpha") is not True or record.get("wrap") is not False):
        raise ValueError(f"Invalid approved item record for {resource!r}")
    hashes = record.get("editions")
    if not isinstance(hashes, dict) or hashes.keys() != set(map(str, SIZES)):
        raise ValueError(f"Invalid editions for {resource}")
    for digest in (record.get("sha256"), *hashes.values()):
        if not isinstance(digest, str) or not re.fullmatch(r"[0-9a-f]{64}", digest):
            raise ValueError(f"Invalid PNG digest for {resource}")


def is_native(record):
    """Either marker is sufficient to require the full checks, even after a partial edit."""
    return record.get("kind") == KIND or record.get("layout") == _LAYOUT


def validate_set(records):
    """Accept a legacy library or the entire approved set, before applying --only."""
    if not isinstance(records, dict):
        raise ValueError("Expected master records keyed by resource")
    found = set()
    for resource, record in records.items():
        if not isinstance(record, dict):
            raise ValueError(f"Invalid master record for {resource!r}")
        if is_native(record):
            _check_record(resource, record)
            found.add(resource)
    if found and found != RESOURCES:
        raise ValueError(f"Incomplete approved items, missing {sorted(RESOURCES - found)}")


def read(resource, png, record, size):
    """Validate the master, including unused space and all editions, and return one native PNG."""
    _check_record(resource, record)
    if type(size) is not int or size not in SIZES:
        raise ValueError(f"{resource} has no approved edition at {size!r}")
    if not isinstance(png, bytes) or sha256(png).hexdigest() != record["sha256"]:
        raise ValueError(f"Master hash mismatch for {resource}")
    sheet = _decode(png, _SIZE)
    for side, (x, y) in _ORIGIN.items():
        box = (x, y, x + side, y + side)
        cell = sheet.crop(box)
        _check_cutout(resource, cell)
        data = _encode(cell)
        if sha256(data).hexdigest() != record["editions"][str(side)]:
            raise ValueError(f"Edition hash mismatch for {resource} at {side}")
        if side == size:
            selected = data
        sheet.paste((0, 0, 0, 0), box)
    if sheet.getbbox(alpha_only=False) is not None:
        raise ValueError(f"Nonempty padding in {resource}")
    return selected
