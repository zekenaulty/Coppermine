"""Smooth copper and inspection-window conduits; terminal nodes appear only at external connection points."""
from pathlib import Path

from processing_machines import json_file
from project_table import Pixels


ASSETS = Path(__file__).resolve().parents[2] / "demo/src/main/resources/assets/mycraft"
SIDES = (
    ("north", {}),
    ("east", {"y": 90}),
    ("south", {"y": 180}),
    ("west", {"y": 270}),
    ("up", {"x": 270}),
    ("down", {"x": 90}),
)


def window_texture():
    # End-cap window with a copper rim, plus a span window with longitudinal rails only (no transverse seams).
    p = Pixels(32, 32)
    p.box(0, 0, 31, 0, "d6a474")
    p.box(0, 0, 0, 31, "bf8759")
    p.box(0, 31, 31, 31, "77533c")
    p.box(31, 0, 31, 31, "916342")
    p.box(1, 1, 30, 1, "b7754d")
    p.box(1, 1, 1, 30, "995d42")
    p.box(1, 30, 30, 30, "bd7951")
    p.box(30, 1, 30, 30, "d99c69")
    for x, y in ((0, 0), (31, 0), (0, 31), (31, 31)):
        p.dot(x, y, "edc58e")
    for x, y, color in ((3, 4, "7fa69e"), (4, 3, "a2c9be"), (5, 3, "c4e2d5"),
                        (4, 5, "7fa69e"), (5, 4, "a2c9be"), (27, 26, "71988f"),
                        (28, 25, "93b6a8")):
        p.dot(x, y, color)
    p.save("block/conduit_window.png")
    assert all(row[i] in (0, 255) for row in p.rows for i in range(3, len(row), 4))
    assert sum(row[i] == 0 for row in p.rows for i in range(3, len(row), 4)) > 32 * 32 * .75

    span = Pixels(32, 32)
    span.box(0, 0, 0, 31, "bf8759")
    span.box(1, 0, 1, 31, "995d42")
    span.box(30, 0, 30, 31, "d99c69")
    span.box(31, 0, 31, 31, "916342")
    for x, y, color in ((5, 8, "7fa69e"), (6, 7, "a2c9be"), (7, 7, "c4e2d5"),
                        (25, 22, "71988f"), (26, 21, "93b6a8")):
        span.dot(x, y, color)
    span.save("block/conduit_window_span.png")
    assert all(row[i] in (0, 255) for row in span.rows for i in range(3, len(row), 4))


def conduit_models():
    # Unconnected sides seal the 4.8x4.8 center [5.6..10.4] flush with the arms: zero junction bulges or internal walls.
    json_file("models/block/copperline_conduit_core.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "mycraft:block/project_table_copper",
            "copper": "mycraft:block/project_table_copper",
        },
        "elements": [{
            "name": "flush side cap",
            "from": [5.6, 5.6, 5.6],
            "to": [10.4, 10.4, 10.4],
            "faces": {
                "north": {"texture": "#copper"}
            },
        }],
    })
    json_file("models/block/copperline_conduit_core_window.json", {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:cutout",
        "textures": {
            "particle": "mycraft:block/project_table_copper",
            "window": "mycraft:block/conduit_window",
        },
        "elements": [{
            "name": "flush window cap",
            "from": [5.6, 5.6, 5.6],
            "to": [10.4, 10.4, 10.4],
            "faces": {
                "north": {"texture": "#window", "uv": [2, 2, 14, 14]}
            },
        }],
    })
    # Connected arms run smoothly from 0.0 to 5.6 with no block-boundary collar.
    json_file("models/block/copperline_conduit_arm.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "mycraft:block/project_table_copper",
            "copper": "mycraft:block/project_table_copper",
        },
        "elements": [{
            "name": "smooth conduit span",
            "from": [5.6, 5.6, 0.0],
            "to": [10.4, 10.4, 5.6],
            "faces": {
                "east": {"texture": "#copper"},
                "west": {"texture": "#copper"},
                "up": {"texture": "#copper"},
                "down": {"texture": "#copper"},
            },
        }],
    })
    json_file("models/block/copperline_conduit_arm_window.json", {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:cutout",
        "textures": {
            "particle": "mycraft:block/project_table_copper",
            "span": "mycraft:block/conduit_window_span",
        },
        "elements": [{
            "name": "smooth window span",
            "from": [5.6, 5.6, 0.0],
            "to": [10.4, 10.4, 5.6],
            "faces": {
                "up": {"texture": "#span", "uv": [0, 0, 16, 16]},
                "down": {"texture": "#span", "uv": [0, 0, 16, 16]},
                "east": {"texture": "#span", "uv": [0, 0, 16, 16], "rotation": 90},
                "west": {"texture": "#span", "uv": [0, 0, 16, 16], "rotation": 90},
            },
        }],
    })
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


def blockstate():
    pieces = []
    for clear in (False, True):
        name = "_window" if clear else ""
        flag = str(clear).lower()
        for side, rotation in SIDES:
            pieces.append({"when": {"transparent": flag, f"{side}_link": "none"},
                           "apply": {"model": f"mycraft:block/copperline_conduit_core{name}", **rotation}})
            pieces.append({"when": {"transparent": flag, f"{side}_link": "conduit|endpoint|insert|extract"},
                           "apply": {"model": f"mycraft:block/copperline_conduit_arm{name}", **rotation}})
    # Terminal nodes appear only at endpoint / insert / extract connection points, never between two conduits.
    for side, rotation in SIDES:
        for mode in ("endpoint", "insert", "extract"):
            pieces.append({"when": {f"{side}_link": mode},
                           "apply": {"model": f"mycraft:block/copperline_conduit_{mode}_port", **rotation}})
    assert len(pieces) == 42
    json_file("blockstates/copperline_conduit.json", {"multipart": pieces})


if __name__ == "__main__":
    window_texture()
    conduit_models()
    blockstate()
