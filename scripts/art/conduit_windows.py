"""Smooth copper and inspection-window conduits; terminal nodes appear only at external connection points."""
from itertools import product

from processing_machines import json_file
from project_table import ASSETS, Pixels


SIDES = (
    ("north", {}),
    ("east", {"y": 90}),
    ("south", {"y": 180}),
    ("west", {"y": 270}),
    ("up", {"x": 270}),
    ("down", {"x": 90}),
)


def makers_mark():
    """Cast C-shaped gear on a petrol-enamel field with one luminous axle."""
    face = Pixels(32, 32)
    teeth = set()
    for x, y in product(range(32), repeat=2):
        u, v = x-15.5, y-15.5
        a, b = sorted((abs(u), abs(v)))
        r = u*u + v*v
        # Cut the corners of the bezel with stepped facets. Bright edge at top left.
        edge = min(15.5-b, (26-a-b)*.7)
        lit = u+v < 0
        if edge < 0:
            color = "37232a"
        elif edge < 1:
            color = "291a22"
        elif edge < 3:
            color = "ffd186" if lit else "a15731"
        elif edge < 4:
            color = "643223"
        else:
            color = "173a41" if lit else "205458"
        face.dot(x, y, color)
        if (47 <= r <= 88 or (b <= 11 and a < 2.5 and b >= 8)
                or (abs(a-b) <= 3 and 11 <= a+b <= 15)) and not (u > 0 and abs(v) <= 4):
            teeth.add((x, y))
    for x, y in teeth:
        face.dot(x, y+1, "3a211b")
        face.dot(x, y+2, "23191e")
    for x, y in teeth:
        edge = (x-1,y) not in teeth or (x,y-1) not in teeth
        face.dot(x, y, "fff0ae" if edge else "ffba57" if y < 16 else "dc8034")
    face.box(13, 13, 18, 18, "0c222b")
    face.box(14, 14, 17, 17, "59dbbf")
    face.box(14, 14, 16, 15, "cdfff0")
    face.box(19, 15, 27, 16, "5dd1b2")
    face.save("block/conduit_hallmark.png")


def casing_textures():
    """Original fallback palette. Keep the hand-finished spans on normal rebuilds."""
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


def pinion():
    """Two crossed bars and their diagonal twins form an eight-tooth brass wheel."""
    parts = []
    def box(x, y, z, depth, swatch, angle=0):
        # Sample brass, shadow and mint from the same enamel badge at both resolutions.
        u, v = swatch
        faces = {side: {"texture": "#metal", "uv": [u+.25, v+.25, u+.75, v+.75]}
                 for side, _ in SIDES}
        part = {"from": [8-x, 8-y, z], "to": [8+x, 8+y, z+depth], "faces": faces}
        if angle:
            part["rotation"] = {"origin": [8, 8, 8], "axis": "z", "angle": angle}
        parts.append(part)

    for angle in (0, 45):
        offset = .02 if angle else 0
        box(1.045, .16, 7.86+offset, .22, (8, 12), angle)
        box(.16, 1.045, 7.87+offset, .22, (8, 12), angle)
        box(.53, .53, 7.81+offset, .29, (10, 4), angle)
    box(.44, .44, 7.77, .12, (0, 0), 45)
    box(.23, .23, 7.71, .96, (8, 8))
    json_file("models/block/conduit_pinion.json", {"parent": "minecraft:block/block",
              "textures": {"metal": "mycraft:block/conduit_hallmark"}, "elements": parts})


def conduit_models():
    pinion()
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
            if not clear and name != "arm":
                # This face is already selected by the multipart conditions. Keep the
                # casting inside the four pipes and leave inspection glass unobstructed.
                textures.update(mark="mycraft:block/conduit_hallmark", edge="mycraft:block/conduit_forged")
                rim = {side: {"texture": "#edge", "uv": [0, 0, 16, 2]}
                       for side in ("up", "down", "east", "west")}
                elements.append({"name": "Copperline maker's plate", "from": [6.1, 6.1, 5.05],
                                 "to": [9.9, 9.9, 5.6], "faces": {**rim, "north": {
                                     "texture": "#mark", "uv": [3.1, 3.1, 3.9, 3.9]}}})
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
            "particle": "mycraft:block/conduit_forged",
            "shell": "mycraft:block/quarry_band",
            "copper": "mycraft:block/conduit_forged",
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
    # The bundled inventory model and corner profiles are built together by conduit_rails.mjs.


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
    # The extraction gear is rendered dynamically. Only static endpoint parts go here.
    for side, rotation in SIDES:
        for mode in ("endpoint", "insert"):
            pieces.append({"when": {f"{side}_link": mode},
                           "apply": {"model": f"mycraft:block/copperline_conduit_{mode}_port", **rotation}})
    assert len(pieces) == 60
    json_file("blockstates/copperline_conduit.json", {"multipart": pieces})


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser()
    parser.add_argument("--fallback", action="store_true", help="Overwrite the hand-finished casing sprites with the original flat palette")
    fallback = parser.parse_args().fallback
    if fallback:
        casing_textures()
    if fallback or not (ASSETS / "block/conduit_hallmark.png").is_file():
        makers_mark()
    conduit_models()
    blockstate()
