"""Offline tests for seamless tiling. No API key, network or Minecraft install needed."""
from contextlib import redirect_stdout
import io
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

try:
    import numpy as np
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The tiling tools require NumPy and Pillow") from None

from art import tiling
from art.texture_sheets import png
import texture_tiling


def waves(size=512, gradient=0.0):
    """A periodic test surface, optionally lit unevenly across the tile."""
    y, x = np.mgrid[0:size, 0:size] / size
    value = (128 + 40 * np.cos(2 * np.pi * 3 * x) + 30 * np.cos(2 * np.pi * 2 * y)
             + 20 * np.cos(2 * np.pi * 5 * (x + y)) + gradient * (x - .5))
    rgb = np.stack([value, value * .8 + 20, value * .6 + 30], axis=-1)
    return Image.fromarray(np.clip(np.rint(rgb), 0, 255).astype(np.uint8))


class SeamCheckTests(unittest.TestCase):
    def test_periodic_passes_and_lighting_drift_fails(self):
        self.assertEqual(tiling.seam_report(waves(64))["result"], "pass")
        lit = waves(64, gradient=60)
        report = tiling.seam_report(lit)
        self.assertEqual(report["result"], "fail")
        self.assertGreater(report["worst"], tiling.SEAM_LIMIT)
        self.assertEqual(tiling.seam_report(tiling.make_periodic(lit))["result"], "pass")

    def test_grain_cannot_hide_a_lighting_gradient(self):
        rng = np.random.default_rng(8)
        grain = rng.normal(120, 15, (64, 64, 1)).repeat(3, axis=-1)
        self.assertEqual(tiling.seam_report(Image.fromarray(grain.astype(np.uint8)))["result"], "pass")
        lit = grain + (20 * (np.arange(64) / 64 - .5))[None, :, None]
        report = tiling.seam_report(Image.fromarray(np.clip(lit, 0, 255).astype(np.uint8)))
        self.assertLessEqual(report["worst"], tiling.SEAM_LIMIT, "the grain hides the step")
        self.assertGreater(report["drift"], tiling.DRIFT_LIMIT)
        self.assertEqual(report["result"], "fail")

    def test_flat_and_texel_art_are_judged_fairly(self):
        self.assertEqual(tiling.seam_report(Image.new("RGB", (64, 64), "#456"))["result"], "pass")
        rng = np.random.default_rng(3)
        texels = Image.fromarray(rng.integers(40, 200, (16, 16, 3), dtype=np.uint8))
        big = texels.resize((64, 64), Image.Resampling.NEAREST)
        report = tiling.seam_report(big)
        self.assertEqual(report["axes"]["x"]["seam"]["grid"], 4)
        self.assertEqual(report["result"], "pass")
        self.assertEqual(tiling.texels(big), 4)

    def test_cut_feature_fails(self):
        image = waves(64)
        broken = np.asarray(image).copy()
        broken[:, -6:] = broken[:, -6:] // 2  # a dark strip ending at the right edge
        self.assertEqual(tiling.seam_report(Image.fromarray(broken))["result"], "fail")

    def test_rejects_transparency_and_non_squares(self):
        with self.assertRaisesRegex(ValueError, "opaque"):
            tiling.seam_report(Image.new("RGBA", (16, 16), (1, 2, 3, 0)))
        with self.assertRaisesRegex(ValueError, "square"):
            tiling.seam_report(Image.new("RGB", (16, 32)))


class ExtractionTests(unittest.TestCase):
    def test_exact_repeat_returns_the_period_bit_for_bit(self):
        source = waves()
        final, master, info = tiling.finish(png(tiling.tile(source)), "periodic")
        x, y = info["origin"]
        expected = np.roll(np.asarray(source), (-y, -x), axis=(0, 1))
        self.assertTrue(np.array_equal(np.asarray(master), expected))
        self.assertEqual(info["period"], [512, 512])
        self.assertEqual(info["trend"], 0.0)
        self.assertEqual(final.size, (64, 64))

    def test_wrap_avoids_a_designed_joint(self):
        # Boards with a dark gap every 128 rows: any phase repeats, but a wrap on a gap
        # would read as a seam.
        y = np.arange(512)[:, None, None]
        boards = np.where(y % 128 < 6, 40, 170 + 20 * np.sin(2 * np.pi * y / 128)).astype(float)
        rgb = np.broadcast_to(boards, (512, 512, 3)).copy()
        rgb += np.sin(2 * np.pi * np.arange(512) / 64)[None, :, None] * 8
        source = Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8))
        final, _, info = tiling.finish(png(tiling.tile(source)), "periodic")
        self.assertEqual(info["seam"]["result"], "pass", info["seam"])
        phase = info["origin"][1] % 128
        self.assertTrue(12 < phase < 116, f"wrap at row phase {phase} sits on a gap")

    def test_lit_and_drifting_response_still_wraps(self):
        source = waves()
        rgb = np.asarray(tiling.tile(source), dtype=float)
        y, x = np.mgrid[0:1024, 0:1024]
        rgb += (30 * (x / 1024 - .5))[..., None]
        rng = np.random.default_rng(1)
        rgb += rng.normal(0, 4, rgb.shape)
        # The lower right repeat drifts a little, blended in like a real painting.
        blend = np.clip((np.minimum(x, y) - 448) / 128, 0, 1)[..., None]
        rgb = (1 - blend) * rgb + blend * np.roll(rgb, (3, -2), axis=(0, 1)) * 1.03
        response = Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8))
        final, _, info = tiling.finish(png(response), "periodic")
        self.assertEqual(info["seam"]["result"], "pass", info["seam"])
        self.assertGreater(info["trend"], 5)
        naive = response.crop((256, 256, 768, 768)).resize((64, 64), Image.Resampling.LANCZOS)
        self.assertEqual(tiling.seam_report(naive)["result"], "fail")

    def test_cells_response_keeps_size_and_evens_tone(self):
        guide = tiling.cells_guide("minecraft:cobblestone", size=256)
        final, _, info = tiling.finish(png(guide), "cells")
        self.assertEqual(final.size, (64, 64))
        self.assertEqual(info["seam"]["result"], "pass")


