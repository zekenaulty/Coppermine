#!/usr/bin/env python3
"""Generate the fixed-ratio gearbox models and the shared, non-overlapping omni frame.

Uses existing Minecraft/Create textures. No downloaded or raster-generated art is needed.
The block renderer supplies moving gears; item models contain an unpowered gear train.
"""

import argparse
import itertools
import json
import math
import subprocess
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "coppermine/src/main/resources/assets/coppermine"
FACES = ("north", "south", "west", "east", "up", "down")


def uv_for(face, lo, hi):
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    return {
        "north": [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        "south": [x0, 16 - y1, x1, 16 - y0],
        "west": [z0, 16 - y1, z1, 16 - y0],
        "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0],
        "up": [x0, z0, x1, z1],
        "down": [x0, 16 - z1, x1, 16 - z0],
    }[face]


def box(name, lo, hi, texture, faces=FACES, per_face=None, full_uv=False):
    return {
        "name": name,
        "from": lo,
        "to": hi,
        "faces": {
            f: {
                "texture": (per_face or {}).get(f, texture),
                "uv": [0, 0, 16, 16] if full_uv else uv_for(f, lo, hi),
            }
            for f in faces
        },
    }


def write(kind, name, data):
    path = ASSETS / kind / f"{name}.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    if "elements" not in data:
        path.write_text(json.dumps(data, indent=2) + "\n")
        return
    # Keep generated geometry reviewable: one complete element per line, with
    # ordinary indentation for the much smaller parent/texture metadata.
    lines = ["{"]
    for index, (key, value) in enumerate(data.items()):
        if key == "elements":
            lines.append('  "elements": [')
            lines.extend("    " + json.dumps(element, separators=(",", ":"))
                         + ("," if i < len(value) - 1 else "") for i, element in enumerate(value))
            lines.append("  ]")
        else:
            rendered = json.dumps(value, indent=2).splitlines()
            lines.append("  " + json.dumps(key) + ": " + rendered[0])
            lines.extend("  " + line for line in rendered[1:])
        if index < len(data) - 1:
            lines[-1] += ","
    lines.append("}")
    path.write_text("\n".join(lines) + "\n")


def omni_frame():
    # The X rails own every corner. Y posts end at those rails, then Z rails
    # span only the gap between them. Their hidden end caps are not emitted.
    # Previously all twelve full-length rails painted each corner three times.
    elements = [box("Core", [1, 1, 1], [15, 15, 15], "#panel", full_uv=True)]
    for y in (0, 14):
        for z in (0, 14):
            elements.append(box("Corner rail", [0, y, z], [16, y + 2, z + 2], "#frame", full_uv=True))
    for x in (0, 14):
        for z in (0, 14):
            elements.append(box("Upright", [x, 2, z], [x + 2, 14, z + 2], "#frame",
                                faces=("north", "south", "west", "east"), full_uv=True))
    for x in (0, 14):
        for y in (0, 14):
            elements.append(box("Side rail", [x, y, 2], [x + 2, y + 2, 14], "#frame",
                                faces=("west", "east", "up", "down"), full_uv=True))
    return {
        "parent": "minecraft:block/block",
        "textures": {
            "frame": "create:block/andesite_casing",
            "panel": "create:block/gearbox",
            "particle": "create:block/andesite_casing",
        },
        "elements": elements,
    }


TEXTURES = {
    "frame": "create:block/andesite_casing",
    "metal": "create:block/axis",
    "end": "create:block/axis_top",
    "dark": "minecraft:block/polished_deepslate",
    "high": "minecraft:block/cyan_concrete",
    "low": "minecraft:block/iron_block",
    "wood": "minecraft:block/stripped_spruce_log_top",
    "particle": "create:block/andesite_casing",
}


def stage_z(stage, count):
    # Keep the entire train inside the end bearings, even at six stages.
    return 13 - (stage + .5) * 10 / count


def bearing(elements, high):
    front = "north" if high else "south"
    low_z, high_z = (.25, 2) if high else (14, 15.75)
    outer_lo, outer_hi = (4, 12) if high else (3, 13)
    material = "#high" if high else "#low"
    # The six-pixel opening clears the full rotating diagonal of Create's
    # four-pixel shaft. Color, collar size, and a raised H/L identify the port.
    top = 13.5 if high else 13
    elements.extend([
        box("High bearing" if high else "Low bearing", [outer_lo, 11, low_z], [outer_hi, top, high_z],
            "#metal", per_face={front: material}),
        box("Bearing foot", [outer_lo, outer_lo, low_z], [outer_hi, 5, high_z],
            "#metal", per_face={front: material}),
        box("Bearing left", [outer_lo, 5, low_z], [5, 11, high_z],
            "#metal", faces=("north", "south", "west", "east"), per_face={front: material}),
        box("Bearing right", [11, 5, low_z], [outer_hi, 11, high_z],
            "#metal", faces=("north", "south", "west", "east"), per_face={front: material}),
        box("Bearing lower brace", [7.25, 2, low_z + .25], [8.75, outer_lo, high_z - .25],
            "#metal", faces=("north", "south", "west", "east")),
        box("Bearing upper brace", [7.25, top, low_z + .25], [8.75, 14, high_z - .25],
            "#metal", faces=("north", "south", "west", "east")),
    ])
    a, b = (.125, .25) if high else (15.75, 15.875)
    glyph_texture = "#low" if high else "#dark"
    glyph_faces = tuple(f for f in FACES if f != ("south" if high else "north"))
    if high:
        for x in (6.5, 9):
            elements.append(box("H upright", [x, 11.4, a], [x + .5, 13.05, b], glyph_texture, glyph_faces))
        elements.append(box("H crossbar", [7, 12, a], [9, 12.45, b], glyph_texture,
                            tuple(f for f in glyph_faces if f not in ("west", "east"))))
    else:
        elements.append(box("L upright", [6.75, 11.35, a], [7.25, 12.7, b], glyph_texture, glyph_faces))
        elements.append(box("L foot", [7.25, 11.35, a], [9.25, 11.8, b], glyph_texture,
                            tuple(f for f in glyph_faces if f != "west")))


def casing(count):
    elements = [box("Base casting", [0, 0, 0], [16, 2, 16], "#frame")]
    for z in (0, 14):
        elements.append(box("Top crossrail", [0, 14, z], [16, 16, z + 2], "#frame"))
    for x in (0, 14):
        elements.append(box("Top side rail", [x, 14, 2], [x + 2, 16, 14], "#frame",
                            faces=("west", "east", "up", "down")))
        for z in (0, 14):
            elements.append(box("Corner post", [x, 2, z], [x + 2, 14, z + 2], "#frame",
                                faces=("north", "south", "west", "east")))
    elements.append(box("Oil sump", [2, 2, 2], [14, 2.5, 14], "#dark", faces=("up",)))
    bearing(elements, True)
    bearing(elements, False)
    for x in (5.14, 10.86):
        elements.append(box("Internal bearing pin", [x - .3, 7.7, 2.5], [x + .3, 8.3, 13.5], "#metal",
                            per_face={"north": "#end", "south": "#end"}))
    for z in (2, 13.5):
        elements.append(box("End bearing bridge", [3.75, 7.25, z], [12.25, 8.75, z + .5], "#metal"))
    for i in range(count):
        z = stage_z(i, count)
        elements.append(box("Stage bearing bridge", [2, 13.5, z - .3], [14, 14.25, z + .3], "#metal",
                            faces=("north", "south", "up", "down")))
        # An upper inspection notch makes the number of compressed stages visible.
        elements.append(box("Stage index", [7.25, 14.25, z - .3], [8.75, 14.6, z + .3], "#low",
                            faces=("north", "south", "west", "east", "up")))
    return elements


def static_gear(elements, cx, cy, z, radius, teeth, phase_shift=0):
    """Merge a small pixel-gear silhouette into non-overlapping model rectangles.

    Item-only geometry: native Create cog partials provide the moving world model.
    Adjacent front faces tile the silhouette instead of laying intersecting bars
    over one another, so the icon does not reproduce the omni corner problem.
    """
    size = teeth * 2
    cells = set()
    for y in range(size):
        for x in range(size):
            dx = (x + .5 - size / 2) / (size / 2)
            dy = (y + .5 - size / 2) / (size / 2)
            distance = math.hypot(dx, dy)
            phase = ((math.atan2(dy, dx) * teeth / (2 * math.pi) + .5 + phase_shift) % 1) - .5
            # A little tooth-flank clearance also accounts for the square pixels
            # extending beyond their sample centers at the meshing contact.
            outer = 1 if abs(phase) < .22 else .79
            if .2 < distance <= outer:
                cells.add((x, y))
    step = 2 * radius / size
    while cells:
        x, y = min(cells, key=lambda p: (p[1], p[0]))
        width = 1
        while (x + width, y) in cells:
            width += 1
        height = 1
        while all((u, y + height) in cells for u in range(x, x + width)):
            height += 1
        for v in range(y, y + height):
            for u in range(x, x + width):
                cells.remove((u, v))
        lo = [round(cx - radius + x * step, 5), round(cy - radius + y * step, 5), round(z - .47, 5)]
        hi = [round(cx - radius + (x + width) * step, 5), round(cy - radius + (y + height) * step, 5), round(z + .47, 5)]
        elements.append(box("Stationary item gear", lo, hi, "#wood"))


def item_gears(count):
    elements = []
    for i in range(count):
        z = stage_z(i, count)
        large_x, small_x = (5.14, 10.86) if i % 2 == 0 else (10.86, 5.14)
        static_gear(elements, large_x, 8, z, 3.9, 16)
        static_gear(elements, small_x, 8, z, 2.34, 8, phase_shift=.5)
        for x in (large_x, small_x):
            elements.append(box("Gear spindle", [x - .5, 7.5, z - .65], [x + .5, 8.5, z + .65], "#metal",
                                per_face={"north": "#end", "south": "#end"}))
    # The actual split shafts are dynamically rendered for the placed block.
    for z0, z1 in ((0, 3), (13, 16)):
        elements.append(box("Item shaft end", [6, 6, z0], [10, 10, z1], "#metal",
                            per_face={"north": "#end", "south": "#end"}))
    return elements


def generate():
    write("models/block", "omni_gearbox_off", omni_frame())
    for name in ("omni_gearbox_on", "omni_gearshift_gearbox_off"):
        write("models/block", name, {"parent": "coppermine:block/omni_gearbox_off"})
    write("models/block", "omni_gearshift_gearbox_on", {
        "parent": "coppermine:block/omni_gearbox_off",
        "textures": {"panel": "create:block/gearshift_on"},
    })
    rotations = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270},
                 "up": {"x": 270}, "down": {"x": 90}}
    for count in range(1, 7):
        name = "compound_gearbox" + (f"_{count}" if count > 1 else "")
        elements = casing(count)
        model = {"parent": "minecraft:block/block", "textures": TEXTURES, "elements": elements}
        write("models/block", name, model)
        write("blockstates", name, {"variants": {
            f"facing={f}": {"model": f"coppermine:block/{name}", **rotation}
            for f, rotation in rotations.items()
        }})
        write("models/item", name, {
            "parent": f"coppermine:block/{name}",
            "elements": elements + item_gears(count),
        })


