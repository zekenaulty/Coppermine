"""Offline fixtures for the #506 census. No external providers or artwork required."""
import csv
from hashlib import sha256
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
import zipfile

from PIL import Image
from art import brief_inventory as bi
from art import canvas, coverage
import copper_canvas as cc


class BriefInventoryTest(unittest.TestCase):
    def setUp(self):
        folder = TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.mod = self.root / "mod"
        self.lib = canvas.Library(self.root / "art")
        self.art = cc.Art(self.root / "briefs")
        self.empty = self.root / "empty"
        self.json(self.art.root / "coverage/keeps.json", {"keeps": []})

    @staticmethod
    def json(path, data):
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_text(json.dumps(data), encoding="utf-8")

    def texture(self, name, root=None):
        path = (root or self.mod) / cc.Sources.entry(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.new("RGBA", (16, 16), "orange").save(path)
        return path

    def scan(self, pack=None):
        game = coverage.Tree()
        game.add_folder(self.mod, namespaces=("coppermine",))
        sources = cc.Sources(self.empty, self.empty, self.mod)
        rows = list(bi.inventory(sources, game, pack or coverage.Tree(), self.art, self.lib))
        self.assertEqual([r["path"] for r in rows], sorted({r["path"] for r in rows}))
        return {r["resource"]: r for r in rows}

    def test_consumers_are_separate_from_owners_and_follow_parents(self):
        face, half = "coppermine:block/tall_top", "coppermine:block/tall_bottom"
        owner, other = "coppermine:block/tall", "coppermine:item/door"
        self.texture(face)
        self.texture(half)
        self.json(self.mod / cc.Sources.entry(owner, "models", ".json"), {"textures": {"side": face}})
        self.json(self.mod / cc.Sources.entry(other, "models", ".json"), {"parent": owner})
        self.json(self.art.record_path(owner), {"asset": owner, "faces": {face: {}, half: {"linked": face}}})
        self.json(self.art.record_path(other), {"asset": other, "faces": {}, "shared": [face]})
        rows = self.scan()
        self.assertEqual(rows[face]["model_references"], owner + " " + other)
        self.assertEqual(rows[face]["owners"], owner)
        self.assertEqual(rows[face]["shared_by"], other)
        self.assertEqual(rows[half]["linked"], face)
        self.assertEqual(rows[half]["supplied"], 0)
        self.assertEqual(rows[half]["resolution"], "brief")

    def test_family_membership_is_neither_ownership_nor_pack_presence(self):
        import station_sprites
        self.assertEqual(bi.STATION, station_sprites.SPRITES.keys())
        name = "coppermine:gui/sprites/station/frame"
        self.texture(name)
        self.texture("coppermine:gui/sprites/station/future")
        rows = self.scan()
        self.assertEqual(rows[name]["resolution"], "family")
        self.assertEqual(rows[name]["owners"], "")
        self.assertEqual(rows[name]["supplied"], 0)
        self.assertEqual(rows["coppermine:gui/sprites/station/future"]["resolution"], "gap")

    def test_pending_keep_is_inert(self):
        face = "coppermine:block/proposed"
        self.texture(face)
        self.json(self.art.record_path(face).with_suffix(".proposed.json"),
                  {"asset": face, "faces": {face: {"keep_original": "proposal"}}})
        self.assertEqual(self.scan()[face]["pack"], "missing")

    def test_shared_particle_and_bitmap_consumers(self):
        for kind in ("a", "b"):
            self.json(self.mod / f"assets/coppermine/particles/{kind}.json", {"textures": ["cloud", "cloud"]})
        self.texture("minecraft:particle/cloud")
        self.texture("coppermine:font/test")
        self.json(self.mod / "assets/coppermine/font/body.json",
                  {"providers": [{"type": "bitmap", "file": "coppermine:font/test.png"}]})
        rows = self.scan()
        self.assertEqual(rows["minecraft:particle/cloud"]["particle_references"], "coppermine:a coppermine:b")
        self.assertEqual(rows["coppermine:font/test"]["font_references"], "coppermine:font/body.json")

    def test_generated_trim_has_three_inputs_but_no_texture_file(self):
        cache = self.root / "cache"
        cache.mkdir()
        client = self.root / "client.jar"
        atlas = "assets/minecraft/atlases/blocks.json"
        for path, suffix in ((client, "iron"), (cache / "mod.jar", "blue")):
            rule = {"type": "minecraft:paletted_permutations", "textures": ["trim"],
                    "palette_key": "key", "permutations": {suffix: "dyes:" + suffix}}
            with zipfile.ZipFile(path, "x") as archive:
                archive.writestr(atlas, json.dumps({"sources": [rule]}))
            self.json(self.mod / f"assets/dyes/models/item/{suffix}.json",
                      {"textures": {"layer0": "shoe", "layer1": "trim_" + suffix}})
        self.texture("minecraft:shoe")
        sources = cc.Sources(client, cache, self.mod)
        self.assertEqual(sources.textures_of_model("dyes:item/iron"), {"minecraft:shoe"})
        direct, indirect = bi.model_users(sources, bi.atlas_sources(client, cache, self.mod))
        self.assertEqual(set(direct), {"minecraft:shoe"})
        self.assertEqual(indirect["minecraft:trim"], {"dyes:item/blue", "dyes:item/iron"})
        self.assertEqual(indirect["minecraft:key"], direct["minecraft:shoe"])
        self.assertEqual(indirect["dyes:blue"], {"dyes:item/blue"})
        self.assertEqual(indirect["dyes:iron"], {"dyes:item/iron"})

    def test_master_wins_over_recolor_but_not_derivation(self):
        older, newer, base = "coppermine:item/a", "coppermine:item/b", "coppermine:item/c"
        for name in (older, newer):
            path = self.lib.master_path(name)
            path.parent.mkdir(parents=True, exist_ok=True)
            Image.new("RGBA", (16, 16), "orange").save(path)
            self.json(path.with_suffix(".json"), {"resource": name})
            self.texture(name)
        self.json(self.lib.root / "recolored.json", {older: base})
        self.json(self.lib.root / "derived.json", {newer: base})
        rows = self.scan()
        self.assertEqual(rows[older]["inherits"], "")
        self.assertEqual(rows[newer]["inherits"], base)

    def test_composite_inputs(self):
        graft = next(iter(cc.GRAFTS))
        for name in (graft, cc.potion_fluid.POTION, cc.fire_family.SOUL_CAMPFIRE):
            self.texture(name)
        rows = self.scan()
        self.assertEqual(rows[graft]["inherits"].split(), list(cc.GRAFTS[graft]))
        self.assertEqual(rows[cc.potion_fluid.POTION]["inherits"], cc.potion_fluid.WATER)
        self.assertEqual(rows[cc.fire_family.SOUL_CAMPFIRE]["inherits"], cc.fire_family.CAMPFIRE)

    def test_original_animation_and_static_neighbor_have_distinct_routes(self):
        icon = "minecraft:gui/sprites/realm_status/"
        path = self.texture(icon + "expires_soon")
        self.json(path.with_suffix(".png.mcmeta"), {"animation": {"height": 8}})
        self.texture(icon + "open")
        rows = self.scan()
        self.assertEqual(rows[icon + "expires_soon"]["animated"], 1)
        self.assertEqual(rows[icon + "expires_soon"]["family"], "")
        self.assertEqual(rows[icon + "open"]["family"], "gui_sprites")

    def test_frame_records_and_mappings_remain_separate(self):
        base, state = "coppermine:block/reel", "coppermine:block/reel_on"
        self.texture(base)
        self.texture(state)
        for number in (0, 1):
            name = f"{base}@{number:02d}"
            path = self.lib.master_path(name)
            path.parent.mkdir(parents=True, exist_ok=True)
            Image.new("RGBA", (16, 16), "orange").save(path)
            self.json(path.with_suffix(".json"), {"resource": name, "sha256": bi.digest(path)})
        self.json(self.lib.root / "states.json", {state: base})
        rows = self.scan()
        self.assertEqual(rows[base]["frames"], 2)
        self.assertEqual(rows[state]["inherits"], base)
        self.assertEqual(rows[state]["frames"], 0)
        self.assertEqual(rows[state]["resolution"], "inherited")
        self.assertEqual(rows[state]["pack"], "missing")

    def test_only_active_overlay_supplies_a_mod_path(self):
        chosen = "other:item/chosen"
        inactive = "other:item/later"
        path = self.texture(chosen)
        self.texture(inactive)
        self.json(self.mod / "assets/coppermine/font/test.json", {"providers": []})
        source = self.root / "overlay.zip"
        with zipfile.ZipFile(source, "x") as archive:
            layers = [{"directory": "active", "formats": 34}, {"directory": "future", "formats": 42}]
            archive.writestr("pack.mcmeta", json.dumps({"overlays": {"entries": layers}}))
            archive.write(path, "active/" + cc.Sources.entry(chosen))
            archive.write(path, "future/" + cc.Sources.entry(inactive))
        pack = coverage.Tree()
        pack.add_pack(source)
        rows = self.scan(pack)
        self.assertEqual(rows[chosen]["scope"], "other")
        self.assertEqual(rows[chosen]["supplied"], 1)
        self.assertEqual(rows[chosen]["resolution"], "gap")
        self.assertEqual(rows[inactive]["supplied"], 0)
        self.assertEqual(rows["coppermine:font/test.json"]["resolution"], "font_definition")

    def test_bitmap_consumers_include_both_sets_of_providers(self):
        path = "assets/coppermine/font/body.json"
        pack = coverage.Tree()
        for folder, name in ((self.mod, "original"), (self.empty, "added")):
            self.json(folder / path, {"providers": [{"type": "bitmap", "file": f"coppermine:font/{name}.png"}]})
            self.texture(f"coppermine:font/{name}")
        pack.add_folder(self.empty)
        rows = self.scan(pack)
        for name in ("original", "added"):
            self.assertEqual(rows[f"coppermine:font/{name}"]["font_references"], "coppermine:font/body.json")

    def test_omitted_font_does_not_claim_custom_lettering(self):
        self.json(self.mod / cc.FONT_INCLUDE, {"providers": []})
        self.json(self.art.root / "coverage/keeps.json", {
            "keeps": [{"match": "^assets/minecraft/font/", "reason": "custom lettering"}]})
        game = coverage.Tree()
        game.add_folder(self.mod)
        sources = cc.Sources(self.empty, self.empty, self.mod)
        row, = bi.inventory(sources, game, coverage.Tree(), self.art, self.lib)
        self.assertEqual((row["pack"], row["supplied"]), ("kept", 0))
        self.assertIn("game definition retained", row["reason"])

    def test_ambiguity_and_catalogue_only_are_not_approvals(self):
        for owners, routes in ((["a", "b"], []), ([], ["kit", "pattern"])):
            self.assertEqual(bi.resolution(owners, routes, "", "", "custom", ""), "ambiguous")
        self.assertEqual(bi.resolution([], [], "", "", "fallback", "catalogued"), "gap")
        self.assertEqual(bi.resolution([], [], "", "", "fallback", "animated"), "fallback")
        self.assertEqual(bi.resolution([], [], "", "", "kept", "original painting"), "kept")

    def test_check_the_complete_provider_set(self):
        client = self.root / "client.jar"
        lock = self.root / "lock.json"
        cache = self.root / "cache"
        cache.mkdir()
        client.write_bytes(b"client")
        (cache / "mod.jar").write_bytes(b"mod")
        self.json(lock, {"mods": [{"filename": "mod.jar", "sha256": sha256(b"mod").hexdigest()}]})
        (self.lib.root / "masters").mkdir(parents=True)
        for key in ("derived", "recolored", "states"):
            self.json(self.lib.root / f"{key}.json", {})
        with patch.object(bi, "CLIENT_SHA256", bi.digest(client)):
            bi.check_inputs(client, cache, lock, self.lib)
            (cache / "mod.jar").write_bytes(b"changed")
            with self.assertRaisesRegex(ValueError, "Mod cache"):
                bi.check_inputs(client, cache, lock, self.lib)
            (cache / "mod.jar").write_bytes(b"mod")
            (cache / "extra.jar").write_bytes(b"extra")
            with self.assertRaisesRegex(ValueError, "Mod cache"):
                bi.check_inputs(client, cache, lock, self.lib)

    def test_report_never_overwrites_an_existing_file(self):
        path = self.root / "report.csv"
        rows = [{"path": "test", "owners": "a,b"}]
        bi.write(path, rows)
        first = path.read_bytes()
        with self.assertRaises(FileExistsError):
            bi.write(path, [{"path": "other"}])
        self.assertEqual(path.read_bytes(), first)
        self.assertEqual(list(csv.DictReader(first.decode().splitlines())), rows)
