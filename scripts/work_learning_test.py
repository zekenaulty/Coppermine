"""Offline reconciliation tests using disposable stores and independent CLI processes."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import redirect_stderr, redirect_stdout
from dataclasses import replace
from datetime import datetime, timedelta, timezone
from io import StringIO
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

from scoped_guidance import Host, Match, Snapshot
import work_learning as wl


START = datetime(2026, 12, 1, tzinfo=timezone.utc)
DAY = timedelta(days=1)


def lesson(key, *, status="accepted", replaces=(), **changes):
    return dict({"schema_version": 1, "id": key, "scope": "demo", "kind": "practice",
                 "status": status, "title": f"Verify {key}", "trigger": "export checks",
                 "guidance": f"Check the {key} path before exporting.", "tags": ["export"],
                 "recheck": "Revisit when the exporter changes.", "supersedes": list(replaces),
                 "evidence": [{"kind": "offline_test", "reference": f"fixture-{key}"}],
                 "recorded_on": "2026-12-01"}, **changes)


class LearningTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        self.files = self.root / ".agents/learning/records"
        self.files.mkdir(parents=True)
        (self.files.parent / "scope.json").write_bytes(wl.encode({"schema_version": 1, "scope": "demo"}))
        self.store = wl.Store(self.root)

    def add(self, key, **kwargs):
        self.store.capture(wl.encode(lesson(key, **kwargs)))

    def reconcile(self, now=START, **kwargs):
        return self.store.run("reconcile", now=now, **kwargs)

    def cli(self, *args):
        cmd = [sys.executable, str(Path(wl.__file__).resolve()), "--repo", str(self.root), *args]
        return json.loads(subprocess.check_output(cmd, cwd=self.root, timeout=30))

    def test_two_cli_writers_and_a_fresh_process_publish_only_once(self):
        self.add("first")
        with ThreadPoolExecutor(max_workers=2) as pool:
            results = list(pool.map(self.cli, ["reconcile", "reconcile"]))
        self.assertCountEqual([r["result"] for r in results], ["published", "current"])
        first, second = results
        fresh = self.cli("reconcile")
        self.assertEqual(first["cursor"], second["cursor"])
        self.assertEqual(fresh["cursor"], first["cursor"])
        self.assertEqual((fresh["result"], fresh["revision"]), ("current", 1))

    def test_unchanged_pass_skips_records_even_after_cooldown(self):
        self.add("first")
        self.reconcile()
        before = self.store.path.read_bytes()
        original = Path.open

        def guard(path, *args, **kwargs):
            self.assertNotEqual(path.parent, self.files, "reopened the ledger")
            return original(path, *args, **kwargs)

        with patch.object(Path, "open", guard):
            for action in ("status", "reconcile"):
                result = wl.Store(self.root).run(action, now=START + DAY)
                self.assertEqual(result["result"], "current")
        self.assertEqual(self.store.path.read_bytes(), before)

    def test_changed_records_wait_a_day_and_only_review_resets_weekly_reminder(self):
        self.add("first")
        first = self.reconcile()
        self.add("second")
        deferred = self.reconcile(START + DAY - timedelta(seconds=1))
        self.assertEqual(deferred["result"], "deferred")
        self.assertEqual(deferred["cursor"], first["cursor"])
        second = self.reconcile(START + DAY)
        self.assertEqual(second["result"], "published")
        self.assertNotEqual(first["cursor"], second["cursor"])
        self.assertEqual(second["review_due_at_utc"], first["review_due_at_utc"])
        due = self.reconcile(START + 7 * DAY, force=True)
        self.assertTrue(due["review_due"])
        self.assertEqual(due["revision"], second["revision"])
        reviewed = self.reconcile(START + 7 * DAY, reviewed=True)
        self.assertFalse(reviewed["review_due"])
        self.assertEqual(reviewed["review_due_at_utc"], "2026-12-15T00:00:00Z")
        self.assertEqual(reviewed["last_reviewed_at_utc"], "2026-12-08T00:00:00Z")
        self.assertEqual(self.reconcile(START + 7 * DAY, reviewed=True)["result"], "current")

    def test_capture_cannot_replace_even_a_record_named_scope(self):
        self.add("scope")
        path = self.files / "scope.json"
        before = path.read_bytes()
        with self.assertRaises(FileExistsError):
            self.add("scope", guidance="Replacement")
        self.assertEqual(path.read_bytes(), before)
        self.assertEqual([r["id"] for r in self.store.find("export")], ["scope"])

    def test_find_applies_corrections_immediately_but_not_candidates(self):
        self.add("old")
        self.add("idea", status="candidate", replaces=["old"])
        found = self.store.find("export")
        self.assertEqual({r["id"]: r["status"] for r in found}, {"old": "accepted", "idea": "pending"})
        self.add("new", replaces=["old", "idea"])
        self.assertEqual([r["id"] for r in self.store.find("export")], ["new"])
        self.add("withdrawn", status="retracted", replaces=["new"])
        self.assertEqual(self.store.find("export"), [])

    def test_task_start_ranks_reviewed_lessons_only_and_observes_changes(self):
        self.add("accepted")
        self.add("proposal", status="candidate", tags=["export", "proposal"])
        self.add("withdrawn")
        self.add("withdrawal", status="retracted", replaces=["withdrawn"])
        self.add("old")
        for key in ("left", "right"):
            self.add(key, replaces=["old"])
        query = ("proposal", "export", "--limit", "1")
        self.assertEqual(self.cli("find", *query)[0]["status"], "pending")
        self.assertEqual(self.cli("start", *query)["local"], self.cli("find", "accepted"))
        self.add("replacement", replaces=["accepted"])
        self.assertEqual([x["id"] for x in self.cli("start", "export")["local"]], ["replacement"])
        self.add("remove", status="retracted", replaces=["replacement"])
        self.assertEqual(self.cli("start", "export")["local"], [])

    def test_optional_guidance_needs_a_host_grant_for_this_scope(self):
        lookup = Mock()
        host = Host(self.root, "coppermine", 2, lookup, Mock())
        self.assertEqual(wl.receipt(self.store, host)["status"], "wrong-scope")
        store = Mock(scope="coppermine", root=self.root)
        for changes in (dict(grant="demo"), dict(root=self.root.parent)):
            self.assertEqual(wl.receipt(store, replace(host, **changes))["status"], "wrong-scope")
        self.assertEqual(wl.receipt(store, replace(host, grant=""))["status"], "no-grant")
        self.assertEqual(wl.receipt(store, None)["status"], "no-grant")
        lookup.assert_not_called()

    def test_global_entitlement_is_additional_and_preserves_source_scope(self):
        now = datetime.now(timezone.utc)
        scope = "coppermine"
        store = Mock(scope=scope, root=self.root)
        shared = Match("global", "accepted", True)
        view = Snapshot(scope, 7, now - DAY, now + DAY,
                        (Match("demo", "accepted", True), replace(shared, owner_approved=False),
                         replace(shared, status="withdrawn"), shared, Match(scope, "accepted", True)))
        lookup, deliver = Mock(return_value=view), Mock(return_value=True)
        host = Host(self.root, scope, 7, lookup, deliver)

        def request(caller):
            return wl.receipt(store, caller, ("export",), 2)

        self.assertEqual(request(host)["global_matches"], 0)
        deliver.assert_called_once_with(view, (4,))
        deliver.reset_mock()
        granted = replace(host, allow_global=True)
        answer = request(granted)
        self.assertEqual((answer["scope"], answer["matches"], answer["global_matches"]), (scope, 2, 1))
        deliver.assert_called_once_with(view, (3, 4))
        self.assertIs(deliver.call_args.args[0].matches[3], shared)
        self.assertEqual(shared.scope, "global")
        lookup.reset_mock()
        deliver.reset_mock()
        self.assertEqual(request(replace(granted, grant=""))["status"], "no-grant")
        self.assertEqual(request(replace(granted, grant="global"))["status"], "wrong-scope")
        self.assertEqual(request(replace(granted, root=self.root.parent))["status"], "wrong-scope")
        lookup.assert_not_called()
        deliver.assert_not_called()

    def test_start_and_status_with_synthetic_host_do_not_publish_private_content(self):
        scope = "coppermine"
        (self.files.parent / "scope.json").write_bytes(wl.encode({"schema_version": 1, "scope": scope}))
        store = wl.Store(self.root)
        store.capture(wl.encode(lesson("local", scope=scope)))
        self.assertEqual(self.cli("status")["optional"], {"status": "no-grant"})
        local = self.cli("start", "export")["local"]
        self.assertEqual([x["id"] for x in local], ["local"])
        before = store.path.read_bytes()
        now = datetime.now(timezone.utc)
        accepted = Match(scope, "accepted", True)
        matches = (replace(accepted, scope="demo"), replace(accepted, owner_approved=False),
                   *(replace(accepted, status=s) for s in ("candidate", "disputed", "retired", "withdrawn")),
                   accepted, accepted)
        data = Snapshot(scope, 3, now - DAY, now + DAY, matches)
        deliver = Mock(return_value=True)
        lookup = Mock(return_value=data)
        host = Host(self.root, scope, 3, lookup, deliver)

        def run(*args):
            out, err = StringIO(), StringIO()
            with patch.object(sys, "argv", ["helper", "--repo", str(self.root), *args]), \
                    redirect_stdout(out), redirect_stderr(err):
                wl.main(host=host)
            self.assertEqual(err.getvalue(), "")
            self.assertNotIn("synthetic diagnostic", out.getvalue())
            answer = json.loads(out.getvalue())
            if args[0] == "start":
                self.assertEqual(answer["local"], local)
            self.assertEqual(store.path.read_bytes(), before)
            return answer["optional"]

        meta = run("status")
        self.assertEqual(meta, dict(scope=scope, status="current", version=3,
                                    published_utc=data.published.isoformat(), expires_utc=data.expires.isoformat()))
        lookup.assert_called_once_with(scope, ())
        deliver.assert_not_called()
        self.assertEqual(run("start", "export", "--limit", "1"), dict(meta, matches=1, global_matches=0))
        lookup.assert_called_with(scope, ("export",))
        deliver.assert_called_once_with(data, (6,))
        deliver.reset_mock()
        lookup.return_value = replace(data, version=4, matches=(replace(accepted, status="withdrawn"),))
        self.assertEqual(run("start", "export")["matches"], 0)
        lookup.return_value = data
        self.assertEqual(run("start", "export"), {"status": "rollback"})
        data = replace(data, version=5)
        for change, expected in ((dict(version=2), "rollback"), (dict(scope="demo"), "wrong-scope"),
                                 (dict(version=True), "unavailable"), (dict(published=now + DAY), "unavailable"),
                                 (dict(published=now - 2 * DAY, expires=now - DAY), "stale")):
            lookup.return_value = replace(data, **change)
            report = run("start", "export")
            self.assertEqual(report["status"], expected)
            self.assertNotIn("matches", report)
        deliver.assert_not_called()

        def offline(*args):
            print("synthetic diagnostic")
            print("synthetic diagnostic", file=sys.stderr)
            raise OSError("synthetic diagnostic")

        lookup.side_effect = offline
        self.assertEqual(run("start", "export"), {"status": "unavailable"})
        deliver.assert_not_called()
        lookup.side_effect = None
        lookup.return_value = data
        deliver.return_value = False
        self.assertEqual(run("start", "export"), {"status": "unavailable"})
        deliver.side_effect = offline
        self.assertEqual(run("start", "export"), {"status": "unavailable"})

    def test_alias_correction_retires_both_and_compact_summary_keeps_pending_work(self):
        guidance = ("Exercise the public export path with a fresh profile. Compare the exported file's "
                    "field names and dates with the submitted form, including empty optional fields. "
                    "Keep both input and output as evidence, and flag incomplete round trips. ")
        self.add("a", guidance=guidance * 3)
        self.add("b", guidance=guidance * 3)
        self.assertEqual(self.reconcile()["duplicates"], {"a": ["b"]})
        self.add("new", guidance=guidance * 2 + "Use a second reader.", replaces=["b"])
        self.add("pending", status="candidate", guidance=guidance + "Try an older profile.")
        self.reconcile(START + DAY)
        summary = self.store.current()
        self.assertEqual(summary["active"], ["new"])
        self.assertEqual(summary["pending"], ["pending"])
        self.assertEqual(set(summary["retired"]), {"a", "b"})
        records = sum(p.stat().st_size for p in self.files.glob("*.json"))
        self.assertLess(len(wl.encode(summary)), records)
        report = self.store.summary()
        self.assertEqual(report["summary_bytes"], len(wl.encode(summary)))
        self.assertEqual(report["total_bytes"], report["source_bytes"] + report["summary_bytes"])

    def test_incomplete_foreign_record_is_pending_and_capture_stays_strict(self):
        marker = self.files.parent / "scope.json"
        marker.write_bytes(wl.encode({"schema_version": 1, "scope": "agentica"}))
        store = wl.Store(self.root)
        item = lesson("historical", scope="agentica")
        del item["recorded_on"]
        with self.assertRaises(ValueError):
            store.capture(wl.encode(item))
        (self.files / "historical.json").write_bytes(wl.encode(item))
        self.assertEqual(store.find("export")[0]["status"], "pending")
        self.assertIn("historical", store.summary()["gaps"])

    def test_diverging_corrections_stay_pending_until_resolved(self):
        self.add("old")
        for key in ("left", "right"):
            self.add(key, replaces=["old"])
        self.assertEqual(self.reconcile()["conflicts"], ["old"])
        self.assertCountEqual([(r["id"], r["status"]) for r in self.store.find("export")],
                              [("left", "pending"), ("right", "pending")])
        self.add("next-left", replaces=["left"])
        self.assertCountEqual([(r["id"], r["status"]) for r in self.store.find("export")],
                              [("next-left", "pending"), ("right", "pending")])
        self.add("resolved", replaces=["next-left", "right"])
        self.assertEqual([r["id"] for r in self.store.find("export")], ["resolved"])

    def test_search_alias_without_duplicate_votes(self):
        self.add("first", guidance="Same")
        self.add("second", guidance="Same", tags=["packaging"])
        self.assertEqual([x["id"] for x in self.store.find("packaging")], ["first"])
        self.assertEqual([x["also"] for x in self.store.find("export")], [["second"]])

    def test_review_never_acknowledges_unread_records_or_prints_blind_ids(self):
        self.add("private-verdict", status="candidate")
        cursor = self.reconcile()["cursor"]
        self.assertNotIn("private-verdict", str(self.cli("status")))
        self.add("later")
        with self.assertRaises(ValueError):
            self.reconcile(reviewed=cursor)
        new = self.reconcile(START + DAY)
        with self.assertRaises(ValueError):
            self.reconcile(START + DAY, reviewed=cursor)
        reviewed = self.reconcile(START + DAY, reviewed=new["cursor"])
        self.assertEqual(reviewed["reviewed_cursor"], new["cursor"])

    def test_invalid_source_or_cycle_cannot_advance_success(self):
        self.add("good")
        self.reconcile()
        before = self.store.path.read_bytes()
        path = self.files / "bad.json"
        path.write_bytes(b"{")
        with self.assertRaises(ValueError):
            self.reconcile(START + DAY)
        self.assertEqual(self.store.path.read_bytes(), before)
        path.write_bytes(wl.encode(lesson("bad", replaces=["other"])))
        (self.files / "other.json").write_bytes(wl.encode(lesson("other", replaces=["bad"])))
        with self.assertRaises(ValueError):
            self.reconcile(START + DAY)
        self.assertEqual(self.store.path.read_bytes(), before)

    def test_interrupted_publication_preserves_previous_revision_and_allows_retry(self):
        self.add("first")
        self.reconcile()
        before = self.store.path.read_bytes()
        self.add("second")
        with patch.object(wl.os, "replace", side_effect=OSError("interrupted")), self.assertRaises(OSError):
            self.reconcile(START + DAY)
        self.assertEqual(self.store.path.read_bytes(), before)
        self.assertEqual(self.cli("reconcile", "--force")["revision"], 2)

    def test_change_during_pass_is_not_marked_read(self):
        self.add("first")
        self.reconcile()
        before = self.store.path.read_bytes()
        self.add("second")
        original = self.store.card

        def read_and_append(path, data, **kwargs):
            card = original(path, data, **kwargs)
            (self.files / "late.json").write_bytes(wl.encode(lesson("late")))
            return card

        with patch.object(self.store, "card", read_and_append), self.assertRaises(ValueError):
            self.reconcile(START + DAY)
        self.assertEqual(self.store.path.read_bytes(), before)
        self.assertEqual(self.reconcile(START + DAY)["revision"], 2)
        self.assertCountEqual(self.store.current()["active"], ["first", "second", "late"])


if __name__ == "__main__":
    unittest.main()
