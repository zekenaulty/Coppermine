"""Offline registration checks for the vanilla 1.21.1 expedition meshes."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, expedition_materials as expedition
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Expedition materials need Pillow and NumPy") from None


ART = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
NAMES = ("elytra", "lead_knot", "trident", "shield_base", "shield_base_nopattern",
         "projectiles/arrow", "projectiles/tipped_arrow", "projectiles/spectral_arrow",
         "breeze/breeze", "slime/magmacube", "slime/slime")
ROOT = "assets/minecraft/textures/entity/"


def rgba(data):
    return Image.open(BytesIO(data)).convert("RGBA")


class ExpeditionTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, role, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture="entity/" + role, Animated="False")
        return expedition.render(row | changes, data, meta, self.swatches)

    def test_refuses_tiny_effects_unreviewed_skins_and_animations(self):
        self.assertEqual(expedition.SUPPORTED, {("minecraft", "entity/" + name) for name in NAMES})
        for role in ("bee/bee_stinger", "fishing_hook", "breeze/breeze_eyes", "breeze/breeze_wind"):
            self.assertIsNone(self.render(role, b"")[0])
        for changes in ({"Namespace": "coppermine"}, {"Animated": "True"}):
            self.assertIsNone(self.render("elytra", b"", **changes)[0])
        self.assertIsNone(self.render("elytra", b"", b"{}")[0])
        for size in ((64, 32), (64, 64)):
            self.assertIsNone(self.render("elytra", png(Image.new("RGBA", size, "blue")))[0])

    def test_moving_rings_preserve_all_lids_eyes_and_inner_cube(self):
        canvas = np.full((128, 256, 3), 106.)
        expedition._magma(canvas, self.swatches)
        changed = np.any(canvas != 106, axis=2)
        allowed = np.zeros_like(changed)
        for u, v in ((0, 0), (0, 1), (24, 10), (24, 19), (0, 4), (0, 5), (0, 6), (0, 7)):
            self.assertFalse(changed[4*v:4*(v+8), 4*(u+8):4*(u+24)].any())
            for x in (u, u+24):
                region = np.s_[4*(v+8):4*(v+9), 4*x:4*(x+8)]
                allowed[region] = True
                self.assertTrue(changed[region].any())
        self.assertFalse(changed[~allowed].any())

    def test_decorated_shield_has_no_boss_in_banner_area(self):
        canvas = np.full((256, 256, 3), 140.)
        plain = canvas.copy()
        expedition._shield(canvas, self.swatches, False)
        expedition._shield(plain, self.swatches, True)
        panel = np.zeros((256, 256), bool)
        panel[8:88, 8:48] = True
        self.assertTrue(np.all(canvas[panel] == 140))
        self.assertGreater(np.ptp(plain[panel]), 120)
        np.testing.assert_array_equal(canvas[~panel], plain[~panel])

    @unittest.skipUnless(CLIENT.is_file(), "No cached Minecraft 1.21.1 client")
    def test_locked_meshes_and_render_states(self):
        with ZipFile(CLIENT) as jar:
            raw = {name: jar.read(ROOT + name + ".png") for name in NAMES}
            for name, visible in (("bee/bee_stinger", 2), ("fishing_hook", 15)):
                alpha = np.asarray(rgba(jar.read(ROOT + name + ".png")))[..., 3]
                self.assertEqual(np.count_nonzero(alpha), visible)
            patterns = [np.asarray(rgba(jar.read(n)))[..., 3] for n in jar.namelist()
                        if n.startswith(ROOT + "shield/") and n.endswith(".png")]
            eyes = np.asarray(rgba(jar.read(ROOT + "breeze/breeze_eyes.png")))[..., 3] > 0
        self.assertEqual(len(patterns), 43)
        panel = np.any(patterns, axis=0)
        self.assertEqual(panel.sum(), 200)
        self.assertTrue(panel[2:22, 2:12].all())
        states = {}
        for name, data in raw.items():
            source = rgba(data)
            outputs, method = self.render(name, data)
            self.assertEqual(method, "fitted expedition")
            self.assertEqual(set(outputs), {16, 32, 64})
            self.assertEqual(outputs, self.render(name, data)[0])
            self.assertIsNone(self.render(name, outputs[16])[0])
            for tier, rendered in outputs.items():
                with self.subTest(name=name, tier=tier):
                    k = tier//16
                    ref = np.asarray(source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST))
                    out = np.asarray(rgba(rendered))
                    states[name, tier] = out
                    np.testing.assert_array_equal(out[..., 3], ref[..., 3])
                    changed = np.any(ref != out, axis=2)
                    self.assertTrue(changed.any())
                    self.assertFalse(changed[ref[..., 3] != 255].any())

                    def within(*rectangles):
                        mask = np.zeros_like(changed)
                        for x, y, w, h in rectangles:
                            region = np.s_[y*k:(y+h)*k, x*k:(x+w)*k]
                            self.assertTrue(changed[region].any())
                            mask[region] = True
                        self.assertFalse(changed[~mask].any())

                    if name == "elytra":
                        within((36, 2, 10, 20))
                    elif name == "trident":
                        within((0, 7, 4, 25))
                    elif name == "lead_knot":
                        within(*[(x, 6, 6, 8) for x in (0, 6, 12, 18)])
                    elif name.startswith("projectiles/"):
                        within((4, 2, 9, 1))
                        if name.endswith("spectral_arrow"):
                            self.assertFalse(changed[ref[..., 1] >= 240].any())
                    elif name.startswith("shield_base"):
                        within((1, 1, 12, 22), (14, 1, 12, 22))
                        mask = np.kron(panel, np.ones((k, k), bool))
                        if name == "shield_base":
                            self.assertFalse(changed[mask].any())
                        else:
                            np.testing.assert_array_equal(out[~mask], states["shield_base", tier][~mask])
                            self.assertTrue(changed[mask].any())
                    elif name == "breeze/breeze":
                        within((0, 19, 8, 8))
                        self.assertFalse(changed[np.kron(eyes, np.ones((k, k), bool))].any())
                    elif name == "slime/slime":
                        within((0, 22, 6, 6), (12, 22, 6, 6), (18, 22, 6, 6))

                        def composite(pixels):
                            inside = Image.fromarray(pixels[22*k:28*k, :6*k])
                            outer = Image.fromarray(pixels[9*k:15*k, k:7*k])
                            return np.asarray(Image.alpha_composite(inside, outer))

                        self.assertTrue(np.any(composite(out) != composite(ref)))
        for tier in (16, 32, 64):
            np.testing.assert_array_equal(states["projectiles/arrow", tier],
                                          states["projectiles/tipped_arrow", tier])


if __name__ == "__main__":
    unittest.main()
