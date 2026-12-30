"""Offline interface fixtures. No game installation or private source artwork required."""
from io import BytesIO
import json
from pathlib import Path
import unittest

try:
    import numpy as np
    from PIL import Image, ImageDraw
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional interface tools require Pillow and NumPy") from None

from art.interface_materials import FINISHED_PORTRAITS, render
from art.texture_sheets import digest, png


def sliced(size, border):
    return json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": size[0], "height": size[1],
                                       "border": border}}}).encode()


class InterfaceTests(unittest.TestCase):
    def setUp(self):
        self.swatches = [Image.new("RGB", (8, 8), "tan") for _ in range(9)]
        self.button = Image.new("RGBA", (200, 20), "#707070")

    def paint(self, name, image, meta=None, ns="minecraft", **fields):
        row = dict(Namespace=ns, Texture="gui/" + name, Width=str(image.width), Height=str(image.height),
                   Category="gui", Animated="False")
        row.update(fields)
        return render(row, png(image), meta, self.swatches)

    def test_container_layout_ink_registration_and_tier_alpha(self):
        base = Image.new("RGBA", (256, 256))
        draw = ImageDraw.Draw(base)
        draw.rectangle((0, 0, 175, 165), fill="#c6c6c6")
        draw.rectangle((8, 18, 23, 33), fill="#8b8b8b")
        draw.point((4, 18), fill="#ef2411")
        draw.point((50, 80), fill=(85, 85, 85, 128))
        draw.point((0, 0), fill=(0, 0, 0, 0))
        layers, method = self.paint("container/inventory", base)
        self.assertEqual("workshop-panel", method)
        self.assertEqual({16, 32, 64}, set(layers))
        for tier, data in layers.items():
            scale = tier // 16
            with Image.open(BytesIO(data)) as result:
                self.assertEqual((256*scale, 256*scale), result.size)
                expected = base.resize(result.size, Image.Resampling.NEAREST)
                self.assertEqual(expected.getchannel("A").tobytes(), result.getchannel("A").tobytes())
                for x, y in ((4, 18), (50, 80), (184, 103)):
                    self.assertEqual(base.getpixel((x, y)), result.getpixel((x*scale, y*scale)))
                self.assertGreater(min(result.getpixel((60*scale, 7*scale))[:3]), 135)
                self.assertLess(max(result.getpixel((8*scale, 18*scale))[:3]), 125)
                self.assertNotEqual(result.getpixel((3*scale, 3*scale)), result.getpixel((90*scale, 3*scale)))

    def test_button_states_and_logical_slice_cuts(self):
        states = []
        for name, border in (("button", 3), ("button_disabled", 1), ("button_highlighted", 3)):
            meta = sliced(self.button.size, border)
            tiers, method = self.paint("sprites/widget/" + name, self.button, meta)
            self.assertEqual("workshop-widget", method)
            states.append(tiers[16])
            for tier, data in tiers.items():
                factor = tier // 16
                pixels = np.asarray(Image.open(BytesIO(data)))
                self.assertEqual(pixels.shape[:2], (20*factor, 200*factor))
                self.assertFalse((pixels[:, :factor] != pixels[0, 0]).any())
                self.assertTrue((pixels[:, factor:2*factor] != pixels[0, 0]).any())
        self.assertEqual(3, len(set(states)))

    def test_support_asymmetric_nine_slice_without_touching_the_sidecar(self):
        size = (8, 20)
        meta = sliced(size, {"left": 2, "right": 2, "top": 2, "bottom": 3})
        tiers, _ = self.paint("sprites/widget/slider_handle", self.button.resize(size), meta)
        self.assertEqual((32, 80), Image.open(BytesIO(tiers[64])).size)
        self.assertEqual(3, json.loads(meta)["gui"]["scaling"]["border"]["bottom"])

    def test_offset_jei_glyph_retains_registration_and_warning_state_is_inherited(self):
        glyph = Image.new("RGBA", (9, 7), (255, 255, 255, 0))
        ImageDraw.Draw(glyph).polygon([(3, 0), (7, 3), (3, 6)], fill="white")
        layers, _ = self.paint("sprites/icons/arrow_next_v2", glyph, ns="jei")
        for tier, data in layers.items():
            out = Image.open(BytesIO(data))
            self.assertEqual((9*tier//16, 7*tier//16), out.size)
            self.assertEqual(glyph.getchannel("A").resize(out.size, Image.Resampling.NEAREST).tobytes(),
                             out.getchannel("A").tobytes())
            self.assertGreater(min(out.getpixel((4*tier//16, 3*tier//16))[:3]), 180)
        self.assertIsNone(self.paint("sprites/icons/config_button_cheat", glyph, ns="jei")[0])

    def test_translucent_tab_keeps_alpha_and_unavailable_recipe_keeps_warning(self):
        tab = Image.new("RGBA", (130, 24))
        ImageDraw.Draw(tab).rectangle((0, 4, 129, 23), outline=(0, 0, 0, 191))
        meta = sliced(tab.size, {"left": 2, "right": 2, "top": 2, "bottom": 0})
        layers, _ = self.paint("sprites/widget/tab_selected", tab, meta)
        result = Image.open(BytesIO(layers[16]))
        self.assertEqual(tab.getchannel("A").tobytes(), result.getchannel("A").tobytes())
        self.assertNotEqual(result.getpixel((0, 4)), tab.getpixel((0, 4)))
        slot = Image.new("RGBA", (25, 25), "#6a6a6a")
        ImageDraw.Draw(slot).rectangle((0, 0, 24, 24), outline="#8a2222")
        layers, _ = self.paint("sprites/recipe_book/slot_uncraftable", slot)
        self.assertEqual(slot.getpixel((0, 4)), Image.open(BytesIO(layers[16])).getpixel((0, 4)))

    def test_finished_portraits_keep_native_bytes_without_reapplying_the_footer(self):
        root = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources/assets/coppermine/textures"
        for name in ("gui/station/table", "gui/station/drawer"):
            with self.subTest(name=name):
                data = (root / (name + ".png")).read_bytes()
                self.assertEqual(digest(data), FINISHED_PORTRAITS[name])
                row = {"Namespace": "coppermine", "Texture": name, "Category": "gui", "Animated": "False",
                       "Width": "192", "Height": "192", "SHA-256": digest(data)}
                outputs, method = render(row, data, None, self.swatches)
                self.assertEqual("native station painting", method)
                self.assertEqual(dict.fromkeys((16, 32, 64), data), outputs)
                self.assertIsNone(render(row, data, sliced((192, 192), 2), self.swatches)[0])
                for change in ({"SHA-256": "0"*64}, {"Width": "191"}, {"Animated": "True"}):
                    self.assertIsNone(render({**row, **change}, data, None, self.swatches)[0])

    def test_station_paper_contrast_and_unreviewed_portrait(self):
        tile = Image.new("RGBA", (192, 192), "#f8d397")
        paper, method = self.paint("station/parchment", tile, ns="coppermine")
        self.assertEqual("workshop-panel", method)
        self.assertGreater(min(Image.open(BytesIO(paper[16])).getpixel((64, 64))[:3]), 150)
        self.assertIsNone(self.paint("station/drawer", tile, ns="coppermine")[0])
        tile.putpixel((12, 12), (200, 140, 92, 125))
        self.assertIsNone(self.paint("station/parchment", tile, ns="coppermine")[0])

    def test_inherit_unsupported_metadata_paths_and_geometry(self):
        button = "sprites/widget/button"
        for meta in (None, b'{"animation":{}}', b'{"gui":{"scaling":{"type":"tile"}}}',
                     sliced((100, 20), 3), sliced(self.button.size, -1), sliced(self.button.size, 12)):
            self.assertIsNone(self.paint(button, self.button, meta)[0])
        meta = sliced(self.button.size, 3)
        for overrides in (dict(Animated="True"), dict(Category="item"), dict(Width="201")):
            self.assertIsNone(self.paint(button, self.button, meta, **overrides)[0])
        self.assertIsNone(self.paint("container/inventory", self.button)[0])
        self.assertIsNone(self.paint("sprites/hud/heart/full", self.button)[0])
        self.assertIsNone(self.paint(button, self.button, meta, ns="unknown")[0])


if __name__ == "__main__":
    unittest.main()
