"""Exercise the actual station plates and synthetic HUD states without a Minecraft client."""
from io import BytesIO
from pathlib import Path
import unittest
from unittest.mock import patch

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow and NumPy") from None

from art import station_surfaces as surfaces
from art.texture_sheets import digest, png

ROOT = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources/assets/coppermine/textures"
SWATCHES = [Image.new("RGB", (16, 16), "gray")] * 9


def draw(name, data, meta=None, **changes):
    with Image.open(BytesIO(data)) as source:
        row = {"Texture": name, "Namespace": "coppermine" if name.startswith("gui/station/") else "minecraft",
               "Category": "gui", "Animated": "False", "Width": str(source.width), "Height": str(source.height),
               "SHA-256": digest(data)}
    return surfaces.render({**row, **changes}, data, meta, SWATCHES)


class SurfaceTests(unittest.TestCase):
    def test_native_plates_are_complete_at_every_tier(self):
        names = [name for ns, name in surfaces.SUPPORTED if ns == "coppermine"]
        self.assertEqual(24, len(names))
        for name in sorted(names):
            with self.subTest(name=name):
                data = (ROOT / (name + ".png")).read_bytes()
                side = 214 if name in ("gui/station/ports", "gui/station/watch") else 192
                self.assertEqual((side, side), Image.open(BytesIO(data)).size)
                outputs, method = draw(name, data)
                self.assertEqual("native station painting", method)
                self.assertEqual(dict.fromkeys((16, 32, 64), data), outputs)
                plate = name.split("/")[-1]
                if plate in surfaces.FINISHED:
                    self.assertEqual(digest(data), surfaces.FINISHED[plate])
                    changed = png(Image.new("RGB", (side, side), "tan"))
                    self.assertIsNone(draw(name, changed)[0])
                    self.assertIsNone(draw(name, data, b"{}")[0])
                    self.assertIsNone(draw(name, data, Width="191")[0])
                    self.assertIsNone(draw(name, data, **{"SHA-256": "0"*64})[0])

    def test_only_the_old_pinned_sources_get_footer_repairs(self):
        fixture = Image.new("RGB", (192, 192), "tan")
        data = png(fixture)
        for plate, (y, _) in surfaces.REPAIRS.items():
            name = "gui/station/" + plate
            with self.subTest(plate=plate), patch.dict(surfaces.REPAIRS, {plate: (y, digest(data))}):
                outputs, method = draw(name, data)
                self.assertEqual("native station repair", method)
                self.assertEqual({16, 32, 64}, set(outputs))
                self.assertEqual(1, len(set(outputs.values())))
                new = Image.open(BytesIO(outputs[64])).convert("RGBA")
                old = fixture.convert("RGBA")
                self.assertEqual(old.size, new.size)
                self.assertEqual(old.getchannel("A").tobytes(), new.getchannel("A").tobytes())
                self.assertEqual(old.crop((0, 0, 192, y)).tobytes(), new.crop((0, 0, 192, y)).tobytes())
                self.assertNotEqual(old.tobytes(), new.tobytes())

    def test_historical_ports_and_watch_keep_their_original_dimensions(self):
        data = png(Image.new("RGB", (192, 192), "tan"))
        for plate in ("ports", "watch"):
            name = "gui/station/" + plate
            self.assertIsNone(draw(name, data)[0])
            with patch.dict(surfaces.ORIGINAL_192, {plate: digest(data)}):
                outputs, method = draw(name, data)
                self.assertEqual("native station painting", method)
                self.assertEqual(dict.fromkeys((16, 32, 64), data), outputs)

    def test_selection_cutout_translucent_wells_and_indicator_masks(self):
        for sprite in ("hud/hotbar", "hud/hotbar_selection", "hud/heart/frozen_half", "boss_bar/red_progress"):
            name = "gui/sprites/" + sprite
            size = surfaces.SIZES["minecraft", name]
            source = Image.new("RGBA", size, (190, 52, 31, 255))
            source.paste((0, 0, 0, 0), (4, 1, size[0]-1, size[1]-1))
            source.putpixel((3, 2), (34, 38, 4, 186))
            outputs, method = draw(name, png(source))
            self.assertEqual("workshop-widget", method)
            for tier, data in outputs.items():
                actual = Image.open(BytesIO(data))
                dims = tuple(n*tier//16 for n in size)
                expected = source.resize(dims, Image.Resampling.NEAREST)
                self.assertEqual(dims, actual.size)
                self.assertEqual(expected.getchannel("A").tobytes(), actual.getchannel("A").tobytes())
                self.assertNotEqual(expected.tobytes(), actual.tobytes())

    def test_keep_warning_red_and_status_colors_distinct(self):
        error = Image.new("RGB", (28, 21), "#c6c6c6")
        error.putpixel((5, 3), (186, 55, 15))
        outputs, _ = draw("gui/sprites/container/anvil/error", png(error))
        for tier, data in outputs.items():
            image = Image.open(BytesIO(data))
            self.assertEqual((186, 55, 15, 255), image.getpixel((5*(tier//16), 3*(tier//16))))
        for state, color, dominant in (("full", "#ff1313", 0), ("frozen_full", "#4cbad8", 2)):
            outputs, _ = draw("gui/sprites/hud/heart/" + state, png(Image.new("RGB", (9, 9), color)))
            self.assertEqual(dominant, np.asarray(Image.open(BytesIO(outputs[64])))[:, :, :3].mean((0, 1)).argmax())

    def test_enchantment_runes_and_costs_on_all_three_rows(self):
        # EnchantmentScreen.renderBg uses these fixed foreground colors.
        # The disabled sprite is also drawn empty when an offer has cost 0.
        def luminance(rgb):
            c = np.asarray(rgb, dtype=float)/255
            linear = np.where(c <= .04045, c/12.92, ((c+.055)/1.055)**2.4)
            return linear @ np.array([.2126, .7152, .0722])

        def contrast(background, text):
            a, b = luminance(background), luminance(text)
            return ((np.maximum(a, b)+.05)/(np.minimum(a, b)+.05)).min()

        for suffix, fill, runes, price in (
            ("", "#a09172", (104, 94, 74), (128, 255, 32)),
            ("_highlighted", "#b688ae", (255, 255, 128), (128, 255, 32)),
            ("_disabled", "#51493a", (52, 47, 37), (64, 127, 16)),
        ):
            name = "gui/sprites/container/enchanting_table/enchantment_slot" + suffix
            sprite = Image.new("RGBA", (108, 19), fill)
            sprite.putpixel((0, 0), (1, 2, 3, 127))
            layers, method = draw(name, png(sprite))
            self.assertEqual(method, "workshop-widget")
            self.assertEqual(set(layers), {16, 32, 64})
            for tier, data in layers.items():
                with self.subTest(state=suffix, tier=tier):
                    s = tier//16
                    art = np.asarray(Image.open(BytesIO(data)))
                    self.assertEqual(art.shape, (19*s, 108*s, 4))
                    self.assertTrue((art[:s, :s] == (1, 2, 3, 127)).all())
                    self.assertTrue((art[s:-s, s:-s, 3] == 255).all())
                    # EnchantmentNames clips to the first line. Keep the
                    # lower left usable for shorter wrapped text as well.
                    for area in (art[2*s:9*s, 20*s:100*s], art[11*s:18*s, 20*s:89*s]):
                        self.assertGreaterEqual(contrast(area[..., :3], runes), 4.5)
                    # One or two digits and their one-pixel shadow.
                    cost = art[9*s:17*s, 94*s:106*s, :3]
                    self.assertGreaterEqual(contrast(cost, price), 4.5)
                    level = art[s:17*s, s:17*s, :3]
                    self.assertEqual(luminance(level).mean() > .30, suffix == "_disabled")

    def test_never_guess_changed_crops_masks_or_state_layouts(self):
        self.assertIsNone(draw("gui/station/navigation", png(Image.new("RGB", (192, 192))))[0])
        self.assertIsNone(draw("gui/station/artisan", png(Image.new("RGBA", (192, 192))))[0])
        name, data = "gui/sprites/hud/armor_full", png(Image.new("RGB", (9, 9), "gray"))
        for changes in ({"Animated": "True"}, {"Width": "8"}, {"Category": "item"},
                        {"SHA-256": "0"*64}, {"Namespace": "create"}):
            self.assertIsNone(draw(name, data, **changes)[0])
        self.assertIsNone(draw(name, data, b"{}")[0])
        for sprite in ("hud/crosshair", "boss_bar/notched_6_progress", "widget/button", "container/loom/error"):
            self.assertNotIn(("minecraft", "gui/sprites/" + sprite), surfaces.SUPPORTED)


if __name__ == "__main__":
    unittest.main()
