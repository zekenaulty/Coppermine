"""Offline tests for the optional item review path."""
from io import BytesIO
import json
import unittest
from zipfile import ZipFile

try:
    from PIL import Image
    import numpy as np
except ModuleNotFoundError:
    raise unittest.SkipTest("Copper & Canvas needs NumPy and Pillow") from None

from art import canvas
import canvas_item_edges as edges
from copper_canvas import Sources, style


class Items(unittest.TestCase):
    target = "sample:item/mug"
    path = Sources.entry(target)
    model = Sources.entry(target, "models", ".json")

    def setUp(self):
        self.icon = Image.new("RGBA", (16, 16))
        self.icon.paste((190, 115, 90, 255), (2, 3, 14, 13))
        self.index = {self.path: canvas.png(self.icon), self.model: json.dumps(
            dict(parent="minecraft:item/generated", textures={"layer0": self.target})).encode()}
        self.files = {self.path: canvas.png(self.icon.resize((64, 64), Image.NEAREST))}

    def has(self, target):
        return Sources.entry(target) in self.index

    def raw(self, path):
        return self.index[path]

    def image(self, target):
        return self.icon

    def tinted(self):
        return set()

    def pack(self):
        archive = ZipFile(BytesIO(), "w")
        self.addCleanup(archive.close)
        for name, data in self.files.items():
            archive.writestr(name, data)
        return archive

    def test_solo_proposal_preserves_the_original_plan(self):
        entry = dict(target=self.target, brief="a glazed mug", kind="silhouette", reference=False, sheet="old")
        job = edges.transparent_request(entry, self, self.pack(), None, style())
        self.assertEqual(job.params()["background"], "transparent")
        self.assertEqual(job.params()["n"], 1)
        self.assertNotIn("petals", job.prompt)
        self.assertIn("a glazed mug", job.prompt)
        self.assertNotIn("sheet", job.tags)
        self.assertEqual(entry["sheet"], "old")

    def test_other_models_and_metadata_stay_on_their_own_paths(self):
        extra = {"assets/sample/models/item/other.json": json.dumps({"parent": self.target}).encode(),
                 self.path + ".mcmeta": b"{}", self.model: self.index[self.model],
                 "assets/minecraft/models/item/generated.json": b"{}"}
        for file, data in extra.items():
            with self.subTest(file=file):
                self.files[file] = data
                with self.assertRaisesRegex(ValueError, "provider and model"):
                    edges.transparent_request(dict(target=self.target), self, self.pack(), None, style())
                del self.files[file]
        self.index[self.model] = json.dumps(dict(parent="minecraft:item/generated",
                                                  textures={"layer0": self.target, "layer1": "sample:item/film"})).encode()
        self.assertEqual(edges.audit(self, self.pack())[self.target], "custom model or layers")

    def test_painted_hole_survives_without_the_source_outline(self):
        body = self.icon.copy()
        body.paste((255, 0, 255, 0), (4, 6, 7, 10))
        handle = Image.new("RGBA", body.size)
        handle.paste((20, 30, 40, 255), (12, 6, 15, 10))
        clear = edges.composite([body, handle])
        for size in (16, 32, 64):
            result, stats = edges.render(clear, size, openings=1)
            self.assertEqual(stats["holes"], [12 * (size // 16)**2])
            self.assertEqual(result.getpixel((5 * size // 16, 7 * size // 16)), (0, 0, 0, 0))
            self.assertEqual(result.getpixel((13 * size // 16, 7 * size // 16))[3], 255)
        self.assertEqual(clear.getpixel((12, 7)), (20, 30, 40, 255))
        self.assertNotEqual(clear.tobytes(), edges.composite([handle, body]).tobytes())

    def test_refuse_flattened_or_empty_art_and_unregistered_layers(self):
        for layers in ([], [self.icon.convert("RGB")], [Image.new("RGBA", (16, 16), "gray")],
                       [Image.new("RGBA", (16, 16))], [self.icon, self.icon.resize((32, 32))]):
            with self.assertRaises(ValueError):
                edges.composite(layers)

    def test_out_of_bounds_and_detached_parts_fail(self):
        with self.assertRaisesRegex(ValueError, "outside"):
            edges.render(self.icon, 16, openings=0, open_edges=[(-1, 1)])
        with self.assertRaisesRegex(ValueError, "holes"):
            edges.render(self.icon, 16, openings=1)
        self.icon.putpixel((0, 0), (10, 60, 90, 255))
        with self.assertRaisesRegex(ValueError, "2 parts"):
            edges.render(self.icon, 16, openings=0)
