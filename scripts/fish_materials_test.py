"""Offline UV, variant and independent dye tests for the 1.21.1 fish atlases."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, fish_materials as fish
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("numpy", "PIL"):
        raise
    raise unittest.SkipTest("Fish materials need NumPy and Pillow") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
PREFIX = "assets/minecraft/textures/entity/fish/"


def row(skin):
    return {"Namespace": "minecraft", "Texture": f"entity/fish/{skin}", "Animated": "False"}


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def expand(source, tier):
    return source.repeat(tier//16, axis=0).repeat(tier//16, axis=1)


class FishTests(unittest.TestCase):
    def test_declines_foreign_or_unknown_art(self):
        cod = row("cod")
        self.assertEqual(len(fish.SUPPORTED), 17)
        self.assertEqual(fish.SUPPORTED, {("minecraft", "entity/fish/" + name) for name in fish._SKINS})
        for entry, meta in ((row("tropical_a_pattern_7"), None), (dict(cod, Namespace="other"), None),
                            (dict(cod, Animated="True"), None), (cod, b"")):
            self.assertIsNone(fish.render(entry, b"", meta, [])[0])
        for size in ((32, 32), (64, 64), (32, 64)):
            self.assertIsNone(fish.render(cod, png(Image.new("RGBA", size, "white")), None, [])[0])

    def test_opposite_flanks_and_fin_membranes(self):
        swatches, _ = entity_materials.materials(ARCHIVE)
        for rig in fish._BODIES:
            relief = fish._relief(rig, swatches)

            def face(u, v, w, h):
                return relief[v*4:(v+h)*4, u*4:(u+w)*4]

            for u, v, w, h, d in fish._BODIES[rig]:
                side = face(u, v+d, d, h)
                self.assertGreater(np.ptp(side), 1)
                np.testing.assert_array_equal(side, face(u+d+w, v+d, d, h)[:, ::-1])
            for u, v, d, h in fish._FINS.get(rig, ()):
                second = face(u+d, v, d, h)
                np.testing.assert_array_equal(second, face(u, v, d, h)[:, ::-1][:, :second.shape[1]])
            if rig == "tropical_a":
                self.assertFalse(relief[:12, :8].any(), "tail wrapped past U=32")
            if rig == "salmon":
                self.assertFalse(np.array_equal(face(0, 8, 8, 5), face(0, 21, 8, 5)))
            if rig != "pufferfish":
                right, left = {"salmon": ((0, 0), (4, 0)), "cod": ((26, 1), (26, 4))}.get(
                    rig, ((2, 16), (2, 12)))
                np.testing.assert_array_equal(face(*right, 2, 2), face(*left, 2, 2)[:, ::-1])


@unittest.skipUnless(CLIENT.is_file(), "Needs the local NeoForm Minecraft 1.21.1 client")
class ClientFishTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        with ZipFile(CLIENT) as jar:
            cls.data = {n[len(PREFIX):-4]: jar.read(n) for n in jar.namelist()
                        if n.startswith(PREFIX) and n.endswith(".png")}
        cls.outputs = {}
        for skin, data in cls.data.items():
            result, method = fish.render(row(skin), data, None, cls.swatches)
            if method != "fitted fish":
                raise AssertionError(f"{skin}: {method}")
            cls.outputs[skin] = result

    def test_all_client_variants_and_masks(self):
        self.assertEqual(self.data.keys(), fish._SKINS.keys())
        for skin, data in self.data.items():
            source = pixels(data)
            self.assertEqual(set(self.outputs[skin]), {16, 32, 64})
            for tier, fitted in self.outputs[skin].items():
                with self.subTest(skin=skin, tier=tier):
                    guide, art = expand(source, tier), pixels(fitted)
                    np.testing.assert_array_equal(art[..., 3], guide[..., 3])
                    protected = (guide[..., 3] != 255) | (guide[..., :3].max(axis=2) == 0)
                    np.testing.assert_array_equal(art[protected], guide[protected])
                    visible = art[..., 3] > 0
                    change = np.any(art[visible] != guide[visible], axis=1)
                    self.assertGreater(change.mean(), .15)
                    if skin.startswith("tropical_"):
                        self.assertFalse(np.ptp(art[visible, :3], axis=1).any())
            self.assertIsNone(fish.render(row(skin), self.outputs[skin][16], None, self.swatches)[0])

    def test_native_eyes_heads_and_three_puff_states(self):
        for skin, eyes in {
            "cod": [(12, 4), (17, 4)], "salmon": [(23, 4), (28, 4)],
            "tropical_a": [(5, 7), (8, 7)], "tropical_b": [(4, 29), (9, 29)],
            "pufferfish": [(3, 29), (5, 29), (9, 9), (14, 9), (17, 28), (21, 28), (5, 9), (18, 9)],
        }.items():
            for tier, data in self.outputs[skin].items():
                scale = tier//16
                changed = np.any(pixels(data) != expand(pixels(self.data[skin]), tier), axis=2)
                changed = changed.reshape(32, scale, 32, scale).any(axis=(1, 3))
                for x, y in eyes:
                    self.assertFalse(changed[y, x])
                if skin == "pufferfish":
                    self.assertFalse(changed[:8].any() or changed[16:27].any())
                    for y, x, w, h in ((30, 0, 3, 2), (27, 12, 5, 5), (8, 0, 8, 8)):
                        self.assertTrue(changed[y:y+h, x:x+w].any())

    def test_tropical_dye_pairs_and_extensions(self):
        # One entry from TropicalFish.COMMON_VARIANTS per model/pattern,
        # in enum order, using the corresponding DyeColor diffuse RGB.
        pairs = (
            (0xf9801d, 0xf9fffe), (0x3c44aa, 0x474f52), (0x474f52, 0xb02e26),
            (0x169c9c, 0xf38baa), (0x80c71f, 0x3ab3da), (0xf38baa, 0x3ab3da),
            (0x474f52, 0x3c44aa), (0xf9801d, 0x474f52), (0xf9fffe, 0x474f52),
            (0x8932b8, 0xfed83d), (0xb02e26, 0xf9fffe), (0xf9fffe, 0xf9801d),
        )

        def dyed(layer, tint):
            rgb = np.frombuffer(tint.to_bytes(3, "big"), dtype=np.uint8)
            return layer[..., :3].astype(float) * rgb / 255

        for index, (main, accent) in enumerate(pairs):
            rig = "tropical_a" if index < 6 else "tropical_b"
            skin = f"{rig}_pattern_{index%6+1}"
            for tier in (16, 32, 64):
                base, pattern = (pixels(self.outputs[name][tier]) for name in (rig, skin))
                exposed = (base[..., 3] == 255) & (pattern[..., 3] == 0)
                extensions = (pattern[..., 3] == 255) & (base[..., 3] == 0)
                self.assertTrue(exposed.any() and extensions.any())
                # Compare the two real dye passes against the original at full
                # coverage, independent of the GPU's partial-alpha threshold.
                def composite(body, detail):
                    return np.where(detail[..., 3:] == 255, dyed(detail, accent), dyed(body, main))

                fitted = composite(base, pattern)
                source = composite(*(expand(pixels(self.data[n]), tier) for n in (rig, skin)))
                for mask in (exposed, extensions, (pattern[..., 3] == 255) & (base[..., 3] == 255)):
                    self.assertTrue(mask.any())
                    self.assertTrue(fitted[mask].max() > 0)
                    # The finish changes brightness but preserves the strongest dye channel.
                    np.testing.assert_array_equal(fitted[mask].argmax(axis=1), source[mask].argmax(axis=1))
                    self.assertLessEqual(np.abs(fitted[mask] - source[mask]).max(), 60)

    def test_changed_mask_or_wrong_pattern_declined(self):
        skin = "tropical_a_pattern_5"
        changed = pixels(self.data[skin])
        self.assertEqual(changed[1, 29, 3], 104)
        changed[1, 29, 3] = 255
        self.assertIsNone(fish.render(row(skin), png(Image.fromarray(changed)), None, self.swatches)[0])
        self.assertIsNone(fish.render(row(skin), self.data["tropical_b_pattern_5"], None, self.swatches)[0])


if __name__ == "__main__":
    unittest.main()
