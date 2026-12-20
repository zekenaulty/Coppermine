"""Measured, nonoverlapping face paintings. Multiple model paths may share one cut."""
from io import BytesIO
import json
import re

from PIL import Image

from .texture_sheets import digest
from .wall_art import measured_box


def _unique(pairs):
    if len(dict(pairs)) != len(pairs):
        raise ValueError("Repeated sheet field")
    return dict(pairs)


def _validate(boxes, dims, names):
    if not isinstance(boxes, dict) or set(names) != boxes.keys():
        raise ValueError("Supply exactly the required named paintings")
    bounds = []
    for box in boxes.values():
        left, top, right, bottom = measured_box(box)
        if (right > dims[0] or bottom > dims[1] or right-left != bottom-top or right-left < 256
                or any(left < x2 and right > x1 and top < y2 and bottom > y1 for x1, y1, x2, y2 in bounds)):
            raise ValueError("Invalid or overlapping square selections")
        bounds.append(box)


def load(folder, names):
    if folder is None:
        return {}
    raw = (folder / "sheet.png").read_bytes()
    selection = (folder / "selection.json").read_bytes()
    recipe = json.loads(selection, object_pairs_hook=_unique)
    if (not isinstance(recipe, dict) or recipe.get("sha256") != digest(raw)
            or not isinstance(recipe.get("prompt"), str) or not recipe["prompt"].strip()):
        raise ValueError("Changed or undocumented sheet")
    with Image.open(BytesIO(raw), formats=["PNG"]) as im:
        if im.is_animated or im.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("Face master must be opaque and static")
        boxes = recipe.get("boxes")
        _validate(boxes, im.size, names.values())
        info = dict(sheet=digest(raw), selection=digest(selection), dimensions=list(im.size))
        return {key: (im.crop(boxes[name]).convert("RGB"), dict(info, box=boxes[name]))
                for key, name in names.items()}


def verify(entries, method, sources, names):
    group = {k: rec for k, rec in entries.items() if rec["method"] == method}
    if not group:
        return
    if (group.keys() != sources.keys() or len({(p["sheet"], p["selection"]) for p in group.values()}) != 1
            or any(rec["source"] != sources[k][1] or "metadata" in rec
                   or not all(re.fullmatch("[a-f0-9]{64}", rec[f]) for f in ("sheet", "selection"))
                   for k, rec in group.items())):
        raise ValueError(f"Incomplete or inconsistent {method} receipt")
    dims = next(iter(group.values()))["dimensions"]
    if (not isinstance(dims, list) or len(dims) != 2 or any(type(d) is not int for d in dims)
            or any(rec["dimensions"] != dims for rec in group.values())):
        raise ValueError("Invalid master sheet dimensions")
    boxes = {}
    for key, rec in group.items():
        if boxes.setdefault(names[key], rec["box"]) != rec["box"]:
            raise ValueError("Conflicting selections for one shared painting")
    _validate(boxes, dims, names.values())
