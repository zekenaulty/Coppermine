"""Dye-family fixtures using a synthetic painted relief, without client files."""
from io import BytesIO
import unittest

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow and NumPy") from None

from art.dyed_materials import MATERIALS, SUPPORTED, render
from art.texture_sheets import digest, png


class DyedTests(unittest.TestCase):
    def setUp(self):
        self.color = (48, 57, 165)
        self.source = png(Image.new("RGB", (16, 16), self.color))
        self.row = {"Namespace": "minecraft", "Category": "block", "Texture": "block/blue_wool",
                    "Animated": "False", "SHA-256": digest(self.source)}
        grain = np.tile(np.arange(64, dtype=np.uint8) + 170, (64, 1))
        self.master = png(Image.fromarray(grain))
        self.key = "assets/minecraft/textures/block/white_wool.png"

    def test_all_five_families_select_their_own_white_parent(self):
        self.assertEqual(75, len(SUPPORTED))
        for kind in MATERIALS:
            path = f"block/light_blue_{kind}"
            self.assertIn(path, SUPPORTED)
            key = f"assets/minecraft/textures/block/white_{kind}.png"
            outputs, parent = render(dict(self.row, Texture=path), self.source, None, {key: self.master})
            self.assertEqual("minecraft:white_" + kind, parent)
            self.assertEqual({16, 32, 64}, set(outputs))
            for tier, data in outputs.items():
                with Image.open(BytesIO(data)) as image:
                    self.assertEqual((tier, tier), image.size)
                    self.assertEqual((255, 255), image.getchannel("A").getextrema())
                    pixels = np.asarray(image)[:, :, :3]
                    np.testing.assert_allclose(np.median(pixels, (0, 1)), self.color, atol=1)
                    self.assertLess(pixels[:, 0].mean(), pixels[:, -1].mean())

    def test_source_layout_is_not_copied(self):
        # Shuffling the dye texture cannot change the spatial pattern of the variant.
        tile = Image.new("RGB", (16, 16), "#a02028")
        tile.paste("#c24235", (0, 0, 16, 5))
        outputs = []
        for target in (tile, tile.transpose(Image.Transpose.ROTATE_90)):
            data = png(target)
            row = {**self.row, "SHA-256": digest(data)}
            outputs.append(render(row, data, None, {self.key: self.master})[0])
        self.assertEqual(outputs[0], outputs[1])

    def test_never_replace_masters_or_other_atlases(self):
        for override in ({"Namespace": "create"}, {"Category": "item"}, {"Animated": "True"},
                         {"Texture": "block/white_wool"}, {"Texture": "block/blue_glazed_terracotta"},
                         {"Texture": "entity/shulker/shulker_blue"}, {"SHA-256": "0" * 64}):
            self.assertIsNone(render({**self.row, **override}, self.source, None, {self.key: self.master})[0])
        self.assertIsNone(render(self.row, self.source, b"{}", {self.key: self.master})[0])

    def test_require_static_opaque_square_inputs(self):
        for library in ({}, {self.key: self.master, self.key + ".mcmeta": b"{}"}, {self.key: b"invalid"},
                        {self.key: self.source}, {self.key: png(Image.new("RGBA", (64, 64)))}):
            self.assertIsNone(render(self.row, self.source, None, library)[0])
        for invalid in (self.master, png(Image.new("RGBA", (16, 16), (255, 0, 0, 128)))):
            row = {**self.row, "SHA-256": digest(invalid)}
            self.assertIsNone(render(row, invalid, None, {self.key: self.master})[0])


if __name__ == "__main__":
    unittest.main()
