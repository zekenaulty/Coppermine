"""Offline tests for Copper & Canvas (#504). No API key, network or Minecraft install needed."""
import io
import json
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest import mock

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("Copper & Canvas needs NumPy and Pillow") from None

from art import canvas, canvas_guides as guides
import copper_canvas


def texture(size=16, alpha=False, seed=4):
    rng = np.random.default_rng(seed)
    rgba = np.concatenate([rng.integers(40, 200, (size, size, 3)), np.full((size, size, 1), 255)], axis=-1)
    if alpha:
        rgba[: size // 4, :, 3] = 0
    return Image.fromarray(rgba.astype(np.uint8), "RGBA")


class FakeSources:
    def __init__(self, images):
        self.images = images

    def has(self, resource):
        return resource in self.images

    def image(self, resource):
        return self.images[resource].copy()


class LibraryTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.library = canvas.Library(self.root)
        self.job = canvas.Job(prompt="stone", images=[("guide", b"png")], tags={"target": "minecraft:block/stone"})

    def test_job_name_ignores_tags_and_follows_the_request(self):
        same = canvas.Job(prompt="stone", images=[("guide", b"png")], tags={"other": 1})
        self.assertEqual(self.job.name(), same.name())
        self.assertNotEqual(self.job.name(), canvas.Job(prompt="stone", quality="medium").name())
        self.assertEqual(self.job.params()["n"], 1)

    def test_cost_counts_image_and_text_input_and_output(self):
        usage = {"input_tokens_details": {"image_tokens": 1000, "text_tokens": 200}, "output_tokens": 1000}
        self.assertAlmostEqual(canvas.cost(usage), 1000 * 8e-6 + 200 * 5e-6 + 1000 * 30e-6)
        self.assertEqual(canvas.cost(None), 0.0)

    def test_one_paid_request_is_saved_ledgered_and_then_reused(self):
        receipt = {"http_status": 200, "usage": {"output_tokens": 100}}
        with mock.patch.object(canvas, "request", return_value=(b"raw-png", dict(receipt))) as request:
            data, paid = self.library.paint(self.job, key="test-key")
            again, paid_again = self.library.paint(self.job, key="test-key")
        self.assertEqual((data, paid, again, paid_again), (b"raw-png", True, b"raw-png", False))
        self.assertEqual(request.call_count, 1)
        rows = [json.loads(l) for l in (self.root / "ledger.jsonl").read_text(encoding="utf-8").splitlines()]
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["tags"], {"target": "minecraft:block/stone"})
        self.assertEqual(self.library.spent(), (rows[0]["usd"], 1))
        self.assertNotIn("test-key", json.dumps(rows) + (self.library.folder(self.job) / "request.json").read_text())

    def test_unknown_outcome_blocks_a_second_paid_request(self):
        with mock.patch.object(canvas, "request", side_effect=RuntimeError("interrupted")):
            with self.assertRaises(RuntimeError):
                self.library.paint(self.job, key="k")
        with mock.patch.object(canvas, "request") as request:
            with self.assertRaisesRegex(RuntimeError, "unknown outcome"):
                self.library.paint(self.job, key="k")
            request.assert_not_called()
        with self.assertRaisesRegex(RuntimeError, "no request allowed"):
            self.library.paint(canvas.Job(prompt="dirt"), allow=False)

    def test_saving_a_master_keeps_the_earlier_one(self):
        first = self.library.save_master("minecraft:block/stone", Image.new("RGB", (8, 8), "red"), {"kind": "tile"})
        self.library.save_master("minecraft:block/stone", Image.new("RGB", (8, 8), "blue"), {"kind": "tile"})
        self.assertEqual(Image.open(first).getpixel((0, 0)), (0, 0, 255))
        history = list((self.root / "history" / "minecraft" / "block").glob("stone-*.png"))
        self.assertEqual(len(history), 1)
        self.assertEqual(Image.open(history[0]).getpixel((0, 0)), (255, 0, 0))


