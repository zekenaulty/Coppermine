"""Check fitted armor against local game archives, with no downloads or baked-in game art."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import armor_materials as armor, entity_materials
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Armor materials need Pillow and NumPy") from None


ROOT = Path(__file__).resolve().parents[1]
ARCHIVE = ROOT / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
CREATE = Path(os.environ.get("CREATE_JAR", ROOT / ".local/mod-cache/coppermine/create-1.21.1-6.0.10.jar"))
FOLDERS = ("models/armor/", "entity/cat/", "entity/wolf/", "entity/iron_golem/", "entity/skeleton/", "entity/zombie/")
DAMAGE = ("entity/iron_golem/iron_golem", "entity/wolf/wolf_armor")
DYE = {"entity/cat/cat_collar", "entity/wolf/wolf_collar", "entity/wolf/wolf_armor_overlay",
       "models/armor/leather_layer_1", "models/armor/leather_layer_2"}


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


class ArmorTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)

    def render(self, ns, name, data, meta=None, animated="False"):
        row = dict(Namespace=ns, Texture=name, Animated=animated)
        return armor.render(row, data, meta, self.swatches)

    def test_synthetic_collar_and_guards(self):
        name = "entity/cat/cat_collar"
        image = Image.new("RGBA", (64, 32))
        for box in ((26, 3, 30, 4), (20, 6, 24, 7), (32, 6, 40, 7)):
            image.paste((185, 185, 185, 255), box)
        data = png(image)
        output, method = self.render("minecraft", name, data)
        self.assertEqual(method, "fitted armor")
        self.assertEqual(output, self.render("minecraft", name, data)[0])
        for art in output.values():
            rgb = pixels(art)[..., :3]
            self.assertFalse(np.ptp(rgb, axis=2).any())
            self.assertGreater(len(np.unique(rgb)), 3)
        self.assertIsNone(self.render("create", name, data)[0])
        self.assertIsNone(self.render("minecraft", name, output[64])[0])
        self.assertIsNone(self.render("minecraft", name, data, b"{}")[0])
        self.assertIsNone(self.render("minecraft", name, data, animated="True")[0])
        image.putpixel((20, 6), (185, 185, 185, 254))
        self.assertIsNone(self.render("minecraft", name, png(image))[0])

    def test_face_bounds_and_nonoverlap(self):
        self.assertEqual(len(armor.SUPPORTED), 75)
        for rig in set(armor._BOXES) | {"sleeves"}:
            size = (128, 128) if rig == "golem" else (64, 64) if rig in {"drowned", "zombie", "sleeves"} else (64, 32)
            covered = set()
            for u, v, w, h in armor._faces(rig):
                self.assertTrue(0 <= u < u+w <= size[0] and 0 <= v < v+h <= size[1], rig)
                face = {(x, y) for x in range(u, u+w) for y in range(v, v+h)}
                self.assertTrue(covered.isdisjoint(face), rig)
                covered.update(face)

    def check_layer(self, ns, name, data):
        output, method = self.render(ns, name, data)
        self.assertEqual(method, "fitted armor")
        self.assertEqual(set(output), {16, 32, 64})
        source = pixels(data)
        for tier, encoded in output.items():
            s = tier//16
            art = pixels(encoded)
            guide = source.repeat(s, 0).repeat(s, 1)
            self.assertEqual(guide.shape, art.shape)
            np.testing.assert_array_equal(guide[..., 3], art[..., 3])
            mask = guide[..., 3] > 0
            self.assertTrue(np.any(art[mask, :3] != guide[mask, :3]))
            if name in DYE:
                self.assertFalse(np.ptp(art[mask, :3], axis=1).any())
            if name.endswith("_overlay") and "leather_layer" in name:
                self.assertTrue(np.ptp(art[mask, :3], axis=1).any())
            region = None
            if name.startswith("entity/wolf/") and "armor" not in name and name not in DYE:
                region = np.s_[4*s:8*s, 4*s:10*s]
            elif name.startswith("entity/cat/") and name not in DYE:
                region = np.s_[5*s:9*s, 5*s:10*s]
            elif name == DAMAGE[0]:
                region = np.s_[8*s:18*s, 8*s:16*s]
                vines = mask & (guide[..., 1] > guide[..., 0].astype(int)+20)
                np.testing.assert_array_equal(art[vines], guide[vines])
            elif name.endswith("diving_layer_1"):
                region = np.s_[8*s:16*s, 8*s:16*s]
            if region:
                np.testing.assert_array_equal(art[region][mask[region]], guide[region][mask[region]])
        return output

    def check_archive(self, path, ns):
        prefix = f"assets/{ns}/textures/"
        inherited = {f"{base}_crackiness_{stage}" for base in DAMAGE for stage in ("low", "medium", "high")}
        outputs = {}
        with ZipFile(path) as jar:
            names = {n[len(prefix):-4] for n in jar.NameToInfo if n.startswith(prefix)
                     and n.endswith(".png") and n[len(prefix):].startswith(FOLDERS)}
            self.assertEqual(names-inherited, {name for namespace, name in armor.SUPPORTED if namespace == ns})
            for name in sorted(names-inherited):
                with self.subTest(name=name):
                    entry = prefix + name + ".png"
                    self.assertNotIn(entry + ".mcmeta", jar.NameToInfo)
                    output = self.check_layer(ns, name, jar.read(entry))
                    if name in DAMAGE:
                        outputs[name] = output
            if ns == "minecraft":
                for name in inherited:
                    base = name.split("_crackiness_")[0]
                    data = jar.read(prefix + name + ".png")
                    self.assertIsNone(self.render(ns, name, data)[0])
                    mask = pixels(data)[..., 3] > 0
                    # Vanilla's medium wolf crack includes one texel on the coat.
                    expected = np.zeros_like(mask)
                    if name.endswith("wolf_armor_crackiness_medium"):
                        expected[7, 23] = True
                    for tier, buf in outputs[base].items():
                        s = tier//16
                        outside = mask.repeat(s, 0).repeat(s, 1) & (pixels(buf)[..., 3] == 0)
                        np.testing.assert_array_equal(outside, expected.repeat(s, 0).repeat(s, 1))

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 Minecraft client")
    def test_vanilla(self):
        self.check_archive(CLIENT, "minecraft")

    @unittest.skipUnless(CREATE.is_file(), "Set CREATE_JAR to the local Create 1.21.1-6.0.10 archive")
    def test_create(self):
        self.check_archive(CREATE, "create")


if __name__ == "__main__":
    unittest.main()
