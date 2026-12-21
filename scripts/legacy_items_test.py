"""Offline Workshop replay checks. Set COPPERLINE_WORKSHOP_LIBRARY for the private replay."""
from io import BytesIO
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    from PIL import Image
    from art import legacy_items as legacy
    from art.texture_sheets import digest, png
    from art.bake_collection import bake
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Workshop replay requires Pillow and NumPy") from None


class LegacyItemsTests(unittest.TestCase):
    def test_git_replay_reads_pre_rename_module_and_exports_to_current_namespace(self):
        old = "demo/src/main/resources/assets/mycraft/textures/item"
        archive = BytesIO()
        with ZipFile(archive, "w") as pack:
            pack.writestr(old + "/part.png", b"original")
        with patch.object(legacy.subprocess, "run") as run:
            run.return_value.returncode = 0
            run.return_value.stdout = archive.getvalue()
            with legacy._originals() as original:
                self.assertEqual(original.read(legacy.PRE_BAKE_TEXTURES + "item/part.png"), b"original")
            self.assertEqual(run.call_args.args[0][-3:], [legacy.REVISION, "--", old])
        self.assertEqual(legacy.PREFIX, "assets/coppermine/textures/")
        self.assertEqual(legacy.TEXTURES, "coppermine/src/main/resources/assets/coppermine/textures/")

    @staticmethod
    def fixture(color=(91, 65, 31, 255)):
        art = Image.new("RGBA", (64, 64))
        art.paste(color, (4, 8, 59, 63))
        art.putpixel((4, 8), color[:3] + (72,))
        local = png(art)
        native = png(legacy.render(art, 16))
        return dict(name="item/test", replay=art, historical=b"input", local=local, current=native,
                    published={"source": digest(native), "method": "registered materials"},
                    receipt={"source": digest(b"input"), "output": digest(local)}, tint=False)

    def test_retain_exact_native_and_antialiasing(self):
        inputs = self.fixture()
        result = legacy._restore(**inputs)
        self.assertEqual(result[16], inputs["current"])
        self.assertEqual(result[64], inputs["local"])
        self.assertEqual(result[32], png(legacy.render(inputs["replay"], 32)))
        self.assertEqual(legacy._image(result[64]).getpixel((4, 8))[3], 72)

    def test_fail_closed_on_drift_and_dedicated_art(self):
        for change in (dict(historical=b"changed"), dict(local=b"changed"),
                       dict(replay=Image.new("RGBA", (64, 64))), dict(current=b"changed")):
            with self.assertRaises(ValueError):
                legacy._restore(**(self.fixture() | change))
        inputs = self.fixture()
        inputs["published"]["method"] = "painting"
        with self.assertRaisesRegex(ValueError, "superseding"):
            legacy._restore(**inputs)
        inputs = self.fixture()
        inputs["current"] = png(Image.new("RGBA", (16, 16), "blue"))
        inputs["published"]["source"] = digest(inputs["current"])
        with self.assertRaisesRegex(ValueError, "shipped pixels"):
            legacy._restore(**inputs)

    def test_tint_neutrality_and_model_order(self):
        with self.assertRaisesRegex(ValueError, "Non-neutral"):
            legacy._restore(**(self.fixture() | {"tint": True}))
        legacy._restore(**(self.fixture((130, 130, 130, 255)) | {"tint": True}))
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            path = root / "item/omni/base_0_gui.json"
            path.parent.mkdir(parents=True)
            name = "item/omni/base_0_fixed"
            layers = {"layer0": "coppermine:" + name, "layer1": "coppermine:item/omni/base_0_metal"}
            path.write_text(json.dumps({"textures": layers}))
            self.assertEqual(legacy._pair(name, root), "item/omni/base_0_metal")
            layers["layer1"], layers["layer0"] = layers["layer0"], layers["layer1"]
            path.write_text(json.dumps({"textures": layers}))
            with self.assertRaisesRegex(ValueError, "assignment"):
                legacy._pair(name, root)

    @unittest.skipUnless(os.environ.get("COPPERLINE_WORKSHOP_LIBRARY"), "Private Workshop library not configured")
    def test_archived_jobs(self):
        library = Path(os.environ["COPPERLINE_WORKSHOP_LIBRARY"])
        workshop = legacy.ROOT / "art-and-assets/2026-12-19/Copperline-64x.zip"
        records = legacy.build(library, workshop)
        self.assertEqual(len(records), 184)
        ledger = "item/order_ledger.png"
        self.assertNotIn(legacy.PREFIX + ledger, records)
        old = legacy._image((library / "collection/textures" / ledger).read_bytes())
        native = legacy._image((legacy.ROOT / legacy.TEXTURES / ledger).read_bytes())
        self.assertNotEqual(bake(old, (16, 16)).tobytes(), native.tobytes())
        items, tints = 0, 0
        for entry, (outputs, metadata, record) in records.items():
            self.assertIsNone(metadata)
            self.assertFalse({"source", "output"} & record.keys())
            name = entry.removeprefix(legacy.PREFIX)
            current = (legacy.ROOT / legacy.TEXTURES / name).read_bytes()
            self.assertEqual(outputs[16], current)
            self.assertEqual(outputs[64], (library / "collection/textures" / name).read_bytes())
            self.assertEqual(bake(legacy._image(outputs[64]), (16, 16)).tobytes(),
                             legacy._image(current).tobytes())
            self.assertEqual(legacy._image(outputs[32]).size, (32, 32))
            if record["method"] == "restored workshop tint":
                tints += 1
                self.assertTrue(name.endswith("_metal.png"))
                self.assertIn("pair", record)
            else:
                self.assertEqual(record["method"], "restored workshop item")
                items += 1
            if "pair" in record:
                partner = records[record["pair"]][2]
                self.assertEqual(partner["pair"], entry)
                self.assertEqual((partner["sheet"], partner["cell"]), (record["sheet"], record["cell"]))
                self.assertNotEqual(partner["method"], record["method"])
        self.assertEqual((items, tints), (158, 26))


if __name__ == "__main__":
    unittest.main()
