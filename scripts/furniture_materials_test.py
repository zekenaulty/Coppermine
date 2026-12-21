"""Offline furniture registration, including the local 1.21.1 client when present."""
from io import BytesIO
import json
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, furniture_materials as furniture
    from art.texture_sheets import digest, png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Furniture materials need Pillow and NumPy") from None


ROOT = Path(__file__).resolve().parents[1]
ARCHIVE = ROOT / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
LOOTR = next(m for m in json.loads((ROOT / "coppermine/mods.lock.json").read_text(encoding="utf-8"))["mods"]
             if m["id"] == "lootr")
LOOTR_JAR = Path(os.environ.get("LOOTR_JAR", ROOT / ".local/mod-cache/coppermine" / LOOTR["filename"]))
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
PREFIX = "assets/minecraft/textures/"


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


class FurnitureTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)

    def render(self, name, data, meta=None, **changes):
        row = dict(Namespace="minecraft", Texture=name, Animated="False")
        return furniture.render(row | changes, data, meta, self.swatches)

    def test_static_registration_only(self):
        name = "entity/chest/normal"
        chest = Image.new("RGBA", (64, 64))
        for box in ((1, 0, 5, 1), (0, 1, 6, 5), (14, 0, 42, 14), (0, 14, 56, 19),
                    (14, 19, 42, 33), (0, 33, 56, 43)):
            chest.paste((140, 86, 41, 255), box)
        data = png(chest)
        output, method = self.render(name, data)
        self.assertEqual(method, "fitted furniture")
        self.assertEqual(output, self.render(name, data)[0])
        self.assertEqual(len(furniture.SUPPORTED), 107)
        self.assertNotIn(("minecraft", "entity/shulker/spark"), furniture.SUPPORTED)
        for change in ({"Animated": "True"}, {"Namespace": "coppermine"}, {"Texture": "entity/chest/normal_left"}):
            self.assertIsNone(self.render(name, data, **change)[0])
        self.assertIsNone(self.render(name, data, b"{}")[0])
        self.assertIsNone(self.render(name, output[64])[0])
        chest.putpixel((1, 1), (140, 86, 41, 254))
        self.assertIsNone(self.render(name, png(chest))[0])
        self.assertIsNone(self.render("chest", data, Namespace="lootr")[0])

    def test_double_chest_field_reverses_at_the_back(self):
        # Flat source makes the added grain and pair of studs observable.
        halves = {}
        for side in ("left", "right"):
            canvas = np.full((256, 256, 3), 130.)
            furniture._chest(canvas, "entity/chest/normal_" + side, self.swatches)
            halves[side] = canvas
        for y, height in ((14, 5), (33, 10)):
            front = np.hstack([furniture._patch(halves[s], 14, y, 15, height) for s in ("right", "left")])
            back = np.hstack([furniture._patch(halves[s], 43, y, 15, height) for s in ("left", "right")])
            np.testing.assert_allclose(front, back[::-1])
            self.assertGreater(front.max(), 152)  # Nails only at outer bands.
            self.assertLessEqual(front[:, 52:68].max(), 152)

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 Minecraft client")
    def test_registered_vanilla_layers_and_shared_views(self):
        folders = ("entity/banner_base.png", "entity/bed/", "entity/shulker/", "entity/chest/", "entity/signs/",
                   "entity/boat/", "entity/chest_boat/", "gui/hanging_signs/")
        with ZipFile(CLIENT) as jar:
            names = {n[len(PREFIX):-4] for n in jar.NameToInfo if n.startswith(PREFIX)
                     and n.endswith(".png") and n[len(PREFIX):].startswith(folders)} - {"entity/shulker/spark"}
            self.assertEqual({n for ns, n in furniture.SUPPORTED if ns == "minecraft"}, names)
            outputs = {}
            for name in sorted(names):
                with self.subTest(name=name):
                    path = PREFIX + name + ".png"
                    data = jar.read(path)
                    self.assertNotIn(path + ".mcmeta", jar.NameToInfo)
                    output, method = self.render(name, data)
                    self.assertEqual(method, "fitted furniture")
                    self.assertEqual(set(output), {16, 32, 64})
                    source = pixels(data)
                    for tier, encoded in output.items():
                        scale = tier//16
                        guide = source.repeat(scale, 0).repeat(scale, 1)
                        art = pixels(encoded)
                        self.assertEqual(art.shape, guide.shape)
                        np.testing.assert_array_equal(art[..., 3], guide[..., 3])
                        mask = guide[..., 3] > 0
                        self.assertTrue(np.any(art[mask, :3] != guide[mask, :3]))
                        if name == "entity/banner_base":
                            flag = np.s_[:41*scale, :42*scale]
                            np.testing.assert_array_equal(art[flag][mask[flag]], guide[flag][mask[flag]])
                        if name.startswith(("entity/chest/", "entity/chest_boat/")):
                            y = 59 if "/chest_boat/" in name else 0
                            lock = np.s_[y*scale:(y+5)*scale, :6*scale]
                            np.testing.assert_array_equal(art[lock][mask[lock]], guide[lock][mask[lock]])
                        if name.startswith("entity/shulker/"):
                            np.testing.assert_array_equal(art[52*scale:][mask[52*scale:]],
                                                          guide[52*scale:][mask[52*scale:]])
                        if name == "entity/chest/ender":
                            jewel = np.s_[35*scale:41*scale, 46*scale:52*scale]
                            np.testing.assert_array_equal(art[jewel], guide[jewel])
                        if name.startswith("entity/signs/hanging/"):
                            outputs[name.rsplit("/", 1)[1], tier] = art[14*scale:24*scale, 2*scale:16*scale]
                        if name.startswith("gui/hanging_signs/"):
                            np.testing.assert_array_equal(outputs[name.rsplit("/", 1)[1], tier],
                                                          art[6*scale:16*scale, scale:15*scale])
                        if name.startswith("entity/boat/"):
                            outputs[name, tier] = art[:52*scale]
                        if name.startswith("entity/chest_boat/"):
                            hull = outputs[name.replace("chest_boat/", "boat/"), tier]
                            # Jungle has extra unused texels in the plain boat only.
                            shared = (hull[..., 3] > 0) & (art[:52*scale, :, 3] > 0)
                            np.testing.assert_array_equal(hull[shared], art[:52*scale][shared])

    @unittest.skipUnless(LOOTR_JAR.is_file(), "Set LOOTR_JAR to the locked Lootr archive")
    def test_lootr_state_markers_and_masks(self):
        self.assertEqual(digest(LOOTR_JAR.read_bytes()), LOOTR["sha256"])
        prefix = "assets/lootr/textures/"
        with ZipFile(LOOTR_JAR) as jar:
            data = {k[len(prefix):-4]: jar.read(k) for k in jar.NameToInfo
                    if k.startswith(prefix) and k.endswith(".png") and "/" not in k[len(prefix):]}
            names = {n for n, d in data.items() if pixels(d).shape == (64, 64, 4)}
            self.assertEqual(names, {n for ns, n in furniture.SUPPORTED if ns == "lootr"})
            for name in names:
                self.assertNotIn(prefix + name + ".png.mcmeta", jar.NameToInfo)
        # Identical alpha maps cannot disambiguate a switched opened or trapped skin.
        for other in ("chest_opened", "chest_trapped"):
            self.assertIsNone(self.render("chest", data[other], Namespace="lootr")[0])
        for family in ("chest", "old_chest", "shulker", "old_shulker"):
            group = {n: pixels(data[n]) for n in names if n.removesuffix("_opened").removesuffix("_trapped") == family}
            # Protect the union of all state changes, including the legacy opaque apron.
            cues = np.logical_or.reduce([np.any(src != group[family], axis=2) for src in group.values()])
            self.assertTrue(cues.any())
            for name, src in group.items():
                with self.subTest(name=name):
                    output, method = self.render(name, data[name], Namespace="lootr")
                    self.assertEqual(method, "fitted furniture")
                    self.assertEqual(set(output), {16, 32, 64})
                    for tier, encoded in output.items():
                        s = tier//16
                        art = pixels(encoded)
                        guide = src.repeat(s, 0).repeat(s, 1)
                        np.testing.assert_array_equal(art[..., 3], guide[..., 3])
                        visible = guide[..., 3] > 0
                        protected = cues.repeat(s, 0).repeat(s, 1) & visible
                        np.testing.assert_array_equal(art[protected], guide[protected])
                        self.assertTrue(np.any(art[visible] != guide[visible]))

if __name__ == "__main__":
    unittest.main()
