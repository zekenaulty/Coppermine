"""Offline regression tests for the reviewed item silhouettes in Test 0032."""
from hashlib import sha256
from io import BytesIO
import unittest
from unittest.mock import patch

try:
    import numpy as np
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Contour checks require Pillow and NumPy") from None

from art import item_contours as edges


class Contours(unittest.TestCase):
    def test_all_reviewed_shapes_at_each_size(self):
        plan = edges.plan()
        self.assertEqual(len(plan["items"]), 38)
        self.assertEqual(len(plan["outlines"]), 24)
        self.assertEqual({r["outline"] for r in plan["items"].values()}, set(plan["outlines"]))
        for entry in plan["items"].values():
            self.assertEqual(set(entry["rgba"]), {"16", "32", "64"})
        for key, rules in plan["outlines"].items():
            with Image.open(edges.ROOT / (key.split("/")[-1] + ".png")) as mask:
                self.assertEqual(mask.mode, "1")
                # Saturated guide ground cannot leak into a foreground pixel, even on a thin wire.
                painting = Image.composite(Image.new("RGB", mask.size, "#ba8941"),
                                           Image.new("RGB", mask.size, "#ff00ff"), mask)
                for size in edges.SIZES:
                    with self.subTest(key=key, size=size):
                        out = np.asarray(edges.render(painting, np.asarray(mask), size, rules))
                        self.assertEqual(set(np.unique(out[:, :, 3])), {0, 255})
                        self.assertFalse(out[out[:, :, 3] == 0].any())
                        self.assertLess(out[out[:, :, 3] > 0, 2].max(), 150)

    def test_selection_and_exact_inputs(self):
        key = "create:item/whisk"
        entry = edges.plan()["items"][key].copy()
        self.assertTrue(edges.selected(key, dict(alpha=True), 64))
        self.assertFalse(edges.selected(key, dict(sprite=True, alpha=True), 64))
        self.assertFalse(edges.selected(key, dict(alpha=True), 128))
        self.assertFalse(edges.selected("create:block/mixer_head", dict(alpha=True), 64))
        source = Image.new("RGBA", (16, 16), "#bb6633")
        with Image.open(edges.ROOT / "whisk.png") as mask:
            master = Image.new("RGB", mask.size, "#af6733")
            expected = edges.render(master, np.asarray(mask), 64, edges.plan()["outlines"][key])
        entry.update(source=sha256(source.tobytes()).hexdigest(), paint=sha256(master.tobytes()).hexdigest(),
                     rgba={"64": sha256(expected.tobytes()).hexdigest()})
        with patch.dict(edges.plan()["items"], {key: entry}):
            data = edges.edition(key, master, source, 64)
            self.assertEqual(Image.open(BytesIO(data)).tobytes(), expected.tobytes())
            self.assertIsNone(edges.edition(key, master, Image.new("RGBA", source.size), 64))
            self.assertIsNone(edges.edition(key, Image.new("RGB", master.size), source, 64))
            entry["rgba"]["64"] = "0" * 64
            with self.assertRaisesRegex(ValueError, "Reviewed"):
                edges.edition(key, master, source, 64)
