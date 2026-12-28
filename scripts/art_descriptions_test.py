"""Offline tests for Copper & Canvas art descriptions (#506). Model responses are mocked; nothing is bought."""
import contextlib
import io
import json
from pathlib import Path
import shutil
import tempfile
import types
import unittest
from unittest import mock

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("art descriptions need Pillow") from None

from art import canvas
from art.descriptions import Art, sha
import art_descriptions
import copper_canvas

REAL = Path(copper_canvas.ART)


class FakeSources:
    """Two objects: a two-part door (with its item) and a plain block, plus a texture the block shares."""
    def __init__(self):
        solid = Image.new("RGBA", (16, 16), (150, 110, 70, 255))
        windowed = solid.copy()
        windowed.paste((0, 0, 0, 0), (4, 2, 12, 7))
        self.images = {"t:block/gate_top": windowed, "t:block/gate_bottom": solid, "t:item/gate": windowed,
                       "t:block/loam": Image.new("RGBA", (16, 16), (120, 90, 60, 255)),
                       "t:block/pebbles": Image.new("RGBA", (16, 16), (128, 128, 128, 255))}
        self.index = {f"assets/t/textures/{k.split(':')[1]}.png": None for k in self.images}

    def has(self, resource):
        return resource in self.images

    def image(self, resource):
        return self.images[resource].copy()

    def tinted(self):
        return set()

    def read(self, resource, suffix=""):
        return None

    def json(self, resource, folder):
        return {"block.t.gate": "Garden Gate"} if folder == "lang" else None

    def textures_of(self, block):
        return {"t:gate": {"t:block/gate_top", "t:block/gate_bottom", "t:item/gate"},
                "t:loam": {"t:block/loam", "t:block/pebbles"}}[block]


def answer(asset):
    if asset == "t:block/gate":
        faces = [{"texture": "t:block/gate_top", "part": "upper half", "direction": "Glazed upper panel."},
                 {"texture": "t:block/gate_bottom", "part": "lower half", "direction": "Two raised panels."},
                 {"texture": "t:item/gate", "part": "icon", "direction": "The whole gate, small."}]
        family, materials = "architecture.doors", ["honey_oak", "forged_iron"]
    else:
        faces = [{"texture": "t:block/loam", "part": "", "direction": "Loose loam."}]
        family, materials = "terrain.soil", ["soil"]
    return {"identity": f"A {asset.split('/')[-1]}.", "family": family, "materials": materials,
            "composition": "Even.", "palette": "Brown.", "details": "Crumbs.", "character": "Calm.",
            "extra_direction": [{"aspect": "Wood", "text": "Straight grain."}], "preserve": ["Window opening"],
            "avoid": ["Hardware"], "faces": faces, "uncertain": [], "new_material_suggestions": []}


class Caller:
    def __init__(self, fail=()):
        self.calls, self.fail = [], set(fail)

    def __call__(self, model, prompt, images, schema, key):
        asset = next(a for a in ("t:block/gate", "t:block/loam") if a in prompt)
        self.calls.append(asset)
        if asset in self.fail:
            raise RuntimeError("model unavailable")
        return answer(asset), {"input_tokens": 1000, "output_tokens": 500}


def args(**values):
    base = dict(target=None, plan=None, refresh=False, dry_run=False, max_calls=5, model=art_descriptions.MODEL,
                style="copper-canvas", overwrite_edits=False, material=None, family=None, out=None)
    base.update(values)
    return types.SimpleNamespace(**base)


class DescriptionsTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        art = self.root / "art"
        for part in ("styles", "materials", "families"):
            shutil.copytree(REAL / part, art / part)
        shutil.copy(REAL / "profiles.json", art / "profiles.json")
        self.art, self.sources = Art(art), FakeSources()
        self.library = canvas.Library(self.root / "library")
        (self.library.root / "references").mkdir(parents=True)
        Image.new("RGB", (60, 40), (200, 150, 90)).save(self.library.root / "references/clockwork-caretaker.png")

    def run_quiet(self, function, *a, **k):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            code = function(*a, **k)
        return code, out.getvalue()

    def generate(self, caller, **values):
        return self.run_quiet(art_descriptions.generate, args(**values), self.art, self.sources, self.library, caller)

    def atlas(self, size, elements, animation=None):
        assets = self.root / "res" / "assets" / "t"
        texture = assets / "textures/item/sheet.png"
        model = assets / "models/item/sheet.json"
        texture.parent.mkdir(parents=True, exist_ok=True)
        model.parent.mkdir(parents=True, exist_ok=True)
        Image.new("RGBA", size, (130, 70, 40, 255)).save(texture)
        if animation is not None:
            texture.with_suffix(".png.mcmeta").write_text(json.dumps({"animation": animation}), encoding="utf-8")
        model.write_text(json.dumps({"textures": {"a": "t:item/sheet"}, "elements": elements}), encoding="utf-8")
        return copper_canvas.Sources(client_jar=self.root / "none.jar", mod_cache=self.root / "none",
                                     coppermine=self.root / "res")

    def test_model_facts_use_independent_axes_for_tall_atlas_and_mirrored_uv(self):
        face = {"texture": "#a", "uv": [16, 15, 0, 14]}
        sources = self.atlas((16, 64), [{"faces": {"south": face}}])
        request = art_descriptions.gather("t:item/sheet", sources, self.art, self.library, copper_canvas.DEFAULT_STYLE)
        owned, = request["inputs"]["owned"]
        self.assertEqual(owned["model_regions"], [{"pixels": [0, 56, 16, 60], "drawn_on": "part south"}])
        self.assertIn("[0, 56, 16, 60]", request["prompt"])

    def test_model_facts_measure_one_frame_instead_of_the_whole_strip(self):
        face = {"texture": "#a", "uv": [4, 0, 16, 12]}
        sources = self.atlas((32, 64), [{"faces": {"east": face}}], animation={"width": 32, "height": 16})
        self.assertEqual(sources.regions("t:item/sheet"), [((8, 0, 32, 12), "part east")])

    def test_description_turns_survive_region_merges_without_changing_the_paint_guide(self):
        target = "t:item/sheet"
        face = {"texture": "#a", "uv": [0, 0, 8, 8]}
        elements = [
            {"name": "Hub1", "faces": {"up": face, "east": dict(face, rotation=90)}},
            {"name": "Hub2", "faces": {"up": dict(face, rotation=270, uv=[1, 0, 9, 8])}},
            {"name": "Nut", "faces": {"down": dict(face, rotation=180), "south": {"texture": "#a"}}},
        ]
        sources = self.atlas((16, 16), elements)
        # Populate the normal cache before building the request. Implicit UVs remain excluded.
        uses = sources.uses("t")[target]
        self.assertEqual(len(uses), 4)
        self.assertTrue(all(len(use) == 3 for use in uses))
        before = art_descriptions.gather(target, sources, self.art, self.library, copper_canvas.DEFAULT_STYLE)
        label = "Hub up (UV 0°/270°), east (UV 90°); Nut down (UV 180°)"
        self.assertEqual(before["inputs"]["owned"][0]["model_regions"],
                         [{"pixels": [0, 0, 9, 8], "drawn_on": label}])
        self.assertEqual(sources.regions(target), [((0, 0, 9, 8), "Hub up, east; Nut down")])
        self.assertEqual(sources.uses("t")[target], uses)
        elements[0]["faces"]["east"]["rotation"] = 180
        changed = self.atlas((16, 16), elements)
        after = art_descriptions.gather(target, changed, self.art, self.library, copper_canvas.DEFAULT_STYLE)
        self.assertNotEqual(before["inputs_sha256"], after["inputs_sha256"])
        self.assertEqual(sources.regions(target), changed.regions(target))

    def test_missing_records_are_written_once_and_reruns_make_no_calls(self):
        caller = Caller()
        self.generate(caller, target=["t:block/gate", "t:block/loam"])
        self.assertEqual(caller.calls, ["t:block/gate", "t:block/loam"])
        paths = [self.art.record_path(a) for a in ("t:block/gate", "t:block/loam")]
        before = [p.read_bytes() for p in paths]
        code, out = self.generate(caller, target=["t:block/gate", "t:block/loam"])
        self.assertEqual((code, len(caller.calls)), (0, 2))
        self.assertIn("0 missing record(s)", out)
        self.assertEqual([p.read_bytes() for p in paths], before)
        rows = (self.library.root / "ledger.jsonl").read_text(encoding="utf-8").splitlines()
        self.assertEqual(len(rows), 2)
        self.assertEqual(self.art.validate(self.sources), [])

    def test_an_incomplete_tool_copy_cannot_request_a_description(self):
        caller = Caller()
        with mock.patch.object(art_descriptions, "legacy_order", side_effect=FileNotFoundError):
            with self.assertRaises(FileNotFoundError):
                self.generate(caller, target=["t:block/loam"])
        self.assertEqual(caller.calls, [])

    def test_a_new_library_folder_is_made_before_any_paid_call(self):
        self.library = canvas.Library(self.root / "fresh" / "library")
        code, _ = self.generate(Caller(), target=["t:block/loam"])
        self.assertEqual(code, 0)
        self.assertTrue(self.art.record_path("t:block/loam").is_file())
        self.assertEqual(len((self.library.root / "ledger.jsonl").read_text(encoding="utf-8").splitlines()), 1)

    def test_door_halves_link_and_resolve_into_one_request(self):
        self.generate(Caller(), target=["t:block/gate"])
        record = self.art.record("t:block/gate")
        self.assertEqual(record["faces"]["t:block/gate_bottom"]["linked"], "t:block/gate_top")
        self.assertEqual(record["art_direction"]["wood"], "Straight grain.")
        entries = {e["target"]: e for e in self.art.entries("t:block/gate")}
        self.assertEqual(sorted(entries), ["t:block/gate_top", "t:item/gate"])
        self.assertEqual((entries["t:block/gate_top"]["kind"], entries["t:block/gate_top"]["bottom"]),
                         ("door", "t:block/gate_bottom"))
        self.assertEqual(entries["t:item/gate"]["kind"], "silhouette")
        layers = [layer for layer, _, _, _ in self.art.rules("t:block/gate", "t:block/gate_top")]
        self.assertEqual(layers, ["material", "material", "family", "object", "face", "face", "preserve", "avoid"])

    def test_selecting_either_door_half_is_one_paired_job(self):
        self.generate(Caller(), target=["t:block/gate"])
        plan = {"jobs": [{"object": "t:block/gate"}]}
        top, bottom = "t:block/gate_top", "t:block/gate_bottom"
        for selection in ([bottom], [top], [bottom, top]):
            with self.subTest(selection=selection):
                jobs = copper_canvas.selected(plan, selection, self.art)
                self.assertEqual([entry["target"] for entry in jobs], [top])
                self.assertEqual(copper_canvas.unit_resources(jobs), [top, bottom])
        self.assertEqual(copper_canvas.selected(plan, ["t:block/other"], self.art), [])
        self.assertEqual(len(copper_canvas.selected(plan, ["t:block/gate"], self.art)), 2)

    def test_preview_reports_the_missing_style_reference_and_fails(self):
        self.generate(Caller(), target=["t:block/loam"])
        request = args(target="t:block/loam")
        status, preview = self.run_quiet(art_descriptions.preview, request, self.art, self.sources, self.library)
        self.assertEqual(status, 0)
        self.assertIn("  prompt ", preview)
        empty = canvas.Library(self.root / "no_reference")
        status, preview = self.run_quiet(art_descriptions.preview, request, self.art, self.sources, empty)
        self.assertNotEqual(status, 0)
        self.assertIn("clockwork-caretaker.png", preview)
        self.assertNotIn("  prompt ", preview)
        self.assertNotIn("None", preview)

    def test_a_door_edge_texture_is_painted_as_a_guided_face(self):
        self.generate(Caller(), target=["t:block/gate"])
        path = self.art.record_path("t:block/gate")
        record = json.loads(path.read_text(encoding="utf-8"))
        record["faces"]["t:block/gate_side"] = {"part": "edge strip", "direction": "A narrow banded edge."}
        path.write_text(json.dumps(record), encoding="utf-8")
        entries = {e["target"]: e for e in self.art.entries("t:block/gate")}
        self.assertEqual(entries["t:block/gate_side"]["kind"], "guided")
        self.assertEqual(entries["t:block/gate_top"]["kind"], "door")

    def test_prompt_is_built_broad_to_specific_in_the_image_path(self):
        self.generate(Caller(), target=["t:block/gate"])
        words = copper_canvas.style("copper-canvas", self.art)
        entry = self.art.entries("t:block/gate")[0]
        job, _, _ = copper_canvas.build(entry, self.library, self.sources, words, self.art)
        prompt = job.prompt
        self.assertEqual([label for label, _ in job.images][1], "style reference references/clockwork-caretaker.png")
        order = [words["common"], words["kinds"]["door_guided"], "Image 2 is a Copper & Canvas illustration", "Honey oak:", "Doors:", "Subject: A gate.",
                 "This texture (upper half): Glazed upper panel.", "Its lower half (lower half): Two raised panels.",
                 "Keep exactly: Window opening.", "Avoid: Hardware."]
        positions = [prompt.index(text) for text in order]
        self.assertEqual(positions, sorted(positions))
        again, _, _ = copper_canvas.build(entry, self.library, self.sources, words, self.art)
        self.assertEqual(again.name(), job.name())
        (self.library.root / "references/clockwork-caretaker.png").unlink()
        with self.assertRaises(FileNotFoundError):
            copper_canvas.build(entry, self.library, self.sources, words, self.art)

    def test_a_face_marked_alone_leaves_the_subject_out(self):
        self.generate(Caller(), target=["t:block/gate"])
        words = copper_canvas.style("copper-canvas", self.art)
        entry = self.art.entries("t:block/gate")[0]
        before, _, _ = copper_canvas.build(entry, self.library, self.sources, words, self.art)
        path = self.art.record_path("t:block/gate")
        record = json.loads(path.read_text(encoding="utf-8"))
        record["faces"][entry["target"]]["alone"] = True
        path.write_text(json.dumps(record), encoding="utf-8")
        after, _, _ = copper_canvas.build(entry, self.library, self.sources, words, self.art)
        self.assertIn("Subject: A gate.", before.prompt)
        self.assertNotIn("Subject:", after.prompt)
        self.assertNotIn("Window opening", after.prompt)
        self.assertIn("Avoid: Hardware.", after.prompt)
        self.assertIn("This texture (upper half): Glazed upper panel.", after.prompt)
        self.assertNotEqual(before.name(), after.name())

    def test_hand_edits_change_the_prompt_and_survive_a_refresh(self):
        self.generate(Caller(), target=["t:block/loam"])
        path = self.art.record_path("t:block/loam")
        record = json.loads(path.read_text(encoding="utf-8"))
        record["identity"] = "Dark, crumbly garden loam."
        path.write_text(json.dumps(record, indent=2) + "\n", encoding="utf-8")
        edited = path.read_bytes()
        texts = [text for _, _, _, text in self.art.rules("t:block/loam", "t:block/loam")]
        self.assertIn("Subject: Dark, crumbly garden loam.", texts[2])
        _, out = self.generate(Caller(), target=["t:block/loam"], refresh=True)
        self.assertEqual(path.read_bytes(), edited)
        self.assertTrue(path.with_suffix(".proposed.json").is_file())
        self.assertIn("-  \"identity\": \"Dark, crumbly garden loam.\"", out)
        self.run_quiet(art_descriptions.accept, args(target="t:block/loam"), self.art)
        accepted = self.art.record("t:block/loam")
        self.assertEqual(accepted["identity"], "Dark, crumbly garden loam.")
        self.assertEqual(accepted["provenance"]["revision"], 2)
        self.assertFalse(path.with_suffix(".proposed.json").exists())

    def test_accept_keeps_deleted_generated_fields_until_explicit_overwrite(self):
        asset = "t:block/loam"
        self.generate(Caller(), target=[asset])
        path = self.art.record_path(asset)
        record = self.art.record(asset)
        del record["avoid"]
        path.write_text(art_descriptions.dump(record), encoding="utf-8")
        for overwrite in (False, False, True):
            self.generate(Caller(), target=[asset], refresh=True)
            self.run_quiet(art_descriptions.accept, args(target=asset, overwrite_edits=overwrite), self.art)
            self.assertEqual("avoid" in self.art.record(asset), overwrite)
        self.assertEqual(self.art.record(asset)["avoid"], ["Hardware"])

    def test_direction_order_changes_the_job_and_survives_a_refresh(self):
        asset = "t:block/loam"
        self.generate(Caller(), target=[asset])
        path = self.art.record_path(asset)
        record = self.art.record(asset)
        entry = self.art.entries(asset)[0]
        words = copper_canvas.style("copper-canvas", self.art)
        painted = dict(target=asset, object=asset, style="copper-canvas",
                       rules=copper_canvas.recorded_rules(entry, words, self.art))
        before, _, _ = copper_canvas.build(entry, self.library, self.sources, words, self.art)
        record["art_direction"] = dict(reversed(record["art_direction"].items()))
        path.write_text(art_descriptions.dump(record), encoding="utf-8")
        after, _, _ = copper_canvas.build(entry, self.library, self.sources, words, self.art)
        self.assertNotEqual(before.name(), after.name())
        self.assertEqual(self.art.stale(painted), ["descriptions/t/block/loam.json"])
        self.generate(Caller(), target=[asset], refresh=True)
        self.run_quiet(art_descriptions.accept, args(target=asset), self.art)
        accepted = self.art.record(asset)
        self.assertEqual(list(accepted["art_direction"]), list(record["art_direction"]))
        self.generate(Caller(), target=[asset], refresh=True)
        self.run_quiet(art_descriptions.accept, args(target=asset, overwrite_edits=True), self.art)
        self.assertEqual(self.art.stale(painted), [])

    def test_old_direction_hashes_still_detect_reordering_and_respect_alone(self):
        asset = "minecraft:block/dirt"
        path = self.art.record_path(asset)
        path.parent.mkdir(parents=True, exist_ok=True)
        # Freeze the original key order here so later artwork edits don't change this regression.
        fields = ("composition", "palette", "details", "character", "surface_rhythm", "accenting")
        record = dict(asset=asset, identity="Dirt.", materials=["soil"], family="terrain.soil",
                      faces={asset: {"direction": "Scattered pebbles."}},
                      art_direction={key: key.replace("_", " ") for key in fields})
        path.write_text(art_descriptions.dump(record), encoding="utf-8")
        legacy = sha({key: record[key] for key in ("identity", "art_direction", "materials", "family")})
        words = copper_canvas.style("copper-canvas", self.art)
        entry = self.art.entries(asset)[0]
        rules = copper_canvas.recorded_rules(entry, words, self.art)
        source = "descriptions/minecraft/block/dirt.json"
        self.assertIn(["object", source, legacy], rules)
        painted = dict(target=asset, object=asset, style="copper-canvas", rules=rules)
        self.assertEqual(self.art.stale(painted), [])
        record["art_direction"] = dict(reversed(record["art_direction"].items()))
        path.write_text(art_descriptions.dump(record), encoding="utf-8")
        self.assertEqual(self.art.stale(painted), [source])
        record["faces"][asset]["alone"] = True
        path.write_text(art_descriptions.dump(record), encoding="utf-8")
        painted["rules"] = copper_canvas.recorded_rules(entry, words, self.art)
        record["art_direction"] = dict(reversed(record["art_direction"].items()))
        path.write_text(art_descriptions.dump(record), encoding="utf-8")
        self.assertEqual(self.art.stale(painted), [])

    def test_checkout_newlines_do_not_invalidate_styles_or_hide_other_changes(self):
        target = "t:block/loam"
        self.generate(Caller(), target=[target])
        entry = self.art.entries(target)[0]
        path = self.art.layer_path("styles", "copper-canvas")
        relative = "styles/copper-canvas.json"
        lf = path.read_bytes().replace(b"\r\n", b"\n")
        crlf = lf.replace(b"\n", b"\r\n")
        self.assertNotEqual(lf, crlf)
        for original, checkout in ((lf, crlf), (crlf, lf)):
            path.write_bytes(original)
            words = copper_canvas.style("copper-canvas", self.art)
            rules = copper_canvas.recorded_rules(entry, words, self.art)
            self.assertIn(["style", relative, sha(original)], rules)
            record = dict(target=target, object=target, style="copper-canvas", rules=rules)
            path.write_bytes(checkout)
            self.assertEqual(self.art.stale(record), [])
            self.assertIn(["style", relative, sha(original)], rules)
            changed = json.loads(checkout)
            changed["text"] += " Extra detail."
            path.write_text(json.dumps(changed), encoding="utf-8")
            self.assertEqual(self.art.stale(record), [relative])
            path.write_bytes(checkout)
            profile = next(rule for rule in rules if rule[0] == "profile")
            profile[2] = "0" * 64
            self.assertEqual(self.art.stale(record), [profile[1]])

    def test_a_shared_rule_change_lists_and_flags_dependents_without_repainting(self):
        self.generate(Caller(), target=["t:block/gate", "t:block/loam"])
        words = copper_canvas.style("copper-canvas", self.art)
        entry = self.art.entries("t:block/loam")[0]
        self.library.save_master("t:block/loam", Image.new("RGB", (8, 8)), {
            "kind": "tile", "style": "copper-canvas", "object": "t:block/loam", "target": "t:block/loam",
            "rules": copper_canvas.recorded_rules(entry, words, self.art)})
        found = self.art.affected(material="soil", library=self.library)
        self.assertEqual(found, [("t:block/loam", "t:block/loam", "painted")])
        # A finish setting on the family reaches the plan entries but not the prompt, so nothing goes stale.
        family = self.art.layer_path("families", self.art.record("t:block/loam")["family"])
        settings = json.loads(family.read_text(encoding="utf-8"))
        family.write_text(json.dumps(dict(settings, calibrate=0.5)), encoding="utf-8")
        self.assertEqual(self.art.entries("t:block/loam")[0]["calibrate"], 0.5)
        self.assertEqual(self.art.affected(material="soil", library=self.library)[0][2], "painted")
        # The technical profile's words are tracked too: changing the tile profile flags the master.
        profiles_path = self.art.root / "profiles.json"
        saved = profiles_path.read_text(encoding="utf-8")
        profiles = json.loads(saved)
        profiles["kinds"]["tile"] += " Keep it calm."
        profiles_path.write_text(json.dumps(profiles), encoding="utf-8")
        self.assertEqual(self.art.affected(material="soil", library=self.library)[0][2], "stale")
        profiles_path.write_text(saved, encoding="utf-8")
        self.assertEqual(self.art.affected(material="soil", library=self.library)[0][2], "painted")
        soil = self.art.layer_path("materials", "soil")
        oak = self.art.layer_path("materials", "honey_oak").read_bytes()
        soil.write_text(json.dumps({"id": "soil", "text": "Darker soil."}), encoding="utf-8")
        self.assertEqual(self.art.affected(material="soil", library=self.library)[0][2], "stale")
        self.assertEqual(self.art.layer_path("materials", "honey_oak").read_bytes(), oak)
        code, out = self.run_quiet(art_descriptions.validate, args(), self.art, self.sources, self.library)
        self.assertIn("stale: t:block/loam: painted before a change to materials/soil.json", out)
        self.assertEqual(code, 0)

    def test_failures_are_isolated_and_an_unknown_outcome_needs_reconciliation(self):
        code, out = self.generate(Caller(fail={"t:block/gate"}), target=["t:block/gate", "t:block/loam"])
        self.assertEqual(code, 1)
        self.assertIn("failed t:block/gate", out)
        self.assertIn("2 request(s) attempted", out)
        self.assertIsNone(self.art.record("t:block/gate"))
        self.assertIsNotNone(self.art.record("t:block/loam"))
        caller = Caller()
        code, out = self.generate(caller, target=["t:block/gate", "t:block/loam"])
        self.assertEqual((code, caller.calls), (1, []))
        self.assertIn("Unfinished description", out)
        pending, = (self.library.root / "jobs/descriptions").glob("*.jsonl")
        self.assertEqual(json.loads(pending.read_text())["target"], "t:block/gate")
        pending.rename(pending.with_suffix(".reconciled"))  # simulated manual usage review
        self.generate(caller, target=["t:block/gate", "t:block/loam"])
        self.assertEqual(caller.calls, ["t:block/gate"])

    def test_a_second_worker_and_a_repeat_refresh_cannot_replace_a_proposal(self):
        target = ["t:block/loam"]
        self.generate(Caller(), target=target)
        proposal = self.art.record_path(target[0]).with_suffix(".proposed.json")
        other = Caller()

        def first(*params):
            code, out = self.generate(other, target=target, refresh=True)
            self.assertEqual((code, other.calls), (1, []))
            self.assertIn("Unfinished description", out)
            return Caller()(*params)

        self.assertEqual(self.generate(first, target=target, refresh=True)[0], 0)
        proposal.write_text("keep this draft")
        code, out = self.generate(other, target=target, refresh=True)
        self.assertEqual((code, other.calls), (1, []))
        self.assertIn("proposal already exists", out)
        self.assertEqual(proposal.read_text(), "keep this draft")

    def test_a_proposal_that_appears_during_the_request_survives(self):
        target = ["t:block/loam"]
        self.generate(Caller(), target=target)
        proposal = self.art.record_path(target[0]).with_suffix(".proposed.json")

        def race(*params):
            proposal.write_text("another draft")
            return Caller()(*params)

        self.assertEqual(self.generate(race, target=target, refresh=True)[0], 1)
        self.assertEqual(proposal.read_text(), "another draft")
        pending, = (self.library.root / "jobs/descriptions").glob("*.jsonl")
        self.assertEqual(json.loads(pending.read_text().splitlines()[1])["output"], answer(target[0]))

    def test_dry_run_counts_and_estimates_without_calls(self):
        caller = Caller()
        code, out = self.generate(caller, target=["t:block/gate", "t:block/loam"], dry_run=True)
        self.assertEqual((code, caller.calls), (0, []))
        self.assertIn("would make 2 text request(s)", out)

    def test_nonpositive_limits_make_no_call_and_default_submits_one_even_with_workers(self):
        caller = Caller()
        targets = ["t:block/gate", "t:block/loam"]
        for limit in (0, -1):
            code, _ = self.generate(caller, target=targets, max_calls=limit)
            self.assertEqual((code, caller.calls), (0, []))
            self.assertFalse((self.library.root / "ledger.jsonl").exists())
        with mock.patch.object(art_descriptions, "generate") as generate:
            art_descriptions.main(["generate", "--target", *targets, "--workers", "4"])
        parsed = generate.call_args.args[0]
        self.assertEqual(parsed.max_calls, 1)
        self.run_quiet(art_descriptions.generate, parsed, self.art, self.sources, self.library, caller)
        self.assertEqual(caller.calls, targets[:1])

    def test_paid_call_is_recorded_before_local_conversion_failure(self):
        with mock.patch.object(art_descriptions, "to_record", side_effect=ValueError("invalid record")):
            code, out = self.generate(Caller(), target=["t:block/loam"])
        self.assertEqual(code, 1)
        self.assertIn("1 request(s)", out)
        cost, count = self.library.spent()
        self.assertGreater(cost, 0)
        self.assertEqual(count, 1)
        self.assertIsNone(self.art.record("t:block/loam"))
        next_caller = Caller()
        self.assertEqual(self.generate(next_caller, target=["t:block/loam"])[0], 1)
        self.assertEqual(next_caller.calls, [])
        pending, = (self.library.root / "jobs/descriptions").glob("*.jsonl")
        self.assertEqual(json.loads(pending.read_text().splitlines()[1])["output"], answer("t:block/loam"))

    def test_http_error_omits_provider_body_and_malformed_answer_keeps_usage(self):
        http = mock.Mock()
        response = http.post.return_value
        response.status_code, response.text = 401, "private detail"
        with mock.patch.dict("sys.modules", requests=http):
            with self.assertRaises(RuntimeError) as error:
                art_descriptions.call("test", "", [], {}, "dummy")
            self.assertNotIn("private detail", str(error.exception))
            response.status_code = 200
            response.json.return_value = {"usage": {"output_tokens": 2}, "output": []}
            self.assertEqual(art_descriptions.call("test", "", [], {}, "dummy"), (None, {"output_tokens": 2}))

    def test_validation_reports_bad_references_and_double_owners(self):
        self.generate(Caller(), target=["t:block/gate", "t:block/loam"])
        path = self.art.record_path("t:block/loam")
        record = json.loads(path.read_text(encoding="utf-8"))
        record["materials"].append("unobtainium")
        record["faces"]["t:block/gate_top"] = {"direction": "Stolen."}
        path.write_text(json.dumps(record), encoding="utf-8")
        problems = "\n".join(self.art.validate(self.sources))
        self.assertIn("unknown material unobtainium", problems)
        self.assertIn("t:block/gate_top is owned by t:block/gate, t:block/loam", problems)


class CreaturePartsTest(unittest.TestCase):
    def test_a_creature_skin_must_describe_every_painted_part(self):
        import art_descriptions
        from art.descriptions import Art
        art = Art(copper_canvas.ART)
        owned = [{"texture": "minecraft:entity/villager/profession/cleric",
                  "model_boxes": [{"part": "hat", "box_uv_whd": [32, 0, 8, 10, 8]}, {"part": "robe", "box_uv_whd": [0, 38, 8, 20, 6]}]}]
        parts = art_descriptions.creature_parts(owned)
        self.assertEqual(parts, ["hat", "robe"])
        made = art_descriptions.schema(art, ["minecraft:entity/villager/profession/cleric"], parts)
        self.assertEqual(made["properties"]["creature_parts"]["required"], ["hat", "robe"])
        self.assertIn("creature_parts", made["required"])
        self.assertIsNone(art_descriptions.creature_parts([{"texture": "minecraft:block/stone"}]))


if __name__ == "__main__":
    unittest.main()
