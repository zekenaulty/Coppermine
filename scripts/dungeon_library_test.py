"""Offline trials of real room inputs in disposable catalogs. No client or provider."""
import contextlib
import gzip
from hashlib import sha256
import io
import os
from pathlib import Path
from shutil import copyfile
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import Mock, patch

import nbtlib

import dungeon_library as library
from dungeon_library import MANIFEST, MIGRATION, PLANS, REPO, STRUCTURES, load, write_json


class LibraryTests(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name) / "archive"
        self.batch = Path(tmp.name) / "drafts"
        # Freeze the original eight here. The live check separately verifies every
        # shipped addition, including any future admission of this test draft.
        self.entries = load(REPO / MANIFEST, 1_048_576)[:8]
        for folder in (MANIFEST.parent, PLANS, STRUCTURES):
            (self.root / folder).mkdir(parents=True)
        write_json(self.root / MANIFEST, self.entries)
        for entry in self.entries:
            for folder, suffix in ((PLANS, ".json"), (STRUCTURES, ".nbt")):
                path = folder / (entry["name"] + suffix)
                copyfile(REPO / path, self.root / path)
        self.first = self.entries[0]["name"]
        self.bellworks = load(REPO / "docs/dungeon-studio/last-shift-bellworks.json")
        self.enterContext(patch("urllib.request.build_opener", side_effect=AssertionError("Network access")))
        self.enterContext(patch.dict(os.environ, COPPERMINE_OFFLINE="1"))

    def draft(self, number, plan):
        path = self.batch / str(number) / "blueprint.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        write_json(path, plan)
        return path

    def snapshot(self):
        return {p: p.read_bytes() for p in self.root.rglob("*") if p.is_file()}

    def test_archive_proves_both_namespaces_without_git(self):
        before = self.snapshot()
        with patch("subprocess.run", side_effect=AssertionError("Unexpected subprocess")):
            self.assertEqual(self.entries, library.validate_library(self.root))
        self.assertEqual(before, self.snapshot())
        # Independent #383 control. Undo only the namespaced fields in memory.
        rows = load(MIGRATION)["rooms"]
        self.assertEqual(8, len(rows))
        for room in rows:
            name = room["name"]
            nbt = nbtlib.load(self.root / STRUCTURES / (name + ".nbt"))
            for state in nbt["palette"]:
                state["Name"] = nbtlib.String(state["Name"].replace("coppermine:", "mycraft:"))
            for cell in nbt["blocks"]:
                tag = cell.get("nbt", {})
                if "Schematic" in tag:
                    for field in ("id", "Schematic"):
                        tag[field] = nbtlib.String(tag[field].replace("coppermine:", "mycraft:"))
            buf = io.BytesIO()
            nbt.write(buf)
            self.assertEqual(room["sha256"], sha256(buf.getvalue()).hexdigest(), name)
            self.assertTrue(name.endswith("_" + room["sha256"][:8]), name)

    def test_archive_refuses_prefix_changes_even_with_matching_base(self):
        for changed in (self.entries[:-1], self.entries[::-1],
                        [dict(self.entries[0], sha256="0" * 64), *self.entries[1:]]):
            write_json(self.root / MANIFEST, changed)
            with self.assertRaisesRegex(ValueError, "original eight"):
                library.validate_library(self.root, changed)

    def test_corrupt_payload_and_blueprint_metadata(self):
        path = self.root / STRUCTURES / (self.first + ".nbt")
        raw = gzip.decompress(path.read_bytes())
        path.write_bytes(gzip.compress(raw + b"!", mtime=0))
        with self.assertRaisesRegex(ValueError, "Room and source blueprint"):
            library.validate_library(self.root)
        # If both the writer and its committed output drift in lockstep, comparison
        # to one another cannot detect it. The migration payload pin still must.
        template = Mock()
        template.encode.return_value = raw + b"!"
        with patch.object(library, "compile_room", return_value=(template, None, None)):
            with self.assertRaisesRegex(ValueError, "migrated payload"):
                library.validate_library(self.root)
        path.write_bytes(gzip.compress(raw, mtime=0))
        source = self.root / PLANS / (self.first + ".json")
        plan = load(source)
        for change in (dict(hook="Only the unencoded story changed."), dict(slug="other_room")):
            write_json(source, dict(plan, **change))
            with self.assertRaisesRegex(ValueError, "Published blueprint"):
                library.validate_library(self.root)

    def test_admission_keeps_prefix_for_partially_saved_cells_and_protects_later_releases(self):
        self.draft(1, self.bellworks)
        before = self.snapshot()
        with patch("subprocess.run", side_effect=AssertionError("Admission must stay offline")):
            first, = library.prepare(self.root, self.batch)
        self.assertEqual("last_shift_bellworks_fe45433b", first)
        for path, data in before.items():
            if path != self.root / MANIFEST:
                self.assertEqual(data, path.read_bytes())
        first_release = load(self.root / MANIFEST)
        self.assertEqual(self.entries, first_release[:-1])
        self.draft(2, dict(self.bellworks, title="Last Light", slug="last_light"))
        second, = library.prepare(self.root, self.batch, True, base=first_release)
        second_release = library.validate_library(self.root, first_release)
        self.assertEqual(first_release, second_release[:-1])
        self.assertEqual(second, second_release[-1]["name"])
        # A saved cell can continue choosing every original index in the same order.
        for changed in (first_release, self.entries + second_release[-2:][::-1]):
            write_json(self.root / MANIFEST, changed)
            with self.assertRaisesRegex(ValueError, "append-only"):
                library.validate_library(self.root, second_release)

    def test_base_ref_protects_unencoded_metadata_after_append(self):
        self.draft(1, self.bellworks)
        name, = library.prepare(self.root, self.batch)
        base = load(self.root / MANIFEST)
        source = self.root / PLANS / (name + ".json")
        write_json(source, dict(self.bellworks, hook="A changed story."))
        with patch.object(library, "base_json", side_effect=[base, self.bellworks]) as git:
            with self.assertRaisesRegex(ValueError, "Published blueprint changed since"):
                library.validate_library(self.root, "main")
            self.assertEqual(git.call_count, 2)

    def test_invalid_batch_and_failed_catalog_write_leave_no_changes(self):
        self.draft(1, self.bellworks)
        candidate = self.draft(2, dict(self.bellworks, slug="../escape"))
        before = self.snapshot()
        with self.assertRaises(ValueError):
            library.prepare(self.root, self.batch)
        self.assertEqual(before, self.snapshot())
        write_json(candidate, self.bellworks)
        with patch.object(library, "write_json", side_effect=OSError("no space")):
            with self.assertRaisesRegex(OSError, "no space"):
                library.prepare(self.root, self.batch)
        self.assertEqual(before, self.snapshot())

    def test_malformed_existing_catalog_blocks_admission_before_writes(self):
        self.draft(1, self.bellworks)
        write_json(self.root / MANIFEST, self.entries[1:])
        before = self.snapshot()
        with self.assertRaisesRegex(ValueError, "original eight"):
            library.prepare(self.root, self.batch)
        self.assertEqual(before, self.snapshot())

    def test_no_publish_command_and_no_implicit_spend(self):
        brief = REPO / "docs/dungeon-studio/brief.txt"
        args = ["generate", "--brief", str(brief), "--count", "1", "--out", str(self.batch)]
        with patch("subprocess.run") as external, patch.object(library, "generate") as provider, \
                patch.dict(os.environ, OPENAI_API_KEY="fixture"), contextlib.redirect_stderr(io.StringIO()):
            for offline, command in (("0", ["publish", str(self.batch)]), ("0", args + ["--publish"]),
                                     ("0", args), ("0", args + ["--allow"]), ("1", args + ["--allow-paid"])):
                os.environ["COPPERMINE_OFFLINE"] = offline
                with self.assertRaises(SystemExit) as stopped:
                    library.main(command)
                self.assertNotEqual(stopped.exception.code, 0)
            self.assertFalse(self.batch.exists())
            provider.assert_not_called()
            os.environ["COPPERMINE_OFFLINE"] = "0"
            provider.side_effect = RuntimeError("uncertain outcome")
            with self.assertRaises(SystemExit):
                library.main(args + ["--allow-paid"])
            provider.assert_called_once()
            self.assertTrue(provider.call_args.kwargs["allow_paid"])
            external.assert_not_called()

    def test_focused_trial_needs_each_room_witness_and_summary(self):
        def trial(*args, **kwargs):
            self.assertIn("--offline", args[0])
            self.assertEqual(args[0][args[0].index("-x") + 1], "downloadAssets")
            self.assertEqual("1", kwargs["env"]["COPPERMINE_OFFLINE"])
            kwargs["stdout"].write(result)

        witness = f"STUDIO_LIBRARY_PASS {self.first}\n"
        summary = "All 1 required tests passed :)\n"
        incomplete = [witness, summary, witness.rstrip() + "_other\n" + summary,
                      witness * 2 + summary, witness + summary * 2, witness + "All 24 required tests passed\n"]
        with patch.object(library, "validate_library", return_value=self.entries), \
                patch("subprocess.run", side_effect=trial) as external:
            for i, result in enumerate(incomplete):
                with self.assertRaises(ValueError):
                    library.test_native(self.root, [self.first], self.root / f"{i}.log")
            result = witness + summary
            library.test_native(self.root, [self.first], self.root / "passed.log")
            self.assertEqual(external.call_count, len(incomplete) + 1)


if __name__ == "__main__":
    unittest.main()
