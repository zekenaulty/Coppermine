"""Masked repair of finished masters (#504; method from MazeQuestTileLab's skin refinement).

A repair repaints only chosen texels of masters already approved, instead of repainting whole textures and risking
the parts the owner liked. One request sends two images: a work sheet of the faces involved (each enlarged into its
own cell on a dark background, as on a face sheet) and an aligned black-and-white guide, white where the model may
repaint and black where the sheet is context. Whatever the model returns, only the selected texels are copied back,
scaled into each master; every other pixel and the master's alpha stay exactly as they were.

A repair is written as a JSON spec in art-and-assets/copper-canvas/repairs/NAME.json:

    {"words": "what to paint in the selected texels",
     "pieces": [{"target": "minecraft:block/fire_0@16", "texels": [[4, 3], [5, 3]]},
                {"target": "minecraft:block/fire_0@15"},
                {"target": "minecraft:entity/skeleton/skeleton", "faces": ["head bottom"]}]}

A piece without a selection is context only. "texels" lists [x, y] and "rects" [x0, y0, x1, y1) in the game
texture's own texels; "faces" names faces of the entity's model boxes ("head bottom"). An entity piece shows every
face of each part its selection touches, so the model sees the whole head around a repaired face, or only the faces
it lists under "show" (with every selected one), so several creatures fit on one sheet; any other texture shows
whole. Selections never include texels the game leaves clear.

The repair is recorded on each master it changes ("repairs": its job, cells and mask), and finishing the master
again from its painting applies the recorded repairs once more, so a refinish keeps them.
"""
import io
import json
import time
from pathlib import Path

import numpy as np
from PIL import Image

from . import canvas, facesheet
from .canvas_guides import box_faces

SIZE = facesheet.SIZE


def selection(piece, source, boxes=None):
    """The piece's selected texels as a boolean (height, width) array at the game texture's size."""
    width, height = source.size
    mask = np.zeros((height, width), bool)
    for x, y in piece.get("texels", []):
        if type(x) is not int or type(y) is not int or not (0 <= x < width and 0 <= y < height):
            raise ValueError(f"Invalid texel {(x, y)} for {source.size}")
        mask[y, x] = True
    for x0, y0, x1, y1 in piece.get("rects", []):
        if (any(type(v) is not int for v in (x0, y0, x1, y1))
                or not (0 <= x0 < x1 <= width and 0 <= y0 < y1 <= height)):
            raise ValueError(f"Invalid rectangle {(x0, y0, x1, y1)} for {source.size}")
        mask[y0:y1, x0:x1] = True
    for name in piece.get("faces", []):
        found = [rect for label, rect in model_faces(boxes or []) if label == name]
        if not found:
            raise ValueError(f"{piece['target']} has no face {name!r} in its model boxes")
        for x0, y0, x1, y1 in found:
            mask[y0:y1, x0:x1] = True
    return mask & (np.asarray(source.convert("RGBA").getchannel("A")) > 0)


def model_faces(boxes):
    """[("part side", (x0, y0, x1, y1))] for every face of BOXES, each rectangle once."""
    found, seen = [], set()
    for part, u, v, w, h, d in boxes:
        for side, x0, y0, x1, y1 in box_faces(u, v, w, h, d):
            rect = (x0, y0, x1, y1)
            if x1 > x0 and y1 > y0 and rect not in seen:
                seen.add(rect)
                found.append((f"{part} {side}", rect))
    return found


def cells(piece, source, mask, boxes=None):
    """[(label, rect)] the piece shows on the work sheet: every face of each model part the selection touches (or
    of the parts the piece names under "context"), or the whole texture when it has no model boxes."""
    name = piece.get("label") or piece["target"].split(":", 1)[1]
    if not boxes:
        return [(f"{name} (the whole texture)", (0, 0) + source.size)]
    faces = [(label, rect) for label, rect in model_faces(boxes)
             if rect[2] <= source.width and rect[3] <= source.height]
    touched = {label for label, (x0, y0, x1, y1) in faces if mask[y0:y1, x0:x1].any()}
    if piece.get("show"):  # only these faces (and every selected one), so several creatures fit on one sheet
        shown = set(piece["show"]) | touched
        chosen = [(f"{name} {label}", rect) for label, rect in faces if label in shown]
    else:
        parts = set(piece.get("context", [])) | {label.rsplit(" ", 1)[0] for label in touched}
        chosen = [(f"{name} {label}", rect) for label, rect in faces if label.rsplit(" ", 1)[0] in parts]
    if not chosen:
        raise ValueError(f"{piece['target']}: the selection touches no face of its model")
    return chosen


def scaled(rect, master, source):
    """A rectangle in game texels as pixels of MASTER (masters may be square for an oblong game texture)."""
    sx, sy = master.width / source.width, master.height / source.height
    x0, y0, x1, y1 = rect
    return round(x0 * sx), round(y0 * sy), round(x1 * sx), round(y1 * sy)


def sheets(resolved):
    """(work sheet, guide) for resolved pieces [(piece, master, source, mask, cells)]: each cell's master pixels
    enlarged into its slot on the dark background, and the guide white over the selected texels."""
    flat = [cell for _, _, _, _, piece_cells in resolved for cell in piece_cells]
    slots = facesheet.layout(flat)[3]
    work = Image.new("RGBA", (SIZE, SIZE), facesheet.BACKGROUND + (255,))
    guide = Image.new("L", (SIZE, SIZE), 0)
    n = 0
    for _, master, source, mask, piece_cells in resolved:
        rgba = master.convert("RGBA")
        native = Image.fromarray(mask.astype(np.uint8) * 255, "L")
        for _, rect in piece_cells:
            x, y, w, h = slots[n]
            work.alpha_composite(rgba.crop(scaled(rect, master, source)).resize((w, h), Image.LANCZOS), (x, y))
            guide.paste(native.crop(rect).resize((w, h), Image.NEAREST), (x, y))
            n += 1
    return work.convert("RGB"), guide.convert("RGB")


