"""Original 16px WorldEdit wand sprite. Rebuild with python scripts/art/worldedit.py."""
from pathlib import Path
import json

from project_table import Pixels


ROOT = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"


def main():
    # A turned wooden rod held diagonally, a brass collar and a cut teal surveying crystal at the tip.
    palette = {
        "x": "2b1d12", "w": "6b4a2b", "h": "8f6a40", "l": "b38a55",
        "b": "8a6420", "g": "d6a640", "y": "f2d27a",
        "t": "1f6f73", "c": "3fb7b0", "s": "a8f0e6", "k": "103c40",
    }
    rows = [
        "............kkk.",
        "...........kcsck",
        "..........ktcsck",
        "..........kttcck",
        ".........gykttk.",
        "........bgyykk..",
        ".......xlbgb....",
        "......xlhx......",
        ".....xlhx.......",
        "....xlhx........",
        "...xlhx.........",
        "..xlwx..........",
        ".xhwx...........",
        ".xwx............",
        "..x.............",
        "",
    ]
    canvas = Pixels(16, 16)
    for y, row in enumerate(rows):
        assert len(row) <= 16, (y, row)
        for x, pixel in enumerate(row):
            if pixel != ".":
                canvas.dot(x, y, palette[pixel])
    canvas.save("item/worldedit_wand.png")
    model = {"parent": "minecraft:item/handheld", "textures": {"layer0": "coppermine:item/worldedit_wand"}}
    (ROOT / "models/item/worldedit_wand.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
