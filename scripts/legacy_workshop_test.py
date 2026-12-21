"""Local restoration checks using synthetic legacy jobs and the published mask reference."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

from art import legacy_workshop as legacy
from art.texture_sheets import digest, png

WORKSHOP = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-64x.zip"
PREFIX = "assets/mycraft/textures/block/"


class LegacyTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.job = self.root / "collection/jobs/crusher"
        self.job.mkdir(parents=True)
        self.tiles = self.root / "textures"
        self.tiles.mkdir()
        guide = png(Image.new("RGB", (16, 16), "maroon"))
        sheet = png(Image.new("RGB", (64, 64), "tan"))
        ticket = json.dumps(dict(guide=digest(guide), sources=["block/crusher_flutes_east"], grid=[1, 1])).encode()
        (self.job / "request.json").write_bytes(ticket)
        (self.job / "guide.png").write_bytes(guide)
        (self.job / "raw.png").write_bytes(sheet)
        (self.job / "receipt.json").write_text(json.dumps(dict(sha256=digest(sheet))))
        records = {"block/project_table_copper": {"method": "existing block"},
                   "block/steel_block": {"method": "existing block"},
                   "block/conduit_window": {"method": "registered foundry materials"},
                   "item/order_ledger": {"method": "items_order_ledger"}}
        audit = {}
        with ZipFile(WORKSHOP) as dated, ZipFile(self.root / "Copperline-64x.zip", "w") as pack:
            for suffix in ("east", "west", "west_active"):
                name = "crusher_flutes_" + suffix
                key = PREFIX + name + ".png"
                animated = suffix == "west_active"
                size = (64, 512 if animated else 64)
                art = Image.new("RGB", size, "tan")
                if animated:
                    art.paste("navy", (0, 64, 64, 128))
                data = png(art)
                pack.writestr(key, data)
                (self.tiles / (name + ".png")).write_bytes(data)
                entry = dict(method="crusher", size=size, output=digest(data), source=digest(guide))
                if animated:
                    meta = dated.read(key + ".mcmeta").replace(b"\n", b"\r\n")
                    pack.writestr(key + ".mcmeta", meta)
                    (self.tiles / (name + ".png.mcmeta")).write_bytes(meta)
                    entry.update(method="crusher + source motion", metadata=digest(meta))
                (self.tiles / (name + ".json")).write_text(json.dumps(entry))
                records["block/" + name] = entry
                audit["block/" + name] = [digest(ticket), digest(sheet), digest(data), entry.get("metadata")]
        (self.root / "collection/manifest.json").write_text(json.dumps(dict(textures=records)))
        self.pin = digest(json.dumps(audit, sort_keys=True).encode())

    def restore(self):
        with patch.object(legacy, "APPROVED", self.pin):
            return legacy.build(self.root, WORKSHOP)

    def test_restore_once_with_exact_copy_and_motion_lineage(self):
        result = self.restore()
        self.assertEqual(3, len(result))
        for key, (outputs, metadata, record) in result.items():
            self.assertTrue(key.startswith("assets/coppermine/textures/block/"))
            self.assertEqual("coppermine:crusher_flutes_east", record["parent"])
            self.assertEqual(0, record["cell"])
            self.assertEqual({16, 32, 64}, set(outputs))
            source = self.tiles / Path(key).name
            self.assertEqual(source.read_bytes(), outputs[64])
            if key.endswith("_active.png"):
                self.assertEqual(source.with_suffix(".png.mcmeta").read_bytes(), metadata)
                self.assertEqual("restored workshop animation", record["method"])
            else:
                self.assertIsNone(metadata)
                self.assertEqual("restored workshop block", record["method"])

    def test_unapproved_selection_fails_closed(self):
        with self.assertRaisesRegex(ValueError, "audited selection"):
            legacy.build(self.root, WORKSHOP)

    def test_changed_art_guide_output_or_timing_is_rejected(self):
        for path in (self.job / "raw.png", self.job / "guide.png", self.tiles / "crusher_flutes_east.png",
                     self.tiles / "crusher_flutes_west_active.png.mcmeta"):
            original = path.read_bytes()
            with self.subTest(name=path.name), self.assertRaisesRegex(ValueError, "Changed"):
                path.write_bytes(original + b"!")
                self.restore()
            path.write_bytes(original)

    def test_mask_change_and_unmarked_strip_are_rejected(self):
        opaque = png(Image.new("RGB", (64, 64), "tan"))
        with self.assertRaisesRegex(ValueError, "mask"):
            legacy._outputs(png(Image.new("RGBA", (64, 64))), opaque, [64, 64], False)
        with self.assertRaisesRegex(ValueError, "layout"):
            legacy._outputs(opaque, opaque, [64, 64], True)


if __name__ == "__main__":
    unittest.main()
