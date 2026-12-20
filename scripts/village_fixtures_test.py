"""Check local UV work and, when cached, all four real 1.21.1 fixture sheets."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, village_fixtures as fixtures
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Village fixtures need Pillow and NumPy") from None


ART = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
# Representative visible faces from MinecartModel, BellRenderer, ArmorStandModel
# and BookModel. Coordinates are native (u, v, width, height).
FACES = {
    "entity/minecart": [(20, 2, 16, 8), (2, 2, 16, 8), (24, 12, 20, 16)],
    "entity/bell/bell_body": [(u, 6, 6, 7) for u in range(0, 24, 6)] + [(0, 21, 32, 2)],
    "entity/armorstand/wood": [(10, 2, 2, 11), (42, 18, 2, 11), (3, 29, 12, 3), (12, 32, 12, 12)],
    "entity/enchanting_table_book": [(6, 0, 6, 10), (22, 0, 6, 10), (12, 0, 4, 10),
                                     (24, 10, 5, 8), (29, 10, 5, 8)],
}


class FixtureTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, name, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture=name, Animated="False")
        return fixtures.render(row | changes, data, meta, self.swatches)

    def test_static_reviewed_art_only(self):
        self.assertEqual(fixtures.SUPPORTED, {("minecraft", n) for n in FACES})
        name = "entity/minecart"
        data = png(Image.new("RGBA", (64, 32), "red"))
        self.assertIsNone(self.render(name, data)[0])
        self.assertIsNone(self.render(name, png(Image.new("RGB", (32, 64))))[0])
        # Decline metadata and unsupported rows before even decoding the image.
        self.assertIsNone(self.render(name, b"", b"{}")[0])
        self.assertIsNone(self.render(name, b"", Animated="True")[0])
        self.assertIsNone(self.render(name, b"", Namespace="create")[0])
        self.assertIsNone(self.render("entity/minecart_aux", b"")[0])

    def test_face_local_details_and_registration(self):
        for name, paint in (("entity/minecart", fixtures._minecart),
                            ("entity/bell/bell_body", fixtures._bell),
                            ("entity/armorstand/wood", fixtures._stand),
                            ("entity/enchanting_table_book", fixtures._book)):
            with self.subTest(name=name):
                w, h = fixtures._LAYOUT[name][0]
                canvas = np.full((h*4, w*4, 3), 245.)
                paint(canvas, self.swatches)
                for u, v, width, height in FACES[name]:
                    face = canvas[v*4:(v+height)*4, u*4:(u+width)*4]
                    self.assertGreater(np.ptp(face), 4)
                if name.endswith("wood"):
                    self.assertTrue(np.all(canvas[52*4:] == 245))  # Authorship mark.
                if name.endswith("book"):
                    self.assertTrue(np.all(canvas[19*4:] == 245))  # Opaque apron.
                    self.assertTrue(np.all(canvas[:, 34*4:] == 245))

    @unittest.skipUnless(CLIENT.is_file(), "No local Minecraft 1.21.1 client")
    def test_locked_masks_visible_faces_and_reserved_pixels(self):
        with ZipFile(CLIENT) as jar:
            for name in FACES:
                data = jar.read(f"assets/minecraft/textures/{name}.png")
                source = Image.open(BytesIO(data)).convert("RGBA")
                outputs, method = self.render(name, data)
                self.assertEqual(method, "fitted village fixture")
                self.assertEqual(set(outputs), {16, 32, 64})
                self.assertEqual(outputs, self.render(name, data)[0])
                self.assertIsNone(self.render(name, outputs[16])[0])  # Same mask, different artwork.
                for tier, tile in outputs.items():
                    with self.subTest(name=name, tier=tier):
                        k = tier//16
                        ref = np.array(source.resize((source.width*k, source.height*k), Image.Resampling.NEAREST))
                        out = np.array(Image.open(BytesIO(tile)).convert("RGBA"))
                        np.testing.assert_array_equal(out[..., 3], ref[..., 3])
                        changed = np.any(out != ref, axis=2)
                        self.assertFalse(changed[ref[..., 3] == 0].any())
                        for u, v, width, height in FACES[name]:
                            self.assertTrue(changed[v*k:(v+height)*k, u*k:(u+width)*k].any())
                        if name.endswith("wood"):
                            self.assertFalse(changed[52*k:].any())
                        if name.endswith("book"):
                            self.assertFalse(changed[19*k:].any())
                            self.assertFalse(changed[:, 34*k:].any())
                            # Dark ink and the black borders of both page stacks and flip sheet.
                            self.assertFalse(changed[10*k:][ref[10*k:, :, 0] < 240].any())


if __name__ == "__main__":
    unittest.main()
