"""Inspect Create's small cog model and walk its bar joins. No colour pass threshold."""
import argparse
from itertools import combinations
import json
from pathlib import Path

import numpy as np
from PIL import Image

from .small_cog import ISLANDS, NAME

# Signed normal, horizontal and vertical in local XYZ. A rigid element turn
# moves both sides of a join together. Individual face rotations still matter.
AXES = {"up": (2, 1, 3), "down": (-2, 1, -3), "north": (-3, -1, -2),
        "east": (1, -3, -2), "south": (3, 1, -2), "west": (-1, 3, -2)}


def layout(model):
    """Require the 24 bar and four exposed plate faces, in native half units."""
    expected = {"Gear", "Gear2", "Gear3", "Gear4", "GearCaseInner"}
    elements = [e for e in model["elements"] if e["name"] in expected]
    if len(elements) != len(expected) or {e["name"] for e in elements} != expected:
        raise ValueError("Incomplete cog geometry")
    bars = []
    for element in elements:
        name = element["name"]
        faces = element["faces"]
        if name != "GearCaseInner":
            bars.append(faces)
        for side in AXES:
            if name == "GearCaseInner":
                if side in ("up", "down"):
                    continue
                role = "plate_edge"
            elif side in ("up", "down"):
                role = "broad"
            else:
                ends = ("north", "south") if name == "Gear4" else ("east", "west")
                role = "tip" if side in ends else "side"
            turn = 90 if role == "broad" and name == "Gear4" else 0
            face = faces.get(side, {})
            if (tuple(2*x for x in face.get("uv", [])) != ISLANDS[role][0]
                    or face.get("rotation", 0) != turn
                    or model["textures"].get(face.get("texture", "").removeprefix("#")) != NAME):
                raise ValueError(f"Unexpected cog UV, rotation or texture on {name} {side}")
    return bars


def edge(pixels, face, axes, points):
    u, v = [(1 + points[abs(axis)-1] * np.sign(axis)) / 2 for axis in axes[1:]]
    for _ in range(face.get("rotation", 0) // 90):
        u, v = v, 1-u
    left, top, right, bottom = (np.asarray(face["uv"]) * len(pixels) / 16).astype(int)
    # Sample just inside the face even on a half-unit upper bound.
    x = np.minimum((left + u*(right-left)).astype(int), right-1)
    y = np.minimum((top + v*(bottom-top)).astype(int), bottom-1)
    return pixels[y, x]


def joins(model, image):
    """Mean absolute RGB differences for twelve edge pairs on each of four bars."""
    if image.width != image.height or image.width % 32:
        raise ValueError("Expected a square cog atlas at an integer native scale")
    pixels = np.asarray(image.convert("RGB"), dtype=float)
    errors = []
    for faces in layout(model):
        for first, second in combinations(AXES, 2):
            a, b = AXES[first][0], AXES[second][0]
            if abs(a) == abs(b):
                continue
            # Fixed probe density across editions, both faces sampled in the
            # same physical direction. Includes portions hidden by the plate.
            points = np.zeros((3, 72))
            points[abs(a)-1], points[abs(b)-1] = np.sign(a), np.sign(b)
            points[5-abs(a)-abs(b)] = (np.arange(72) + .5) / 36 - 1
            x, y = [edge(pixels, faces[f], AXES[f], points) for f in (first, second)]
            errors.append(float(np.abs(x-y).mean()))
    return errors


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("textures", nargs="+", type=Path)
    args = parser.parse_args()
    model = json.loads(args.model.read_text(encoding="utf-8"))
    for path in args.textures:
        with Image.open(path) as image:
            steps = joins(model, image)
        print(f"{path}: {len(steps)} bar joins, mean RGB step {np.mean(steps):.2f}")
