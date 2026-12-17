"""Offline regression tests. No Minecraft installation, API key, or network required."""
from contextlib import redirect_stdout
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional block texture tools require Pillow") from None

import block_textures as bt
from art.mod_sources import catalog
from art.texture_sheets import Tile, png, prepare, split


def guide_response(params, guide, key):
    return guide or png(Image.new("RGB", (1024, 1024), "blue")), {"http_status": 200}


class TextureTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.assets, self.work, self.client = root / "assets/mycraft", root / "out", root / "client"
        self.models = self.assets / "models/block"
        self.sprites = self.assets / "textures/block"
        for path in (self.models, self.sprites, self.client / "mods", self.client / "resourcepacks"):
            path.mkdir(parents=True)
        self.model("plate", {"textures": {"all": "mycraft:block/plate", "particle": "#all"}})
        Image.new("RGB", (16, 16), "red").save(self.sprites / "plate.png")
        for mock in (patch.dict(os.environ, OPENAI_API_KEY="test-only"), patch.object(bt, "palette", return_value="")):
            mock.start()
            self.addCleanup(mock.stop)
        req = patch.object(bt, "request_image", side_effect=guide_response)
        self.request = req.start()
        self.addCleanup(req.stop)

    def model(self, name, data):
        (self.models / (name + ".json")).write_text(json.dumps(data))

    def run_tool(self, *args):
        buffer = io.StringIO()
        with redirect_stdout(buffer):
            bt.main([*args, "--assets", str(self.assets), "--out", str(self.work),
                     "--client", str(self.client)])
        return buffer.getvalue()

    def add_mod(self):
        with zipfile.ZipFile(self.client / "mods/factory.jar", "w") as jar:
            jar.writestr("assets/factory/models/block/pump.json",
                         json.dumps({"textures": {"plate": "factory:block/pump/plate"}}))
            jar.writestr("assets/factory/textures/block/pump/plate.png",
                         png(Image.new("RGB", (16, 16), "green")))
            jar.writestr("assets/factory/models/block/overlay.json",
                         json.dumps({"textures": {"all": "factory:block/virtual"}}))
        self.model("shared", {"textures": {"x": "factory:block/pump/plate"}})

    def test_free_default_incremental_build_and_no_key_rerun(self):
        self.assertIn("1 missing", self.run_tool())
        self.assertFalse(self.work.exists())
        self.run_tool("build")
        self.request.assert_not_called()
        self.run_tool("build", "--max-requests", "1", "--install")
        path = self.client / "resourcepacks" / bt.PACK
        snapshot = path.read_bytes()
        with patch.dict(os.environ, OPENAI_API_KEY=""):
            self.run_tool("build", "--max-requests", "1", "--install")
        self.request.assert_called_once()
        self.assertEqual(snapshot, path.read_bytes())
        with Image.open(self.sprites / "plate.png") as original:
            self.assertEqual(original.size, (16, 16))
        self.model("added", {"textures": {"side": "mycraft:block/power/side"}})
        self.run_tool("build", "--max-requests", "1")
        self.assertIsNone(self.request.call_args.args[1])
        with zipfile.ZipFile(self.work / bt.PACK) as pack:
            self.assertEqual(json.loads(pack.read("pack.mcmeta"))["pack"]["pack_format"], 34)
            self.assertEqual(set(pack.namelist()), {"pack.mcmeta", "assets/mycraft/textures/block/plate.png",
                                                    "assets/mycraft/textures/block/power/side.png"})
            self.assertIsNone(pack.testzip())

    def test_incremental_pack_keeps_full_collection_across_checkout_versions(self):
        self.run_tool("build", "--max-requests", "1")
        collection = self.work / "collection"
        badge = png(Image.new("RGB", (256, 256), "orange"))
        item = png(Image.new("RGBA", (64, 64), "gold"))
        newer = png(Image.new("RGB", (64, 128), "teal"))
        meta = b'{"animation":{"frametime":4}}'
        bt.save(collection / "pack.png", badge)
        bt.save(collection / "textures/item/bearing.png", item)
        bt.save(self.work / "textures/newer.png", newer)
        bt.save(self.work / "textures/newer.png.mcmeta", meta)
        bt.save(collection / "manifest.json", bt.encode({
            "icon": bt.digest(badge),
            "textures": {"item/bearing": {"output": bt.digest(item)},
                         "block/plate": {},
                         "block/newer": {"output": bt.digest(newer), "metadata": bt.digest(meta)}}}))
        self.run_tool("pack", "--install")
        installed = self.client / "resourcepacks" / bt.PACK
        with zipfile.ZipFile(installed) as pack:
            self.assertEqual(len(pack.namelist()), 6)
            self.assertEqual(pack.read("pack.png"), badge)
            self.assertEqual(pack.read("assets/mycraft/textures/item/bearing.png"), item)
            self.assertEqual(pack.read("assets/mycraft/textures/block/newer.png"), newer)
            self.assertEqual(pack.read("assets/mycraft/textures/block/newer.png.mcmeta"), meta)
            self.assertIn("assets/mycraft/textures/block/plate.png", pack.namelist())
        previous = installed.read_bytes()
        bt.save(collection / "pack.png", b"corrupt")
        with self.assertRaisesRegex(ValueError, "Collection asset changed"):
            self.run_tool("pack", "--install")
        self.assertEqual(installed.read_bytes(), previous)
        self.request.assert_called_once()

    def test_shared_budget_zip_namespacing_and_patch_replacement(self):
        self.add_mod()
        self.run_tool("build", "--namespace", "all", "--max-requests", "1")
        self.request.assert_called_once()
        self.run_tool("build", "--namespace", "all", "--max-requests", "1")
        with zipfile.ZipFile(self.work / bt.PACK) as pack:
            self.assertIn("assets/factory/textures/block/pump/plate.png", pack.namelist())
            self.assertIn("assets/mycraft/textures/block/plate.png", pack.namelist())
            self.assertNotIn("assets/factory/textures/block/virtual.png", pack.namelist())
        self.assertIn("mycraft:shared", (self.work / "index.html").read_text(encoding="utf-8"))
        with zipfile.ZipFile(self.client / "resourcepacks/style.zip", "w") as pack:
            pack.writestr("pack.mcmeta", "{}")
            pack.writestr("assets/factory/models/block/pump.json",
                          json.dumps({"textures": {"new": "factory:block/covered"}}))
            pack.writestr("assets/factory/textures/block/covered.png",
                          png(Image.new("RGB", (64, 64), "gold")))
        plan = self.run_tool("plan", "--namespace", "factory")
        self.assertIn("1 patched, 0 missing", plan)
        self.run_tool("pack")
        with zipfile.ZipFile(self.work / bt.PACK) as pack:
            # The replaced pump no longer needs the plate, but Copperline still does.
            self.assertIn("assets/factory/textures/block/pump/plate.png", pack.namelist())
            self.assertNotIn("assets/factory/textures/block/covered.png", pack.namelist())
        self.model("shared", {"textures": {"x": "factory:block/covered"}})
        self.run_tool("pack")
        with zipfile.ZipFile(self.work / bt.PACK) as pack:
            self.assertFalse(any(n.startswith("assets/factory") for n in pack.namelist()))
        self.run_tool("build", "--mode", "original", "--namespace", "factory", "--max-requests", "1")
        self.assertTrue((self.work / "original/mods/factory/textures/pump/plate.png").is_file())
        self.assertIn("house palette", self.request.call_args.args[0]["prompt"])

    def test_effective_parent_slots_multipart_direct_faces_and_path_guards(self):
        models = {"base": {"textures": {"x": "mycraft:block/a", "other": "minecraft:block/stone"},
                           "elements": [{"faces": {"up": {"texture": "mycraft:block/c"}}}]},
                  "lit": {"parent": "mycraft:block/base", "textures": {"x": "mycraft:block/b"}}}
        states = {"machine": {"multipart": [{"apply": [{"model": "mycraft:block/base"},
                                                       {"model": "mycraft:block/lit"}]}]}}
        by_model, blocks = catalog(models, states, "mycraft")
        self.assertEqual(by_model["lit"], {"b", "c"})
        self.assertEqual(blocks["machine"], {"a", "b", "c"})
        models["base"]["parent"] = "mycraft:block/lit"
        with self.assertRaises(ValueError):
            catalog(models, states, "mycraft")
        self.model("escape", {"textures": {"x": "mycraft:block/../../bad"}})
        with self.assertRaises(ValueError):
            self.run_tool("build", "--max-requests", "5")
        self.request.assert_not_called()

    def test_cross_mod_only_reference_uses_owning_namespace_once(self):
        self.add_mod()
        with zipfile.ZipFile(self.client / "mods/factory.jar", "a") as jar:
            jar.writestr("assets/factory/textures/block/foreign_only.png",
                         png(Image.new("RGB", (16, 16), "green")))
        for name in ("machine_a", "machine_b"):
            self.model(name, {"textures": {"trim": "factory:block/foreign_only"}})
        self.run_tool("build", "--namespace", "factory", "--texture", "foreign_only",
                      "--max-requests", "1")
        self.request.assert_called_once()
        with zipfile.ZipFile(self.work / bt.PACK) as pack:
            self.assertIn("assets/factory/textures/block/foreign_only.png", pack.namelist())
            self.assertNotIn("assets/mycraft/textures/block/foreign_only.png", pack.namelist())

    def test_alpha_order_and_animation_metadata_round_trip(self):
        strip = Image.new("RGBA", (16, 32), "red")
        strip.paste("blue", (0, 16, 16, 32))
        strip.putpixel((0, 0), (0, 0, 0, 0))
        strip.save(self.sprites / "plate.png")
        meta = b'{"animation":{"frames":[1,0,0],"frametime":3,"interpolate":true}}'
        (self.sprites / "plate.png.mcmeta").write_bytes(meta)
        self.run_tool("build", "--max-requests", "1")
        with zipfile.ZipFile(self.work / bt.PACK) as pack:
            entry = "assets/mycraft/textures/block/plate.png"
            self.assertEqual(pack.read(entry + ".mcmeta"), meta)
            image = Image.open(io.BytesIO(pack.read(entry)))
            self.assertEqual(image.size, (64, 128))
            self.assertEqual(image.getpixel((32, 32)), (255, 0, 0, 255))
            self.assertEqual(image.getpixel((32, 96)), (0, 0, 255, 255))
            self.assertEqual(image.getchannel("A").tobytes(), strip.getchannel("A").resize(
                image.size, Image.Resampling.NEAREST).tobytes())

    def test_interrupted_request_never_retries_without_reconciliation(self):
        self.request.side_effect = RuntimeError("interrupted")
        with self.assertRaises(RuntimeError):
            self.run_tool("build", "--max-requests", "1")
        with self.assertRaisesRegex(ValueError, "Unresolved"):
            self.run_tool("build", "--max-requests", "1")
        self.request.assert_called_once()
        job = next((self.work / "jobs").iterdir())
        (job / "raw.png").write_bytes((job / "guide.png").read_bytes())
        self.run_tool("build", "--max-requests", "0")
        self.assertTrue((self.work / "textures/plate.png").exists())
        self.assertFalse((self.work / "pending.json").exists())

    def test_bad_response_and_install_collision_are_preserved(self):
        self.request.side_effect = lambda *_: (png(Image.new("RGB", (32, 32))), {})
        with self.assertRaisesRegex(ValueError, "Unexpected image"):
            self.run_tool("build", "--max-requests", "1")
        self.assertFalse((self.work / "textures/plate.png").exists())
        self.assertTrue(next((self.work / "jobs").glob("*/raw.png")).exists())
        target = self.client / "resourcepacks" / bt.PACK
        target.write_bytes(b"private")
        (self.work / "textures").mkdir()
        Image.new("RGB", (64, 64), "red").save(self.work / "textures/plate.png")
        with self.assertRaisesRegex(ValueError, "Another copy"):
            self.run_tool("pack", "--install")
        self.assertEqual(target.read_bytes(), b"private")

    def test_grouped_sheets_do_not_bleed_between_cells(self):
        tiles = [Tile(str(i), Image.new("RGBA", (16, 16), (i * 35, 50, 15, 255)), None, "")
                 for i in range(6)]
        _, guide = prepare(tiles, "", "", "test", "medium")
        for tile, data in split(guide, tiles):
            self.assertEqual(Image.open(io.BytesIO(data)).getcolors(),
                             [(4096, tile.source.getpixel((0, 0)))])

    def test_item_sheets_keep_requested_cells_when_items_are_added(self):
        from art.collection import item_sheets
        root, jobs = self.assets / "textures", self.work / "collection/jobs"
        (root / "item").mkdir()

        def add(*names):
            for name in names:
                Image.new("RGBA", (16, 16), "red").save(root / "item" / (name + ".png"))

        def ticket(sheet, painted=True):
            folder = jobs / sheet.name
            folder.mkdir(parents=True)
            (folder / "request.json").write_text(json.dumps(dict(
                sources=sheet.sources, grid=[sheet.columns, sheet.rows],
                params=dict(prompt="Sheet guide\n" + sheet.direction))))
            if painted:
                (folder / "raw.png").write_bytes(b"")

        add(*(f"part_{i:02}" for i in range(20)))
        first = [s for s in item_sheets(root, jobs) if s.name.startswith("items_part_")]
        self.assertEqual([len(s.sources) for s in first], [12, 8])
        for sheet in first:
            ticket(sheet)
        add("part_05b")
        second = {s.name: s for s in item_sheets(root, jobs)}
        for sheet in first:
            self.assertEqual((second[sheet.name].sources, second[sheet.name].direction),
                             (sheet.sources, sheet.direction))
        new = second["items_part_05b"]
        self.assertEqual((new.sources, new.columns, new.rows), (["item/part_05b"], 1, 1))
        self.assertEqual(sorted(n for n in second if n.startswith("items_part_")),
                         sorted([s.name for s in first] + ["items_part_05b"]))
        ticket(new, painted=False)
        add("part_05c")
        third = {s.name: s for s in item_sheets(root, jobs)}
        self.assertEqual(third["items_part_05b"].sources, ["item/part_05b"])
        self.assertEqual(third["items_part_05b"].direction, new.direction)
        self.assertEqual(third["items_part_05c"].sources, ["item/part_05c"])


if __name__ == "__main__":
    unittest.main()
