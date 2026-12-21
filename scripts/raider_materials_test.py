"""Offline model-registration checks for the 1.21.1 raid actors and effects."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, raider_materials as raid
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Raid materials need Pillow and NumPy") from None


ART = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
ILLAGERS = ("evoker", "evoker_fangs", "illusioner", "pillager", "ravager", "vex", "vex_charging", "vindicator")
NAMES = {role: "entity/illager/" + role for role in ILLAGERS}
NAMES.update(witch="entity/witch", wandering_trader="entity/wandering_trader")


class RaiderTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, role, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture=NAMES[role], Animated="False")
        return raid.render(row | changes, data, meta, self.swatches)

    def test_declines_unreviewed_layers(self):
        self.assertEqual(raid.SUPPORTED, {("minecraft", name) for name in NAMES.values()})
        for changes in ({"Animated": "True"}, {"Namespace": "coppermine"}, {"Texture": "entity/illager/witch"}):
            self.assertIsNone(self.render("vex", b"", **changes)[0])
        self.assertIsNone(self.render("vex", b"", b"{}")[0])
        for size in ((32, 32), (64, 64)):
            self.assertIsNone(self.render("vex", png(Image.new("RGBA", size, "blue")))[0])

    def test_mirrored_cuffs_and_unmarked_charge_regions(self):
        # Each eight-wide leg face has its studs inset two pixels. A flat
        # input exposes the location independent of the source lighting.
        canvas = np.full((512, 512, 3), 140.)
        raid._ravager(canvas, self.swatches)
        for u in range(64, 128, 8):
            for dx in (2, 6):
                np.testing.assert_array_equal(canvas[38*4, (u+dx)*4], (187, 99, 53))
        self.assertTrue(np.all(canvas[:35*4] == 140))
        vex = np.full((128, 128, 3), 140.)
        raid._vex(vex, self.swatches)
        self.assertTrue(np.all(vex[:22*4, :23*4] == 140))
        self.assertGreater(np.ptp(vex[22*4:27*4, 16*4:24*4]), 20)

    @unittest.skipUnless(CLIENT.is_file(), "No cached Minecraft 1.21.1 client")
    def test_locked_roles_visible_parts_and_state_changes(self):
        with ZipFile(CLIENT) as jar:
            raw = {k: jar.read("assets/minecraft/textures/" + n + ".png") for k, n in NAMES.items()}
        self.assertIsNone(self.render("vex", raw["vex_charging"])[0])
        self.assertIsNone(self.render("evoker", raw["illusioner"])[0])
        states = {}
        for role, data in raw.items():
            source = Image.open(BytesIO(data)).convert("RGBA")
            outputs, method = self.render(role, data)
            self.assertEqual(method, "fitted raider")
            self.assertEqual(set(outputs), {16, 32, 64})
            self.assertEqual(outputs, self.render(role, data)[0])
            self.assertIsNone(self.render(role, outputs[16])[0])
            for tier, image in outputs.items():
                with self.subTest(role=role, tier=tier):
                    k = tier//16
                    ref = np.asarray(source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST))
                    out = np.asarray(Image.open(BytesIO(image)).convert("RGBA"))
                    np.testing.assert_array_equal(out[..., 3], ref[..., 3])
                    changed = np.any(ref != out, axis=2)
                    self.assertFalse(changed[ref[..., 3] != 255].any())

                    def touched(x, y, width, height):
                        return changed[y*k:(y+height)*k, x*k:(x+width)*k].any()

                    if role.startswith("vex"):
                        states[role, tier] = ref, out
                        self.assertTrue(touched(16, 22, 8, 5))  # Visible face of both wings.
                        self.assertTrue(touched(23, 2, 8, 4))
                        self.assertFalse(touched(0, 0, 20, 22))
                    elif role == "ravager":
                        self.assertTrue(touched(64, 35, 32, 6))
                        self.assertTrue(touched(96, 35, 32, 6))
                        self.assertFalse(touched(0, 0, 64, 55))  # Eyes, snout and jaw.
                        self.assertFalse(touched(8, 84, 36, 3))  # Saddle chain.
                    elif role == "evoker_fangs":
                        self.assertTrue(touched(0, 10, 40, 12))
                        self.assertTrue(touched(40, 8, 24, 14))
                        self.assertFalse(changed[ref[..., 0] >= 135].any())  # Teeth.
                    else:
                        self.assertTrue(touched(6, 44, 8, 20))
                        self.assertTrue(touched(20, 44, 8, 20))
                        self.assertFalse(touched(0, 0, 64, 20))  # Face, nose and hood.
                        self.assertFalse(touched(40, 59, 16, 3))  # Hands.
                        if role != "pillager":
                            self.assertTrue(touched(44, 26, 16, 8))
                        if role in ILLAGERS:
                            self.assertTrue(touched(40, 50, 16, 9))
                        if role == "witch":
                            self.assertFalse(touched(8, 83, 5, 4))  # Hat jewel.
                        if role == "wandering_trader":
                            self.assertFalse(touched(40, 42, 24, 4))  # Folded hands.
        for tier in (16, 32, 64):
            a, b = states["vex", tier]
            c, d = states["vex_charging", tier]
            marks = np.any(a != c, axis=2)
            self.assertEqual(marks.sum(), 97*(tier//16)**2)
            np.testing.assert_array_equal(marks, np.any(b != d, axis=2))
            np.testing.assert_array_equal(a[marks], b[marks])
            np.testing.assert_array_equal(c[marks], d[marks])


if __name__ == "__main__":
    unittest.main()
