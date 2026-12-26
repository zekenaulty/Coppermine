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


if __name__ == "__main__":
    unittest.main()
