"""Offline extraction checks with synthetic project items and a disposable baseline."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import numpy as np
from PIL import Image, ImageDraw

import canvas_item_sheet as sprites

IDS = ["example:item/" + name for name in ("hammer", "lens", "bag", "anklet")]
HEADER = b'{"pack":{"pack_format":34, "description":"Test (64x)"}}\n'


def art(colour):
    # Bright hidden colour must not survive in clear pixels or bleed into the next cell.
    cell = Image.new("RGBA", (128, 128), (255, 0, 255, 0))
    draw = ImageDraw.Draw(cell)
    draw.ellipse((12, 18, 115, 109), fill=colour)
    draw.ellipse((43, 45, 84, 82), fill=(255, 0, 255, 0))
    return cell


class BeltEditionTest(unittest.TestCase):
    def test_only_pinned_study_inherits_128(self):
        row = dict(painted_item=dict(original=sprites.OPEN_BEND, pixels=sprites.OPEN_PIXELS))
        pin = sprites.digest(json.dumps(row["painted_item"], sort_keys=True).encode())
        with patch.object(sprites, "OPEN_RECEIPT", pin):
            for size in sprites.SIZES:
                self.assertEqual(sprites.inherit_belt(sprites.BELT, row, size), size == 128)
            self.assertFalse(sprites.inherit_belt(sprites.OAK_DOOR, row, 128))
            self.assertFalse(sprites.inherit_belt(sprites.BELT, {}, 128))
            for key in ("original", "pixels"):
                stale = dict(painted_item=row["painted_item"] | {key: "stale"})
                with self.assertRaisesRegex(ValueError, "Stale"):
                    sprites.inherit_belt(sprites.BELT, stale, 128)


class SpriteTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.assets = self.root / "assets"
        self.enterContext(patch.object(sprites, "PROJECT_CUTOUTS", set(IDS)))
        self.enterContext(patch.object(sprites, "ASSETS", self.assets))
        self.sheet = self.root / "sheet.png"
        self.base = self.root / "baseline.zip"
        self.output = self.root / "fresh"
        self.entries = {"pack.mcmeta": HEADER}
        source = Image.new("RGBA", (16, 16))
        ImageDraw.Draw(source).rectangle((1, 1, 14, 14), fill="white")
        for item in IDS:
            resource = item.split(":")[1]
            model = self.assets / f"example/models/{resource}.json"
            model.parent.mkdir(parents=True, exist_ok=True)
            parent = "handheld" if item == IDS[0] else "generated"
            model.write_text(json.dumps({"parent": "minecraft:item/" + parent, "textures": {"layer0": item}}))
            name = f"assets/example/textures/{resource}.png"
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            source.save(path)
            self.entries[name] = sprites.png(source.resize((64, 64), Image.NEAREST))
        self.hammer = "assets/example/textures/item/hammer.png"
        self.write_base()
        art("blue").save(self.sheet)

    def write_base(self):
        with ZipFile(self.base, "w") as pack:
            for name, value in self.entries.items():
                pack.writestr(name, value)

    def build(self, *, size=64, columns=1, items=IDS[:1], holes=None):
        return sprites.build(self.base, self.sheet, self.output, size=size, columns=columns, items=items, holes=holes)

    def reject(self, pattern, **options):
        with self.assertRaisesRegex(ValueError, pattern):
            self.build(**options)
        self.assertFalse(self.output.exists())

    def test_native_contour_hole_and_clean_transparency_at_each_size(self):
        for size in sprites.SIZES:
            with self.subTest(size=size):
                self.output = self.root / str(size)
                row = self.build(size=size)["items"][IDS[0]]
                self.assertEqual(len(row["holes"]), 1)
                self.assertEqual(row["baseline_size"], 64)
                self.assertEqual(row["alpha_policy"], "painted-cutout")
                self.assertEqual(row["layer0"], IDS[0])
                self.assertEqual(row["parent"], "minecraft:item/handheld")
                with Image.open(self.output / self.hammer) as image:
                    self.assertEqual(image.size, (size, size))
                    rgba = np.asarray(image)
                    self.assertEqual(set(np.unique(rgba[..., 3])), {0, 255})
                    self.assertFalse(rgba[rgba[..., 3] == 0, :3].any())
                    self.assertEqual(image.getpixel((size // 2, size // 2)), (0, 0, 0, 0))
                    expected = sprites.sprite_edition(art("blue"), size)
                    self.assertEqual(image.getchannel("A").tobytes(), expected.getchannel("A").tobytes())

    def test_a_lost_opening_or_a_surprise_pinprick_stops_the_entire_sheet(self):
        sheet = Image.new("RGBA", (256, 128))
        sheet.paste(art("red"), (0, 0))
        sheet.paste(art("blue"), (128, 0))
        sheet.save(self.sheet)
        self.reject("one nonnegative", columns=2, items=IDS[:2], holes=[1])
        for expected in (0, 2):
            self.reject("example:item/lens", columns=2, items=IDS[:2], holes=[1, expected])
        audit = self.build(columns=2, items=IDS[:2], holes=[1, 1])
        row = audit["items"][IDS[0]]
        self.assertEqual(row["baseline_sha256"], sprites.digest(self.entries[self.hammer]))
        model = self.assets / "example/models/item/hammer.json"
        self.assertEqual(row["model_sha256"], sprites.digest(model.read_bytes()))

    def test_sheet_order_explicit_mapping_and_preservation(self):
        sheet = Image.new("RGBA", (256, 256))
        colours = ["red", "blue", "green", "orange"]
        for index, colour in enumerate(colours):
            sheet.paste(art(colour), (index % 2 * 128, index // 2 * 128))
        sheet.save(self.sheet)
        before = self.base.read_bytes(), self.sheet.read_bytes()
        order = IDS[::-1]
        audit = self.build(columns=2, items=order)
        files = {p.relative_to(self.output).as_posix() for p in self.output.rglob("*") if p.is_file()}
        self.assertEqual(files, self.entries.keys())
        self.assertEqual((self.output / "pack.mcmeta").read_bytes(), HEADER)
        for item, colour in zip(order, colours):
            row = audit["items"][item]
            data = (self.output / row["path"]).read_bytes()
            self.assertEqual(row["sha256"], sprites.digest(data))
            with Image.open(BytesIO(data)) as image:
                self.assertEqual(image.getpixel((32, 15)), art(colour).getpixel((64, 30)))
        with self.assertRaises(FileExistsError):
            self.build(columns=2, items=order)
        self.assertEqual((self.base.read_bytes(), self.sheet.read_bytes()), before)

    def test_ambiguous_cells_and_layout_leave_no_selection(self):
        for position, alpha, reason in (((0, 1), 2, "margin"), ((3, 3), 255, "Detached")):
            image = art("red")
            image.putpixel(position, (0, 0, 0, alpha))
            image.save(self.sheet)
            self.reject(reason)
        late_failure = Image.new("RGBA", (256, 128))
        late_failure.paste(art("blue"), (0, 0))
        late_failure.save(self.sheet)
        self.reject("Empty", columns=2, items=IDS[:2])
        self.reject("Unexpected image sheet")
        self.reject("complete grid", columns=2, items=IDS[:3])
        self.reject("unique", columns=2, items=IDS[:1] * 2)
        self.reject("supported edition", size=48)
        self.reject("complete grid", columns=0)
        art("red").resize((64, 64)).save(self.sheet)
        self.reject("smaller", size=128)

    def test_flat_item_id_and_model_required(self):
        for item in ("../escape", "example:block/hammer", "example:item/a/b", "example:item/../hammer"):
            self.reject("flat", items=[item])
        self.reject("Missing", items=["example:item/missing"])
        model = self.assets / "example/models/item/hammer.json"
        original = json.loads(model.read_bytes())
        for change in ({"parent": "minecraft:block/cube_all"}, {"elements": []},
                       {"textures": {"layer0": IDS[1]}}, {"overrides": [{}]}):
            model.write_text(json.dumps(original | change))
            self.reject("Unsupported item model")

    def test_custom_renderer_needs_review_even_for_a_direct_model(self):
        with patch.object(sprites, "PROJECT_CUTOUTS", set()):
            self.reject("Unresolved project item renderer")

    def test_other_model_consumers_and_partial_alpha_are_not_simple_cutouts(self):
        other = self.assets / "example/models/item/other.json"
        other.write_text(json.dumps({"textures": {"layer1": IDS[0]}}))
        self.reject("Shared resource")
        other.unlink()
        child = "assets/other/models/item/variant.json"
        self.entries[child] = json.dumps({"parent": IDS[0]})
        self.write_base()
        self.reject("Shared resource")
        del self.entries[child]
        partial = art("red").resize((64, 64))
        partial.putpixel((31, 31), (0, 0, 0, 1))
        self.entries[self.hammer] = sprites.png(partial)
        self.write_base()
        self.reject("static square")

    def test_requires_static_transparency_and_no_sprite_metadata(self):
        art("red").convert("RGB").save(self.sheet)
        self.reject("RGBA PNG")
        art("red").save(self.sheet, save_all=True, append_images=[art("blue")])
        self.reject("static")
        Image.new("RGBA", (128, 128), "white").save(self.sheet)
        self.reject("margin")
        art("blue").save(self.sheet)
        self.entries[self.hammer + ".mcmeta"] = b'{"animation":{}}'
        self.write_base()
        self.reject("metadata")
        del self.entries[self.hammer + ".mcmeta"]
        self.entries[self.hammer] = sprites.png(Image.new("RGBA", (64, 128)))
        self.write_base()
        self.reject("static square")

    def test_ambiguous_baseline(self):
        self.entries[self.hammer.upper()] = self.entries[self.hammer]
        self.write_base()
        self.reject("Duplicate")
        del self.entries[self.hammer.upper()]
        self.entries["pack.mcmeta"] = b'{"pack":{"pack_format":34,"description":"Example"},"filter":{}}'
        self.write_base()
        self.reject("simple")
        self.entries["pack.mcmeta"] = HEADER
        del self.entries[self.hammer]
        self.write_base()
        self.reject("Missing")


if __name__ == "__main__":
    unittest.main()
