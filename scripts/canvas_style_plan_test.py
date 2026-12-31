"""Exercise the real request builder, finisher and pack CLI without a provider call."""
import json
from pathlib import Path
import shutil
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image

import copper_canvas as cc
from art import canvas


class StylePlanTest(unittest.TestCase):
    def setUp(self):
        self.root = root = Path(self.enterContext(TemporaryDirectory()))
        self.enterContext(patch.object(canvas, "request", side_effect=AssertionError("unexpected request")))
        self.library = canvas.Library(root / "library")
        self.library.root.mkdir()
        self.reference = self.library.root / "swatch.png"
        Image.new("RGB", (4, 4), "green").save(self.reference)
        self.style = root / "styles" / "study.json"
        self.style.parent.mkdir()
        self.style.write_text(json.dumps(dict(id="study", text="Two colours.", reference="Study {n}.",
                                              reference_image=self.reference.name)))
        shutil.copy(cc.ART / "profiles.json", root)
        self.enterContext(patch.object(cc, "ART", root))
        self.enterContext(patch.object(cc, "MOD_CACHE", root))
        self.enterContext(patch.object(canvas, "Library", return_value=self.library))
        self.first, self.second = "test:block/first", "test:block/second"
        self.plan = root / "plan.json"
        self.brief = root / "descriptions/test/block/first.json"
        self.brief.parent.mkdir(parents=True)
        (root / "families").mkdir()
        (root / "families/test.json").write_text(json.dumps(dict(text="Flat surfaces.")))
        self.brief.write_text(json.dumps(dict(family="test", materials=[], identity="Square", art_direction={},
                                              faces={self.first: dict(direction="Two squares."),
                                                     "test:block/keep": dict(keep_original="Use the game")})))
        plan = dict(style="study", jobs=[dict(object=self.first),
                                         dict(kind="guided", target=self.second, brief="Two squares.")])
        self.plan.write_text(json.dumps(plan))
        with ZipFile(root / "fixture.jar", "w") as jar:
            for t in (self.first, self.second, "test:block/keep", "minecraft:mob_effect/regeneration"):
                jar.writestr(cc.Sources.entry(t), canvas.png(Image.new("RGB", (16, 16), "red")))

        class FixtureSources(cc.Sources):
            def __init__(self):
                super().__init__(root / "unused", root, root / "unused")

        self.enterContext(patch.object(cc, "Sources", FixtureSources))
        sources, art = FixtureSources(), cc.Art(root)
        words = cc.style("study", art)
        self.pin = words["style_source"][1]
        for name, group in cc.editable_units(plan, None, art, self.library, sources):
            job, finish = cc.prepare(name, group, self.library, sources, words, art)
            done = finish(canvas.png(Image.new("RGB", (64, 64), "lime")))
            cc.keep(done, job, self.plan.name, self.library, sources, words, art, "fixture")
        self.master = self.library.master_path(self.second)
        self.record = self.master.with_suffix(".json")
        self.out = root / "out"
        self.scope = ["--style-plan", str(self.plan)]

    def pack(self, *extra):
        return cc.main(["pack", str(self.out), "--size", "16", "--no-font", "--no-variants",
                        "--only", self.first, "test:block/keep", "minecraft:mob_effect/regeneration", *extra])

    def reject(self, reason, *extra):
        with self.assertRaisesRegex(ValueError, reason):
            self.pack(*self.scope, *extra)
        self.assertFalse(self.out.exists())

    def test_valid_scope_matches_ordinary_bytes_and_leaves_fallback_absent(self):
        self.assertEqual(self.pack(*self.scope, "--style-sha256", self.pin), 0)

        def files():
            return {p.relative_to(self.out).as_posix(): p.read_bytes() for p in self.out.rglob("*") if p.is_file()}

        strict = files()
        self.assertEqual(set(strict), {"pack.mcmeta", cc.Sources.entry(self.first)})
        with self.assertRaisesRegex(ValueError, "fresh"):
            self.pack(*self.scope)
        self.out = self.root / "ordinary"
        self.assertEqual(self.pack(), 0)
        self.assertEqual(strict, files())

    def test_foreign_stale_or_incomplete_even_outside_only(self):
        original = json.loads(self.record.read_text())
        for key, value in (("style", "old"), ("style", None), ("rules", []), ("job", None),
                           ("origin", None), ("prompt_sha256", "old"), ("repairs", [{"job": "old"}])):
            with self.subTest(key=key):
                self.record.write_text(json.dumps({**original, key: value}))
                self.reject("style")
        self.record.unlink()
        self.reject("Missing style lineage")
        self.record.write_text(json.dumps(original))
        self.master.write_bytes(b"changed")
        self.reject("Stale")

    def test_same_id_reference_or_style_bytes_changed(self):
        self.reject("SHA-256", "--style-sha256", "0" * 64)
        with self.assertRaisesRegex(ValueError, "requires"):
            self.pack("--style-sha256", self.pin)
        original = self.style.read_bytes()
        self.style.write_bytes(original + b" ")
        self.reject("Stale")
        self.style.write_bytes(original)
        Image.new("RGB", (4, 4), "blue").save(self.reference)
        self.reject("Stale", "--style-sha256", self.pin)

    def test_no_unclassified_inputs_or_implicit_inheritance(self):
        mapping = self.library.root / "derived.json"
        mapping.write_text(json.dumps({"test:block/other": self.first}))
        self.reject("mapping")
        mapping.unlink()
        orphan = self.master.with_name("orphan.png")
        orphan.write_bytes(self.master.read_bytes())
        self.reject("Unclassified")
        orphan.unlink()
        plan = json.loads(self.plan.read_text())
        plan["jobs"].pop()
        self.plan.write_text(json.dumps(plan))
        self.reject("Unclassified")

    def test_changed_brief_and_unresolved_object(self):
        contents = self.brief.read_text()
        self.brief.write_text(contents.replace("Two squares.", "Two triangles."))
        self.reject("Stale")
        self.brief.unlink()
        self.reject("Unresolved style plan object")

    def test_ordinary_pack_still_accepts_legacy_input(self):
        first = self.library.master_path(self.first).with_suffix(".json")
        first.write_text(json.dumps(dict(resource=self.first, kind="guided", wrap=False)))
        self.reject("style")
        self.assertEqual(self.pack(), 0)
        self.assertTrue((self.out / cc.Sources.entry(self.first)).is_file())

    def test_no_implicit_style_or_unverified_reference_exception(self):
        plan = json.loads(self.plan.read_text())
        del plan["style"]
        self.plan.write_text(json.dumps(plan))
        self.reject("explicit")
        plan["style"] = "study"
        plan["jobs"][1]["reference"] = False
        self.plan.write_text(json.dumps(plan))
        self.reject("Missing style reference")

    def test_alternate_style_cannot_import_unplanned_reviewed_poison(self):
        name = "minecraft:mob_effect/poison"
        path = self.library.master_path(name).with_suffix(".json")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(cc.approved_icons.record(name)))
        self.reject("Unclassified")
