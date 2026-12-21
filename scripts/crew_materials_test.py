"""Offline coverage and UV registration for the crew material adapters."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import crew_materials as crew, entity_materials as entities
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Crew materials need Pillow and NumPy") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
ROOT = entities.ASSETS / "textures"


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


class CrewTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entities.materials(ARCHIVE)

    def check(self, ns, name, data, meta=None):
        row = dict(Namespace=ns, Texture=name, Animated="False")
        output, method = crew.render(row, data, meta, self.swatches)
        self.assertTrue(output, (name, method))
        self.assertEqual(set(output), {16, 32, 64})
        source = pixels(data)
        for tier, png in output.items():
            art = pixels(png)
            scale = 1 if method.startswith("native ") else tier//16
            guide = source.repeat(scale, 0).repeat(scale, 1)
            self.assertEqual(art.shape, guide.shape)
            np.testing.assert_array_equal(art[..., 3], guide[..., 3])
            opaque = guide[..., 3] > 0
            self.assertTrue(np.any(guide[opaque, :3] != art[opaque, :3]))
        if method.startswith("native "):
            self.assertEqual(len(set(output.values())), 1)
        return output

    def test_line_fitter_apron_is_on_the_visible_robe(self):
        for entity in ("villager", "zombie_villager"):
            data = (ROOT / f"entity/{entity}/profession/line_fitter.png").read_bytes()
            art = pixels(data)
            self.assertEqual((64, 64, 4), art.shape)
            self.assertFalse(art[:44, :, 3].any())
            self.assertTrue((art[52:54, :28, 3] == 255).all())
            self.assertTrue((art[54:59, 6:14, 3] == 255).all())
            self.assertEqual(tuple(art[52, 9, :3]), (227, 171, 113))
            self.assertEqual(tuple(art[55, 12, :3]), (195, 208, 206))

    def test_all_remaining_copperline_layers(self):
        needed = {f.relative_to(ROOT).as_posix()[:-4] for family in ("entity", "models/armor")
                  for f in (ROOT / family).rglob("*.png")}
        needed -= {"entity/bench_golem"} | {k for k in needed if k.startswith("entity/villager/")}
        self.assertEqual(needed, {k for ns, k in crew.SUPPORTED if ns == "coppermine"})
        for name in sorted(needed):
            with self.subTest(name=name):
                data = (ROOT / (name + ".png")).read_bytes()
                output = self.check("coppermine", name, data)
                if name.startswith("entity/zombie_villager/"):
                    peer = (ROOT / (name.replace("zombie_villager", "villager") + ".png")).read_bytes()
                    self.assertEqual(output, entities.fitted(peer, "villager", self.swatches))
                art, raw = pixels(output[64]), pixels(data)
                if name.startswith("models/armor/"):
                    # CORE receives runtime metal tint. GLOW uses a separate full-bright pass.
                    self.assertFalse(np.ptp(art[32:64, 64:128, :3], axis=2).any())
                    np.testing.assert_array_equal(art[64:96, :64], raw[64:96, :64])
                if name == "entity/work_belt":
                    self.assertFalse(np.ptp(art[32:64, 64:96, :3], axis=2).any())
                if name == "entity/assembly_golem":
                    visor = raw[12:14, 24:34].repeat(4, 0).repeat(4, 1)
                    np.testing.assert_array_equal(art[48:56, 96:136], visor)

    def test_reject_reprocessing_and_unknown_layouts(self):
        layer = "entity/work_belt"
        data = (ROOT / (layer + ".png")).read_bytes()
        row = dict(Namespace="coppermine", Texture=layer, Animated="False")
        output, _ = crew.render(row, data, None, self.swatches)
        self.assertIsNone(crew.render(row, output[64], None, self.swatches)[0])
        self.assertIsNone(crew.render(row, data, b"{}", self.swatches)[0])
        for change in ({"Texture": "entity/bench_golem"}, {"Animated": "True"}, {"Namespace": "minecraft"}):
            self.assertIsNone(crew.render(row | change, data, None, self.swatches)[0])

    @unittest.skipUnless(CLIENT.is_file(), "No cached 1.21.1 Minecraft client")
    def test_all_vanilla_zombie_layers(self):
        prefix = "assets/minecraft/textures/"
        matched, hats = 0, 0
        with ZipFile(CLIENT) as jar:
            names = {k[len(prefix):-4] for k in jar.NameToInfo
                     if k.startswith(prefix + "entity/zombie_villager/") and k.endswith(".png")}
            self.assertEqual(names, {k for ns, k in crew.SUPPORTED if ns == "minecraft"})
            for name in sorted(names):
                with self.subTest(name=name):
                    path = prefix + name + ".png"
                    data = jar.read(path)
                    sidecar = path + ".mcmeta"
                    meta = jar.read(sidecar) if sidecar in jar.NameToInfo else None
                    output = self.check("minecraft", name, data, meta)
                    if meta is not None:
                        hats += 1
                        row = dict(Namespace="minecraft", Texture=name, Animated="False")
                        for invalid in (None, b"invalid", b'{"villager":{"hat":"none"}}'):
                            self.assertIsNone(crew.render(row, data, invalid, self.swatches)[0])
                    living = jar.read(path.replace("zombie_villager", "villager"))
                    if living == data:
                        matched += 1
                        self.assertEqual(output, entities.fitted(living, "villager", self.swatches))
        self.assertEqual((len(names), matched, hats), (27, 16, 6))


if __name__ == "__main__":
    unittest.main()
