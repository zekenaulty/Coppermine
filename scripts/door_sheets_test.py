"""Exercise whole-leaf filtering without any game assets or service calls."""
from io import BytesIO
import unittest

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

from art import door_sheets
from art.texture_sheets import png


class DoorTests(unittest.TestCase):
    def setUp(self):
        self.keys = [f"minecraft:{wood}_door_{half}"
                     for half in ("top", "bottom") for wood in ("spruce", "birch")]
        self.recipe = dict(textures=self.keys, doors=[[0, 0, 96, 192], [99, 0, 195, 192]])
        sheet = Image.new("RGBA", (195, 192), "magenta")
        sheet.paste("brown", (0, 0, 96, 192))
        sheet.paste("tan", (99, 0, 195, 192))
        sheet.paste("gold", (30, 89, 50, 96))
        sheet.paste("black", (130, 96, 170, 119))
        self.sheet = sheet
        self.raw = png(sheet)

    def test_full_height_master_then_slice(self):
        tiles = list(door_sheets.split(self.raw, self.recipe, self.keys))
        self.assertEqual(self.keys, [k for k, _ in tiles])
        reference = {key: Image.open(BytesIO(data)).convert("RGBA") for key, data in tiles}
        masters, records = {}, {}
        door_sheets.verify(self.raw, self.recipe, self.keys, reference, masters, records)
        for i, key in enumerate(self.keys):
            self.assertEqual(self.keys[(i+2) % 4], records[key]["partner"])
            self.assertEqual(96, records[key]["pixels"])
            face = self.sheet.crop(self.recipe["doors"][i % 2])
            for size in (16, 32, 64):
                resized = face.resize((size, 2*size), Image.Resampling.LANCZOS)
                y = size * (i // 2)
                expected = resized.crop((0, y, size, y+size))
                actual = door_sheets.slice_leaf(masters[key], size, records[key]["half"])
                self.assertEqual(expected.tobytes(), actual.tobytes())
                if size == 64:
                    self.assertEqual(reference[key].tobytes(), actual.tobytes())
        with self.assertRaisesRegex(ValueError, "native detail"):
            door_sheets.slice_leaf(masters[self.keys[0]], 256, 0)
        reference[self.keys[-1]].putpixel((4, 2), (100, 100, 100, 0))
        with self.assertRaisesRegex(ValueError, "reproduce"):
            door_sheets.verify(self.raw, self.recipe, self.keys, reference, {}, {})

    def test_ambiguous_pairs_and_invalid_geometry(self):
        for change in (dict(cuts={}), dict(textures=self.keys[:2]+self.keys[2:][::-1]),
                       dict(doors=[[0, 0, 100, 192], [99, 0, 195, 192]]),
                       dict(doors=[[0, 0, 64, 192], [99, 0, 195, 192]]),
                       dict(doors=[[0, 0, 96, 192], [99, 0, 195, 193]])):
            with self.subTest(change=change), self.assertRaises(ValueError):
                door_sheets.leaves(self.raw, self.recipe | change)
        self.sheet.putpixel((17, 15), (0, 0, 0, 254))
        with self.assertRaisesRegex(ValueError, "opaque"):
            door_sheets.leaves(png(self.sheet), self.recipe)
