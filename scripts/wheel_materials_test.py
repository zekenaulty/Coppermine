"""Offline checks for fitted Create mechanisms, without redistributing game art."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import unittest

try:
    from PIL import Image
    from art import entity_materials, wheel_materials as wm
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("The wheel material tools require Pillow and NumPy") from None


# SHA-256 of the unpacked 8-bit alpha channels in Create 1.21.1-6.0.10.
MASKS = {
    "axis": "c41c6be83c55b751ebbbb5904f9ee93f0283b6458b6de8a561f1183136c33bcd",
    "cogwheel_axis": "c41c6be83c55b751ebbbb5904f9ee93f0283b6458b6de8a561f1183136c33bcd",
    "axis_top": "70185f5e3f39a6b035470c08cf79b6663d4fac2ebedaee573316173da08ca273",
    "waterwheel_metal": "6ed29b8714a40cc9cca805b4b99fc2cc9aa085242e13cb48c2e62ae4f1a8be98",
    "cogwheel": "85a69708b1339c02735e111a5894a3e42ae735191ede1e3e55310728fcb2b59b",
    "large_cogwheel": "288080b2489ef0e70d3d42566c83a0417d4e0e7a5848eb95a625e39aee4da73c",
    "millstone": "4fae33bb277154a90101470e4d3cbfd74831d90f937ea91325c089faffb68c01",
}


class WheelMaterialsTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        archive = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
        cls.swatches, _ = entity_materials.materials(archive)

    def fixture(self, name):
        side, parts = wm._PARTS[name]
        image = Image.new("RGBA", (side, side))
        for _, x, y, right, bottom in parts:
            self.assertIsNone(image.crop((x, y, right, bottom)).getbbox())
            image.paste((255, 0, 255, 255), (x, y, right, bottom))
        self.assertEqual(sha256(image.getchannel("A").tobytes()).hexdigest(), MASKS[name])
        return {"Namespace": "create", "Texture": "block/" + name, "Animated": "False"}, image

    def test_all_masks_and_tiers(self):
        self.assertEqual(set(MASKS), wm.SUPPORTED)
        for name in wm.SUPPORTED:
            with self.subTest(name=name):
                row, image = self.fixture(name)
                outputs, reason = wm.render(row, wm.png(image), None, self.swatches)
                self.assertEqual(reason, "fitted mechanism")
                self.assertEqual(set(outputs), {16, 32, 64})
                for tier, data in outputs.items():
                    size = image.width * tier // 16
                    with Image.open(BytesIO(data)) as art:
                        self.assertEqual(art.size, (size, size))
                        alpha = image.getchannel("A").resize(art.size, Image.Resampling.NEAREST)
                        self.assertEqual(alpha.tobytes(), art.getchannel("A").tobytes())
                        colors = {color for _, color in art.getcolors(art.width**2)}
                        self.assertGreater(len(colors), 6)
                        self.assertNotIn((255, 0, 255, 255), colors)

    def test_reject_unverified_input(self):
        row, image = self.fixture("axis")
        data = wm.png(image)
        for change in ({"Animated": "True"}, {"Namespace": "coppermine"}, {"Texture": "block/shaft"}):
            self.assertIsNone(wm.render(row | change, data, None, self.swatches)[0])
        self.assertIsNone(wm.render(row, data, b"{}", self.swatches)[0])
        self.assertIsNone(wm.render(row, wm.png(image.resize((32, 32))), None, self.swatches)[0])
        image.putpixel((6, 4), (255, 255, 255, 127))
        self.assertIsNone(wm.render(row, wm.png(image), None, self.swatches)[0])

    def test_mechanical_details(self):
        def master(name):
            row, image = self.fixture(name)
            outputs, _ = wm.render(row, wm.png(image), None, self.swatches)
            return Image.open(BytesIO(outputs[64]))

        shaft = master("axis")
        for y in (31, 32, 63):
            self.assertEqual(shaft.crop((24, 0, 40, 1)).tobytes(), shaft.crop((24, y, 40, y+1)).tobytes())
        spindle = master("cogwheel_axis")
        self.assertEqual(shaft.getpixel((32, 32)), spindle.getpixel((32, 32)))
        self.assertGreater(spindle.getpixel((32, 20))[0], spindle.getpixel((32, 20))[2] + 70)
        mill = master("millstone")
        self.assertLess(max(mill.getpixel((104, 40))[:3]), 32)
        self.assertGreater(min(mill.getpixel((24, 24))[:3]), 70)
        self.assertGreater(mill.getpixel((104, 72))[0], mill.getpixel((104, 72))[2] + 30)


if __name__ == "__main__":
    unittest.main()
