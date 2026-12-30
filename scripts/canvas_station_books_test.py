"""Focused dry-run checks using the checked-in art and small disposable ZIPs."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image
import canvas_station_books as books
from art import canvas


class BookTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.spec = json.loads(books.BRIEF.read_text(encoding="utf-8"))

    def changed(self):
        path = self.root / "edited.json"
        path.write_text(json.dumps(self.spec), encoding="utf-8")
        return path

    def test_stock_first_and_zero_calls(self):
        with patch.object(canvas, "request", side_effect=AssertionError), \
             patch.object(canvas.Library, "paint", side_effect=AssertionError):
            self.assertNotIn("proposal", books.plan())
            plan = books.plan(preview="table")
            self.assertEqual(plan["requests"], 0)
            self.assertEqual(plan, books.plan(preview="table"))
            proposal = plan["proposal"]
            self.assertEqual(proposal["images"], [{"label": "table", "sha256": self.spec["plates"]["table"]["sha256"]}])
            self.spec["plates"]["table"]["brief"] += " Keep the tools on the left."
            edited = books.plan(self.changed(), "table")
            self.assertNotEqual(edited["proposal"]["job"], proposal["job"])
            self.assertEqual(edited["proposal"]["images"], proposal["images"])

    def test_refuse_source_drift_unknown_and_path_targets(self):
        with self.assertRaisesRegex(ValueError, "Select"):
            books.plan(preview="inventory")
        self.spec["plates"]["table"]["sha256"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "Unreviewed"):
            books.plan(self.changed())
        self.spec["plates"]["../table"] = self.spec["plates"].pop("table")
        with self.assertRaisesRegex(ValueError, "Invalid"):
            books.plan(self.changed())
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            json.loads('{"table":1,"table":2}', object_pairs_hook=books.unique)

    def archive(self, tier, extra=None, broken=False, label="QA", metadata=None):
        path = self.root / f"proof-{tier}.zip"
        with ZipFile(path, "w") as z:
            pack = {"pack": {"description": f"Copper & Canvas test {label} ({tier}x)"}}
            z.writestr("pack.mcmeta", json.dumps(pack | (metadata or {})))
            z.writestr("unrelated", b"keep")
            if extra:
                z.writestr(books.PREFIX + extra, b"override")
            if tier > 16:
                z.writestr(books.PREFIX + "station_theme.json", b'{"text":{"muted":"#493f32"}}')
                for name in books.SPRITES:
                    key = books.PREFIX + books.KIT + name + ".png"
                    zoom = tier // 16
                    w = 21 if broken and name == "button_disabled" else 20
                    z.writestr(key, canvas.png(Image.new("RGB", (w * zoom, 18 * zoom))))
                    if name != "rule":
                        kind = "tile" if name == "wash" else "nine_slice"
                        meta = {"type": kind, "width": 20, "height": 18, "border": 1}
                        z.writestr(key + ".mcmeta", json.dumps({"gui": {"scaling": meta}}))
        return path

    def test_kit_resolution_and_immutable_input(self):
        plates = books.plan()["plates"]
        for tier in (16, 32, 64):
            path = self.archive(tier)
            original = path.read_bytes()
            result = books.providers(path, tier, plates)
            self.assertEqual(result["kit"], "mod" if tier == 16 else "pack")
            self.assertEqual(path.read_bytes(), original)
            with self.assertRaisesRegex(ValueError, "Unexpected override"):
                books.providers(self.archive(tier, books.PLATES + "table.png"), tier, plates)
        with self.assertRaisesRegex(ValueError, "inherit"):
            books.providers(self.archive(16, books.KIT + "button.png.mcmeta"), 16, plates)
        with self.assertRaisesRegex(ValueError, "scale"):
            books.providers(self.archive(32, broken=True), 32, plates)
        with self.assertRaisesRegex(ValueError, "Expected"):
            books.providers(self.archive(16), 64, plates)

    def test_no_mixed_releases(self):
        packs = [self.archive(tier) for tier in (16, 32, 64)]
        plates = books.plan()["plates"]
        self.assertEqual(set(books.editions(packs, plates)), {16, 32, 64})
        self.archive(32, label="stale")
        with self.assertRaisesRegex(ValueError, "Mixed"):
            books.editions(packs, plates)

    def test_conditional_providers_need_review(self):
        for key in ("filter", "overlays"):
            with self.assertRaisesRegex(ValueError, "overlays and filters"):
                books.providers(self.archive(16, metadata={key: {}}), 16, books.plan()["plates"])
