"""Offline atlas and state checks for the registered 1.21.1 wildlife materials."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, wildlife_materials as wildlife
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Wildlife materials need Pillow and NumPy") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
PREFIX = "assets/minecraft/textures/entity/"
FAMILIES = ("axolotl/", "bee/", "fox/", "frog/", "panda/", "parrot/")


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def footprint(rig):
    w, h = wildlife._SIZE[rig]
    coverage = np.zeros((h, w), dtype=int)
    for u, v, width, height, _ in wildlife._faces(rig):
        if not (0 <= u < u+width <= w and 0 <= v < v+height <= h):
            raise AssertionError(f"Out-of-bounds {rig} face at {u}, {v}")
        coverage[v:v+height, u:u+width] += 1
    return coverage


class WildlifeTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)

    def render(self, name, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture="entity/" + name, Animated="False")
        return wildlife.render(row | changes, data, meta, self.swatches)

    def test_face_local_relief(self):
        self.assertEqual(len(wildlife.SUPPORTED), 28)
        for rig, size in wildlife._SIZE.items():
            with self.subTest(rig=rig):
                count = footprint(rig)
                self.assertEqual(count.max(), 1)
                mapped = (count > 0).repeat(4, 0).repeat(4, 1)
                source = Image.new("RGBA", size, (128, 128, 128, 255))
                result = np.array(wildlife._finish(source, rig, self.swatches))
                self.assertTrue(np.all(result[~mapped, :3] == 128))
                self.assertGreater(np.ptp(result[mapped, 0]), 15)
                self.assertFalse(np.ptp(result[..., :3], axis=2).any())

    def test_reject_new_art_and_unrelated_layers(self):
        data = png(Image.new("RGBA", (64, 64), "yellow"))
        for name in ("bee/bee", "bee/bee_stinger", "fish/cod"):
            self.assertIsNone(self.render(name, data)[0])
        self.assertIsNone(self.render("bee/bee", data, Namespace="coppermine")[0])
        self.assertIsNone(self.render("bee/bee", data, Animated="True")[0])

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 Minecraft client")
    def test_all_registered_variants(self):
        with ZipFile(CLIENT) as jar:
            names = {k[len(PREFIX):-4] for k in jar.NameToInfo if k.startswith(PREFIX)
                     and k.endswith(".png") and k[len(PREFIX):].startswith(FAMILIES)} - {"bee/bee_stinger"}
            self.assertEqual(wildlife.SUPPORTED, {("minecraft", "entity/" + n) for n in names})
            for name in sorted(names):
                with self.subTest(name=name):
                    path = PREFIX + name + ".png"
                    self.assertNotIn(path + ".mcmeta", jar.NameToInfo)
                    data = jar.read(path)
                    out, method = self.render(name, data)
                    self.assertEqual(method, "fitted wildlife")
                    self.assertEqual(set(out), {16, 32, 64})
                    self.assertIsNone(self.render(name, data, b"{}")[0])
                    self.assertIsNone(self.render(name, data, Animated="True")[0])
                    self.assertIsNone(self.render(name, out[16])[0])
                    self.assertIsNone(self.render(name, out[64])[0])
                    raw = pixels(data)
                    rig = name.split("/")[0]
                    hold = footprint(rig) == 0
                    if rig == "axolotl":
                        hold[8, 4:14] = True
                    for tier, encoded in out.items():
                        s = tier//16
                        src = raw.repeat(s, 0).repeat(s, 1)
                        art = pixels(encoded)
                        np.testing.assert_array_equal(art[..., 3], src[..., 3])
                        visible = src[..., 3] > 0
                        protect = hold.repeat(s, 0).repeat(s, 1) & visible
                        np.testing.assert_array_equal(art[protect], src[protect])
                        self.assertTrue(np.any(art[visible] != src[visible]))
                        # The strongest source channel may tie after rounding,
                        # but no other channel should replace it as dominant.
                        dominant = src[visible, :3].argmax(axis=1)
                        rgb = art[visible, :3]
                        self.assertTrue(np.all(rgb[np.arange(len(rgb)), dominant] == rgb.max(axis=1)))

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 Minecraft client")
    def test_state_changes_are_pixel_exact(self):
        pairs = [
            ("bee/bee", "bee/bee_angry", 22), ("bee/bee_nectar", "bee/bee_angry_nectar", 22),
            ("bee/bee", "bee/bee_nectar", 48), ("bee/bee_angry", "bee/bee_angry_nectar", 48),
            ("fox/fox", "fox/fox_sleep", 8), ("fox/snow_fox", "fox/snow_fox_sleep", 18),
        ]
        for state, count in (("aggressive", 25), ("lazy", 9), ("playful", 18), ("weak", 17), ("worried", 11)):
            pairs.append(("panda/panda", "panda/" + state + "_panda", count))
        with ZipFile(CLIENT) as jar:
            for a, b, count in pairs:
                with self.subTest(a=a, b=b):
                    left, right = (jar.read(PREFIX + k + ".png") for k in (a, b))
                    self.assertIsNone(self.render(a, right)[0])
                    first, second = self.render(a, left)[0], self.render(b, right)[0]
                    src, dst = pixels(left), pixels(right)
                    visible = src[..., 3] > 0
                    cue = np.any(src != dst, axis=2) & visible
                    self.assertEqual(cue.sum(), count)
                    for tier in (16, 32, 64):
                        s = tier//16
                        p, q = pixels(first[tier]), pixels(second[tier])
                        mask = cue.repeat(s, 0).repeat(s, 1)
                        np.testing.assert_array_equal(np.any(p != q, axis=2), mask)
                        np.testing.assert_array_equal(p[mask], src.repeat(s, 0).repeat(s, 1)[mask])
                        np.testing.assert_array_equal(q[mask], dst.repeat(s, 0).repeat(s, 1)[mask])


if __name__ == "__main__":
    unittest.main()
