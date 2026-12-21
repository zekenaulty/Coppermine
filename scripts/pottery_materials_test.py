"""Offline checks for 1.21.1 sherd designs, rims and Lootr's broken-pot UVs."""
from io import BytesIO
import json
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, pottery_materials as pottery
    from art.texture_sheets import digest, png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Pottery materials need Pillow and NumPy") from None


ROOT = Path(__file__).resolve().parents[1]
ARCHIVE = ROOT / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
LOOTR = next(m for m in json.loads((ROOT / "coppermine/mods.lock.json").read_text(encoding="utf-8"))["mods"]
             if m["id"] == "lootr")
LOOTR_JAR = Path(os.environ.get("LOOTR_JAR", ROOT / ".local/mod-cache/coppermine" / LOOTR["filename"]))


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


class PotteryTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)

    def test_registration_guards(self):
        self.assertEqual(len(pottery.SUPPORTED), 28)
        row = dict(Namespace="minecraft", Texture="entity/decorated_pot/heart_pottery_pattern")
        data = png(Image.new("RGBA", (16, 16), "brown"))
        for change in ({}, {"Namespace": "lootr"}, {"Animated": "True"}, {"Texture": "item/brick"}):
            self.assertIsNone(pottery.render(row | change, data, None, self.swatches)[0])
        self.assertIsNone(pottery.render(row, data, b"{}", self.swatches)[0])

    def test_brackets_stay_inside_glaze(self):
        clay = np.full((64, 64, 3), (128., 70., 55.))
        clay[12:52, 8:56] = (71, 37, 29)
        before = clay.copy()
        pottery._side(clay, self.swatches)
        np.testing.assert_array_equal(clay[12:52, 8:56], before[12:52, 8:56])
        np.testing.assert_array_equal(clay[:, :8], before[:, :8])
        np.testing.assert_array_equal(clay[:, 56:], before[:, 56:])
        for y in (5, 58):
            for x in (9, 54):
                self.assertGreater(clay[y, x, 0], 210)

    def check_archive(self, ns, path):
        prefix = f"assets/{ns}/textures/"
        outputs = {}
        with ZipFile(path) as jar:
            names = {k[len(prefix):-4] for k in jar.NameToInfo
                     if k.startswith((prefix + "entity/decorated_pot/", prefix + "entity/loot_pot"))
                     and k.endswith(".png")}
            self.assertEqual(names, {name for namespace, name in pottery.SUPPORTED if namespace == ns})
            for name in sorted(names):
                entry = prefix + name + ".png"
                self.assertNotIn(entry + ".mcmeta", jar.NameToInfo)
                row = dict(Namespace=ns, Texture=name, Animated="False")
                source = jar.read(entry)
                raw = pixels(source)
                output, method = pottery.render(row, source, None, self.swatches)
                self.assertEqual(method, "fitted pottery", name)
                self.assertEqual(set(output), {16, 32, 64})
                outputs[name] = output
                self.assertIsNone(pottery.render(row, output[16], None, self.swatches)[0])
                for tier, encoded in output.items():
                    s = tier//16
                    guide = raw.repeat(s, 0).repeat(s, 1)
                    art = pixels(encoded)
                    np.testing.assert_array_equal(art[..., 3], guide[..., 3])
                    visible = guide[..., 3] > 0
                    self.assertTrue(np.any(guide[visible] != art[visible]), (name, tier))
                    if raw.shape[1] == 16:
                        # Check the complete silhouette and pigment of every carved line.
                        mark = visible & (guide[..., 0] < 100)
                        np.testing.assert_array_equal(mark, visible & (art[..., 0] < 100))
                        self.assertEqual(bool(mark.any()), name.endswith("_pottery_pattern"))
                        y, x = np.indices(visible.shape)
                        perimeter = (x < 2*s) | (x >= 14*s) | (y < s) | (y >= 15*s)
                        hold = mark | (visible & perimeter)
                        np.testing.assert_array_equal(art[hold], guide[hold])
                    else:
                        # The two 4x4 dark openings on the paired neck caps stay intact.
                        for x in (10, 18):
                            mouth = np.s_[2*s:6*s, x*s:(x+4)*s]
                            np.testing.assert_array_equal(art[mouth], guide[mouth])
                        if raw.shape[1] == 64:
                            edge = np.s_[27*s:28*s, :56*s]
                            np.testing.assert_array_equal(art[edge], guide[edge])
        return outputs

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 Minecraft client")
    def test_minecraft_patterns(self):
        self.check_archive("minecraft", CLIENT)

    @unittest.skipUnless(LOOTR_JAR.is_file(), "Set LOOTR_JAR to the locked Lootr archive")
    def test_lootr_hardware_and_shared_sherds(self):
        self.assertEqual(digest(LOOTR_JAR.read_bytes()), LOOTR["sha256"])
        rendered = self.check_archive("lootr", LOOTR_JAR)
        with ZipFile(LOOTR_JAR) as jar:
            necks = [pixels(jar.read("assets/lootr/textures/entity/loot_pot" + suffix + ".png"))[:12, :32]
                     for suffix in ("", "_open")]
        hardware = np.any(necks[0] != necks[1], axis=2)
        self.assertEqual(hardware.sum(), 112)
        for tier in (16, 32, 64):
            s = tier//16
            closed, opened = [pixels(rendered["entity/loot_pot" + suffix][tier]) for suffix in ("", "_open")]
            hold = hardware.repeat(s, 0).repeat(s, 1)
            for src, art in zip(necks, (closed, opened)):
                np.testing.assert_array_equal(art[:12*s, :32*s][hold], src.repeat(s, 0).repeat(s, 1)[hold])
            np.testing.assert_array_equal(closed[13*s:27*s, :28*s], opened[13*s:27*s, 14*s:42*s])


if __name__ == "__main__":
    unittest.main()
