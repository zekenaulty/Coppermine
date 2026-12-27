"""Exercise the PR gate in shallow, local-only Git checkouts."""
import contextlib
import io
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
import unittest

import dungeon_library as library
from dungeon_library import MANIFEST, PLANS, REPO, STRUCTURES, load, write_json
from verify_authoring import ci_catalog_base


def git(root, *args):
    return subprocess.check_output(
        ["git", "-c", "user.name=Test", "-c", "user.email=test@example.invalid",
         "-c", "commit.gpgSign=false", *args],
        cwd=root, text=True, env=dict(os.environ, GIT_ALLOW_PROTOCOL="file", GIT_NO_LAZY_FETCH="1")
    ).strip()


class CatalogBaseTests(unittest.TestCase):
    def test_push_and_manual_runs_need_no_pr_or_git_history(self):
        for event in ("push", "workflow_dispatch"):
            self.assertIsNone(ci_catalog_base(None, {"GITHUB_EVENT_NAME": event}))

    def test_reject_unknown_or_incomplete_event(self):
        with self.assertRaises(ValueError):
            ci_catalog_base(None, {"GITHUB_EVENT_NAME": "other"})
        with self.assertRaisesRegex(ValueError, "malformed"):
            ci_catalog_base(None, {"GITHUB_EVENT_NAME": "pull_request", "GITHUB_REF": "refs/pull/3/merge",
                                   "GITHUB_SHA": "a" * 40, "PR_HEAD": "", "PR_BASE": "b" * 40})

    def test_shallow_merge_protects_room_published_after_event_base(self):
        with TemporaryDirectory() as folder:
            repo = Path(folder) / "original"
            repo.mkdir()
            git(repo, "init", "-q", "-b", "main")
            entries = load(REPO / MANIFEST, 1_048_576)[:8]
            for path in (MANIFEST.parent, PLANS, STRUCTURES):
                (repo / path).mkdir(parents=True)
            write_json(repo / MANIFEST, entries)
            for room in entries:
                for subdir, ext in ((PLANS, ".json"), (STRUCTURES, ".nbt")):
                    path = subdir / (room["name"] + ext)
                    shutil.copyfile(REPO / path, repo / path)
            git(repo, "add", "-f", "coppermine")
            git(repo, "commit", "-qm", "Frozen rooms")
            old = git(repo, "rev-parse", "HEAD")
            git(repo, "switch", "-qc", "branch")
            git(repo, "commit", "-qm", "Unrelated PR", "--allow-empty")
            head = git(repo, "rev-parse", "HEAD")
            git(repo, "switch", "-q", "main")

            # A real ninth room only in the newer target, absent from the PR event's base.
            blueprint = load(REPO / "docs/dungeon-studio/last-shift-bellworks.json")
            draft = Path(folder) / "batch" / "1"
            draft.mkdir(parents=True)
            write_json(draft / "blueprint.json", blueprint)
            name, = library.prepare(repo, draft.parent)
            git(repo, "add", "-f", "coppermine")
            git(repo, "commit", "-qm", "Publish Bellworks")
            target = git(repo, "rev-parse", "HEAD")
            git(repo, "merge", "-q", "--no-ff", "branch", "-m", "Test PR")
            merge = git(repo, "rev-parse", "HEAD")
            event = dict(GITHUB_EVENT_NAME="pull_request", GITHUB_REF="refs/pull/3/merge",
                         GITHUB_SHA=merge, PR_HEAD=head, PR_BASE=old)
            checkout = Path(folder) / "shallow"
            git(repo, "clone", "-q", "--no-local", "--depth=2", str(repo), str(checkout))
            self.assertEqual({merge, target, head}, set(git(checkout, "rev-list", "HEAD").split()))
            self.assertNotIn(old, git(checkout, "cat-file", "--batch-all-objects", "--batch-check=%(objectname)"))
            with contextlib.redirect_stdout(io.StringIO()) as log:
                base = ci_catalog_base(checkout, event)
                self.assertEqual(target, base)
                self.assertEqual(target, ci_catalog_base(checkout, dict(event, PR_BASE=target)))
            self.assertIn(old, log.getvalue())
            self.assertEqual(name, library.validate_library(checkout, base)[-1]["name"])
            write_json(checkout / PLANS / (name + ".json"), dict(blueprint, hook="A new story."))
            with self.assertRaisesRegex(ValueError, "Published blueprint changed"):
                library.validate_library(checkout, base)
            write_json(checkout / MANIFEST, entries)
            with self.assertRaisesRegex(ValueError, "append-only"):
                library.validate_library(checkout, base)

            for override in ({"GITHUB_SHA": head}, {"PR_HEAD": target}, {"GITHUB_REF": "refs/heads/main"}):
                with self.subTest(override=override), self.assertRaises(ValueError):
                    ci_catalog_base(checkout, dict(event, **override))
            shallow = Path(folder) / "missing"
            git(repo, "clone", "-q", "--no-local", "--depth=1", str(repo), str(shallow))
            with self.assertRaisesRegex(ValueError, "both parents"):
                ci_catalog_base(shallow, event)
            git(repo, "switch", "-q", "branch")
            with self.assertRaisesRegex(ValueError, "both parents"):
                ci_catalog_base(repo, dict(event, GITHUB_SHA=head))
