"""Offline registration and state checks for 1.21.1 spectator controls."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, spectator_materials as spectator
    from art.texture_sheets import digest, png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Spectator materials need Pillow and NumPy") from None


ART = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
ROLES = ("scroll_left", "scroll_right", "close", "teleport_to_player", "teleport_to_team")
PATHS = {name: "gui/sprites/spectator/" + name for name in ROLES}
PATHS["switcher"] = "gui/container/gamemode_switcher"


class SpectatorTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, role, data, meta=None, **changes):
        size = "128" if role == "switcher" else "16"
        row = dict(Namespace="minecraft", Texture=PATHS[role], Width=size, Height=size,
                   Animated="False", Category="gui")
        row["SHA-256"] = digest(data)
        return spectator.render(row | changes, data, meta, self.swatches)

    def test_declines_changed_or_unrelated_sprites(self):
        self.assertEqual(spectator.SUPPORTED, {("minecraft", path) for path in PATHS.values()})
        for changes in ({"Namespace": "create"}, {"Animated": "True"}, {"Category": "item"},
                        {"Texture": "gui/sprites/gamemode_switcher/slot"}):
            self.assertIsNone(self.render("close", b"", **changes)[0])
        self.assertIsNone(self.render("close", b"", b"{}")[0])
        self.assertIsNone(self.render("close", png(Image.new("RGBA", (16, 16), "red")))[0])

    def test_category_bezel_stays_behind_team_markers_and_player_face(self):
        for team in (True, False):
            raw = np.full((64, 64, 3), 100.)
            spectator._glyph(raw, "teleport_to_team" if team else "teleport_to_player", self.swatches)
            changed = np.any(raw != 100, axis=2)
            self.assertTrue(changed[4:20, 24:36].any())
            self.assertFalse(changed[20:, 16:].any() if team else changed[24:, 20:].any())
            if team:
                self.assertFalse(changed[44:].any())

    @unittest.skipUnless(CLIENT.is_file(), "No cached Minecraft 1.21.1 client")
    def test_locked_glyphs_uniforms_and_switcher_crop(self):
        with ZipFile(CLIENT) as jar:
            assets = {n: jar.read("assets/minecraft/textures/" + path + ".png") for n, path in PATHS.items()}
        states = {}
        for role, data in assets.items():
            source = Image.open(BytesIO(data)).convert("RGBA")
            outputs, method = self.render(role, data)
            self.assertEqual(method, "workshop-spectator")
            self.assertEqual(set(outputs), {16, 32, 64})
            self.assertEqual(outputs, self.render(role, data)[0])
            self.assertIsNone(self.render(role, data, Width="99")[0])
            self.assertIsNone(self.render(role, outputs[16])[0])
            for tier, rendered in outputs.items():
                with self.subTest(role=role, tier=tier):
                    k = tier//16
                    out = np.asarray(Image.open(BytesIO(rendered)))
                    ref = np.asarray(source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST))
                    states[role, tier] = out
                    np.testing.assert_array_equal(out[..., 3], ref[..., 3])
                    changed = np.any(out != ref, axis=2)
                    self.assertTrue(changed.any())
                    self.assertFalse(changed[ref[..., 3] != 255].any())
                    if role == "switcher":
                        self.assertFalse(changed[22*k:].any())  # Slot row, F4 hint and unused sheet.
                        self.assertFalse(changed[:, 125*k:].any())
                        self.assertLess(out[4*k:18*k, 4*k:121*k, :3].max(), 60)  # White mode name.
                        self.assertTrue(changed[k:3*k, 6*k:119*k].any())
                    elif role == "close":
                        sign = out[out[..., 3] > 0, :3].astype(int)
                        self.assertTrue((sign[:, 0] > sign[:, 1] + 65).all())
                    elif role.startswith("teleport"):
                        self.assertFalse(changed[6*k:15*k, 5*k:14*k].any())
                        if role.endswith("team"):
                            self.assertFalse(changed[5*k:, 4*k:].any())
                            self.assertFalse(changed[11*k:].any())
                    else:
                        # SpectatorGui supplies .25 RGB for unavailable navigation.
                        ink = ref[..., 0] > 0
                        self.assertGreater(out[ink, :3].mean(), (out[ink, :3] * .25).max()*2)
                        self.assertFalse(changed[~ink].any())
        for tier in (16, 32, 64):
            np.testing.assert_array_equal(states["scroll_left", tier], states["scroll_right", tier][:, ::-1])


if __name__ == "__main__":
    unittest.main()
