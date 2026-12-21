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

    def test_actions_are_path_scoped_and_do_not_claim_coverage(self):
        action = progress.inherited_step
        self.assertEqual("Keep transparent placeholder", action("coppermine", "item/omni/saw_metal", "invisible placeholder"))
        self.assertEqual("Keep shipped 64x artwork", action("coppermine", "block/conduit_shaft", "native 64x mechanism"))
        self.assertEqual("Review inherited resource", action("coppermine", "block/conduit_shaft", "new mask"))
        for wind in ("entity/conduit/wind", "entity/conduit/wind_vertical"):
            self.assertEqual("Keep fixed-height wind masks", action("minecraft", wind, "entity"))
        self.assertEqual("Keep emissive body passes", action("minecraft", "entity/spider_eyes", "entity"))
        self.assertEqual("Keep moving effect masks", action("minecraft", "entity/breeze/breeze_wind", "entity"))
        self.assertEqual("Keep beam and portal passes", action("minecraft", "entity/guardian_beam", "entity"))
        self.assertEqual("Keep live map color mask", action("minecraft", "item/filled_map_markings", "item"))
        self.assertEqual("Trace model or effect layers",
                         action("minecraft", "entity/guardian", "entity"))
        self.assertEqual("Keep dye masks", action("minecraft", "entity/banner/flower", "entity"))
        self.assertEqual("Trace model or effect layers", action("minecraft", "entity/banner_base", "entity"))
        self.assertEqual("Review inherited resource", action("example", "entity/banner/flower", "entity"))
        self.assertEqual("Review map scale and orientation", action("create", "map/decorations/station", "map"))
        self.assertEqual("Keep map renderer inputs", action("ftbchunks", "circle_mask", "mask"))
        self.assertEqual("Keep unreferenced in locked game", action("ftbchunks", "waypoint_home", "icon"))
        self.assertEqual("Confirm active model or icon consumer", action("ftbteams", "future", "icon"))
        self.assertEqual("Keep connected barrier animation", action("ftbquests", "block/barrier_open_ctm", "block"))
        self.assertEqual("Keep neutral fallback icons", action("minecraft", "misc/unknown_pack", "misc"))
        self.assertEqual("Review full-screen effect or overlay", action("minecraft", "misc/spyglass_scope", "misc"))
        self.assertEqual("Keep steam particle seeds", action("create", "particle/steam_jet_2", "particle"))
        self.assertEqual("Review particle neighbors and alpha", action("create", "particle/steam_jet_3", "particle"))
        self.assertEqual("Keep waypoint tint masks", action("ftbchunks", "waypoint_default", "icon"))
        self.assertEqual("Keep quest theme tint masks", action("ftbquests", "gui/pin", "icon"))
        self.assertEqual("Check UI state, tint and visibility", action("other", "gui/pin", "icon"))

    def test_paths_identity_and_shared_pngs(self):
        keys = ["minecraft:block/dirt", "coppermine:block/dirt", "coppermine:entity/bench_golem"]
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
        keys = ["coppermine:block/tin", "minecraft:block/stone", "create:block/shaft", "coppermine:block/bad", "coppermine:item/wire"]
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
            z.writestr("assets/coppermine/textures/item/wire.png", self.image)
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

    def preview(self, size=64):
        styles = {"block/oak_planks": "dedicated painting", "block/birch_planks": "painted wood variant",
                  "entity/creeper": "fitted entity", "block/stone": "registered material",
                  "block/fire": "registered animation", "gui/slot": "workshop-widget", "font/ascii": "inherited"}
        names = ["minecraft:" + path for path in styles]
        prefix = "assets/minecraft/textures/"
        meta = b'{"animation":{}}'
        self.files[prefix + "block/fire.png.mcmeta"] = meta
        self.prepare(names, names[:-1], ["minecraft:block/fire"])
        archive = self.root / progress.PRIMARY.replace("64x", f"{size}x")
        painting = prefix + "block/oak_planks.png"
        if size > 64:
            with ZipFile(self.archive) as original, ZipFile(archive, "w") as high:
                for key in original.namelist():
                    data = png(Image.new("RGB", (size, size), "green")) if key == painting else original.read(key)
                    high.writestr(key, data)
        entries = {}
        for path, method in styles.items():
            record = entries[prefix + path + ".png"] = dict(method=method, source="a" * 64)
            if method == "inherited":
                record["reason"] = "font"
            else:
                record["output"] = {"64": self.output}
            if path == "block/birch_planks":
                record["parent"] = "minecraft:oak_planks"
            if path == "block/fire":
                record["metadata"] = digest(meta)
            if path == "entity/creeper":
                record["material"] = "e" * 64
        n = 1 if size > 64 else 6
        tier = dict(sha256=digest(archive.read_bytes()), at_target=n, fallback_64=6-n)
        painted = dict(sizes={painting: size}, at_target=1, fallback=0)
        receipt = dict(inventory=digest(self.csv.read_bytes()), counts=Counter(styles.values()), entries=entries,
                       tiers={str(size): tier}, painting_tiers={str(size): painted}, materials="e" * 64)
        (self.root / "layer-manifest.json").write_text(json.dumps(receipt))
        return archive, receipt

    def test_native_layout_counts_and_hashes(self):
        for size in (64, 256):
            archive, receipt = self.preview(size)
            entry = receipt["entries"]["assets/minecraft/textures/gui/slot.png"]
            entry.update(method="native station repair", native=[64, 64],
                         output={str(s): self.output for s in (16, 32, 64)})
            counts = receipt["counts"]
            counts["native station repair"] = counts.pop("workshop-widget")
            tier = receipt["tiers"][str(size)]
            tier["native"] = 1
            tier["at_target" if size == 64 else "fallback_64"] -= 1
            manifest = self.root / "layer-manifest.json"
            manifest.write_text(json.dumps(receipt))
            rows, _ = progress.checklist(self.csv, archive)
            slot = next(r for r in rows if r["Texture"] == "gui/slot")
            self.assertEqual(("native", "Check native renderer"), (slot["EffectiveTier"], slot["NextStep"]))
            entry["output"]["16"] = "bad"
            manifest.write_text(json.dumps(receipt))
            with self.assertRaisesRegex(ValueError, "Native material"):
                progress.checklist(self.csv, archive)
            entry["output"]["16"] = self.output
            entry["native"] = [64, 63]
            manifest.write_text(json.dumps(receipt))
            with self.assertRaisesRegex(ValueError, "Native material"):
                progress.checklist(self.csv, archive)

    def test_gallery_dimensions_are_per_block(self):
        archive, receipt = self.preview()
        name = "assets/minecraft/textures/painting/sea.png"
        record = receipt["entries"].pop("assets/minecraft/textures/gui/slot.png")
        receipt["entries"][name] = record
        receipt["counts"]["original wall art"] = receipt["counts"].pop("workshop-widget")
        record.update(method="original wall art", sheet="1" * 64, selection="2" * 64,
                      box=[0, 0, 640, 320], blocks=[2, 1], pixels=320)
        with ZipFile(archive) as pack:
            files = {k: pack.read(k) for k in pack.namelist() if not k.endswith("/gui/slot.png")}
        files[name] = png(Image.new("RGB", (128, 64), "navy"))
        with ZipFile(archive, "w") as pack:
            for k, data in files.items():
                pack.writestr(k, data)
        record["output"]["64"] = digest(files[name])
        receipt["tiers"]["64"]["sha256"] = digest(archive.read_bytes())
        with self.csv.open(newline="") as handle:
            rows = list(csv.reader(handle))
        row = next(r for r in rows if r[2] == "gui/slot")
        row[1:5] = ["painting", "painting/sea", "32", "16"]
        with self.csv.open("w", newline="") as handle:
            csv.writer(handle).writerows(rows)
        receipt["inventory"] = digest(self.csv.read_bytes())
        manifest = self.root / "layer-manifest.json"
        manifest.write_text(json.dumps(receipt))
        rows, _ = progress.checklist(self.csv, archive)
        scene = next(r for r in rows if r["Texture"] == "painting/sea")
        self.assertEqual((64, "Review in-world painting"), (scene["EffectiveTier"], scene["NextStep"]))
        for malformed in ([0, 0, 32000, 320], [0, 0, 640.0, 320], [True, 0, 641, 320], [0, 0, 640]):
            record["box"] = malformed
            manifest.write_text(json.dumps(receipt))
            with self.subTest(box=malformed), self.assertRaises(ValueError):
                progress.checklist(self.csv, archive)
        record["box"] = [0, 0, 640, 320]
        record["pixels"] = 640
        manifest.write_text(json.dumps(receipt))
        with self.assertRaisesRegex(ValueError, "gallery receipt"):
            progress.checklist(self.csv, archive)

    def test_verified_workshop_pairs(self):
        fixed = "assets/coppermine/textures/item/widget_fixed.png"
        mask = "assets/coppermine/textures/item/widget_metal.png"
        shared = dict(source="abc", output={"16": "abc"}, cell=0, sheet="ink",
                      material="silver", revision="123", request="456")
        entries = {fixed: dict(shared, pair=mask, method="restored workshop item"),
                   mask: dict(shared, pair=fixed, method="restored workshop tint")}
        for name in entries:
            progress.verify_workshop(name, entries)
        entries[mask]["cell"] = 1
        with self.assertRaisesRegex(ValueError, "tint pair"):
            progress.verify_workshop(fixed, entries)
        del entries[fixed]
        with self.assertRaisesRegex(ValueError, "tint pair"):
            progress.verify_workshop(mask, entries)

    def test_layers_keep_original_art_queue_and_64x_fallbacks(self):
        for size in (64, 256):
            archive, receipt = self.preview(size)
            rows, extras = progress.checklist(self.csv, archive)
            self.assertFalse(extras)
            self.assertEqual(receipt["counts"], Counter(r["Provenance"] for r in rows))
            layers = {r["Provenance"]: r for r in rows}
            self.assertEqual("", layers["dedicated painting"]["Batch"])
            self.assertEqual(6, sum(bool(row["Batch"]) for row in rows))
            self.assertEqual("minecraft:oak_planks", layers["painted wood variant"]["Parent"])
            self.assertEqual("font", layers["inherited"]["Reason"])
            self.assertEqual("Keep player, font or title assets", layers["inherited"]["NextStep"])
            self.assertEqual("Missing", layers["inherited"]["Status"])
            self.assertTrue(layers["inherited"]["Batch"])
            self.assertEqual(size, layers["dedicated painting"]["EffectiveTier"])
            self.assertEqual(64, layers["registered material"]["EffectiveTier"])
            self.assertEqual("", layers["inherited"]["EffectiveTier"])

    def test_stale_or_mixed_receipts_are_rejected(self):
        manifest = self.root / "layer-manifest.json"
        for key, value in (("inventory", "bad"), ("tiers.64.sha256", "bad"), ("tiers.64.at_target", 7),
                           ("counts.inherited", 2), ("source", "bad"), ("output.64", "bad"),
                           ("metadata", "bad"), ("parent", "other:oak_planks"), ("materials", "bad")):
            archive, receipt = self.preview()
            node = receipt
            if key.split(".")[0] in {"metadata", "output", "source", "parent"}:
                texture = "birch_planks" if key == "parent" else "fire"
                node = node["entries"][f"assets/minecraft/textures/block/{texture}.png"]
            *parts, field = key.split(".")
            for part in parts:
                node = node[part]
            node[field] = value
            manifest.write_text(json.dumps(receipt))
            with self.subTest(key=key), self.assertRaises(ValueError):
                progress.checklist(self.csv, archive)
        archive, _ = self.preview(256)
        self.archive.write_bytes(archive.read_bytes())
        with self.assertRaisesRegex(ValueError, "tier"):
            progress.checklist(self.csv, self.archive)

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
        self.prepare(["coppermine:block/../x"], [key])
        with self.assertRaisesRegex(ValueError, "Invalid block resource"):
            progress.checklist(self.csv, self.root)


if __name__ == "__main__":
    unittest.main()