class GuideTests(unittest.TestCase):
    def test_periodic_guide_repeats_exactly_and_heals_the_reference_join(self):
        rng = np.random.default_rng(5)
        reference = Image.fromarray(rng.integers(0, 255, (64, 64, 3), dtype=np.uint8))
        guide = np.asarray(tiling.periodic_guide(reference))
        self.assertEqual(guide.shape, (1024, 1024, 3))
        self.assertTrue(np.array_equal(guide[:, :512], guide[:, 512:]))
        self.assertTrue(np.array_equal(guide[:512], guide[512:]))
        self.assertEqual(tiling.seam_report(Image.fromarray(guide[:512, :512]))["result"], "pass")

    def test_cells_guide_puts_mortar_on_every_edge(self):
        guide = np.asarray(tiling.cells_guide("minecraft:cobblestone", size=256))
        for edge in (guide[0], guide[-1], guide[:, 0], guide[:, -1]):
            self.assertTrue((edge == 70).all())
        again = np.asarray(tiling.cells_guide("minecraft:cobblestone", size=256))
        self.assertTrue(np.array_equal(guide, again))
        other = np.asarray(tiling.cells_guide("minecraft:mossy_cobblestone", size=256))
        self.assertFalse(np.array_equal(guide, other))

    def test_prompts_and_request_shape(self):
        self.assertNotIn("lower right", tiling.STYLE)
        self.assertIn("no ornament", tiling.STYLE)
        params, guide = tiling.request("stone", "Quarry stone.", "model", "medium",
                                       mode="periodic", reference=waves(64))
        self.assertIn("two by two", params["prompt"])
        self.assertIn("Quarry stone.", params["prompt"])
        self.assertEqual(params["size"], "1024x1024")
        self.assertEqual(Image.open(io.BytesIO(guide)).size, (1024, 1024))
        params, _ = tiling.request("cobblestone", "", "model", "medium", mode="cells")
        self.assertIn("mortar along all four outer edges", params["prompt"])
        with self.assertRaisesRegex(ValueError, "reference"):
            tiling.request("stone", "", "model", "medium", mode="periodic")


class CommandTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.pack = self.root / "pack.zip"
        with zipfile.ZipFile(self.pack, "w") as pack:
            pack.writestr("assets/minecraft/textures/block/good.png", png(waves(64)))
            pack.writestr("assets/minecraft/textures/block/lit.png", png(waves(64, gradient=60)))
            pack.writestr("assets/minecraft/textures/block/glass.png",
                          png(Image.new("RGBA", (16, 16), (0, 0, 0, 0))))

    def run_tool(self, *args):
        buffer = io.StringIO()
        with redirect_stdout(buffer):
            code = texture_tiling.main([str(a) for a in args])
        return code, buffer.getvalue()

    def test_check_reports_each_face_and_strict_exit(self):
        out = self.root / "check"
        code, text = self.run_tool("check", self.pack, "--out", out)
        self.assertEqual(code, 0)
        self.assertIn("minecraft:good: PASS", text)
        self.assertIn("minecraft:lit: FAIL", text)
        self.assertNotIn("glass", text)
        self.assertTrue((out / "previews/minecraft__good.png").is_file())
        with Image.open(out / "previews/minecraft__good.png") as preview:
            self.assertEqual(preview.size, (256, 256))
        report = json.loads((out / "report.json").read_text())
        self.assertEqual(report["minecraft:lit"]["result"], "fail")
        code, _ = self.run_tool("check", self.pack, "--names", "minecraft:good", "--strict")
        self.assertEqual(code, 0)
        code, _ = self.run_tool("check", self.pack, "--names", "minecraft:lit", "--strict")
        self.assertEqual(code, 1)

    def test_repair_writes_elsewhere_and_compare_shows_both(self):
        fixed = self.root / "fixed"
        _, text = self.run_tool("repair", self.pack, "--names", "minecraft:lit", "--out", fixed)
        self.assertIn("minecraft:lit:", text)
        self.assertTrue((fixed / "minecraft__lit.png").is_file())
        with self.assertRaisesRegex(ValueError, "Keeping existing"):
            self.run_tool("repair", self.pack, "--names", "minecraft:lit", "--out", fixed)
        library = self.root / "library"
        library.mkdir()
        (fixed / "minecraft__lit.png").replace(library / "lit.png")
        out = self.root / "compare"
        _, text = self.run_tool("compare", self.pack, library, "--names", "minecraft:lit", "--out", out)
        self.assertIn("minecraft:lit before: FAIL", text)
        self.assertIn("minecraft:lit after: PASS", text)
        self.assertTrue((out / "before-after.png").is_file())


if __name__ == "__main__":
    unittest.main()
