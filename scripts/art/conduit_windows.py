"""Original copper inspection windows; keep conduit bounds and use chunk-baked cutout faces."""
import copy
import json
from pathlib import Path

from processing_machines import json_file
from project_table import Pixels


ASSETS = Path(__file__).resolve().parents[2] / "demo/src/main/resources/assets/mycraft"


def window_texture():
    # A one-sixteenth edge keeps the frame readable at mid-range. The pane's center is genuinely clear;
    # a few opaque glints suggest glass without a blended, sorting-sensitive full-pane layer.
    p = Pixels(32, 32)
    p.box(0, 0, 31, 0, "d6a474")
    p.box(0, 0, 0, 31, "bf8759")
    p.box(0, 31, 31, 31, "77533c")
    p.box(31, 0, 31, 31, "916342")
    # Shaded inner lip keeps a single fine line visible when downsampled in the world.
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


def window_model(part):
    old = json.loads((ASSETS / f"models/block/copperline_conduit_{part}.json").read_text())
    model = copy.deepcopy(old)
    model["render_type"] = "minecraft:cutout"
    model["textures"]["window"] = "mycraft:block/conduit_window"
    for element in model["elements"]:
        # The original narrow corner seam stays copper. Shells, bands and collars become windows.
        if element.get("name") == "junction seam":
            continue
        for face in element["faces"].values():
            face["texture"] = "#window"
            face["uv"] = [0, 0, 16, 16]
    assert [(e["from"], e["to"]) for e in old["elements"]] == [(e["from"], e["to"]) for e in model["elements"]]
    json_file(f"models/block/copperline_conduit_{part}_window.json", model)


def blockstate():
    pieces = []
    for clear in (False, True):
        name = "_window" if clear else ""
        pieces.append({"when": {"transparent": str(clear).lower()}, "apply": {
            "model": f"mycraft:block/copperline_conduit_core{name}"}})
        for side, rotation in (("north", {}), ("east", {"y": 90}), ("south", {"y": 180}),
                               ("west", {"y": 270}), ("up", {"x": 270}), ("down", {"x": 90})):
            pieces.append({"when": {"transparent": str(clear).lower(), f"{side}_link": "conduit|insert|extract"},
                           "apply": {"model": f"mycraft:block/copperline_conduit_arm{name}", **rotation}})
    # Ports keep their existing gear/flange identity in either casing mode.
    for side, rotation in (("north", {}), ("east", {"y": 90}), ("south", {"y": 180}),
                           ("west", {"y": 270}), ("up", {"x": 270}), ("down", {"x": 90})):
        for mode in ("insert", "extract"):
            pieces.append({"when": {f"{side}_link": mode},
                           "apply": {"model": f"mycraft:block/copperline_conduit_{mode}_port", **rotation}})
    assert len(pieces) == 26
    json_file("blockstates/copperline_conduit.json", {"multipart": pieces})


if __name__ == "__main__":
    window_texture()
    window_model("core")
    window_model("arm")
    blockstate()
