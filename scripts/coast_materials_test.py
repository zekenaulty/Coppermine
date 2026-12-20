"""Offline UV, action and variant checks for the 1.21.1 coastal creatures."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import coast_materials as coast, entity_materials
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("numpy", "PIL"):
        raise
    raise unittest.SkipTest("Coast materials need NumPy and Pillow") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")


def row(skin):
    return {"Namespace": "minecraft", "Texture": "entity/" + skin, "Animated": "False"}


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def footprint(rig, size):
    coverage = np.zeros(size[::-1], dtype=int)
    for x, y, w, h, role, side in coast._faces(rig):
        if not (0 <= x < x+w <= size[0] and 0 <= y < y+h <= size[1]):
            raise AssertionError(f"{rig}: {role} {side} is outside the atlas")
        coverage[y:y+h, x:x+w] += 1
    return coverage


class CoastTests(unittest.TestCase):
    def test_body_only_and_unknown_inputs(self):
        self.assertEqual(len(coast.SUPPORTED), 7)
        guardian = row("guardian")
        for entry, meta in ((row("guardian_beam"), None), (row("conduit/base"), None), (guardian, b""),
                            (dict(guardian, Namespace="other"), None), (dict(guardian, Animated="True"), None)):
            self.assertIsNone(coast.render(entry, b"", meta, [])[0])
        for size in ((64, 64), (32, 32), (64, 32)):
            data = png(Image.new("RGBA", size, "white"))
            self.assertIsNone(coast.render(guardian, data, None, [])[0])

    def test_shell_rotation_and_mirrored_flippers(self):
        swatches, _ = entity_materials.materials(ARCHIVE)
        test = Image.new("RGBA", (128, 64), (80, 80, 80, 255))
        art = np.array(coast._finish(test, "turtle/big_sea_turtle", "turtle", swatches))
        self.assertGreater(np.ptp(art[43*4:63*4, 38*4:57*4]), 15)
        self.assertTrue((art[43*4:63*4, 13*4:32*4] == 80).all())
        for x, y, other, w, h in ((32, 24, 30, 13, 5), (11, 12, 23, 4, 10)):
            left = art[4*y:4*(y+h), 4*x:4*(x+w)]
            right = art[4*other:4*(other+h), 4*x:4*(x+w)]
            np.testing.assert_array_equal(left, right[:, ::-1])


@unittest.skipUnless(CLIENT.is_file(), "Needs the local NeoForm Minecraft 1.21.1 client")
class ClientCoastTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        with ZipFile(CLIENT) as jar:
            cls.sources = {n: jar.read(f"assets/minecraft/textures/entity/{n}.png") for n in coast._SKINS}
        cls.outputs = {}
        for skin, src in cls.sources.items():
            layers, method = coast.render(row(skin), src, None, cls.swatches)
            if method != "fitted coast":
                raise AssertionError(f"{skin}: {method}")
            cls.outputs[skin] = layers

    def tiers(self, skin):
        source = pixels(self.sources[skin])
        for tier, data in self.outputs[skin].items():
            s = tier//16
            yield s, source.repeat(s, 0).repeat(s, 1), pixels(data)

    def test_real_uv_coverage_and_tiers(self):
        for n, (rig, size, _) in coast._SKINS.items():
            coverage = footprint(rig, size)
            src = pixels(self.sources[n])
            # Two guardian tail caps overlap unused transparent parts of the
            # head box. No painted texel may be assigned to two faces.
            self.assertLessEqual(coverage[src[..., 3] > 0].max(), 1)
            self.assertEqual(set(self.outputs[n]), {16, 32, 64})
            for s, guide, art in self.tiers(n):
                np.testing.assert_array_equal(guide[..., 3], art[..., 3])
                active = (coverage.repeat(s, 0).repeat(s, 1) != 0) & (guide[..., 3] > 0)
                np.testing.assert_array_equal(guide[~active], art[~active])
                self.assertGreater(np.any(guide[active] != art[active], axis=1).mean(), .6, n)
            self.assertIsNone(coast.render(row(n), self.outputs[n][16], None, self.swatches)[0])

    def test_tracking_eyes_blowhole_and_egg_visibility(self):
        for skin, rects in {
            "guardian": [(8, 0, 6, 3), (18, 19, 8, 6)],
            "guardian_elder": [(8, 0, 6, 3), (18, 19, 8, 6)],
            "dolphin": [(2, 10, 2, 1), (16, 10, 2, 1), (9, 1, 2, 3)],
            "tadpole/tadpole": [(2, 2, 2, 2), (5, 2, 2, 2)],
            "turtle/big_sea_turtle": [(6, 8, 2, 1), (16, 8, 2, 1), (31, 1, 28, 21), (70, 33, 20, 20)],
        }.items():
            for s, guide, art in self.tiers(skin):
                for x, y, w, h in rects:
                    box = np.s_[s*y:s*(y+h), s*x:s*(x+w)]
                    np.testing.assert_array_equal(guide[box], art[box])
        for skin in ("guardian", "guardian_elder"):
            for s, _, art in self.tiers(skin):
                spike = art[2*s:11*s, :8*s, :3].mean(axis=(0, 1))
                self.assertEqual(spike[0] > spike[2], skin == "guardian")
        self.assertIsNone(coast.render(row("guardian"), self.sources["guardian_elder"], None, self.swatches)[0])

    def test_squid_light_cues_and_shared_arms(self):
        for skin in ("squid/squid", "squid/glow_squid"):
            for s, guide, art in self.tiers(skin):
                for x, y, w, h in ((24, 0, 12, 12), (13, 17, 3, 5), (20, 17, 3, 5)):
                    box = np.s_[s*y:s*(y+h), s*x:s*(x+w)]
                    np.testing.assert_array_equal(guide[box], art[box])
                if skin == "squid/glow_squid":
                    lights = guide[..., 1] >= 180
                    np.testing.assert_array_equal(guide[lights], art[lights])
                arm = np.s_[2*s:20*s, 48*s:56*s]
                self.assertTrue((guide[arm] != art[arm]).any())


if __name__ == "__main__":
    unittest.main()
