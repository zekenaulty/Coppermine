"""Smooth copper and inspection-window conduits; terminal nodes appear only at external connection points."""
from itertools import product

from processing_machines import json_file
from project_table import Pixels


SIDES = (
    ("north", {}),
    ("east", {"y": 90}),
    ("south", {"y": 180}),
    ("west", {"y": 270}),
    ("up", {"x": 270}),
    ("down", {"x": 90}),
)


def casing_textures():
    # Symmetric bevels meet even when facing arms have opposite UV orientations.
    for clear in (False, True):
        for cap in (False, True):
            p = Pixels(32, 32)
            bevel = ("452d27", "e89752", "ffcd83", "8b4227")
            for y in range(32):
                for x in range(32):
                    edge = min(x, 31-x, y, 31-y) if cap else min(x, 31-x)
                    if edge < len(bevel):
                        p.dot(x, y, bevel[edge])
                    elif not clear:
                        # Drawn copper with a warm reflection along the length of the tube.
                        p.dot(x, y, ("b15d36", "c77140", "d9854d", "cb7543", "b86339")[(edge-4)*5//12])
            if clear:
                for x, y in ((6, 9), (7, 8), (8, 7), (9, 6), (24, 23), (23, 24)):
                    p.dot(x, y, "b9e1d6" if x % 2 else "75a79d")
                assert all(row[i] in (0, 255) for row in p.rows for i in range(3, len(row), 4))
            material = "window" if clear else "copper"
            suffix = "" if cap else "_span"
            p.save(f"block/conduit_{material}{suffix}.png")
            if clear:
                # A thinner inner bevel keeps the far edge visible through the inspection glass.
                inner = Pixels(32, 32)
                for i, color in enumerate(("563229", "b56e40")):
                    for edge in (i, 31-i):
                        inner.box(edge, 0, edge, 31, color)
                        if cap:
                            inner.box(0, edge, 31, edge, color)
                inner.save(f"block/conduit_inner{suffix}.png")


def conduit_models():
    # All six directions rotate the same north-facing pieces. Each exposed center face
    # uses one full texture, so its rails meet the spans without a second coplanar layer.
    for clear in (False, True):
        suffix = "_window" if clear else ""
        material = "window" if clear else "copper"
        base = {"parent": "minecraft:block/block"}
        if clear:
            base["render_type"] = "minecraft:cutout"

        def piece(name, texture, rotations):
            textures = {"particle": "mycraft:block/project_table_copper",
                        "surface": f"mycraft:block/conduit_{material}{texture}"}
            start, end = [5.6]*3, [10.4]*3
            if name == "arm":
                start[2], end[2] = 0, 5.6
            faces = {side: {"texture": "#surface", "uv": [0, 0, 16, 16], "rotation": angle}
                     for side, angle in rotations.items()}
            elements = [{"from": start, "to": end, "faces": faces}]
            if clear:
                # Opposite windings on a plane are visible from opposite sides. Do not
                # close the bore at a connection or draw another outward-facing layer.
                textures["inner"] = f"mycraft:block/conduit_inner{texture}"
                elements = []
                for side, face in faces.items():
                    low, high = start.copy(), end.copy()
                    axis, opposite = {"west": (0, "east"), "east": (0, "west"), "up": (1, "down"),
                                      "down": (1, "up"), "north": (2, "south")}[side]
                    if side in ("west", "down", "north"):
                        high[axis] = low[axis]
                    else:
                        low[axis] = high[axis]
                    elements.append({"from": low, "to": high,
                                     "faces": {side: face, opposite: {**face, "texture": "#inner"}}})
            json_file(f"models/block/copperline_conduit_{name}{suffix}.json",
                      {**base, "textures": textures, "elements": elements})

        piece("core", "", {"north": 0})
        piece("vertical", "_span", {"north": 0})
        piece("horizontal", "_span", {"north": 90})
        piece("arm", "_span", {"up": 0, "down": 0, "east": 90, "west": 90})

    # Coupling node shown ONLY where a conduit meets a heat, energy, wire or precision endpoint.
    json_file("models/block/copperline_conduit_endpoint_port.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "mycraft:block/project_table_copper",
            "shell": "mycraft:block/quarry_band",
            "copper": "mycraft:block/project_table_copper",
        },
        "elements": [
            {
                "name": "endpoint coupling collar",
                "from": [4.6, 4.6, 0.0],
                "to": [11.4, 11.4, 1.2],
                "faces": {
                    "north": {"texture": "#copper"},
                    "south": {"texture": "#shell"},
                    "east": {"texture": "#shell"},
                    "west": {"texture": "#shell"},
                    "up": {"texture": "#shell"},
                    "down": {"texture": "#shell"},
                },
            },
            {
                "name": "endpoint copper neck",
                "from": [5.1, 5.1, 1.2],
                "to": [10.9, 10.9, 2.0],
                "faces": {
                    "south": {"texture": "#copper"},
                    "east": {"texture": "#copper"},
                    "west": {"texture": "#copper"},
                    "up": {"texture": "#copper"},
                    "down": {"texture": "#copper"},
                },
            },
        ],
    })
    # Held / inventory item model: smooth continuous span with end collars only (no middle hub lump).
    json_file("models/block/copperline_conduit_inventory.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "mycraft:block/project_table_copper",
            "shell": "mycraft:block/quarry_band",
            "copper": "mycraft:block/project_table_copper",
        },
        "elements": [
            {
                "name": "horizontal pipe span",
                "from": [1.0, 5.6, 5.6],
                "to": [15.0, 10.4, 10.4],
                "faces": {
                    "north": {"texture": "#copper"},
                    "south": {"texture": "#copper"},
                    "up": {"texture": "#copper"},
                    "down": {"texture": "#copper"},
                },
            },
            {
                "name": "west flange",
                "from": [0.0, 5.0, 5.0],
                "to": [1.2, 11.0, 11.0],
                "faces": {
                    "north": {"texture": "#shell"},
                    "south": {"texture": "#shell"},
                    "east": {"texture": "#shell"},
                    "west": {"texture": "#copper"},
                    "up": {"texture": "#shell"},
                    "down": {"texture": "#shell"},
                },
            },
            {
                "name": "east flange",
                "from": [14.8, 5.0, 5.0],
                "to": [16.0, 11.0, 11.0],
                "faces": {
                    "north": {"texture": "#shell"},
                    "south": {"texture": "#shell"},
                    "east": {"texture": "#copper"},
                    "west": {"texture": "#shell"},
                    "up": {"texture": "#shell"},
                    "down": {"texture": "#shell"},
                },
            },
        ],
    })