class GuidesTest(unittest.TestCase):
    def test_layouts_continue_across_opposite_edges(self):
        # Joints sit on the canvas edge by design, so compare the edges with each other, not with the interior.
        for name, options in (("bricks", {}), ("planks", {}), ("grid", {"count": 2}),
                              ("bricks", {"rows": 2, "columns": 2})):
            grey = np.asarray(guides.layout(name, **options).convert("L")).astype(int)
            self.assertEqual(grey.shape, (guides.SIZE, guides.SIZE))
            self.assertTrue((grey[0] == grey[-1]).all() and (grey[:, 0] == grey[:, -1]).all(), (name, options))
            self.assertGreater(len(np.unique(grey)), 1)

    def test_silhouette_and_enlarged_follow_only_the_alpha(self):
        source = texture(alpha=True)
        shape = np.asarray(guides.silhouette(source))
        self.assertTrue((shape[:200] == guides.MAGENTA).all())
        self.assertEqual(len(np.unique(shape[600:].reshape(-1, 3), axis=0)), 1)
        enlarged = np.asarray(guides.enlarged(source))
        self.assertTrue((enlarged[:200] == guides.MAGENTA).all())
        self.assertGreater(len(np.unique(enlarged[600:].reshape(-1, 3), axis=0)), 10)

    def test_calibrate_moves_toward_the_game_colour_and_ignores_the_backdrop(self):
        source = Image.new("RGBA", (16, 16), (120, 90, 60, 255))
        painting = Image.new("RGB", (64, 64), (200, 60, 40))
        moved = np.asarray(guides.calibrate(painting, source, 1.0)).reshape(-1, 3).mean(axis=0)
        self.assertTrue(np.allclose(moved, (120, 90, 60), atol=3), moved)
        half = np.asarray(guides.calibrate(painting, source, 0.5)).reshape(-1, 3).mean(axis=0)
        self.assertTrue(120 < half[0] < 200 and 60 < half[1] < 90, half)
        self.assertIs(guides.calibrate(painting, source, 0), painting)
        cutout = source.copy()
        cutout.paste((0, 0, 0, 0), (0, 0, 16, 8))
        framed = Image.new("RGB", (64, 64), guides.MAGENTA)
        framed.paste((200, 60, 40), (0, 32, 64, 64))
        lower = np.asarray(guides.calibrate(framed, cutout, 1.0))[32:].reshape(-1, 3).mean(axis=0)
        self.assertTrue(np.allclose(lower, (120, 90, 60), atol=3), lower)

    def test_derive_rebuilds_a_composed_sheet_from_the_painted_base(self):
        base = texture()
        sheet = Image.new("RGBA", (32, 32))
        sheet.paste(base, (0, 0))
        sheet.paste(base.crop((0, 0, 16, 8)), (16, 0))     # same local position
        sheet.paste(base.crop((0, 8, 16, 16)), (16, 24))    # moved: found by colour
        painted = base.convert("RGB").resize((64, 64), Image.NEAREST)
        derived = np.asarray(guides.derive(painted, base, sheet, 64))
        self.assertEqual(derived.shape, (128, 128, 4))
        enlarged = np.asarray(base.resize((64, 64), Image.NEAREST))
        self.assertTrue((derived[:64, :64] == enlarged).all())
        self.assertTrue((derived[:32, 64:] == enlarged[:32]).all())
        self.assertTrue((derived[96:, 64:, :3] == enlarged[32:, :, :3]).all())
        self.assertTrue((derived[64:96, 64:, 3] == 0).all())

    def test_door_halves_split_back_where_they_were_drawn(self):
        top, bottom = Image.new("RGBA", (16, 16), (200, 0, 0, 255)), Image.new("RGBA", (16, 16), (0, 0, 200, 255))
        layout = guides.door(top, bottom, "guided")
        self.assertEqual(layout.size, guides.DOOR)
        upper, lower = guides.split_door(layout)
        self.assertEqual(upper.size, (guides.SIZE, guides.SIZE))
        self.assertEqual(upper.getpixel((512, 512)), (200, 0, 0))
        self.assertEqual(lower.getpixel((512, 512)), (0, 0, 200))


class PlanTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.library = canvas.Library(self.root)
        self.words = copper_canvas.style()
        self.library.save_master("minecraft:block/stone", Image.new("RGB", (64, 64), "grey"), {"kind": "tile"})
        grey = Image.fromarray(np.dstack([np.tile(np.arange(16, dtype=np.uint8) * 8, (16, 1))] * 3 +
                                         [np.full((16, 16), 255, np.uint8)]), "RGBA")
        self.sources = FakeSources({"minecraft:block/grass_block_top": grey, "create:block/gearbox": texture(),
                                    "minecraft:block/stone": texture()})

    def test_images_are_labelled_in_prompt_order(self):
        entry = {"target": "create:block/gearbox", "kind": "guided", "brief": "a gearbox",
                 "anchors": ["minecraft:block/stone"]}
        job, source, tint = copper_canvas.build(entry, self.library, self.sources, self.words)
        self.assertEqual([label for label, _ in job.images], ["layout of create:block/gearbox",
                                                              "style anchor minecraft:block/stone"])
        self.assertIn("Image 2 is an approved stone texture", job.prompt)
        self.assertTrue(job.prompt.endswith("Subject: a gearbox"))
        self.assertFalse(tint)

    def test_grey_source_is_painted_neutral_for_the_biome_tint(self):
        entry = {"target": "minecraft:block/grass_block_top", "kind": "tile", "brief": "grass"}
        job, source, tint = copper_canvas.build(entry, self.library, self.sources, self.words)
        self.assertTrue(tint)
        self.assertIn(self.words["tint"], job.prompt)
        painted = Image.new("RGB", (1024, 1024), (40, 160, 40))
        master, record = copper_canvas.finish_one(dict(entry, kind="face"), painted, source, tint)
        r, g, b = np.asarray(master).reshape(-1, 3).mean(axis=0)
        self.assertLess(max(r, g, b) - min(r, g, b), 2)

    def test_derived_entries_are_registered_not_painted(self):
        plan = {"jobs": [{"target": "a:block/x", "kind": "tile", "brief": "x"},
                         {"target": "a:block/x_connected", "kind": "derive", "from": "a:block/x"}]}
        self.assertEqual([e["target"] for e in copper_canvas.selected(plan, None)], ["a:block/x"])
        self.assertEqual(copper_canvas.register_derived(plan, self.library), {"a:block/x_connected": "a:block/x"})

    def test_editions_keep_size_alpha_and_repeat(self):
        master = canvas.seamless(Image.effect_noise((1024, 1024), 60).convert("RGB"))
        record = {"kind": "tile", "wrap": True, "alpha": False}
        for size in (16, 64, 512):
            image = copper_canvas.edition(master, record, size, None)
            self.assertEqual(image.size, (size, size))
        cut = texture(alpha=True)
        image = copper_canvas.edition(master, dict(record, alpha=True), 32, cut)
        self.assertEqual(image.getchannel("A").getextrema(), (0, 255))


if __name__ == "__main__":
    unittest.main()
