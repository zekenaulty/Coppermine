"""Offline tests of the gate-top add-on using synthetic paintings."""

from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import numpy as np
from PIL import Image

import canvas_portal as portal


class PortalTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.png = self.root / portal.TOP
        self.png.parent.mkdir(parents=True)
        self.meta = self.png.with_suffix(".png.mcmeta")
        self.meta.write_text('{"animation": {}, "texture": {"blur": false}}', encoding="utf-8")
        self.zip = self.root / "test.zip"
        # Asymmetric features show the direction of travel. Independent alpha
        # makes it possible to detect a rotated or blended transparency mask.
        frames = np.random.default_rng(721).integers(0, 256, (32, 16, 16, 4), dtype=np.uint8)
        self.rim = np.ones((16, 16), dtype=bool)
        self.rim[2:-2, 2:-2] = False
        frames[:, self.rim, 3] = 255
        self.frames = frames
        Image.fromarray(frames.reshape(512, 16, 4)).save(self.png)
        pins = patch.dict(portal.STRIPS, {16: sha256(frames.tobytes()).hexdigest()})
        pins.start()
        self.addCleanup(pins.stop)

    def read(self, mode):
        portal.build(self.root, self.zip, mode)
        with ZipFile(self.zip) as addon:
            self.assertCountEqual(addon.namelist(), ["pack.mcmeta", portal.TOP, portal.TOP + ".mcmeta"])
            self.assertEqual(json.loads(addon.read("pack.mcmeta"))["pack"]["pack_format"], 34)
            with Image.open(BytesIO(addon.read(portal.TOP))) as strip:
                actual = np.asarray(strip).reshape(self.frames.shape)
            meta = json.loads(addon.read(portal.TOP + ".mcmeta"))
        self.assertEqual(meta["texture"], {"blur": False})
        np.testing.assert_array_equal(actual[..., 3], self.frames[..., 3])
        self.assertTrue((actual[:, self.rim] == self.frames[0, self.rim]).all())
        return actual, meta["animation"]["frames"]

    def test_reverse_uses_each_turning_frame_once(self):
        actual, order = self.read("reverse")
        np.testing.assert_array_equal(actual[:, ~self.rim], self.frames[:, ~self.rim])
        self.assertEqual(order, [*range(32), *range(30, 0, -1)])
        self.assertEqual(set(abs(np.diff(order + [order[0]]))), {1})

    def test_continuous_turn_wraps_clockwise_and_replays(self):
        actual, order = self.read("continuous")
        self.assertEqual(order, list(range(32)))
        rgb = actual[:, 2:-2, 2:-2, :3]
        original = self.frames[:, 2:-2, 2:-2, :3]
        np.testing.assert_array_equal(rgb[4:8], original[4:8])
        np.testing.assert_array_equal(np.roll(rgb, -8, axis=0), np.rot90(rgb, -1, axes=(1, 2)))
        for i in range(4):
            tail = np.rot90(original[8 + i]).astype(int)
            expected = np.rint(((4 - i) * tail + (1 + i) * original[i].astype(int)) / 5)
            np.testing.assert_array_equal(rgb[i], expected)
        copy = self.root / "copy.zip"
        portal.build(self.root, copy, "continuous")
        self.assertEqual(copy.read_bytes(), self.zip.read_bytes())
        with self.assertRaises(FileExistsError):
            portal.build(self.root, copy, "reverse")
        self.assertEqual(copy.read_bytes(), self.zip.read_bytes())

    def test_changed_inputs_need_review(self):
        self.meta.write_text('{"animation": {"frametime": 2}}', encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "one-tick"):
            portal.build(self.root, self.zip, "reverse")
        self.meta.write_text('{"animation": {}}', encoding="utf-8")
        for size, error in [((16, 512), "painting"), ((16, 496), "32 square")]:
            Image.new("RGBA", size).save(self.png)
            with self.assertRaisesRegex(ValueError, error):
                portal.build(self.root, self.zip, "continuous")
        self.assertFalse(self.zip.exists())


if __name__ == "__main__":
    unittest.main()
