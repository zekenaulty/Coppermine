"""Exercise reading-screen geometry without bundling client art or Workshop assets."""
from io import BytesIO
import unittest
from unittest.mock import patch

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow and NumPy") from None

from art import reading_materials as reading
from art.texture_sheets import digest, png


# A ramp makes an unwrapped brush put its biggest step at the repeat boundary.
SWATCHES = [Image.linear_gradient("L").rotate(90).convert("RGB")] * 9


def render(name, source, meta=None, *, pin=True, **changes):
    data = png(source)
    size, fingerprint = reading._LAYOUT[name]
    row = dict(Namespace="minecraft", Category="gui", Texture=name, Animated="False",
               Width=str(source.width), Height=str(source.height), **{"SHA-256": digest(data)})
    if pin:
        fingerprint = digest(data)[:16]
    with patch.dict(reading._LAYOUT, {name: (size, fingerprint)}):
        return reading.render(row | changes, data, meta, SWATCHES)


def luminance(rgb):
    v = np.asarray(rgb, dtype=float)/255
    return np.where(v <= .04045, v/12.92, ((v+.055)/1.055)**2.4) @ [.2126, .7152, .0722]


class ReadingMaterialsTests(unittest.TestCase):
    def outputs(self, name, source, expected):
        tiers, method = render(name, source)
        self.assertEqual(method, expected)
        self.assertEqual(set(tiers), {16, 32, 64})
        for tier, data in tiers.items():
            k = tier // 16
            with Image.open(BytesIO(data)) as image:
                self.assertEqual((source.width*k, source.height*k), image.size)
                ref = np.asarray(source.resize(image.size, Image.Resampling.NEAREST))
                art = np.asarray(image)
            np.testing.assert_array_equal(ref[..., 3], art[..., 3])
            self.assertTrue((ref != art).any())
            yield k, art, ref

    def test_window_title_contrast_clipping_and_shadow_bytes(self):
        window = Image.new("RGBA", (256, 256), (95, 45, 10, 0))
        window.paste("#c6c6c6", (0, 0, 252, 140))
        window.paste((0, 0, 0, 109), (9, 18, 243, 131))
        window.paste((0, 0, 0, 0), (15, 24, 237, 125))
        for k, art, ref in self.outputs("gui/advancements/window", window, "workshop-panel"):
            title = art[6*k:15*k, 8*k:244*k, :3]
            self.assertGreaterEqual((luminance(title).min()+.05)/(luminance([64]*3)+.05), 4.5)
            shadow = ref[..., 3] < 255
            np.testing.assert_array_equal(art[shadow], ref[shadow])
            self.assertEqual(tuple(art[74*k, 4*k, :3]), (103, 237, 200))

    def test_book_preserves_writing_space_page_number_and_unsampled_sheet(self):
        book = Image.new("RGBA", (256, 256), (45, 37, 11, 0))
        book.paste("#75321e", (20, 1, 166, 181))
        book.paste("#f9eed0", (26, 8, 158, 173))
        book.paste("#951a13", (29, 16, 31, 26))
        book.paste("#dae5e8", (191, 202, 254, 220))
        for k, art, ref in self.outputs("gui/book", book, "workshop-panel"):
            field = art[16*k:165*k, 36*k:150*k, :3]
            self.assertGreater((luminance(field).min()+.05)/.05, 10)
            np.testing.assert_array_equal(art[192*k:], ref[192*k:])
            np.testing.assert_array_equal(art[:, 192*k:], ref[:, 192*k:])
            self.assertEqual(tuple(art[7*k, 26*k, :3]), (103, 237, 200))
            self.assertLess(art[16*k, 29*k, 1], 100)

    def test_all_five_grounds_wrap_and_keep_distinct_tab_colors(self):
        samples = set()
        for name in reading.SUPPORTED:
            if "/backgrounds/" not in name[1]:
                continue
            field = Image.new("RGBA", (16, 16), "gray")
            for k, art, _ in self.outputs(name[1], field, "workshop-backdrop"):
                delta = np.abs(art[:, 0, :3].astype(int) - art[:, -1, :3])
                self.assertLessEqual(delta.max(), 2)
                if k == 4:
                    samples.add(tuple(art[0, 0, :3]))
        self.assertEqual(len(samples), 5)

    def test_scrolling_menu_and_separator_polarity(self):
        for prefix in ("gui/", "gui/inworld_"):
            for part, alpha in (("menu_background", 64), ("menu_list_background", 112)):
                field = Image.new("RGBA", (16, 16), (0, 0, 0, alpha))
                for _, art, _ in self.outputs(prefix + part, field, "workshop-backdrop"):
                    self.assertLessEqual(art[..., :3].max(), 22)
            bar = Image.new("RGBA", (32, 2), (0, 0, 0, 191))
            bar.paste((255, 255, 255, 51), (0, 0, 32, 1))
            header = list(self.outputs(prefix+"header_separator", bar, "workshop-trim"))
            footer = self.outputs(prefix+"footer_separator", bar.transpose(Image.Transpose.FLIP_TOP_BOTTOM),
                                  "workshop-trim")
            for (_, top, _), (_, bottom, _) in zip(header, footer, strict=True):
                np.testing.assert_array_equal(top[::-1], bottom)
                np.testing.assert_array_equal(top[:, 0], top[:, -1])
                self.assertGreater(int(top[0, 0, 0]), int(top[-1, 0, 0]))

    def test_only_reviewed_versions_and_sizes(self):
        self.assertEqual(15, len(reading.SUPPORTED))
        field = Image.new("RGBA", (16, 16), (0, 0, 0, 64))
        field.putpixel((0, 0), (1, 2, 3, 64))
        for edits in (dict(pin=False), dict(meta=b"{}"), dict(Animated="True"), dict(Width="17"),
                      dict(Namespace="another"), dict(Category="other"), dict(Texture="gui/other"),
                      {"SHA-256": "0"*64}):
            self.assertIsNone(render("gui/menu_background", field, **edits)[0])


if __name__ == "__main__":
    unittest.main()
