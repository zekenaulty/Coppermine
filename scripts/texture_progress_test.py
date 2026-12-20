"""Fixture-only coverage checks. No game client or image generation."""
from collections import Counter
from contextlib import redirect_stdout
import csv
from io import StringIO
import json
from pathlib import Path
import tempfile
import unittest
import warnings
from zipfile import ZipFile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

from art.texture_sheets import digest, png
import texture_progress as progress


class ProgressTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.csv = self.root / "inventory.csv"
        self.archive = self.root / progress.PRIMARY
        self.image = png(Image.new("RGB", (64, 64), "blue"))
        self.output = digest(self.image)
        self.files = {"pack.mcmeta": b'{"pack":{"pack_format":34}}'}

    def prepare(self, names, packed, animated=()):
        with self.csv.open("w", newline="") as file:
            writer = csv.writer(file)
            writer.writerow(progress.HEADER)
            for key in names:
                ns, path = key.split(":")
                writer.writerow((ns, path.split("/")[0], path, 64, 64, key in animated, "Check UV layout",
                                 "fixture", self.output if key == "minecraft:block/dirt" else "a" * 64))
        with ZipFile(self.archive, "w") as archive:
            for name, value in self.files.items():
                archive.writestr(name, value)
            for key in packed:
                ns, path = key.split(":")
                archive.writestr(f"assets/{ns}/textures/{path}.png", self.image)

    def test_paths_identity_and_shared_pngs(self):
        keys = ["minecraft:block/dirt", "mycraft:block/dirt", "mycraft:entity/bench_golem"]
        self.prepare(keys, (keys[0], keys[2], "mod:block/dirt"), [keys[2]])
        rows, extras = progress.checklist(self.csv, self.archive)
        found = {r["Resource"]: r for r in rows}
        self.assertEqual(["mod:block/dirt"], extras)
        self.assertEqual(["Identical", "Missing", "Different"], [found[k]["Status"] for k in keys])
        self.assertEqual([2, 0, 2], [found[k]["PackCopies"] for k in keys])
        self.assertEqual(2, found[keys[1]]["SourceCopies"])
        self.assertEqual("Check UV layout", found[keys[2]]["Review"])
        self.assertEqual("Mismatch", found[keys[2]]["AnimationCheck"])
        self.assertTrue(all(r["Batch"] for r in rows))

    def test_output_bound_receipts_and_optional_workshop(self):
        keys = ["mycraft:block/tin", "minecraft:block/stone", "create:block/shaft", "mycraft:block/bad", "mycraft:item/wire"]
        self.prepare(keys, keys)
        for file, marker in (("textures/tin", {"painting": "block/tin"}),
                             ("mods/minecraft/textures/stone", {"sheet": "xyz"}),
                             ("mods/create/textures/shaft", {"job": "abc"}),
                             ("textures/bad", {"job": "old", "output": "b" * 64})):
            target = self.root / (file + ".json")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(json.dumps({"output": self.output, **marker}))
        manifest = {"textures": {"item/wire": {"output": self.output}}}
        (self.root / "collection").mkdir()
        (self.root / "collection/manifest.json").write_text(json.dumps(manifest))
        rows, _ = progress.checklist(self.csv, self.root)
        hints = {r["Resource"]: r["Provenance"] for r in rows}
        self.assertEqual(["Workshop painting", "Imported sheet", "Generated", "Unknown", "Inherited/other"],
                         [hints[key] for key in keys])
        self.assertFalse(any(row["Batch"] for row in rows))
        workshop = self.root / "external.zip"
        manifest["textures"]["item/wire"]["method"] = "painting"
        with ZipFile(workshop, "w") as z:
            z.writestr("copperline-overlay.json", json.dumps(dict(manifest, paintings=["item/wire"])))
            z.writestr("assets/mycraft/textures/item/wire.png", self.image)
        verified, _ = progress.checklist(self.csv, self.root, workshop)
        self.assertEqual(2, sum(r["Provenance"] == "Workshop painting" for r in verified))

    def test_order_bounded_batches_and_no_clobber(self):
        names = ["minecraft:block/oak_log", "minecraft:block/wheat_stage0", "minecraft:block/stone_bricks",
                 "minecraft:block/deepslate_iron_ore", "create:block/cogwheel", "minecraft:item/ore"]
        names.extend(f"minecraft:block/dirt_{i}" for i in range(8))
        self.prepare(names, ["other:block/ore"])
        rows, _ = progress.checklist(self.csv, self.root)
        self.assertEqual(6, max(Counter(r["Batch"] for r in rows).values()))
        self.assertEqual(["Terrain", "Timber", "Masonry", "Metals", "Agriculture", "Create", "Items"],
                         list(dict.fromkeys(r["Family"] for r in rows)))
        self.prepare(reversed(names), ["other:block/ore"])
        self.assertEqual(rows, progress.checklist(self.csv, self.root)[0])
        target = self.root / "queue.csv"
        args = ["--inventory", str(self.csv), "--original", str(self.root), "--out", str(target)]
        with redirect_stdout(StringIO()) as output:
            progress.main(args)
        self.assertIn("0/14 exact paths", output.getvalue())
        with self.assertRaises(FileExistsError):
            progress.main(args)

    def test_reject_duplicate_paths_and_traversal(self):
        key = "minecraft:block/dirt"
        self.prepare([key, key], [key])
        with self.assertRaisesRegex(ValueError, "Duplicate inventory"):
            progress.checklist(self.csv, self.root)
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            self.prepare([key], [key, key])
        with self.assertRaisesRegex(ValueError, "Duplicate ZIP"):
            progress.checklist(self.csv, self.root)
        self.prepare(["mycraft:block/../x"], [key])
        with self.assertRaisesRegex(ValueError, "Invalid block resource"):
            progress.checklist(self.csv, self.root)


if __name__ == "__main__":
    unittest.main()