def prompt(resolved, words):
    flat = [cell for _, _, _, _, piece_cells in resolved for cell in piece_cells]
    slots = facesheet.layout(flat)[3]
    listing = " ".join(f"Cell {n + 1}: {label}, rectangle {x},{y},{w},{h}."
                       for n, ((label, _), (x, y, w, h)) in enumerate(zip(flat, slots)))
    return ("Image 1 is a texture work sheet from a Minecraft resource pack: each cell is one face of a finished, "
            "hand-painted game texture, enlarged, on a dark background. Image 2 is its aligned black-and-white "
            "selection guide: white pixels may be repainted, black pixels are read-only context. The guide is not "
            "artwork or a colour reference. Return one flat 1024x1024 work sheet with every cell in exactly the same "
            "rectangle. Do not move, resize, rotate, mirror, merge or reorder cells, and keep the dark gutters dark. "
            "No labels, borders, perspective, shadows or new objects. Keep the painting's own style, palette, light "
            "direction and brushwork, so a repaired pixel cannot be told from its untouched neighbours. Cells that "
            "show faces of the same part are one surface folded flat. Origin is top-left; x right, y down. "
            f"{listing} Only the selected pixels will be copied back; everything else is context. "
            f"Repair directions: {words.strip()}")


def apply(master, raw, source, mask, piece_cells, slots):
    """MASTER with the selected texels taken from the returned sheet RAW: each cell's slot scaled back into its
    rectangle, composited through the selection at the master's scale. The master's alpha is kept."""
    raw = raw.convert("RGB")
    if raw.size != (SIZE, SIZE):
        raw = raw.resize((SIZE, SIZE), Image.LANCZOS)
    candidate = master.convert("RGB")
    for (_, rect), (x, y, w, h) in zip(piece_cells, slots):
        x0, y0, x1, y1 = scaled(rect, master, source)
        candidate.paste(raw.crop((x, y, x + w, y + h)).resize((x1 - x0, y1 - y0), Image.LANCZOS), (x0, y0))
    native = Image.fromarray(mask.astype(np.uint8) * 255, "L").resize(master.size, Image.NEAREST)
    result = Image.composite(candidate, master.convert("RGB"), native)
    if master.mode == "RGBA":
        result.putalpha(master.getchannel("A"))
    return result


def mask_png(mask):
    return canvas.png(Image.fromarray(mask.astype(np.uint8) * 255, "L"))


def entry(job_name, spec_name, words, mask, piece_cells, slots, library):
    """The record of one repair on one master; the mask is kept among the library's blobs."""
    data = mask_png(mask)
    blobs = Path(library.root) / "blobs"
    blobs.mkdir(parents=True, exist_ok=True)
    blob = blobs / f"{canvas.digest(data)}.png"
    if not blob.exists():
        blob.write_bytes(data)
    return {"job": job_name, "spec": spec_name, "words": words, "mask": canvas.digest(data),
            "cells": [[label, list(rect), list(slot)] for (label, rect), slot in zip(piece_cells, slots)],
            "time": time.strftime("%Y-%m-%dT%H:%M:%S")}


def reapply(master, repairs, source, library):
    """Replay every recorded repair in order. Never return a partially repaired replacement."""
    for repair in repairs:
        name, digest = repair["job"], repair["mask"]
        label = f"repair {repair['spec']} ({name[:12]})"
        response = library.raw_by_name(name)
        if response is None:
            raise ValueError(f"{label}: missing saved response, restore the repair before refinishing")
        if len(digest) != 64 or any(c not in "0123456789abcdef" for c in digest):
            raise ValueError(f"{label}: invalid mask digest")
        mask_path = Path(library.root) / "blobs" / f"{digest}.png"
        data = mask_path.read_bytes() if mask_path.is_file() else None
        if not data or canvas.digest(data) != digest:
            raise ValueError(f"{label}: missing or damaged mask, restore the repair before refinishing")
        with Image.open(io.BytesIO(data), formats=["PNG"]) as image:
            if image.size != source.size:
                raise ValueError(f"{label}: mask no longer matches the texture dimensions")
            mask = np.asarray(image.convert("L")) > 127
        piece_cells = [(label, tuple(rect)) for label, rect, _ in repair["cells"]]
        slots = [tuple(slot) for _, _, slot in repair["cells"]]
        covered = np.zeros_like(mask)
        for (_, (x0, y0, x1, y1)), (x, y, w, h) in zip(piece_cells, slots):
            if not (0 <= x0 < x1 <= source.width and 0 <= y0 < y1 <= source.height and
                    0 <= x < x + w <= SIZE and 0 <= y < y + h <= SIZE):
                raise ValueError(f"{label}: invalid recorded repair cell")
            covered[y0:y1, x0:x1] = True
        if not mask.any() or (mask & ~covered).any():
            raise ValueError(f"{label}: recorded cells do not cover the selection")
        with Image.open(io.BytesIO(response), formats=["PNG"]) as raw:
            master = apply(master, raw, source, mask, piece_cells, slots)
    return master


def load(path):
    spec = json.loads(Path(path).read_text(encoding="utf-8"))
    if not spec.get("words", "").strip() or not spec.get("pieces"):
        raise ValueError(f"{path}: a repair needs words and pieces")
    if not any(p.get(k) for p in spec["pieces"] for k in ("texels", "rects", "faces")):
        raise ValueError(f"{path}: no piece selects anything to repaint")
    return spec
