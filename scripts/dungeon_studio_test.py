"""Run offline with py -3.13 scripts/dungeon_studio_test.py. No provider or game required."""
import copy
import gzip
import io
import json
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import Mock, patch

try:
    import nbtlib
    import dungeon_studio as studio
    from underworks import contract, proof, provider
except ModuleNotFoundError as missing:
    if missing.name not in ("jsonschema", "PIL", "nbtlib"):
        raise
    raise unittest.SkipTest("Install scripts/underworks/requirements.txt to test the dungeon studio") from missing


EXAMPLE = Path(__file__).resolve().parents[1] / "docs/dungeon-studio/last-shift-bellworks.json"


def response(plan):
    return dict(status="completed", model=provider.MODELS["terra"], output=[
        dict(type="message", content=[dict(type="output_text", text=json.dumps(plan))])])


class Studio(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name) / "room"
        self.plan = json.loads(EXAMPLE.read_text(encoding="utf-8"))

    def test_example_uses_real_floor_before_and_after_victory(self):
        t, r, proof_data = proof.compile_room(self.plan)
        self.assertEqual((41, 13, 31), t.size)
        self.assertEqual(4, proof_data["guard_posts"])
        self.assertEqual((31, 12), proof_data["routes"]["Seal"][-1])
        self.assertEqual(33, proof_data["exit_steps"])
        self.assertEqual(4, len(proof_data["routes"]))
        self.assertTrue(proof_data["locked_before_win"])
        self.assertEqual("sequence", r["nodes"][-1]["op"])
        for route in proof_data["routes"].values():
            for x, z in route:
                self.assertEqual("minecraft:air", t.blocks[x, 1, z][0]["Name"])

    def test_bad_graph_cast_and_untrusted_fields(self):
        for mutate in (
            lambda p: p.update(slug="../first"),
            lambda p: p.update(slug="bad\n"),
            lambda p: p.update(status="shipped"),
            lambda p: p.update(commands=["anything"]),
            lambda p: p["links"].remove("A2-B2"),
            lambda p: p["links"].append("B2-A2"),
            lambda p: p["links"].append("C2-D3"),
            lambda p: p["links"].append("D2-E2"),
            lambda p: p["puzzle"]["controls"][0].update(cell="A3"),
            lambda p: p["puzzle"]["controls"][0].update(label="Seal"),
            lambda p: p["waves"][0]["cast"][0].update(post="C1"),
            lambda p: p["waves"][0]["cast"][0].update(role="warden"),
            lambda p: p["waves"][1]["cast"][0].update(role="minecraft:unknown"),
            lambda p: p["waves"][0].update(warning=1),
        ):
            plan = copy.deepcopy(self.plan)
            mutate(plan)
            with self.assertRaises(ValueError):
                contract.validate(plan)

    def test_physical_corruption_despite_valid_graph(self):
        t, room, _ = proof.compile_room(self.plan)
        for x, y, z in [(8, 2, 15), (32, 2, 12), (28, 3, 15), (10, 2, 7), (32, 5, 15)]:
            original = t.blocks[x, y, z]
            t.at(x, y, z, "stone")
            with self.assertRaises(ValueError):
                proof.inspect(self.plan, t, room)
            t.blocks[x, y, z] = original
        # A side breach through the lookout makes the sealed treasury reachable.
        t.fill(36, 1, 20, 36, 2, 20, "air")
        with self.assertRaisesRegex(ValueError, "bypass"):
            proof.inspect(self.plan, t, room)

    def test_all_props_under_every_roof_and_alternate_rules(self):
        for i, feature in enumerate(["pool", "columns", "forge", "bell", "clear", "stacks"]):
            for j, roof in enumerate(["low", "vault", "lantern"]):
                self.plan["palette"] = ["ivory", "ember", "verdigris"][j]
                self.plan["puzzle"]["rule"] = ["all", "quiet_last", "sequence"][j]
                for b in self.plan["bays"]:
                    if b["cell"] in ("D2", "B3"):
                        b.update(feature=feature, roof=roof)
                _, r, _ = proof.compile_room(self.plan)
                if j == 1:
                    self.assertEqual(["not", "and"], [n["op"] for n in r["nodes"]])

    def test_offline_determinism_and_pack_isolation(self):
        folders = [self.folder, self.folder.with_name("other")]
        with patch("urllib.request.build_opener", side_effect=AssertionError("Offline build hit network")):
            for path in folders:
                studio.main(["build", str(EXAMPLE), "--out", str(path)])
        packs = [next(p.glob("*.zip")) for p in folders]
        self.assertEqual(packs[0].read_bytes(), packs[1].read_bytes())
        with zipfile.ZipFile(packs[0]) as archive:
            entry = "data/coppermine/structure/underworks_drafts/v1/" + packs[0].stem + ".nbt"
            self.assertEqual(["pack.mcmeta", entry], archive.namelist())
            payload = archive.read(entry)
        self.assertEqual((self.folder / "room.nbt").read_bytes(), payload)
        room = nbtlib.File.parse(io.BytesIO(gzip.decompress(payload)))
        self.assertEqual(0, len(room["entities"]))
        seals = [block["nbt"] for block in room["blocks"] if "Schematic" in block.get("nbt", {})]
        self.assertEqual(1, len(seals))
        self.assertEqual(json.loads((self.folder / "encounter.json").read_text()), json.loads(seals[0]["Schematic"]))

    def test_preview_treats_authored_text_as_data(self):
        self.plan["title"] = "</script><script>alert(1)</script>"
        page = studio.render(self.plan, *proof.compile_room(self.plan))
        self.assertNotIn(self.plan["title"], page)
        self.assertIn("Content-Security-Policy", page)

    def test_revision_exports_original_and_feedback_without_a_key(self):
        path = self.folder.with_suffix(".txt")
        note = self.folder.with_name("notes.txt")
        note.write_text("Try a quieter first wave.")
        studio.main(["prompt", "--brief", str(note), "--revise", str(EXAMPLE), "--out", str(path)])
        text = path.read_text()
        for part in ("Try a quieter first wave.", "Foreman Brack", "JSON Schema"):
            self.assertIn(part, text)

    def test_one_correction_provides_concrete_host_diagnostics(self):
        bad = copy.deepcopy(self.plan)
        bad["links"].remove("A2-B2")
        call = Mock(side_effect=[response(bad), response(self.plan)])
        result, _ = provider.generate("A bellworks", "terra", 1, self.folder, proof.compile_room, call)
        self.assertEqual(result, self.plan)
        self.assertIn("No open path", call.call_args.args[1])
        self.assertEqual(call.call_count, 2)
        self.assertFalse(list(self.folder.glob("*.zip")))
        with self.assertRaises(FileExistsError):
            provider.generate("Another", "terra", 0, self.folder, proof.compile_room, call)
        self.assertEqual(call.call_count, 2)

    def test_uncertain_or_incomplete_outcome_is_never_retried(self):
        for i, failure in enumerate((RuntimeError("connection lost"), {"status":"incomplete"},
                                     {"status":"completed", "output":[]})):
            call = Mock(side_effect=[failure])
            with self.assertRaises(RuntimeError):
                provider.generate("A hall", "terra", 1, self.folder / str(i), proof.compile_room, call)
            self.assertEqual(call.call_count, 1)
        with self.assertRaises(ValueError):
            provider.generate("A hall", "terra", 2, self.folder, proof.compile_room, call)


if __name__ == "__main__":
    unittest.main()
