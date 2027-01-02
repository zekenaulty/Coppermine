"""Native repair coverage and isolation. Fixtures need neither the art branch nor the game."""
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import patch

from PIL import Image

from art import approved_repairs as repairs, canvas


class RepairTest(unittest.TestCase):
    def setUp(self):
        scratch = TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.root = Path(scratch.name)
        self.library = canvas.Library(self.root)
        self.out = self.root / "out"
        self.out.mkdir()
        self.name = "test:item/fixture"
        self.plan = {}
        self.meta = None
        self.provider = repairs.encode(Image.new("RGBA", (4, 12), "white"))
        self.cells = {n: repairs.encode(Image.new("RGBA", (n // 4, 3 * n // 4), (n, 32, 40, 255)))
                      for n in repairs.SIZES}
        self.plan_file = self.root / "plan.json"
        change = patch.object(repairs, "PLAN", self.plan_file)
        change.start()
        self.addCleanup(change.stop)

    def entry(self, key):
        return key.split("/")[-1] + ".png"

    def read(self, key, suffix=""):
        return self.meta if suffix else self.provider

    def store(self, key, base=None):
        png, record = repairs.bundle(key, self.provider, self.meta, self.cells)
        path = self.root / repairs.DIRECTORY / (key.replace(":", "/") + ".png")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(png)
        raw = json.dumps(record).encode()
        path.with_suffix(".json").write_bytes(raw)
        self.plan[key] = dict(record=repairs.digest(raw), base={str(n): base for n in repairs.SIZES})
        self.plan_file.write_text(json.dumps(self.plan))
        return path

    def select(self, n=64):
        items = repairs.selected(self.library, self, n, [self.name])
        for key, (_, expected) in items.items():
            repairs.check_base(self.out, self, key, expected)
        return {k: pair[0] for k, pair in items.items()}

    def test_three_cells_no_scaling_and_no_unselected_output(self):
        self.assertEqual(self.select(), {})
        self.store(self.name)
        self.store("test:item/other")
        for n in repairs.SIZES:
            self.assertEqual(self.select(n), {self.name: self.cells[n]})
        self.assertEqual(self.select(128), {})

    def test_missing_or_tampered_other_cell_fails_before_filtering(self):
        self.store(self.name)
        other = self.store("test:item/other")
        other.write_bytes(b"damaged")
        with self.assertRaisesRegex(ValueError, "sheet"):
            self.select()
        other.unlink()
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            self.select()

    def test_do_not_hide_a_newer_base_or_provider(self):
        image = Image.new("RGBA", (16, 48), "green")
        self.store(self.name, repairs.fingerprint(image))
        path = self.out / self.entry(self.name)
        with self.assertRaisesRegex(ValueError, "underlying"):
            self.select()
        image.save(path)
        self.assertEqual(self.select()[self.name], self.cells[64])
        image.putpixel((3, 0), (5, 6, 7, 255))
        image.save(path)
        with self.assertRaisesRegex(ValueError, "underlying"):
            self.select()
        self.store(self.name, repairs.fingerprint(image))
        self.provider = self.cells[16]
        with self.assertRaisesRegex(ValueError, "Provider"):
            self.select()

    def test_supersession_retains_the_archive_and_other_provider_checks(self):
        path = self.store(self.name)
        other = "test:item/other"
        self.store(other)
        replacement = {self.entry(self.name): self.cells[16]}
        def selected():
            return repairs.selected(self.library, self, 16, None, replacements=replacement)
        self.assertEqual(set(selected()), {other})
        self.meta = b"changed"
        with self.assertRaisesRegex(ValueError, other):
            selected()
        self.meta = None
        path.write_bytes(b"stale")
        with self.assertRaisesRegex(ValueError, "sheet"):
            selected()

    def test_animated_strip_requires_the_original_schedule(self):
        self.meta = b'{"animation":{"frametime":1}}'
        self.store(self.name)
        with self.assertRaisesRegex(ValueError, "metadata"):
            self.select()
        path = self.out / (self.entry(self.name) + ".mcmeta")
        path.write_bytes(self.meta + b"\n")
        self.assertEqual(self.select()[self.name], self.cells[64])
        path.write_bytes(b'{"animation":{"frametime":2}}')
        with self.assertRaisesRegex(ValueError, "metadata"):
            self.select()

    def test_record_padding_and_hidden_color(self):
        png, record = repairs.bundle(self.name, self.provider, None, self.cells)
        sheet = repairs.decode(png, (24, 48))
        sheet.putpixel((23, 47), (7, 9, 12, 255))
        changed = repairs.encode(sheet)
        record["sha256"] = repairs.digest(changed)
        with self.assertRaisesRegex(ValueError, "padding"):
            repairs.read(self.name, self.provider, None, changed, record, 16)
        self.cells[16] = repairs.encode(Image.new("RGBA", (4, 4)))
        with self.assertRaisesRegex(ValueError, "RGBA image"):
            repairs.bundle(self.name, self.provider, None, self.cells)
        for alpha in (0, 127):
            self.cells[16] = repairs.encode(Image.new("RGBA", (4, 12), (0, 0, 0, alpha)))
            with self.assertRaisesRegex(ValueError, "binary alpha"):
                repairs.bundle(self.name, self.provider, None, self.cells)
        dirty = Image.new("RGBA", (4, 12), "white")
        dirty.putpixel((0, 0), (1, 1, 1, 0))
        self.cells[16] = repairs.encode(dirty)
        with self.assertRaisesRegex(ValueError, "Hidden"):
            repairs.bundle(self.name, self.provider, None, self.cells)

    def test_plan_matches_the_review(self):
        plan = json.loads(Path(__file__).resolve().parents[1].joinpath(
            "art-and-assets/copper-canvas/plans/native-repairs.json").read_text())
        self.assertEqual(len(plan), 97)
        for key, row in plan.items():
            self.assertRegex(key, r"^(minecraft|create|coppermine):(item|entity|block)/[a-z0-9_/]+$")
            self.assertRegex(row["record"], "^[a-f0-9]{64}$")
            self.assertEqual(set(row["base"]), {"16", "32", "64"})
            for base in row["base"].values():
                if key == "coppermine:item/shotgun_double_barrel":
                    self.assertIsNone(base)
                else:
                    self.assertRegex(base, "^[a-f0-9]{64}$")

    def test_pack_new_fitting_in_isolation(self):
        import copper_canvas
        from zipfile import ZipFile

        self.name = "coppermine:item/shotgun_double_barrel"
        self.store(self.name)
        self.store("test:item/other")
        (self.root / "fixture.jar").touch()
        self.entry = copper_canvas.Sources.entry
        args = SimpleNamespace(only=[self.name], out=self.out / "fresh", no_font=True, no_variants=True,
                               name="fixture", size=32, zip=self.root / "out.zip")
        with patch.object(copper_canvas, "MOD_CACHE", self.root), \
                patch.object(copper_canvas.canvas, "Library", return_value=self.library), \
                patch.object(copper_canvas, "Sources", wraps=copper_canvas.Sources, return_value=self):
            self.assertEqual(copper_canvas.pack(args), 0)
            args.size, args.out = 128, self.out / "unsupported"
            with self.assertRaisesRegex(ValueError, "No texture"):
                copper_canvas.pack(args)
            self.assertFalse(args.out.exists())
        with ZipFile(args.zip) as packed:
            self.assertCountEqual(packed.namelist(), ["pack.mcmeta", self.entry(self.name)])
            self.assertEqual(packed.read(self.entry(self.name)), self.cells[32])
