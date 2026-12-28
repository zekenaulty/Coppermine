"""In-memory Copper & Canvas fixtures for the approved cutout library."""
from hashlib import sha256
from io import BytesIO
import json
import unittest

from PIL import Image, PngImagePlugin

from . import approved_items as items


HAMMER = "coppermine:item/stone_hammer"
METAL = "coppermine:item/armor/helmet/base_0_metal"


def encode(image, **options):
    stream = BytesIO()
    image.save(stream, "PNG", **options)
    return stream.getvalue()


def cutout(size):
    image = Image.new("RGBA", (size, size))
    image.putpixel((3, 4), (size, size, size, 255))
    return image


class ApprovedItemsTest(unittest.TestCase):
    def setUp(self):
        self.editions = {side: encode(cutout(side)) for side in (16, 32, 64, 128)}
        self.png, self.record = items.bundle(HAMMER, self.editions)

    def test_exact_layout_and_stable_files_after_json_round_trip(self):
        reverse = dict(reversed(list(self.editions.items())))
        self.assertEqual(items.bundle(HAMMER, reverse), (self.png, self.record))
        record = json.loads(json.dumps(self.record))
        record["approval"] = "#504"
        self.assertEqual(record["sha256"], sha256(self.png).hexdigest())
        expected = Image.new("RGBA", (192, 128))
        for side, origin in ((128, (0, 0)), (64, (128, 0)), (32, (128, 64)), (16, (160, 64))):
            expected.paste(cutout(side), origin)
            self.assertEqual(items.read(HAMMER, self.png, record, side), self.editions[side])
        self.assertEqual(self.png, encode(expected))

    def test_legacy_or_complete_cohort_only(self):
        self.assertEqual(len(items.RESOURCES), 85)
        legacy = {HAMMER: {"kind": "silhouette"}, "t:block/test": {"kind": "guided"}}
        items.validate_set({})
        items.validate_set(legacy)
        records = {name: dict(self.record, resource=name) for name in items.RESOURCES}
        items.validate_set(legacy | records)
        for bad in ({HAMMER: self.record}, records | legacy, {HAMMER: None},
                    {HAMMER: dict(self.record, kind="silhouette")}, {METAL: self.record}):
            with self.assertRaises(ValueError):
                items.validate_set(bad)

    def test_strict_resources_and_sizes(self):
        for bad in ("minecraft:item/stone_hammer", "coppermine:item/armor/helmet/base_5", HAMMER + ".png", None):
            with self.assertRaises(ValueError):
                items.bundle(bad, self.editions)
        for bad in (256, 16.0, "16", False):
            with self.assertRaises(ValueError):
                items.read(HAMMER, self.png, self.record, bad)
        incomplete = dict(self.editions)
        del incomplete[16]
        for bad in (incomplete, incomplete | {16.0: self.editions[16]}, self.editions | {256: self.editions[16]}):
            with self.assertRaises(ValueError):
                items.bundle(HAMMER, bad)

    def test_malformed_or_inconsistent_records(self):
        editions = self.record["editions"]
        for edits in ({"layout": "unknown"}, {"size": [128, 192]}, {"alpha": 1}, {"wrap": True},
                      {"resource": METAL}, {"kind": "guided"}, {"sha256": "0" * 64},
                      {"editions": {"16": editions["16"]}}, {"editions": editions | {"64": None}},
                      {"editions": editions | {"256": "0" * 64}}):
            with self.subTest(edits=edits), self.assertRaises(ValueError):
                items.read(HAMMER, self.png, self.record | edits, 16)

    def test_invalid_image_encodings(self):
        info = PngImagePlugin.PngInfo()
        info.add_text("Comment", "discarded by an ordinary encoder")
        animated = encode(cutout(16), save_all=True, append_images=[Image.new("RGBA", (16, 16))])
        for bad in (b"", self.editions[16][:-3], self.editions[16] + b"tail", self.editions[32], animated,
                    encode(cutout(16).convert("RGB")), encode(cutout(16), pnginfo=info)):
            with self.assertRaises(ValueError):
                items.bundle(HAMMER, self.editions | {16: bad})

    def test_cutouts_and_tints(self):
        for color in ((0, 0, 0, 0), (0, 0, 0, 255)):
            with self.assertRaises(ValueError):
                items.bundle(HAMMER, self.editions | {16: encode(Image.new("RGBA", (16, 16), color))})
        for color in ((7, 0, 0, 0), (88, 88, 88, 128), (250, 10, 232, 255)):
            image = cutout(16)
            image.putpixel((0, 2), color)
            with self.assertRaises(ValueError):
                items.bundle(HAMMER, self.editions | {16: encode(image)})
        png, record = items.bundle(METAL, self.editions)
        self.assertEqual(items.read(METAL, png, record, 32), self.editions[32])
        ink = cutout(16)
        ink.putpixel((1, 1), (54, 43, 53, 255))
        editions = self.editions | {16: encode(ink)}
        png, record = items.bundle(HAMMER, editions)
        self.assertEqual(items.read(HAMMER, png, record, 16), editions[16])
        with self.assertRaisesRegex(ValueError, "grayscale"):
            items.bundle(METAL, editions)

    def test_rehashed_master_cannot_hide_bad_padding_or_changed_unselected_cell(self):
        for pos, color, why in (((191, 127), (0, 3, 0, 0), "padding"), ((175, 91), (0, 0, 0, 255), "padding"),
                                ((3, 4), (1, 1, 1, 255), "Edition hash"), ((2, 1), (3, 0, 0, 0), "clear")):
            with self.subTest(pos=pos), Image.open(BytesIO(self.png)) as sheet:
                sheet.putpixel(pos, color)
                png = encode(sheet)
                with self.assertRaisesRegex(ValueError, why):
                    items.read(HAMMER, png, dict(self.record, sha256=sha256(png).hexdigest()), 16)


if __name__ == "__main__":
    unittest.main()
