"""Offline checks against Minecraft 1.21.1's map and projectile layouts."""
from io import BytesIO
import json
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, signal_materials as signals
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("numpy", "PIL"):
        raise
    raise unittest.SkipTest("Signal materials need NumPy and Pillow") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
MAP, MARKS = "item/filled_map", "item/filled_map_markings"
SHOT, SPIT = "entity/enderdragon/dragon_fireball", "entity/llama/spit"
BULLET, WIND, XP = "entity/shulker/spark", "entity/projectiles/wind_charge", "entity/experience_orb"
TARGETS = (MAP, SHOT, SPIT, BULLET, WIND, XP)


def row(name):
    return {"Namespace": "minecraft", "Texture": name, "Animated": "False"}


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def expand(a, tier):
    return a.repeat(tier//16, axis=0).repeat(tier//16, axis=1)


class SignalTests(unittest.TestCase):
    def test_only_static_registered_sprites(self):
        self.assertEqual(signals.SUPPORTED, {("minecraft", name) for name in TARGETS})
        for entry, meta in ((row(MARKS), None), (row(MAP), b""), (dict(row(SHOT), Namespace="another"), None),
                            (dict(row(BULLET), Animated="True"), None), (row("item/wind_charge"), None)):
            self.assertIsNone(signals.render(entry, b"", meta, [])[0])
        for size in ((16, 16), (32, 16)):
            self.assertIsNone(signals.render(row(MAP), png(Image.new("RGBA", size, "white")), None, [])[0])

    def test_seven_spit_cubes_share_one_face_set(self):
        swatches, _ = entity_materials.materials(ARCHIVE)
        art = np.zeros((128, 256, 3))
        signals._cubes(art, swatches, spit=True)
        self.assertEqual((art[..., 0] > 0).sum(), 24*16)
        face = art[0:8, 8:16]
        self.assertGreater(np.ptp(face[..., 0]), 40)
        for x, y in ((16, 0), (0, 8), (8, 8), (16, 8), (24, 8)):
            np.testing.assert_array_equal(art[y:y+8, x:x+8], face)


@unittest.skipUnless(CLIENT.is_file(), "Needs the local NeoForm Minecraft 1.21.1 client")
class ClientSignalTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        with ZipFile(CLIENT) as jar:
            cls.model = json.loads(jar.read("assets/minecraft/models/item/filled_map.json"))
            cls.sources = {n: jar.read("assets/minecraft/textures/" + n + ".png") for n in (*TARGETS, MARKS)}
        cls.outputs = {}
        for name in TARGETS:
            outputs, method = signals.render(row(name), cls.sources[name], None, cls.swatches)
            if method != "fitted signal" or set(outputs) != {16, 32, 64}:
                raise AssertionError(f"{name}: {method}")
            cls.outputs[name] = {tier: pixels(data) for tier, data in outputs.items()}

    def test_real_alpha_and_subpixel_detail(self):
        for name in TARGETS:
            self.assertIsNone(signals.render(row(name), png(Image.fromarray(self.outputs[name][16])),
                                             None, self.swatches)[0])
            for tier, sprite in self.outputs[name].items():
                with self.subTest(name=name, tier=tier):
                    ref = expand(pixels(self.sources[name]), tier)
                    self.assertEqual(sprite.shape, ref.shape)
                    np.testing.assert_array_equal(sprite[..., 3], ref[..., 3])
                    visible = ref[..., 3] > 0
                    np.testing.assert_array_equal(sprite[~visible], ref[~visible])
                    self.assertGreater(np.abs(sprite[visible, :3].astype(int) - ref[visible, :3]).mean(), 7)
                    if tier > 16:
                        self.assertFalse(np.array_equal(sprite, expand(self.outputs[name][16], tier)))

    def test_map_color_stays_registered_on_pale_stock(self):
        self.assertEqual(self.model["textures"], {"layer0": MAP, "layer1": MARKS})
        mask = pixels(self.sources[MARKS])
        self.assertEqual(set(np.unique(mask[..., 3])), {0, 71, 153, 217, 255})
        self.assertEqual(np.count_nonzero(mask[..., 3]), 26)
        for tier, sprite in self.outputs[MAP].items():
            visible = expand(mask[..., 3], tier) > 0
            self.assertTrue((sprite[visible, 3] == 255).all())
            # MapItemColor.DEFAULT is 0x46402e. Inspect even partly tinted
            # turns and ensure the brass rule never crosses the route.
            self.assertTrue((sprite[visible, :3] >= [220, 200, 147]).all())
            self.assertLess(sprite[sprite[..., 3] > 0, 1].min(), 145)

    def test_fireball_and_six_interlocking_bullet_faces(self):
        for tier, fire in self.outputs[SHOT].items():
            f = tier//16
            self.assertGreater(fire[7*f:9*f, 7*f:9*f, 2].mean(), 220)
            bullet = self.outputs[BULLET][tier]
            for left, top in ((2, 2), (12, 2), (0, 18), (10, 18), (28, 0), (36, 0)):
                face = bullet[top*f:(top+8)*f, left*f:(left+8)*f]
                self.assertTrue((face[..., 3] == 255).all())
                self.assertGreater(face[3*f:5*f, 3*f:5*f, 1].mean(), face[..., 1].mean()+22)

    def test_wind_scrolling_period_and_alpha(self):
        for tier, sprite in self.outputs[WIND].items():
            self.assertEqual(set(np.unique(sprite[..., 3])), {0, 127})
            core = sprite[:tier//2]
            np.testing.assert_array_equal(core, np.tile(core[:, :tier], (1, 4, 1)))
            # The last stroke in row 6 is shorter in alternating half periods.
            self.assertFalse(np.array_equal(core[:, :tier//2], core[:, tier//2:tier]))

    def test_experience_color_inputs_and_spare_cells(self):
        for tier, sprite in self.outputs[XP].items():
            ref = expand(pixels(self.sources[XP]), tier)
            for index in range(16):
                v, u = divmod(index, 4)
                sl = np.s_[v*tier:(v+1)*tier, u*tier:(u+1)*tier]
                target, source = sprite[sl], ref[sl]
                if index > 10:
                    np.testing.assert_array_equal(target, source)
                    continue
                core = source[..., 0] != source[..., 1]
                np.testing.assert_array_equal(target[core], source[core])
                np.testing.assert_array_equal(target[~core, 0], target[~core, 1])
                np.testing.assert_array_equal(target[~core, 0], target[~core, 2])
                self.assertFalse(np.array_equal(target, source))


if __name__ == "__main__":
    unittest.main()
