"""Full candidate paths including a provider double. No credentials, sockets or game."""
from contextlib import redirect_stderr
from io import StringIO
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import author_content as cli
from authoring_io import ROOT, load, fingerprint
from authoring_tasks import TASKS, task_for, validate_design
from underworks import provider
import village_astra_islands as islands

DISPATCH = ROOT / "scripts/fixtures/dispatch_hall.json"


def reply(text):
    return {"status": "completed", "model": provider.MODELS["terra"], "id": "fixture",
            "output": [{"type": "message", "content": [{"type": "output_text", "text": text}]}]}


class Contract(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.enterContext(patch.dict(os.environ, OPENAI_API_KEY="unusable-test-value", COPPERMINE_OFFLINE="1"))
        self.transport = self.enterContext(patch("urllib.request.build_opener", side_effect=AssertionError("network")))
        self.addCleanup(self.transport.assert_not_called)

    def invoke(self, mode, task, name, *options):
        out = self.tmp / name
        cli.main([mode, task, "--out", str(out), *map(str, options)])
        return out

    def rejected(self, *args):
        with redirect_stderr(StringIO()), self.assertRaises(SystemExit) as exc:
            self.invoke(*args)
        self.assertNotEqual(0, exc.exception.code)

    def simulated(self, response, *args):
        with patch.object(provider, "respond", return_value=response) as call, \
                patch.dict(os.environ, COPPERMINE_OFFLINE="0"):
            args[0]("provider", args[1], args[2], "--model", "terra", "--allow-paid")
            call.assert_called_once()
            self.assertTrue(call.call_args.kwargs["allow_paid"])

    def test_replay_agent_and_simulated_provider_agree(self):
        for task, artifact in (("room", "room.nbt"), ("pilot", "compiled/village-pilot.zip"),
                               ("islands", "astra_islands.json")):
            with self.subTest(task=task):
                packet = self.invoke("brief", task, task + ".json")
                brief = load(packet, 262144)
                for key in ("instructions", "constraints", "schema", "example", "validation"):
                    self.assertTrue(brief[key])
                path = self.tmp / "design.json"
                path.write_text(json.dumps(brief["example"]))
                replay = self.invoke("replay", task, task + "-replay")
                agent = self.invoke("agent", task, task + "-agent", "--author", "fixture",
                                    "--design", path, "--from-brief", packet)
                self.simulated(reply(path.read_text()), self.invoke, task, task + "-provider")
                for mode in ("agent", "provider", "replay"):
                    out = self.tmp / (task + "-" + mode)
                    self.assertEqual((out / artifact).read_bytes(), (replay / artifact).read_bytes())
                    info = load(out / "provenance.json")
                    self.assertEqual(info["method"], mode)
                    self.assertEqual(info["status"], "candidate")
                    self.assertEqual(info["admission"], "pending")
                    self.assertEqual(info["design_sha256"], load(agent / "provenance.json")["design_sha256"])
                    self.assertNotIn("unusable-test-value", str(info))
                    self.assertEqual("author" in info, mode == "agent")
                    self.assertEqual("model" in info, mode == "provider")

    def test_schemas_cover_studio_and_ordered_examples(self):
        for kind in TASKS:
            for index in ((1, 8) if kind in ("astra", "revision") else (None,)):
                with self.subTest(kind=kind, index=index):
                    task = task_for(kind, index)
                    validate_design(kind, task, task.example)
                    with self.assertRaises(ValueError):
                        validate_design(kind, task, dict(task.example, commands=["forbidden"]))

    def test_repair_in_new_folder_retains_failed_attempt(self):
        bad = load(DISPATCH)
        bad["links"].remove("A2-B2")
        source = self.tmp / "broken.json"
        source.write_text(json.dumps(bad))
        self.rejected("agent", "room", "first", "--author", "fixture", "--design", source)
        first = self.tmp / "first"
        self.assertFalse((first / "blueprint.json").exists())
        record = load(first / "provenance.json")
        self.assertEqual(record["status"], "rejected")
        self.assertIn("No open path", record["issues"])
        options = ["--revise", first]
        brief = self.invoke("brief", "room", "revision.json", *options)
        self.assertIn("No open path", load(brief)["revision"]["feedback"])
        second = self.invoke("agent", "room", "second", "--author", "Astra · Archivist / Codex / GPT-6",
                             "--design", DISPATCH, "--from-brief", brief, *options)
        self.assertEqual(load(first / "provenance.json"), record)
        self.assertTrue(load(second / "provenance.json")["revises"])
        self.assertTrue(load(second / "checks.json")["locked_before_win"])
        self.assertEqual(load(second / "blueprint.json"), load(DISPATCH))

        receipt = fingerprint(load(second / "provenance.json"))
        options = ["--saved", second, "--receipt-sha256", receipt]
        with patch.dict(provider.MODELS, clear=True):
            replay = self.invoke("replay", "room", "preserved", *options)
        self.assertEqual((second / "room.nbt").read_bytes(), (replay / "room.nbt").read_bytes())
        self.assertEqual("agent", load(replay / "provenance.json")["original_method"])
        saved_brief = second / "brief.json"
        original = saved_brief.read_bytes()
        self.assertEqual(load(replay / "brief.json"), load(saved_brief))
        saved_brief.write_text("{}")
        self.rejected("replay", "room", "changed-brief", *options)
        saved_brief.write_bytes(original)
        (second / "proposal.json").write_text("{}")
        self.rejected("replay", "room", "corrupt", *options)
        self.rejected("replay", "room", "unverified", "--saved", second)

    def test_blind_packet_hides_the_worked_design_and_previous_choices(self):
        path = self.invoke("brief", "astra", "blind.json", "--batch", 6, "--blind")
        brief = load(path)
        self.assertNotIn("example", brief)
        self.assertIn("example_sha256", brief)
        self.assertNotIn('"prior":', brief["instructions"])
        self.assertNotIn('"notes":', brief["instructions"])
        self.assertIn("cottage", brief["schema"]["properties"]["designs"]["required"])

    def test_missing_dependencies_block_transport(self):
        with patch.dict(os.environ, COPPERMINE_OFFLINE="0"), patch.object(provider, "respond") as call, \
                patch("village_landmarks.ROOT", self.tmp):
            for task in ("landmarks", "towns"):
                self.rejected("provider", task, task, "--model", "terra", "--allow-paid")
                self.assertFalse((self.tmp / task).exists())
            call.assert_not_called()

    def test_regeneration_comparison_preserves_json_types_and_rejects_duplicates(self):
        from verify_authoring import canonical_json
        self.assertNotEqual(canonical_json(b'{"bonus_rolls":0}'), canonical_json(b'{"bonus_rolls":false}'))
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            canonical_json(b'{"bonus_rolls":1,"bonus_rolls":0}')

    def test_blank_identity_and_incomplete_design(self):
        self.rejected("replay", "room", "empty", "--room", "")
        design = islands.replay()
        design["sky_ridge"]["name"] = "  "
        path = self.tmp / "blank.json"
        path.write_text(json.dumps(design))
        self.rejected("agent", "islands", "blank", "--author", "fixture", "--design", path)
        self.assertIn("sky_ridge.name", load(self.tmp / "blank/provenance.json")["issues"])

    def test_no_fallback_or_overwrite(self):
        self.rejected("agent", "room", "missing", "--author", "fixture", "--design", self.tmp / "absent")
        self.rejected("replay", "room", "missing")
        self.rejected("replay", "room", "mismatch", "--allow-paid")
        self.rejected("provider", "room", "blocked", "--model", "terra", "--allow-paid")
        with patch.dict(os.environ, COPPERMINE_OFFLINE="0"):
            with patch.dict(os.environ, OPENAI_API_KEY=""):
                self.rejected("provider", "room", "no-key", "--model", "terra", "--allow-paid")
                self.assertFalse((self.tmp / "no-key").exists())
            self.rejected("provider", "room", "absent", "--model", "terra")
            self.rejected("provider", "room", "abbreviated", "--model", "terra", "--allow")
            self.rejected("provider", "room", "unknown", "--model", "unknown", "--allow-paid")
            self.rejected("provider", "room", "wrong", "--model", "terra", "--allow-paid",
                          "--from-brief", DISPATCH)
        with self.assertRaises(ValueError):
            provider.respond("terra", "no", allow_paid=True)
        with patch.object(islands, "OUT", islands.OUT / "missing"):
            self.rejected("replay", "islands", "no-cache")
            with self.assertRaises(FileNotFoundError):
                islands.replay()

    def test_explicit_legacy_revision_cannot_become_a_new_paid_draft(self):
        import dungeon_studio
        brief, prior, out = (self.tmp / name for name in ("brief", "prior", "draft"))
        brief.write_text("Preserve the original approach.")
        with patch.dict(os.environ, COPPERMINE_OFFLINE="0"), patch.object(provider, "respond") as call:
            for invalid in ("null", "[]", "{}", ""):
                prior.write_text(invalid)
                with redirect_stderr(StringIO()), self.assertRaises(SystemExit) as exc:
                    dungeon_studio.main(["generate", "--model", "terra", "--allow-paid", "--brief", str(brief),
                                         "--revise", str(prior), "--out", str(out)])
                self.assertNotEqual(0, exc.exception.code)
                call.assert_not_called()
                self.assertFalse(out.exists())

    def test_invalid_data_and_ambiguous_responses_never_retry(self):
        for i, raw in enumerate(('{"slug":1,"slug":2}', '{"version":NaN}', '{}')):
            source = self.tmp / "malformed.json"
            source.write_text(raw)
            self.rejected("agent", "room", f"agent{i}", "--author", "fixture", "--design", source)
            self.simulated(reply(raw), self.rejected, "room", f"provider{i}")
            for name in (f"agent{i}", f"provider{i}"):
                self.assertEqual(load(self.tmp / name / "provenance.json")["status"], "rejected")
        mixed = reply("{}")
        mixed["output"][0]["content"].append({"type": "refusal"})
        for i, result in enumerate((None, [], mixed, {"status": "incomplete"}, dict(reply("{}"), model="other"),
                                     dict(reply("{}"), output=[]))):
            self.simulated(result, self.rejected, "room", f"uncertain{i}")
            self.assertEqual(load(self.tmp / f"uncertain{i}" / "provenance.json")["status"], "unconfirmed")


if __name__ == "__main__":
    unittest.main()
