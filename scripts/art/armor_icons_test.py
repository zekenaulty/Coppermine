"""Focused offline checks for the clockwork armor overlay preflight."""
from contextlib import redirect_stdout
from io import BytesIO, StringIO
from pathlib import Path
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import numpy as np
from PIL import Image

if __package__:
    from . import armor_icons as icons
else:
    import armor_icons as icons


class ArmorIconTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.files = {path: (icons.RESOURCES / path).read_bytes() for path in icons.FILES}
        cls.header = b'{"pack":{"description":"Test","pack_format":34}}'
        cls.first = next(iter(cls.files))

    def archive(self, **replace):
        data = BytesIO()
        with ZipFile(data, "w") as pack:
            for name, raw in {**self.files, "pack.mcmeta": self.header, **replace}.items():
                if raw is not None:
                    pack.writestr(name, raw)
        return data

    def test_registered_stock_overlays(self):
        icons.registration()
        cores = icons.core_tints()
        self.assertEqual(cores["copper"], (0, (224, 122, 74)))
        self.assertEqual(cores["netherite"], (3, (77, 66, 70)))
        self.assertEqual(len(icons.FILES), 80)
        report = icons.audit(icons.read_overlay(self.archive(), 16), cores)
        self.assertEqual((report.selections, report.states, report.changes), (880, 5136, 11496))
        self.assertEqual((report.pairs, report.sampled_pairs, report.hidden), (0, 0, 0))

    def test_material_tint_keeps_alpha_and_rounds_once(self):
        rgba = np.array([[[255, 127, 1, 255], [0, 0, 0, 0]]], dtype=np.uint8)
        original = rgba.copy()
        tinted = icons.tint(rgba.view(np.uint32).reshape(1, 2), (224, 122, 74))
        self.assertEqual(tinted.view(np.uint8).tolist(), [[224, 61, 0, 255, 0, 0, 0, 0]])
        np.testing.assert_array_equal(rgba, original)

    def test_strict_mode_rejects_a_measured_tie_only(self):
        data = icons.read_overlay(self.archive())
        # The helmet provides no visual cue when its impact damper moves from I to II.
        data["helmet"]["damper_2"] = data["helmet"]["damper_1"]
        with patch.object(icons, "read_overlay", return_value=data), redirect_stdout(StringIO()) as messages:
            self.assertEqual(icons.main(["candidate.zip"]), 0)
            self.assertEqual(icons.main(["candidate.zip", "--strict"]), 1)
        self.assertIn("damper_2", messages.getvalue())

    def test_wrong_child_layer(self):
        read = Path.read_bytes

        def swapped(path):
            raw = read(path)
            return raw.replace(b"layer1", b"layer2") if path.name == "base_0.json" else raw

        with patch.object(Path, "read_bytes", swapped), self.assertRaisesRegex(ValueError, "helmet/base_0"):
            icons.registration()

    def test_contrast_counts_only_visible_changes_below_the_threshold(self):
        before = np.full((4, 256, 4), 255, dtype=np.uint8)
        after = before.copy()
        after[:, 0, 0] -= np.array([0, 23, 24, 255], dtype=np.uint8)
        report = icons.Report()
        report.step(before.view(np.uint32).reshape(4, -1), after.view(np.uint32).reshape(4, -1),
                    "helmet", "lining_2", 2)
        self.assertEqual((report.unchanged, report.hidden, report.faint), (0, 1, 1))

    def test_membership_header_and_encoding(self):
        for name, raw, reason in [(self.first, None, "missing .*base_0.png"), ("other", b"", "extra .*other"),
                                  ("pack.mcmeta", b"{}", "pack.mcmeta"), (self.first, b"text", "invalid PNG")]:
            with self.subTest(reason), self.assertRaisesRegex(ValueError, reason):
                icons.read_overlay(self.archive(**{name: raw}))
        data = self.archive()
        with ZipFile(data, "a") as pack, self.assertWarnsRegex(UserWarning, "Duplicate name"):
            pack.writestr(self.first, self.files[self.first])
        with self.assertRaisesRegex(ValueError, "duplicate .*base_0.png"):
            icons.read_overlay(data)

    def test_dimensions_and_alpha(self):
        second = list(self.files)[1]
        for w, h, alpha in [(16, 32, 0), (32, 32, 0), (16, 16, 0), (16, 16, 255)]:
            data = BytesIO()
            Image.new("RGBA", (w, h), (0, 0, 0, alpha)).save(data, "PNG")
            reason = "square PNG" if (w, h) != (16, 16) else "empty or fully opaque"
            with self.subTest(w=w, h=h, alpha=alpha), self.assertRaisesRegex(ValueError, reason):
                icons.read_overlay(self.archive(**{second: data.getvalue()}))

    def test_grade_lost_only_under_wear(self):
        parts = icons.read_overlay(self.archive())["helmet"]
        parts["worn"] = np.where(parts["laminate_1"], np.uint32(0xffffffff), np.uint32(0))
        report = icons.audit({"helmet": parts}, {"copper": icons.core_tints()["copper"]})
        self.assertGreater(report.unchanged, 0)
        self.assertGreater(report.pairs, 0)
        self.assertIn("laminate_1", report.examples["hidden step"])

    def test_cross_core_ties_without_lost_steps(self):
        parts = icons.read_overlay(self.archive())["helmet"]
        core = icons.core_tints()["copper"]
        report = icons.audit({"helmet": parts}, {"copper": core, "other": core})
        self.assertEqual(report.pairs, report.states // 2)
        self.assertEqual(report.hidden, 0)

    def test_noncentral_sample_can_lose_the_entire_mark(self):
        parts = icons.read_overlay(self.archive())["helmet"]
        layers = {key: layer.repeat(2, 0).repeat(2, 1) for key, layer in parts.items()}
        # One worn pixel survives the (1,1) center probe and vanishes at all three other offsets.
        layers["worn"] = np.zeros((32, 32), dtype=np.uint32)
        layers["worn"][1, 1] = 0xffffffff
        report = icons.audit({"helmet": layers}, {"copper": icons.core_tints()["copper"]})
        self.assertEqual((report.pairs, report.unchanged), (0, 0))
        self.assertEqual(report.hidden, 3 * (report.states // 2))
        self.assertEqual(report.sampled_pairs, report.hidden)
        self.assertRegex(report.examples["hidden step"], r"worn .*x=0, y=0")


if __name__ == "__main__":
    unittest.main()