def resolve_model(identifier, chain=()):
    """Resolve this generator's local parents and merged texture aliases."""
    if identifier == "minecraft:block/block":
        return {"textures": {}, "elements": []}
    if not identifier.startswith("coppermine:") or identifier in chain:
        raise ValueError(f"Unsupported or cyclic model parent: {identifier}")
    path = ASSETS / "models" / (identifier.split(":", 1)[1] + ".json")
    model = json.loads(path.read_text())
    parent = resolve_model(model.get("parent", "minecraft:block/block"), chain + (identifier,))
    resolved = {**parent, **model, "textures": {**parent["textures"], **model.get("textures", {})}}
    for element in resolved["elements"]:
        for face in element["faces"].values():
            texture = face["texture"]
            seen = set()
            while texture.startswith("#"):
                if texture in seen or texture[1:] not in resolved["textures"]:
                    raise ValueError(f"Unresolved texture {texture} in {identifier}")
                seen.add(texture)
                texture = resolved["textures"][texture[1:]]
    return resolved


def coplanar_overlaps(elements):
    """Find positive-area overlaps between same-facing, unrotated model faces."""
    axes = {"north": (2, 0), "south": (2, 1), "west": (0, 0),
            "east": (0, 1), "up": (1, 1), "down": (1, 0)}
    if any("rotation" in element for element in elements):
        raise ValueError("This gearbox check expects unrotated generated elements")
    overlaps = []
    for (i, a), (j, b) in itertools.combinations(enumerate(elements), 2):
        for face in a["faces"].keys() & b["faces"].keys():
            axis, side = axes[face]
            boundary = "to" if side else "from"
            if abs(a[boundary][axis] - b[boundary][axis]) > 1e-5:
                continue
            if all(min(a["to"][d], b["to"][d]) - max(a["from"][d], b["from"][d]) > 1e-5
                   for d in range(3) if d != axis):
                overlaps.append((i, j, face))
    return overlaps


