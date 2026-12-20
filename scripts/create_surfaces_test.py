"""Synthetic GUI registrations. No installed client or private mod assets required."""
from io import BytesIO
import unittest
from unittest.mock import patch

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow and NumPy") from None

from art import create_surfaces as surfaces
from art.texture_sheets import digest, png

SWATCHES = [Image.new("RGB", (16, 16), "gray")] * 9


def draw(ns, name, image, meta=None, **changes):
    data = png(image)
    row = {"Namespace": ns, "Texture": name, "Category": "teams" if ns == "ftbteams" else "gui",
           "Width": str(image.width), "Height": str(image.height), "Animated": "False", "SHA-256": digest(data)}
    return surfaces.render({**row, **changes}, data, meta, SWATCHES)


def panel(name, image):
    # Replace only the private source pin. Exercise the real UV bounds and palette.
    fixture = (digest(png(image))[:16], *surfaces.CREATE[name][1:])
    with patch.dict(surfaces.CREATE, {name: fixture}):
        return draw("create", "gui/" + name, image)


class CreateSurfaceTests(unittest.TestCase):
    def test_outer_pixels_translucent_art_and_stock_counter_keep_registration(self):
        stock = Image.new("RGBA", (256, 256), "#8c5d4b")
        stock.putpixel((10, 10), (130, 90, 77, 85))
        stock.putpixel((11, 11), (140, 93, 75, 0))
        stock.putpixel((12, 12), (255, 255, 255, 255))
        outputs, method = panel("stock_keeper", stock)
        self.assertEqual("workshop-panel", method)
        self.assertEqual({16, 32, 64}, set(outputs))
        for tier, data in outputs.items():
            k = tier//16
            out = Image.open(BytesIO(data))
            self.assertEqual((256*k, 256*k), out.size)
            expected = stock.resize(out.size, Image.Resampling.NEAREST)
            self.assertEqual(out.getchannel("A").tobytes(), expected.getchannel("A").tobytes())
            for y0, y1 in ((36, 48), (68, 80), (160, 256)):
                box = (0, y0*k, 256*k, y1*k)
                self.assertEqual(expected.crop(box).tobytes(), out.crop(box).tobytes())
            for i in (10, 11, 12):
                self.assertEqual(out.getpixel((i*k, i*k)), stock.getpixel((i, i)))
            self.assertNotEqual(out.getpixel((0, 0)), stock.getpixel((0, 0)))

    def test_widgets_respect_states_and_unselected_indicator_banks(self):
        source = Image.new("RGB", (256, 256), "#8b8b8b")
        source.paste("#8892c9", (18, 0, 36, 18))
        source.paste("#a5afe6", (36, 0, 54, 18))
        outputs, _ = panel("widgets", source)
        for tier, data in outputs.items():
            k = tier//16
            out = Image.open(BytesIO(data))
            states = [out.getpixel(((x+8)*k, 9*k))[:3] for x in (0, 18, 36, 90)]
            self.assertEqual(4, len(set(states)))
            self.assertLess(sum(states[-1]), sum(states[0]))
            for x, y in ((72, 0), (0, 18), (52, 51), (219, 4), (0, 185), (0, 209)):
                self.assertEqual((139, 139, 139), out.getpixel((x*k, y*k))[:3])

    def test_package_filter_fixed_title_ink_is_readable(self):
        source = Image.new("RGBA", (256, 256), "#68849f")
        outputs, _ = panel("filters_2", source)

        def luminance(rgb):
            value = np.asarray(rgb, dtype=float) / 255
            return np.where(value <= .04045, value/12.92, ((value+.055)/1.055)**2.4) @ [.2126, .7152, .0722]

        for tier, data in outputs.items():
            k = tier // 16
            rgb = np.asarray(Image.open(BytesIO(data)))[:, :, :3]
            # Create requests #3d3c48. The client capture rounds it down to #3c3b47.
            text = luminance([61, 60, 72])
            field = luminance(rgb[2*k:13*k, 12*k:207*k])
            self.assertGreaterEqual((field.min()+.05)/(text+.05), 4.5)
            self.assertLess(rgb[23*k, 100*k, 1], 150)
            self.assertEqual(tuple(rgb[7*k, 7*k]), (99, 222, 188))

    def test_single_controls_keep_signals_and_tier_masks(self):
        for ns, key in (("jei", "gui/sprites/icons/config_button_cheat"), ("ftbteams", "teams"),
                        ("ftbquests", "gui/alert"), ("jade", "gui/sprites/energy")):
            icon = Image.new("RGBA", (16, 16))
            icon.paste((215, 45, 32, 255), (1, 4, 15, 9))
            icon.putpixel((0, 4), (215, 45, 32, 170))
            outputs, method = draw(ns, key, icon)
            self.assertEqual("workshop-widget", method)
            for tier, data in outputs.items():
                arr = np.asarray(Image.open(BytesIO(data)))
                guide = np.asarray(icon.resize((tier, tier), Image.Resampling.NEAREST))
                np.testing.assert_array_equal(arr[:, :, 3], guide[:, :, 3])
                np.testing.assert_array_equal(arr[guide[:, :, 3] < 255], guide[guide[:, :, 3] < 255])
                self.assertTrue((arr[:, :, 0][arr[:, :, 3] == 255] > 150).all())

    def test_do_not_repaint_tinted_technical_or_unverified_assets(self):
        for ns, key in (("create", "gui/icons"), ("create", "gui/logo"), ("create", "gui/trainmap_sprite_sheet"),
                        ("jade", "gui/sprites/progress_base"), ("ftbquests", "gui/pin"),
                        ("jei", "gui/sprites/exclusion_area_shadow")):
            self.assertNotIn((ns, key), surfaces.SUPPORTED)
        self.assertIsNone(draw("create", "gui/filters", Image.new("RGB", (256, 256)))[0])
        gray = Image.new("RGB", (16, 16), "gray")
        for changes in ({"meta": b"{}"}, {"Animated": "True"}, {"SHA-256": "0"*64}, {"Category": "block"}):
            self.assertIsNone(draw("ftbquests", "gui/alert", gray, **changes)[0])
        self.assertIsNone(draw("ftbquests", "gui/alert", Image.new("RGB", (8, 8)))[0])


if __name__ == "__main__":
    unittest.main()
