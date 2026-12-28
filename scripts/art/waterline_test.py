"""Tests for art.waterline: PYTHONPATH=. python -m unittest art.waterline_test (from scripts/)."""
import json
import tempfile
import unittest
from pathlib import Path

import numpy as np
from PIL import Image

from art import waterline


def mossy_face(size=64):
    """A face whose moss is a checkerboard of green texels on grey stone."""
    face = np.full((size, size, 3), 120, np.uint8)
    rows, columns = np.indices((size, size))
    face[(rows + columns) % 2 == 0] = (90, 130, 60)
    return face


class WaterlineTest(unittest.TestCase):
    def test_moss_is_the_green_of_the_mossy_face(self):
        face = mossy_face()
        self.assertEqual(waterline.moss_mask(face).mean(), 0.5)
        self.assertFalse(waterline.moss_mask(np.full((4, 4, 3), 128, np.uint8)).any())

    def test_bands_keep_moss_at_their_own_edge_and_meet_themselves_across_a_joint(self):
        size = 64
        above, at = (np.asarray(image)[..., 3] > 0 for image in waterline.bands(mossy_face(size)))
        for band, spec in ((above, waterline.ABOVE), (at, waterline.AT)):
            self.assertTrue(band.any())
            deepest = waterline.depth(spec, size).max()
            self.assertLessEqual(deepest, size / 2)
        rows = np.nonzero(above.any(axis=1))[0]
        self.assertGreaterEqual(rows.min(), size - waterline.depth(waterline.ABOVE, size).max() - 1)
        self.assertEqual(rows.max(), size - 1)
        self.assertEqual(np.nonzero(at.any(axis=1))[0].min(), 0)
        for spec in (waterline.ABOVE, waterline.AT):
            # The cut line is periodic: one column past the face's right edge would be its first column again.
            self.assertTrue(np.allclose(waterline.depth(spec, size, [size, size + 1]), waterline.depth(spec, size)[:2]))

    def test_each_side_looks_at_its_own_neighbour(self):
        entries = waterline.modifier()["append_models"]
        self.assertEqual(len(entries), 8)
        for entry in entries:
            band, side = entry["model"].rsplit("/", 1)[1].split("_")
            (dx, dz), _ = waterline.SIDES[side]
            water, unless = entry["conditions"]["predicates"]
            self.assertEqual(water["block"], "minecraft:water")
            self.assertEqual(unless["type"], "not")
            if band == "above":
                self.assertEqual((water["offset"], unless["predicate"]["offset"]), ([dx, -1, dz], [dx, 0, dz]))
            else:
                self.assertEqual((water["offset"], unless["predicate"]["offset"]), ([dx, 0, dz], [dx, 1, dz]))
            self.assertFalse(entry["show_breaking_overlay"])

    def test_each_overlay_lies_just_outside_its_face_and_culls_with_it(self):
        for side, ((dx, dz), _) in waterline.SIDES.items():
            model = waterline.model("above", side)
            self.assertEqual(model["render_type"], "minecraft:cutout")
            element = model["elements"][0]
            self.assertEqual(list(element["faces"]), [side])
            self.assertEqual(element["faces"][side]["cullface"], side)
            axis = 0 if dx else 2
            plane = element["from"][axis]
            self.assertEqual(plane, element["to"][axis])
            self.assertEqual(plane, 16.1 if (dx or dz) > 0 else -0.1)

    def test_the_pack_holds_every_model_and_texture_it_names(self):
        with tempfile.TemporaryDirectory() as temp:
            edition = Path(temp) / "edition"
            textures = edition / "assets/minecraft/textures/block"
            textures.mkdir(parents=True)
            Image.fromarray(mossy_face()).save(textures / "mossy_cobblestone.png")
            out = waterline.write(Path(temp) / "pack", edition)
            meta = json.loads((out / "pack.mcmeta").read_text(encoding="utf-8"))
            self.assertEqual(meta["fusion"]["minimum_version"], waterline.FUSION)
            root = out / "assets" / waterline.NAMESPACE
            modifier = json.loads((root / "fusion/model_modifiers/blocks/waterline.json").read_text(encoding="utf-8"))
            self.assertEqual(modifier["targets"], waterline.TARGETS)
            for entry in modifier["append_models"]:
                path = entry["model"].split(":", 1)[1]
                model = json.loads((root / f"models/{path}.json").read_text(encoding="utf-8"))
                texture = model["textures"]["moss"].split(":", 1)[1]
                self.assertTrue((root / f"textures/{texture}.png").is_file(), texture)
            zipped = waterline.zip_folder(out, Path(temp) / "pack.zip")
            self.assertGreater(zipped.stat().st_size, 0)

    def test_a_wide_strip_meets_itself_at_every_joint(self):
        size, blocks = 64, 7
        face = np.repeat(np.arange(size)[:, None], size, axis=1)[..., None].repeat(3, axis=2)  # value = source row
        wide = waterline.strip(face, blocks)[..., 0].astype(int)
        self.assertEqual(wide.shape, (size, size * blocks))
        # down a column the drifted rows still run on, so a block's lower band meets the band of the block above
        self.assertTrue(((wide[0] - wide[-1]) % size == 1).all())
        # along the strip a row moves at most one source row a column, wrapping where the strip wraps
        steps = np.diff(np.c_[wide, wide[:, :1]], axis=1) % size
        self.assertTrue(np.isin(steps, (0, 1)).all())
        self.assertTrue((waterline.strip(face, 1) == face).all())  # one block is the face itself

    def test_a_wide_strip_cuts_each_block_differently_and_wraps(self):
        size, blocks = 64, 7
        for spec in (waterline.ABOVE, waterline.AT):
            line = waterline.depth(spec, size, blocks=blocks)
            width = size * blocks
            self.assertTrue(np.allclose(waterline.depth(spec, size, [width, width + 1], blocks), line[:2]))
            cuts = line.reshape(blocks, size)
            for a in range(blocks):
                for b in range(a + 1, blocks):
                    self.assertGreater(np.abs(cuts[a] - cuts[b]).max(), 1.0)

    def test_a_wide_pack_marks_its_bands_continuous(self):
        with tempfile.TemporaryDirectory() as temp:
            edition = Path(temp) / "edition"
            textures = edition / "assets/minecraft/textures/block"
            textures.mkdir(parents=True)
            Image.fromarray(mossy_face()).save(textures / "mossy_cobblestone.png")
            out = waterline.write(Path(temp) / "pack", edition, blocks=7)
            folder = out / "assets" / waterline.NAMESPACE / "textures/block/waterline"
            for band in ("above", "at"):
                self.assertEqual(Image.open(folder / f"moss_{band}.png").size, (64 * 7, 64))
                meta = json.loads((folder / f"moss_{band}.png.mcmeta").read_text(encoding="utf-8"))
                self.assertEqual(meta, {"fusion": {"type": "continuous", "columns": 7, "rows": 1}})
            sentinel = out / "keep.txt"
            sentinel.write_text("existing", encoding="utf-8")
            with self.assertRaises(ValueError):
                waterline.write(out, edition, blocks=10)
            with self.assertRaises(FileExistsError):
                waterline.write(out, edition, blocks=1)
            self.assertEqual(sentinel.read_text(encoding="utf-8"), "existing")


if __name__ == "__main__":
    unittest.main()
