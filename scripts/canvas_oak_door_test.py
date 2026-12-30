"""Oak inventory and world textures use different alpha contracts. No game assets or requests."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image

import canvas_item_sheet as sheets
import copper_canvas as c


class OakDoorTest(unittest.TestCase):
    def test_pilot_item_and_linked_block(self):
        root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        item = "minecraft:item/oak_door"
        block = "minecraft:block/oak_door"
        model = json.dumps(dict(parent="minecraft:item/generated", textures=dict(layer0=item))).encode()
        source = Image.new("RGBA", (16, 16))
        source.paste("brown", (3, 2, 13, 16))
        sprite = sheets.png(source)
        with ZipFile(root / "game.jar", "x") as jar:
            jar.writestr("assets/minecraft/models/item/oak_door.json", model)
            for t in (item, block + "_bottom", block + "_top"):
                jar.writestr(c.Sources.entry(t), sprite)
        s = c.Sources(root / "game.jar", root, root)
        art, library = c.Art(), c.canvas.Library(root)
        plan = json.loads((c.ART / "plans/pilot-506.json").read_text())
        self.assertIn({"object": block}, plan["jobs"])
        top, icon = c.selected(plan, [block], art)
        self.assertEqual(c.selected(plan, [block + "_bottom"], art), [top])
        self.assertEqual((top["kind"], top["bottom"]), ("door", block + "_bottom"))
        self.assertEqual(icon["target"], item)
        with self.assertRaisesRegex(ValueError, "stale"):
            c.item_contract(icon, s)
        pins = sheets.digest(model), sheets.digest(sprite), *sheets.REVIEWED[item][2:]
        with patch.dict(sheets.REVIEWED, {item: pins}), patch.object(c.canvas, "request", side_effect=AssertionError):
            for words in (c.style(), dict(c.style(), common="Synthetic alternate style")):
                words["reference_image"] = None
                job, _, tint = c.build(icon, library, s, words, art)
                self.assertEqual(job.params()["background"], "transparent")
                self.assertFalse(tint or job.images)
                self.assertNotIn("magenta", job.prompt.lower())
                self.assertIn("four", job.prompt)
                door, _, _ = c.build(top, library, s, words, art)
                self.assertEqual(door.size, "1024x1536")
                self.assertIn("magenta", door.prompt)
                self.assertFalse(door.background)
            with self.assertRaisesRegex(ValueError, "item_policy"):
                c.item_contract(dict(icon, sprite=False), s)
        for name in ("spruce_door", "copper_door", "waxed_copper_door"):
            self.assertNotIn("minecraft:item/" + name, sheets.REVIEWED)

    def test_four_upper_panes_and_clear_margin(self):
        cell = Image.new("RGBA", (64, 64))
        cell.paste("brown", (12, 4, 52, 60))
        for x in (16, 36):
            for y in (8, 24):
                cell.paste((0, 0, 0, 0), (x, y, x+12, y+12))
        for size in sheets.SIZES:
            def render(image):
                return sheets.render(image, size, "minecraft:item/oak_door", alpha_policy=sheets.PAINTED)
            self.assertEqual(len(render(cell)[1]["holes"]), 4)
            missing = cell.copy()
            missing.paste("brown", (16, 8, 28, 20))
            for bad in (missing, cell.transpose(Image.Transpose.FLIP_TOP_BOTTOM)):
                with self.assertRaisesRegex(ValueError, "pane"):
                    render(bad)
            cell_edge = cell.copy()
            cell_edge.paste("brown", (12, 60, 52, 64))
            with self.assertRaisesRegex(ValueError, "margin"):
                render(cell_edge)
