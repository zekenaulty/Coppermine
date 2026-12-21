"""Nether material registration and paired-state checks, entirely offline."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, nether_materials as nether
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Nether materials need Pillow and NumPy") from None


ART = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
NAMES = {
    "piglin": ("piglin", "piglin_brute", "zombified_piglin"),
    "hoglin": ("hoglin", "zoglin"),
    "strider": ("strider", "strider_cold", "strider_saddle"),
    "ghast": ("ghast", "ghast_shooting"),
}
PATHS = {n: f"entity/{rig}/{n}" for rig, names in NAMES.items() for n in names}
PATHS["blaze"] = "entity/blaze"


class NetherTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, role, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture=PATHS[role], Animated="False")
        return nether.render(row | changes, data, meta, self.swatches)

    def test_only_reviewed_static_layers(self):
        self.assertEqual(nether.SUPPORTED, {("minecraft", path) for path in PATHS.values()})
        for changes in ({"Animated": "True"}, {"Namespace": "coppermine"}, {"Texture": "entity/strider"}):
            self.assertIsNone(self.render("strider", b"", **changes)[0])
        self.assertIsNone(self.render("strider", b"", b"{}")[0])
        for size in ((64, 128), (64, 64)):
            self.assertIsNone(self.render("strider", png(Image.new("RGBA", size, "red")))[0])

    def test_strider_shading_is_independent_of_temperature(self):
        warm, cold = [np.full((512, 256, 3), color, dtype=float)
                      for color in ((136, 45, 47), (107, 74, 93))]
        reference = warm - cold
        for world in (warm, cold):
            nether._strider(world, self.swatches)
            self.assertGreater(np.ptp(world[64:120, :64, 0]), 20)
            self.assertEqual(np.ptp(world[64:120, 64:128, 0]), 0)  # Face.
        np.testing.assert_array_equal(warm - cold, reference)

    def test_flanks_mirror_and_fire_keeps_its_highlights(self):
        canvas = np.full((256, 512, 3), (187, 114, 91), dtype=float)
        nether._hoglin(canvas, "hoglin", self.swatches)
        west = canvas[108:164, 4:108]
        east = canvas[108:164, 172:276]
        self.assertGreater(np.ptp(west[..., 0]), 20)
        np.testing.assert_array_equal(west[:, ::-1], east)
        flame = np.full((128, 256, 3), (255, 248, 71), dtype=float)
        before = flame.copy()
        nether._blaze(flame, self.swatches)
        np.testing.assert_array_equal(flame, before)

    @unittest.skipUnless(CLIENT.is_file(), "No cached Minecraft 1.21.1 client")
    def test_pinned_masks_visible_parts_and_roles(self):
        with ZipFile(CLIENT) as jar:
            raw = {k: jar.read("assets/minecraft/textures/" + name + ".png") for k, name in PATHS.items()}
        for a, b in (("ghast", "ghast_shooting"), ("strider", "strider_cold"), ("piglin", "piglin_brute")):
            self.assertIsNone(self.render(a, raw[b])[0])
        states = {}
        for role, data in raw.items():
            source = Image.open(BytesIO(data)).convert("RGBA")
            outputs, method = self.render(role, data)
            self.assertEqual(method, "fitted nether")
            self.assertEqual(set(outputs), {16, 32, 64})
            self.assertEqual(outputs, self.render(role, data)[0])
            self.assertIsNone(self.render(role, outputs[16])[0])
            for tier, tile in outputs.items():
                with self.subTest(role=role, tier=tier):
                    k = tier//16
                    ref = np.asarray(source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST))
                    out = np.asarray(Image.open(BytesIO(tile)).convert("RGBA"))
                    np.testing.assert_array_equal(out[..., 3], ref[..., 3])
                    changed = np.any(out != ref, axis=2)
                    self.assertFalse(changed[ref[..., 3] != 255].any())

                    def touches(u, v, w, h):
                        return changed[v*k:(v+h)*k, u*k:(u+w)*k].any()

                    if role in NAMES["piglin"]:
                        self.assertFalse(touches(0, 0, 64, 16))  # Head, tusks and ears.
                        self.assertTrue(touches(20, 20, 8, 12))
                        self.assertTrue(touches(32, 20, 8, 12))
                        self.assertFalse(changed[ref[..., 0] > 180].any())  # Gold and bones.
                        if role == "piglin_brute":
                            self.assertTrue(touches(16, 36, 24, 12))  # Outer jacket.
                            self.assertTrue(touches(32, 52, 16, 5))
                    elif role in NAMES["hoglin"]:
                        self.assertFalse(touches(61, 1, 66, 25))  # Head.
                        self.assertFalse(touches(1, 13, 17, 13))  # Tusks.
                        self.assertTrue(touches(1, 27, 26, 14))
                        self.assertTrue(touches(43, 27, 26, 14))
                        if role == "zoglin":
                            self.assertFalse(changed[ref[..., 1] >= 170].any())  # Exposed ribs.
                    elif role == "strider_saddle":
                        self.assertTrue(touches(20, 5, 8, 6))
                        self.assertFalse(changed[16*k:].any())  # Stirrups.
                    elif role == "blaze":
                        self.assertTrue(touches(0, 18, 8, 8))
                        self.assertFalse(touches(0, 0, 32, 18))  # Head and hot rod caps.
                        self.assertFalse(changed[ref[..., 1] >= 240].any())
                    else:
                        states[role, tier] = ref, out
                        self.assertTrue(touches(0, 16, 16, 14))
                        self.assertFalse(touches(16, 16, 16, 16))  # Both rigs' faces.
                        if role.startswith("strider"):
                            self.assertFalse(changed[32*k:].any())  # Legs and bristles.
                        else:
                            self.assertTrue(touches(0, 2, 8, 8))
        for tier in (16, 32, 64):
            for role, pair, pixels in (("ghast", "ghast_shooting", 55), ("strider", "strider_cold", 1963)):
                source, art = states[role, tier]
                alternate, fitted = states[pair, tier]
                self.assertEqual(np.any(source != alternate, axis=2).sum(), pixels*(tier//16)**2)
                np.testing.assert_array_equal(source.astype(int)-alternate, art.astype(int)-fitted)


if __name__ == "__main__":
    unittest.main()
