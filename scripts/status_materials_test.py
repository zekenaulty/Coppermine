"""Small synthetic status sheets. No client JAR or private art required."""
from io import BytesIO
import unittest
from unittest.mock import patch

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow and NumPy") from None

from art import status_materials as status
from art.texture_sheets import digest, png


SWATCHES = [Image.linear_gradient("L").convert("RGB")] * 9


def render(name, image, *, pin=True, meta=None, **changes):
    raw = png(image)
    dims, signature = status._LAYOUT[name]
    row = dict(Namespace="minecraft", Texture="gui/sprites/"+name, Category="gui",
               Animated="False", Width=str(image.width), Height=str(image.height))
    row["SHA-256"] = digest(raw)
    if pin:
        signature = digest(raw)[:16]
    with patch.dict(status._LAYOUT, {name: (dims, signature)}):
        return status.render(row | changes, raw, meta, SWATCHES)


def lum(rgb):
    x = np.asarray(rgb, dtype=float)/255
    return np.where(x <= .04045, x/12.92, ((x+.055)/1.055)**2.4) @ [.2126, .7152, .0722]


class StatusMaterialTests(unittest.TestCase):
    def outputs(self, name, image):
        outputs, method = render(name, image)
        self.assertEqual(method, "workshop-status")
        self.assertEqual(set(outputs), {16, 32, 64})
        for tier, data in outputs.items():
            k = tier//16
            with Image.open(BytesIO(data)) as result:
                self.assertEqual((image.width*k, image.height*k), result.size)
                art = np.asarray(result)
                ref = np.asarray(image.resize(result.size, Image.Resampling.NEAREST))
            np.testing.assert_array_equal(art[..., 3], ref[..., 3])
            np.testing.assert_array_equal(art[ref[..., 3] < 255], ref[ref[..., 3] < 255])
            self.assertTrue((art != ref).any())
            yield k, art

    def test_padded_navigation_selection_and_warning_states(self):
        for name, color, channel in (("server_list/join", "8b8b8b", 0),
                                     ("server_list/join_highlighted", "8892c9", 1),
                                     ("world_list/error_highlighted", "ff5555", 0),
                                     ("world_list/warning_highlighted", "ffaa00", 0)):
            image = Image.new("RGBA", (32, 32), (1, 2, 3, 0))
            image.paste("#"+color, (16, 5, 30, 27))
            image.putpixel((16, 5), (139, 139, 139, 88))
            for k, art in self.outputs(name, image):
                self.assertEqual(art[10*k, 20*k, :3].argmax(), channel)
                if "error" in name or "warning" in name:
                    self.assertEqual(art[10*k, 20*k, 1] > 130, "warning" in name)

    def test_each_ping_and_scan_step_uses_the_same_slots_as_vanilla(self):
        for n in range(1, 6):
            image = Image.new("RGBA", (10, 8))
            for x in range(5):
                image.paste("#00ff21" if x < n else "#5b5b5b", (2*x, 5-x, 2*x+1, 7))
            self.assertEqual(render("icon/ping_"+str(n), image), render("server_list/ping_"+str(n), image))
            for k, art in self.outputs("server_list/ping_"+str(n), image):
                green = art[6*k, ::2*k, 1] > 200
                self.assertEqual(green.tolist(), [i < n for i in range(5)])
            for x in range(5):
                image.paste("#004eff" if x == n-1 else "#5b5b5b", (2*x, 5-x, 2*x+1, 7))
            for k, art in self.outputs("server_list/pinging_"+str(n), image):
                self.assertEqual(np.flatnonzero(art[6*k, ::2*k, 2] > 200).tolist(), [n-1])

    def test_sliced_system_toast_keeps_text_well_and_warning(self):
        image = Image.new("RGBA", (160, 32), "#000000")
        image.paste("#286485", (1, 1, 159, 31))
        image.paste("#082c4c", (3, 3, 157, 29))
        image.paste("#cab60d", (8, 8, 12, 23))
        for k, art in self.outputs("toast/system", image):
            # The repeated 64px strip can stop on any column or any middle row.
            self.assertFalse(np.diff(art[:, 32*k:96*k].astype(int), axis=1).any())
            field = art[3*k:29*k, 18*k:157*k, :3]
            self.assertFalse(np.ptp(field, axis=(0, 1)).any())
            self.assertGreater((lum([255, 255, 0])+.05)/(lum(field[0, 0])+.05), 7)
            self.assertEqual(tuple(art[8*k, 10*k]), (202, 182, 13, 255))

    def test_status_glyph_readability_and_social_disabled_state(self):
        for name, dims, dark, light, minimum in (
                ("icon/info", 20, "#129ed9", "#fff9f9", 4.5),
                ("notification/5", 8, "#b90f0f", "#e4b9b9", 4.5),
                ("social_interactions/report_button_disabled", 20, "#2c2c2c", "#676767", 2.5)):
            image = Image.new("RGBA", (dims, dims), dark)
            image.paste(light, (2, 2, 6, 6))
            for k, art in self.outputs(name, image):
                bright = lum(art[2*k:6*k, 2*k:6*k, :3]).min()
                shade = lum(art[0, :, :3]).max()
                self.assertGreater((bright+.05)/(shade+.05), minimum)

    def test_workstation_registration_and_state_pairs(self):
        for name, dims, on, off in (
                ("container/crafter/powered_redstone", 16, "#f40000", "#858585"),
                ("container/enchanting_table/level_1", 16, "#d8e45a", "#8c605d"),
                ("pending_invite/accept", 18, "#03b803", "#027e02")):
            other = (name.replace("powered", "unpowered") if "redstone" in name else
                     name + ("_highlighted" if "invite" in name else "_disabled"))
            enabled = self.outputs(name, Image.new("RGBA", (dims, dims), on))
            disabled = self.outputs(other, Image.new("RGBA", (dims, dims), off))
            for (_, a), (_, b) in zip(enabled, disabled, strict=True):
                self.assertGreater(a[..., :3].max(), b[..., :3].max())
        guide = Image.new("RGBA", (66, 66), "#d6be96")
        guide.paste("#000000", (11, 22, 12, 32))
        for k, art in self.outputs("container/cartography_table/scaled_map", guide):
            self.assertFalse(art[22*k:32*k, 11*k:12*k, :3].any())

    def test_inherit_unknown_animated_and_technical_overlays(self):
        for name in ("boss_bar/notched_6_progress", "hud/crosshair", "container/loom/error",
                     "realm_status/expires_soon", "icon/trial_available", "spectator/close"):
            self.assertNotIn(("minecraft", "gui/sprites/"+name), status.SUPPORTED)
        image = Image.new("RGBA", (18, 4), "#bf5a00")
        for edits in (dict(pin=False), dict(meta=b"{}"), dict(Animated="True"), dict(Height="5"),
                      dict(Namespace="other"), dict(Category="item"), {"SHA-256": "0"*64}):
            self.assertIsNone(render("container/brewing_stand/fuel_length", image, **edits)[0])


if __name__ == "__main__":
    unittest.main()
