"""Offline livestock checks, with an optional local Minecraft 1.21.1 audit."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, livestock_materials as lm
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("The livestock material tools require Pillow and NumPy") from None


WORKSHOP = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")


def fixture(rig):
    source = Image.new("RGBA", (64, 32))
    for x, y, w, h, role in lm._faces(rig):
        source.paste((189, 152, 106, 255), (x, y, x+w, y+h))
    return source


def row(name):
    return {"Namespace": "minecraft", "Texture": "entity/" + name, "Animated": "False"}


class LivestockTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(WORKSHOP)

    def test_catalog_and_disjoint_faces(self):
        self.assertEqual(len(lm.SUPPORTED), 55)
        self.assertTrue({"entity/pig/pig_saddle", "entity/sheep/sheep_fur", "entity/horse/horse_white",
                         "entity/llama/decor/trader_llama"}.issubset(lm.SUPPORTED))
        self.assertNotIn("entity/horse/horse_skeleton", lm.SUPPORTED)
        for rig in lm._BOXES:
            pixels = set()
            for u, v, w, h, role in lm._faces(rig):
                self.assertIn(role, lm._MATERIAL)
                face = {(x, y) for x in range(u, u+w) for y in range(v, v+h)}
                self.assertTrue(pixels.isdisjoint(face), (rig, u, v))
                pixels.update(face)

    def test_tint_and_pupil_registration(self):
        layer = lm.png(fixture("fleece"))
        outputs, reason = lm.render(row("sheep/sheep_fur"), layer, None, self.swatches)
        self.assertEqual(reason, "fitted livestock")
        for tier, data in outputs.items():
            with Image.open(BytesIO(data)) as art:
                self.assertEqual(art.size, (tier*4, tier*2))
                self.assertEqual(art.getchannel("R").tobytes(), art.getchannel("G").tobytes())
                self.assertEqual(art.getchannel("G").tobytes(), art.getchannel("B").tobytes())
        rabbit = lm.png(fixture("rabbit"))
        outputs, _ = lm.render(row("rabbit/brown"), rabbit, None, self.swatches)
        with Image.open(BytesIO(outputs[64])) as art:
            for u in (38, 40):
                self.assertGreater(art.getpixel((u*4+1, 24))[0], art.getpixel((u*4+1, 26))[0]+60)

    def test_uncertain_inputs_are_inherited(self):
        layer = fixture("fleece")
        info, data = row("sheep/sheep_fur"), lm.png(layer)
        for change in ({"Namespace": "coppermine"}, {"Texture": "entity/sheep/sheep"}, {"Animated": "True"}):
            self.assertIsNone(lm.render(info | change, data, None, self.swatches)[0])
        self.assertIsNone(lm.render(info, data, b"{}", self.swatches)[0])
        self.assertIsNone(lm.render(info, lm.png(layer.resize((128, 64))), None, self.swatches)[0])
        layer.putpixel((6, 1), (220, 220, 220, 192))
        self.assertIsNone(lm.render(info, lm.png(layer), None, self.swatches)[0])

    @unittest.skipUnless(CLIENT.is_file(), "No locally cached 1.21.1 client")
    def test_installed_layers(self):
        with ZipFile(CLIENT) as client:
            for name in sorted(lm.SUPPORTED):
                with self.subTest(layer=name):
                    path = f"assets/minecraft/textures/{name}.png"
                    self.assertNotIn(path + ".mcmeta", client.NameToInfo)
                    data = client.read(path)
                    outputs, reason = lm.render(row(name[7:]), data, None, self.swatches)
                    self.assertEqual(reason, "fitted livestock")
                    self.assertEqual(set(outputs), {16, 32, 64})
                    with Image.open(BytesIO(data)) as image:
                        source = image.convert("RGBA")
                    for tier, result in outputs.items():
                        with Image.open(BytesIO(result)) as art:
                            self.assertEqual(art.size, (source.width*tier//16, source.height*tier//16))
                            guide = source.resize(art.size, Image.Resampling.NEAREST)
                            expected = np.asarray(guide, dtype=float)
                            actual = np.asarray(art, dtype=float)
                            np.testing.assert_array_equal(expected[..., 3], actual[..., 3])
                            visible = expected[..., 3] > 0
                            delta = np.abs(actual[visible, :3] - expected[visible, :3])
                            self.assertGreater(delta.mean(), 3)
                            if any(key in name for key in ("sheep_fur", "armor_leather", "horse_markings")):
                                self.assertEqual(np.ptp(actual[visible, :3], axis=1).max(), 0)


if __name__ == "__main__":
    unittest.main()
