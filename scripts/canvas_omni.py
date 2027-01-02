"""Keep the reviewed, resolution-specific Omni-Tool layers intact through packing (#994)."""
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "assets/coppermine/textures/item/"
EDITIONS = (16, 32, 64)


def pins(root):
    return json.loads((root / "scripts/canvas_approved.json").read_bytes())["omni"]


def sprites(size, only=None, root=ROOT):
    """Use the shipped 16x sprites directly. Larger tiers have their own pixel-fitted marks."""
    if size not in EDITIONS:
        return {}
    base = (root / "coppermine/src/main/resources" / PREFIX if size == 16
            else root / "art-and-assets/copper-canvas/omni" / str(size))
    result = {}
    for member, tiers in pins(root).items():
        name = member.removeprefix(PREFIX)
        resource = "coppermine:item/" + name.removesuffix(".mcmeta").removesuffix(".png")
        if only and resource not in only:
            continue
        data = (base / name).read_bytes()
        if hashlib.sha256(data).hexdigest() != tiers[str(size)]:
            raise ValueError(f"Unreviewed {size}x Omni-Tool input at {member}")
        result[member] = data
    return result


def check_folder(out, size, selected, *, whole, root=ROOT):
    """A selective ZIP includes previously written items. Reject stale layers and orphan sidecars."""
    if size not in EDITIONS:
        return
    ledger = pins(root)
    for member in ledger if whole else selected:
        if not member.endswith(".png"):
            continue
        if member not in selected and not (out / member).exists() and not (out / (member + ".mcmeta")).exists():
            continue
        for key in (member, member + ".mcmeta"):
            path = out / key
            if key in ledger:
                if not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != ledger[key][str(size)]:
                    raise ValueError(f"Stale or missing {size}x Omni-Tool layer at {key}")
            elif path.exists():
                raise ValueError(f"Unexpected static metadata at {key}")
