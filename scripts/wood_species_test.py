"""Synthetic authoring receipts verify wood registration without any game files."""
from io import BytesIO
import json
from pathlib import Path
import tempfile
import unittest

try:
    import numpy as np
    from PIL import Image
    from art import wood_species as wood
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("The wood registration tools require Pillow and NumPy") from None


class WoodTests(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.folder = self.root / "mods/minecraft/textures"
        self.folder.mkdir(parents=True)
        y, x = np.indices((64, 64))
        for species in ("oak", "spruce"):
            for kind in ("planks", "log", "log_top", "stripped_log", "stripped_log_top"):
                name = ("stripped_" if kind.startswith("stripped") else "") + species + "_" + kind.removeprefix("stripped_")
                grain = x if kind != "planks" else y
                a = np.stack([120 + grain, 85 + grain, 40 + grain], axis=-1).astype("uint8")
                self.master(name, Image.fromarray(a).convert("RGBA"))

    def master(self, name, image):
        key = f"minecraft:{name}"
        data = wood.png(image)
        spec = dict(raw=wood.digest(data), sources={key: "fixture"}, recipe=dict(textures=[key]))
        encoded = json.dumps(spec).encode()
        job = wood.digest(encoded)
        folder = self.root / "sheets" / job
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "raw.png").write_bytes(data)
        (folder / "recipe.json").write_bytes(encoded)
        (self.folder / (name + ".png")).write_bytes(data)
        record = dict(sheet=job, source="fixture", output=wood.digest(data))
        (self.folder / (name + ".json")).write_bytes(json.dumps(record).encode())

    def test_all_static_families_are_opaque_and_deterministic(self):
        before = {p: p.read_bytes() for p in self.root.rglob("*") if p.is_file()}
        results = wood.build(self.root)
        self.assertEqual(results, wood.build(self.root))
        self.assertEqual(before, {p: p.read_bytes() for p in self.root.rglob("*") if p.is_file()})
        self.assertEqual(len(results), 44)
        for stem in wood.ANIMATED:
            self.assertNotIn(f"assets/minecraft/textures/block/{stem}.png", results)
        for entry, (data, parent) in results.items():
            self.assertTrue(entry.startswith("assets/minecraft/textures/block/"))
            self.assertTrue(parent.startswith("minecraft:"))
            with Image.open(BytesIO(data)) as image:
                self.assertEqual(image.size, (64, 64))
                self.assertEqual(image.getchannel("A").getextrema(), (255, 255))

    def test_orientation_and_palette(self):
        results = wood.build(self.root)

        def rgb(name):
            raw, _ = results[f"assets/minecraft/textures/block/{name}.png"]
            return np.asarray(Image.open(BytesIO(raw)))[:, :, :3]

        for species, (_, planks, stripped, *_) in wood.WOODS.items():
            side = "stem" if species in ("warped", "crimson") else "log"
            for image, axis, color in ((rgb(species + "_planks"), 1, planks),
                                       (rgb("stripped_" + species + "_" + side), 0, stripped)):
                self.assertFalse(np.any(np.diff(image, axis=axis)))
                self.assertTrue(np.any(np.diff(image, axis=1-axis)))
                np.testing.assert_allclose(np.median(image, axis=(0, 1)), list(bytes.fromhex(color)), atol=2)
        reeds = rgb("stripped_bamboo_block")
        np.testing.assert_array_equal(rgb("bamboo_planks"), reeds.transpose(1, 0, 2))
        mosaic = rgb("bamboo_mosaic")
        np.testing.assert_array_equal(mosaic[:32, :32], reeds[:32, :32])
        np.testing.assert_array_equal(mosaic[:32, 32:], reeds.transpose(1, 0, 2)[:32, 32:])

    def test_missing_transparent_or_changed_master_skips_only_affected_variants(self):
        (self.folder / "spruce_log.png").unlink()
        (self.folder / "oak_planks.png").write_bytes(b"edited master")
        self.master("oak_log", Image.new("RGBA", (64, 64)))
        with self.assertWarns(UserWarning) as warnings:
            outputs = wood.build(self.root)
        self.assertEqual(len(warnings.warnings), 3)
        parents = {p for data, p in outputs.values()}
        self.assertNotIn("minecraft:oak_planks", parents)
        self.assertNotIn("minecraft:oak_log", parents)
        self.assertNotIn("minecraft:spruce_log", parents)
        self.assertIn("minecraft:spruce_planks", parents)