def check(baseline=None):
    """Read-only validation of the specific assets generated above."""
    if baseline:
        commit = subprocess.check_output(
            ["git", "rev-parse", "--verify", "--end-of-options", f"{baseline}^{{commit}}"],
            cwd=ROOT, text=True).strip()
        path = "coppermine/src/main/resources/assets/coppermine/models/block/omni_gearbox_off.json"
        old = json.loads(subprocess.check_output(["git", "show", f"{commit}:{path}"], cwd=ROOT, text=True))
        print(f"Baseline {commit}: omni_gearbox_off has {len(coplanar_overlaps(old['elements']))} coplanar face overlaps")
    failures = []
    for name in ("omni_gearbox_off", "omni_gearbox_on", "omni_gearshift_gearbox_off", "omni_gearshift_gearbox_on"):
        model = resolve_model(f"coppermine:block/{name}")
        overlaps = coplanar_overlaps(model["elements"])
        print(f"{name}: inherited geometry and texture aliases resolved; {len(overlaps)} coplanar overlaps")
        if overlaps:
            failures.append((name, overlaps))
    for count in range(1, 7):
        name = "compound_gearbox" + (f"_{count}" if count > 1 else "")
        state = json.loads((ASSETS / "blockstates" / f"{name}.json").read_text())
        if set(state["variants"]) != {f"facing={face}" for face in FACES}:
            raise ValueError(f"Missing or unexpected facing variants in {name}")
        for variant in state["variants"].values():
            if variant["model"] != f"coppermine:block/{name}":
                raise ValueError(f"Wrong model in {name}: {variant['model']}")
            resolve_model(variant["model"])
        totals = []
        for kind in ("block", "item"):
            model = resolve_model(f"coppermine:{kind}/{name}")
            overlaps = coplanar_overlaps(model["elements"])
            totals.append(f"{kind} {len(overlaps)} overlaps")
            if overlaps:
                failures.append((f"{kind}/{name}", overlaps))
        print(f"{name}: six facing variants, local parents and texture aliases resolved; {'; '.join(totals)}")
    if failures:
        raise ValueError(f"Coplanar face overlaps found: {failures}")
    print("PASS: all four omni states and six compound block/item models are free of same-facing coplanar overlaps.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Check existing assets without writing files")
    parser.add_argument("--baseline", help="Git commit containing the original omni frame, used with --check")
    args = parser.parse_args()
    if args.baseline and not args.check:
        parser.error("--baseline requires --check")
    if args.check:
        check(args.baseline)
    else:
        generate()
