"""Offline checks for overland mesh regions, overlays and state-dependent gear."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, overland_materials as overland
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Overland materials need Pillow and NumPy") from None


ART = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")

# Independently sampled skin islands, in native (U,V,width,height). The left
# group should be painted. The right group belongs to faces or accessories.
# ChestedHorseModel packs an 8x8x3 chest into rows 21..31. The HorseModel
# back begins immediately on row 32 in this same sheet.
HORSE = ([(0, 54, 22, 10), (32, 54, 22, 10), (35, 0, 10, 9)],
         [(0, 13, 26, 12), (26, 21, 22, 11), (32, 18, 32, 3)])
SPIDER = ([(12, 12, 10, 12), (34, 24, 10, 8), (18, 2, 36, 2)], [(32, 4, 32, 16)])
REGIONS = {
    "allay/allay": ([(16, 22, 8, 5), (0, 12, 10, 4)], [(0, 0, 20, 10), (23, 0, 6, 12)]),
    "armadillo": ([(10, 0, 10, 10), (12, 20, 8, 12), (0, 32, 12, 8)],
                  [(10, 10, 10, 10), (43, 10, 10, 12), (0, 52, 40, 8)]),
    "bat": ([(16, 0, 12, 8), (16, 8, 12, 8)], [(0, 7, 12, 5), (0, 15, 14, 5)]),
    "bear/polarbear": ([(0, 30, 11, 14), (39, 10, 44, 12)], [(0, 0, 28, 14), (0, 44, 16, 6)]),
    "camel/camel": ([(0, 52, 27, 12), (29, 89, 11, 7), (29, 109, 11, 7)],
                    [(21, 0, 28, 21), (60, 24, 52, 27), (98, 57, 30, 7), (0, 116, 84, 12)]),
    "horse/horse_skeleton": HORSE, "horse/horse_zombie": HORSE,
    "silverfish": ([(0, 9, 18, 7), (20, 0, 26, 11), (20, 11, 18, 7), (20, 18, 16, 7)], [(0, 0, 10, 4)]),
    "sniffer/sniffer": ([(102, 0, 25, 40), (62, 40, 130, 24), (62, 132, 130, 5)],
                         [(8, 15, 48, 29), (10, 45, 44, 33), (0, 87, 62, 54)]),
    "snow_golem": ([(10, 26, 10, 10), (12, 48, 12, 12)], [(0, 0, 32, 16), (32, 0, 28, 4)]),
    "spider/spider": SPIDER, "spider/cave_spider": SPIDER,
}


class OverlandTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, name, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture="entity/" + name, Animated="False")
        return overland.render(row | changes, data, meta, self.swatches)

    def test_static_set_excludes_eye_overlay_and_other_namespaces(self):
        self.assertEqual(overland.SUPPORTED, {("minecraft", "entity/" + n) for n in REGIONS})
        for change in ({"Animated": "True"}, {"Namespace": "create"}, {"Texture": "entity/spider_eyes"}):
            self.assertIsNone(self.render("spider/spider", b"", **change)[0])
        self.assertIsNone(self.render("bat", b"", b"{}")[0])
        for size in ((32, 32), (64, 64)):
            self.assertIsNone(self.render("bat", png(Image.new("RGBA", size, "brown")))[0])

    def test_bat_wings_pair_front_and_back_at_each_hinge(self):
        canvas = np.full((128, 128, 3), 82.)
        overland._bat(canvas, self.swatches)
        for u, v, w, h in ((12, 0, 2, 7), (16, 0, 6, 8), (12, 7, 2, 7), (16, 8, 6, 8)):
            wing = canvas[v*4:(v+h)*4, u*4:(u+2*w)*4]
            front, back = np.hsplit(wing, 2)
            self.assertGreater(np.ptp(front), 10)
            np.testing.assert_allclose(front, back[:, ::-1])

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 client")
    def test_pinned_roles_masks_and_accessories(self):
        with ZipFile(CLIENT) as jar:
            raw = {n: jar.read("assets/minecraft/textures/entity/" + n + ".png") for n in REGIONS}
            eyes = jar.read("assets/minecraft/textures/entity/spider_eyes.png")
        self.assertIsNone(self.render("spider/spider", raw["spider/cave_spider"])[0])
        for name, data in raw.items():
            source = Image.open(BytesIO(data)).convert("RGBA")
            outputs, method = self.render(name, data)
            self.assertEqual(method, "fitted overland")
            self.assertEqual(set(outputs), {16, 32, 64})
            self.assertEqual(outputs, self.render(name, data)[0])
            self.assertIsNone(self.render(name, outputs[16])[0])
            for tier, tile in outputs.items():
                with self.subTest(name=name, tier=tier):
                    k = tier//16
                    ref = np.asarray(source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST))
                    art = Image.open(BytesIO(tile)).convert("RGBA")
                    out = np.asarray(art)
                    np.testing.assert_array_equal(out[..., 3], ref[..., 3])
                    changed = np.any(out != ref, axis=2)
                    self.assertFalse(changed[ref[..., 3] != 255].any())
                    for expected, regions in zip((True, False), REGIONS[name]):
                        for u, v, w, h in regions:
                            region = changed[v*k:(v+h)*k, u*k:(u+w)*k]
                            self.assertEqual(region.any(), expected, (u, v, w, h))
                    if name.startswith("spider/"):
                        overlay = Image.open(BytesIO(eyes)).convert("RGBA").resize(art.size, Image.Resampling.NEAREST)
                        self.assertFalse(changed[np.asarray(overlay)[..., 3] > 0].any())
                    if name == "snow_golem":
                        # Coal buttons below the removable head stay unpainted.
                        self.assertFalse(changed[16*k:][ref[16*k:, :, 0] < 200].any())


if __name__ == "__main__":
    unittest.main()
