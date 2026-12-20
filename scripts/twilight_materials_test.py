"""Offline UV, emissive-pass and state checks for the twilight rigs."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, twilight_materials as twilight
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("numpy", "PIL"):
        raise
    raise unittest.SkipTest("Twilight materials need NumPy and Pillow") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
EMISSION = {
    "enderdragon/dragon": ("enderdragon/dragon_eyes",),
    "enderman/enderman": ("enderman/enderman_eyes",),
    "phantom": ("phantom_eyes",),
    "warden/warden": ("warden/warden_heart", "warden/warden_bioluminescent_layer",
                      "warden/warden_pulsating_spots_1", "warden/warden_pulsating_spots_2"),
}


def row(skin):
    return {"Namespace": "minecraft", "Texture": "entity/" + skin, "Animated": "False"}


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def expand(values, tier):
    return values.repeat(tier//16, axis=0).repeat(tier//16, axis=1)


def footprint(rig, size):
    coverage = np.zeros(size[::-1], dtype=np.uint8)
    for x, y, w, h, role, side in twilight._faces(rig):
        if not (0 <= x < x+w <= size[0] and 0 <= y < y+h <= size[1]):
            raise AssertionError(f"{rig}: {role} {side} outside the atlas")
        coverage[y:y+h, x:x+w] += 1
    return coverage


class TwilightTests(unittest.TestCase):
    def test_dispatch_is_body_only(self):
        self.assertEqual(len(twilight.SUPPORTED), 8)
        effects = [layer for layers in EMISSION.values() for layer in layers]
        effects.extend(("enderdragon/dragon_exploding", "enderdragon/dragon_fireball",
                        "wither/wither_armor", "end_crystal/end_crystal_beam"))
        for skin in effects:
            self.assertIsNone(twilight.render(row(skin), b"", None, [])[0])
        base = row("endermite")
        for entry, meta in ((base, b""), (dict(base, Namespace="other"), None), (dict(base, Animated="True"), None)):
            self.assertIsNone(twilight.render(entry, b"", meta, [])[0])
        for size in ((64, 32), (32, 64)):
            self.assertIsNone(twilight.render(base, png(Image.new("RGBA", size, "white")), None, [])[0])

    def test_registered_faces_include_flat_parts_and_double_density_crystal(self):
        totals = {"dragon": 34272, "enderman": 1368, "endermite": 240, "phantom": 860,
                  "wither": 1182, "crystal": 4992, "warden": 6984}
        for rig, size, _ in twilight._SKINS.values():
            coverage = footprint(rig, size)
            self.assertEqual(coverage.max(), 1, rig)
            self.assertEqual(coverage.sum(), totals[rig], rig)
        self.assertIn((0, 88, 56, 56, "sail", "up"), twilight._faces("dragon"))
        self.assertIn((80, 16, 16, 16, "core", "north"), twilight._faces("crystal"))

    def test_spars_have_opposite_pivots(self):
        blank = [np.zeros((112, 112))]*5
        root, _ = twilight._surface("sail", "up", 56, 56, blank)
        tip, _ = twilight._surface("tip", "up", 56, 56, blank)
        self.assertGreater(np.ptp(root), 10)
        np.testing.assert_allclose(root, tip[:, ::-1])


@unittest.skipUnless(CLIENT.is_file(), "Needs the local NeoForm Minecraft 1.21.1 client")
class ClientTwilightTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        names = set(twilight._SKINS).union(*EMISSION.values())
        with ZipFile(CLIENT) as jar:
            cls.sources = {name: jar.read("assets/minecraft/textures/entity/" + name + ".png") for name in names}
        cls.outputs = {}
        for name in twilight._SKINS:
            outputs, method = twilight.render(row(name), cls.sources[name], None, cls.swatches)
            if method != "fitted twilight" or set(outputs) != {16, 32, 64}:
                raise AssertionError(f"{name}: {method}")
            cls.outputs[name] = {tier: pixels(data) for tier, data in outputs.items()}

    def test_real_atlases_preserve_alpha_unmapped_areas_and_effects(self):
        extras = {"phantom": 112, "wither": 384, "crystal": 8}
        for name, (rig, size, _) in twilight._SKINS.items():
            source = pixels(self.sources[name])
            unused = footprint(rig, size) == 0
            self.assertEqual(np.count_nonzero(unused & (source[..., 3] > 0)), extras.get(rig, 0))
            reserved = unused | (source[..., 3] == 0)
            for layer in EMISSION.get(name, ()):
                reserved |= pixels(self.sources[layer])[..., 3] > 0
            if rig == "warden":
                reserved[32:48, 52:68] = reserved[:16, 58:74] = True
            elif rig == "crystal":
                reserved[:32, 64:] |= source[:32, 64:, 1] < 40
            elif rig == "endermite":
                reserved[2, 3:5] = True
            for tier, actual in self.outputs[name].items():
                with self.subTest(name=name, tier=tier):
                    original = expand(source, tier)
                    self.assertEqual(original.shape, actual.shape)
                    np.testing.assert_array_equal(actual[..., 3], original[..., 3])
                    same = expand(reserved, tier)
                    np.testing.assert_array_equal(actual[same], original[same])
                    changed = np.any(actual != original, axis=2)
                    self.assertGreater(changed[~same].mean(), .55)
                    if tier > 16:
                        self.assertFalse(np.array_equal(actual, expand(self.outputs[name][16], tier)))

    def test_wither_states_and_projectiles(self):
        normal, flash = "wither/wither", "wither/wither_invulnerable"
        self.assertIsNone(twilight.render(row(normal), self.sources[flash], None, self.swatches)[0])
        self.assertIsNone(twilight.render(row(normal), png(Image.fromarray(self.outputs[normal][16])),
                                          None, self.swatches)[0])
        for tier in (16, 32, 64):
            relief = []
            for name in (normal, flash):
                original = expand(pixels(self.sources[name]), tier)
                delta = self.outputs[name][tier].astype(int) - original
                scale = tier//16
                self.assertFalse(delta[11*scale:16*scale, 8*scale:16*scale].any())
                self.assertFalse(delta[7*scale:12*scale, 38*scale:44*scale].any())
                relief.append(delta)
            # Only clamping near black and white should perturb the shared relief.
            self.assertLess(np.abs(relief[0] - relief[1]).mean(), .1)


if __name__ == "__main__":
    unittest.main()