CONNECTED = "conduit|endpoint|insert|extract"


def center_conditions(side):
    # The local north face rotates around Y for walls and around X for floor/ceiling.
    # A single tangent axis continues the rails. Ends and multi-axis junctions get a rim.
    horizontal = ("north", "south") if side in ("east", "west") else ("east", "west")
    vertical = ("north", "south") if side in ("up", "down") else ("up", "down")

    def pair(sides, value):
        return {f"{d}_link": value for d in sides}

    yield "horizontal", [{**pair(vertical, "none"), **pair(horizontal, CONNECTED)}]
    yield "vertical", [{**pair(horizontal, "none"), **pair(vertical, CONNECTED)}]
    # All other cases share either an open or a closed side across the two axes.
    yield "core", [pair((h, v), value) for h in horizontal for v in vertical for value in ("none", CONNECTED)]


def check_casing(pieces):
    # Each direction must contribute one arm or one exposed center face, never both.
    for clear, link in product(("true", "false"), CONNECTED.split("|")):
        for links in product(("none", link), repeat=6):
            state = {f"{side}_link": value for (side, _), value in zip(SIDES, links)}
            state["transparent"] = clear
            for side, rotation in SIDES:
                matches = []
                for piece in pieces:
                    apply = piece["apply"]
                    if any(apply.get(axis, 0) != rotation.get(axis, 0) for axis in ("x", "y")):
                        continue
                    when = piece["when"]
                    if any(all(state[k] in v.split("|") for k, v in case.items())
                           for case in when.get("OR", [when])):
                        matches.append(apply["model"])
                assert len(matches) == 1, (side, state, matches)
                assert ("_arm" in matches[0]) == (state[f"{side}_link"] != "none")
                assert matches[0].endswith("_window") == (clear == "true")


def blockstate():
    pieces = []
    for clear in (False, True):
        name = "_window" if clear else ""
        flag = str(clear).lower()
        for side, rotation in SIDES:
            for model, cases in center_conditions(side):
                when = [{"transparent": flag, f"{side}_link": "none", **case} for case in cases]
                pieces.append({"when": when[0] if len(when) == 1 else {"OR": when},
                               "apply": {"model": f"mycraft:block/copperline_conduit_{model}{name}", **rotation}})
            pieces.append({"when": {"transparent": flag, f"{side}_link": CONNECTED},
                           "apply": {"model": f"mycraft:block/copperline_conduit_arm{name}", **rotation}})
    check_casing(pieces)
    # Terminal nodes appear only at endpoint / insert / extract connection points, never between two conduits.
    for side, rotation in SIDES:
        for mode in ("endpoint", "insert", "extract"):
            pieces.append({"when": {f"{side}_link": mode},
                           "apply": {"model": f"mycraft:block/copperline_conduit_{mode}_port", **rotation}})
    assert len(pieces) == 66
    json_file("blockstates/copperline_conduit.json", {"multipart": pieces})


if __name__ == "__main__":
    casing_textures()
    conduit_models()
    blockstate()
