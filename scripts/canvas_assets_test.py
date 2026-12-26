"""Tests for canvas_assets (#584): PYTHONPATH=scripts python -m unittest canvas_assets_test

Every test works in a temporary folder: a small fake library, a bare repository standing in for GitHub, and the
tool's state folder. Nothing touches the network, the real library or this checkout's refs.
"""
import json
import os
import random
import struct
import subprocess
import sys
import tempfile
import time
import unittest
import zlib
from pathlib import Path

import canvas_assets as ca

SCRIPT = Path(__file__).with_name("canvas_assets.py")


def png(width, height, seed):
    """A valid RGB PNG of noise, so its size is predictable (noise doesn't compress)."""
    rng = random.Random(seed)
    rows = b"".join(b"\0" + bytes(rng.randrange(256) for _ in range(width * 3)) for _ in range(height))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)) + \
        chunk(b"IDAT", zlib.compress(rows, 0)) + chunk(b"IEND", b"")


def font(names):
    """A minimal sfnt holding only a name table with Windows English records {name id: text}."""
    records, strings = b"", b""
    for name, text in sorted(names.items()):
        raw = text.encode("utf-16-be")
        records += struct.pack(">HHHHHH", 3, 1, 0x409, name, len(raw), len(strings))
        strings += raw
    table = struct.pack(">HHH", 0, len(names), 6 + len(records)) + records + strings
    header = struct.pack(">IHHHH", 0x00010000, 1, 16, 0, 0)
    return header + struct.pack(">4sIII", b"name", 0, 12 + 16, len(table)) + table


class Fixture:
    def __init__(self, root, masters=12):
        self.root = Path(root)
        self.library = self.root / "library"
        self.state = self.root / "state"
        self.remote = self.root / "remote.git"
        block = self.library / "masters" / "minecraft" / "block"
        block.mkdir(parents=True)
        for index in range(masters):
            (block / f"face_{index:02d}.png").write_bytes(png(48, 48, index))
            (block / f"face_{index:02d}.json").write_text(json.dumps({"resource": f"face_{index:02d}", "size": 64}))
        for name in ca.CONFIG_FILES:
            (self.library / name).write_text("{}\n")
        for rel, data in {"jobs/j1/receipt.json": b"{}", "references/private.png": png(4, 4, 99),
                          "ledger.jsonl": b"{}\n", "editions/e/x.png": png(4, 4, 98),
                          "masters/minecraft/block/notes.txt": b"note", "blobs/guide.png": png(4, 4, 97)}.items():
            path = self.library / rel
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
        self.fonts = self.root / "fonts"
        self.fonts.mkdir()
        subprocess.run(["git", "init", "-q", "--bare", str(self.remote)], check=True)

    def cli(self, *args, env=None, check=None):
        command = [sys.executable, str(SCRIPT), args[0], "--state", str(self.state)] + list(args[1:])
        result = subprocess.run(command, capture_output=True, text=True, env=dict(os.environ, **(env or {})))
        if check is not None and result.returncode != check:
            raise AssertionError(f"exit {result.returncode}, wanted {check}\n{result.stdout}\n{result.stderr}")
        return result

    def plan(self, *extra):
        return self.cli("plan", "--library", str(self.library), "--fonts-dir", str(self.fonts), "--batch-bytes",
                        "20000", "--author-name", "Test", "--author-email", "test@example.invalid", *extra, check=0)

    def run(self, *extra, env=None, check=0):
        return self.cli("run", "--remote", str(self.remote), "--rate-mbps", "1000", "--backoff", "0.01", *extra,
                        env=env, check=check)

    def head(self, branch):
        result = subprocess.run(["git", "--git-dir", str(self.remote), "rev-parse", "--verify", "-q",
                                 f"refs/heads/{branch}"], capture_output=True, text=True)
        return result.stdout.strip() or None

    def commits(self):
        return json.loads((self.state / "build.json").read_text())["commits"]

    def checkpoint(self):
        return json.loads((self.state / "checkpoint.json").read_text())


class CanvasAssetsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.f = Fixture(self.temp.name)
        self.staging = ca.staging_branch(1)

    def tearDown(self):
        ca.remove_tree(self.temp.name)
        self.temp.cleanup()

    def test_png_check_catches_truncation_and_bad_crc(self):
        data = png(8, 8, 1)
        self.assertIsNone(ca.png_problem(data))
        self.assertEqual(ca.png_problem(data[:60]), "truncated chunk")
        self.assertEqual(ca.png_problem(data[:-6]), "no IEND")
        broken = bytearray(data)
        broken[40] ^= 0xFF
        self.assertTrue(ca.png_problem(bytes(broken)).startswith("bad CRC"))
        self.assertEqual(ca.png_problem(b"GIF89a"), "not a PNG")

    def test_a_font_is_taken_only_when_it_declares_its_licence_and_that_text_is_here(self):
        (self.f.fonts / "ZillaSlab-Bold.ttf").write_bytes(
            font({0: "Copyright 2017, The Mozilla Foundation", 5: "Version 1.1; 2017; ttfautohint (v1.6)",
                  14: "http://scripts.sil.org/OFL"}))
        (self.f.fonts / "NotoSerif-Bold.ttf").write_bytes(font({5: "Version 2.0", 13: "All rights reserved"}))
        self.assertEqual(ca.font_status(self.f.fonts / "ZillaSlab-Bold.ttf")[:3],
                         ("ofl", "Version 1.1; 2017; ttfautohint (v1.6)", "Copyright 2017, The Mozilla Foundation"))
        texts = self.f.root / "licences"
        texts.mkdir()
        files, excluded, _ = ca.scan(self.f.library, self.f.fonts, None)
        self.assertNotIn("fonts/ZillaSlab-Bold.ttf", [row["path"] for row in files])
        self.assertIn("font's licence text not found locally (--licence-dir)", excluded)
        (texts / "ZillaSlab-OFL.txt").write_text("Apache License\nVersion 2.0, January 2004\nTERMS AND CONDITIONS\n")
        files, excluded, _ = ca.scan(self.f.library, self.f.fonts, texts)
        self.assertIn("ZillaSlab-OFL.txt is not the SIL Open Font License 1.1", excluded)  # the wrong text
        (texts / "ZillaSlab-OFL.txt").write_text("Copyright 2017, The Mozilla Foundation\n\nSIL OPEN FONT LICENSE "
                                                  "Version 1.1 - 26 February 2007\n")
        files, excluded, _ = ca.scan(self.f.library, self.f.fonts, texts)
        paths = [row["path"] for row in files]
        self.assertIn("fonts/ZillaSlab-Bold.ttf", paths)
        self.assertIn("fonts/ZillaSlab-OFL.txt", paths)
        self.assertNotIn("fonts/NotoSerif-Bold.ttf", paths)
        self.assertTrue(any(reason.startswith("font declares All rights reserved, not the Apache") for reason in excluded))

    def test_an_apache_font_goes_with_the_apache_text_and_attribution_names_each_licence(self):
        (self.f.fonts / "NotoSerif-Bold.ttf").write_bytes(
            font({0: "Copyright 2012 Google Inc. All Rights Reserved.", 5: "Version 1.02",
                  14: "http://www.apache.org/licenses/LICENSE-2.0"}))
        texts = self.f.root / "licences"
        texts.mkdir()
        (texts / "NotoSerif-LICENSE.txt").write_text("\n   Apache License\n   Version 2.0, January 2004\n\n"
                                                      "   TERMS AND CONDITIONS FOR USE, REPRODUCTION\n")
        files, excluded, _ = ca.scan(self.f.library, self.f.fonts, texts)
        paths = [row["path"] for row in files]
        self.assertIn("fonts/NotoSerif-Bold.ttf", paths)
        self.assertIn("fonts/NotoSerif-LICENSE.txt", paths)
        notices = {"NotoSerif-Bold.ttf": {"version": "Version 1.02",
                                          "copyright": "Copyright 2012 Google Inc. All Rights Reserved."}}
        attribution = ca.base_files(1, "x" * 64, ["NotoSerif-Bold.ttf"], notices)["ATTRIBUTION.md"]
        self.assertIn("`fonts/NotoSerif-Bold.ttf`: Noto Serif Bold (Version 1.02, Copyright 2012 Google Inc. All Rights "
                      "Reserved), under the Apache License 2.0 (`fonts/NotoSerif-LICENSE.txt`)", attribution)
        self.assertIn("Sent unmodified.", attribution)

    def test_the_plan_takes_masters_and_config_and_names_what_stays_local(self):
        files, excluded, problems = ca.scan(self.f.library, self.f.fonts)
        paths = {row["path"] for row in files}
        self.assertEqual(problems, [])
        self.assertEqual(len([p for p in paths if p.startswith("masters/")]), 24)
        self.assertTrue(set(ca.CONFIG_FILES) <= paths)
        for leaked in ("jobs/j1/receipt.json", "references/private.png", "ledger.jsonl", "editions/e/x.png",
                       "blobs/guide.png", "masters/minecraft/block/notes.txt"):
            self.assertNotIn(leaked, paths)
        self.assertIn("masters/minecraft/block/notes.txt", excluded["not on the allowlist"][2])
        self.assertEqual(excluded["the spend ledger"][0], 1)

    def test_a_name_on_the_deny_list_or_a_broken_png_stops_the_run(self):
        (self.f.library / "masters/minecraft/block/receipt.json").write_text("{}")
        (self.f.library / "masters/coppermine/item").mkdir(parents=True)
        (self.f.library / "masters/coppermine/item/order_ledger.json").write_text("{}")  # a real item: allowed
        data = bytearray(png(8, 8, 5))
        data[-10] ^= 1
        (self.f.library / "masters/minecraft/block/face_00.png").write_bytes(bytes(data))
        self.f.plan()
        result = self.f.run(check=ca.FAILED)
        self.assertIn("problems", result.stderr)
        plan = json.loads((self.f.state / "plan.json").read_text())
        self.assertEqual(sorted(plan["problems"]), ["masters/minecraft/block/face_00.png: truncated chunk",
                                                    "masters/minecraft/block/receipt.json: name is on the deny list"])
        self.assertIsNone(self.f.head(ca.BASE_BRANCH))

    def test_batches_keep_a_master_with_its_record_and_stay_near_the_target(self):
        files, _, _ = ca.scan(self.f.library, self.f.fonts)
        rows = ca.by_path(files)
        groups = ca.batches([row for row in files if row["path"].startswith("masters/")], 20000)
        self.assertGreater(len(groups), 2)
        for group in groups:
            stems = {path.rsplit(".", 1)[0] for path in group}
            self.assertEqual(len(group), 2 * len(stems))
            self.assertLess(sum(rows[p]["size"] for p in group), 20000 + 8000)

    def test_building_again_makes_the_same_commits(self):
        self.f.plan()
        self.f.cli("build", check=0)
        first = self.f.commits()
        ca.remove_tree(self.f.state / "work.git")
        (self.f.state / "build.json").unlink()
        self.f.cli("build", check=0)
        self.assertEqual(self.f.commits(), first)

    def test_a_dry_run_to_a_url_sends_nothing(self):
        self.f.plan()
        result = self.f.cli("run", "--remote", "https://example.invalid/coppermine.git", check=0)
        self.assertIn("Dry run", result.stdout)
        result = self.f.cli("run", "--remote", "canvasup::https://example.invalid/coppermine.git", check=0)
        self.assertIn("Dry run", result.stdout)  # the QoS helper's form of the URL is still a network remote
        self.assertFalse((self.f.state / "checkpoint.json").exists())

    def test_later_snapshots_refuse_until_they_send_only_changes(self):
        result = self.f.cli("plan", "--library", str(self.f.library), "--snapshot", "2", check=ca.USAGE)
        self.assertIn("only snapshot 1", result.stderr)

    def test_a_rehearsal_sends_every_batch_and_verifies_from_a_clean_clone(self):
        self.f.plan()
        self.f.run()
        commits = self.f.commits()
        self.assertEqual(self.f.head(ca.BASE_BRANCH), commits[0])
        self.assertEqual(self.f.head(self.staging), commits[-1])
        checkpoint = self.f.checkpoint()
        self.assertEqual(checkpoint["state"], "complete")
        self.assertEqual(checkpoint["confirmed"], len(commits) - 1)
        self.assertIn("complete", self.f.cli("status", check=0).stdout)
        self.f.cli("verify", "--remote", str(self.f.remote), check=0)
        self.assertEqual(list(self.f.state.glob("verify-*")), [])
        second = Path(self.temp.name) / "second.git"
        subprocess.run(["git", "init", "-q", "--bare", str(second)], check=True)
        self.f.cli("run", "--remote", str(second), "--rate-mbps", "1000", "--backoff", "0.01",
                   env={"CANVAS_ASSETS_FAULT": "exit-after-push:1"}, check=70)
        checkpoint = self.f.checkpoint()
        self.assertEqual((checkpoint["state"], checkpoint["remote"]), ("running", str(second)))
        self.assertNotIn("verified", checkpoint)  # the rehearsal's record didn't carry over

    def test_a_lost_acknowledgement_resumes_without_duplicate_commits(self):
        self.f.plan()
        result = self.f.run(env={"CANVAS_ASSETS_FAULT": "exit-after-push:2"}, check=70)
        commits = self.f.commits()
        self.assertEqual(self.f.head(self.staging), commits[2])
        self.assertEqual(self.f.checkpoint()["confirmed"], 1, result.stdout)
        self.assertGreater(len(commits), 4)
        self.f.run()
        self.assertEqual(self.f.head(self.staging), commits[-1])
        count = subprocess.run(["git", "--git-dir", str(self.f.remote), "rev-list", "--count",
                                f"refs/heads/{self.staging}"], capture_output=True, text=True).stdout.strip()
        self.assertEqual(int(count), len(commits))

    def test_an_abrupt_kill_leaves_a_stale_lock_that_the_next_run_takes_over(self):
        self.f.plan()
        command = [sys.executable, str(SCRIPT), "run", "--state", str(self.f.state), "--remote", str(self.f.remote),
                   "--rate-mbps", "0.005"]
        process = subprocess.Popen(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline:
            path = self.f.state / "checkpoint.json"
            if path.exists() and json.loads(path.read_text()).get("confirmed", 0) >= 1:
                break
            time.sleep(0.2)
        process.kill()
        process.wait()
        self.assertTrue((self.f.state / "lock.json").exists())
        self.assertIn("stale", self.f.cli("status", check=0).stdout)
        self.f.run()
        self.assertEqual(self.f.head(self.staging), self.f.commits()[-1])

    def test_a_stop_request_ends_the_run_between_batches_and_run_resumes(self):
        self.f.plan()
        command = [sys.executable, str(SCRIPT), "run", "--state", str(self.f.state), "--remote", str(self.f.remote),
                   "--rate-mbps", "0.005"]
        process = subprocess.Popen(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline and not (self.f.state / "checkpoint.json").exists():
            time.sleep(0.2)
        self.f.cli("stop", check=0)
        self.assertEqual(process.wait(timeout=60), ca.STOPPED)
        self.assertEqual(self.f.checkpoint()["state"], "paused")
        self.assertNotEqual(self.f.head(self.staging), self.f.commits()[-1])
        self.f.run()
        self.assertEqual(self.f.head(self.staging), self.f.commits()[-1])

    def test_a_changed_input_pauses_before_anything_is_sent(self):
        self.f.plan()
        self.f.cli("build", check=0)
        path = self.f.library / "masters/minecraft/block/face_03.png"
        path.write_bytes(png(48, 48, 1234))
        result = self.f.run(check=ca.CHANGED)
        self.assertIn("face_03.png changed", result.stderr)
        self.assertIsNone(self.f.head(ca.BASE_BRANCH))

    def test_history_the_plan_didnt_make_pauses_and_nothing_is_forced(self):
        self.f.plan()
        other = Path(self.temp.name) / "other"
        subprocess.run(["git", "init", "-q", str(other)], check=True)
        (other / "x.txt").write_text("someone else's work")
        env = dict(os.environ, GIT_AUTHOR_NAME="Other", GIT_AUTHOR_EMAIL="o@example.invalid",
                   GIT_COMMITTER_NAME="Other", GIT_COMMITTER_EMAIL="o@example.invalid")
        subprocess.run(["git", "-C", str(other), "add", "x.txt"], check=True)
        subprocess.run(["git", "-C", str(other), "commit", "-q", "-m", "other"], check=True, env=env)
        subprocess.run(["git", "-C", str(other), "push", "-q", str(self.f.remote), f"HEAD:refs/heads/{self.staging}"],
                       check=True)
        foreign = self.f.head(self.staging)
        result = self.f.run(check=ca.UNEXPECTED)
        self.assertIn("didn't make", result.stderr)
        self.assertEqual(self.f.head(self.staging), foreign)

    def test_a_changed_file_on_the_remote_fails_verification(self):
        self.f.plan()
        self.f.run()
        clone = Path(self.temp.name) / "clone"
        subprocess.run(["git", "clone", "-q", "--branch", self.staging, str(self.f.remote), str(clone)], check=True)
        (clone / "masters/minecraft/block/face_01.png").write_bytes(png(48, 48, 777))
        env = dict(os.environ, GIT_AUTHOR_NAME="Other", GIT_AUTHOR_EMAIL="o@example.invalid",
                   GIT_COMMITTER_NAME="Other", GIT_COMMITTER_EMAIL="o@example.invalid")
        subprocess.run(["git", "-C", str(clone), "commit", "-q", "-am", "tamper"], check=True, env=env)
        subprocess.run(["git", "-C", str(clone), "push", "-q"], check=True)
        result = self.f.cli("verify", "--remote", str(self.f.remote), check=ca.FAILED)
        self.assertIn("face_01.png: SHA-256 differs", result.stderr)
        self.assertEqual(self.f.checkpoint()["state"], "paused")

    def test_transient_failures_are_retried_then_pause_and_resume(self):
        self.f.plan()
        self.f.run("--retries", "3", env={"CANVAS_ASSETS_FAIL": "2:2"})
        self.assertEqual(self.f.checkpoint()["retries"], 2)
        fresh = Fixture(Path(self.temp.name) / "second")
        fresh.plan()
        fresh.run("--retries", "2", env={"CANVAS_ASSETS_FAIL": "2:9"}, check=ca.TRANSIENT)
        self.assertEqual(fresh.checkpoint()["state"], "paused")
        fresh.run()
        self.assertEqual(fresh.head(self.staging), fresh.commits()[-1])

    def test_a_running_copy_holds_the_lock(self):
        self.f.plan()
        plan = (self.f.state / "plan.json").read_bytes()
        (self.f.state / "lock.json").write_text(json.dumps(
            {"pid": os.getpid(), "host": ca.socket.gethostname(), "started": ca.process_started(os.getpid())}))
        self.f.run(check=ca.LOCKED)
        self.f.cli("build", check=ca.LOCKED)
        (self.f.library / "masters/minecraft/block/face_00.png").write_bytes(png(48, 48, 4242))
        self.f.cli("plan", "--library", str(self.f.library), "--fonts-dir", str(self.f.fonts), check=ca.LOCKED)
        self.assertEqual((self.f.state / "plan.json").read_bytes(), plan)  # the running copy's plan is untouched

    def test_a_checked_out_branch_is_judged_by_its_own_manifest(self):
        self.f.plan()
        self.f.run()
        clone = Path(self.temp.name) / "clone"
        subprocess.run(["git", "-c", "core.autocrlf=true", "clone", "-q", "--branch", self.staging,
                        str(self.f.remote), str(clone)], check=True)
        self.assertEqual(ca.check_tree(clone), [])
        (clone / "masters/minecraft/block/face_02.png").write_bytes(png(48, 48, 4321))
        (clone / "masters/minecraft/block/stray.png").write_bytes(png(4, 4, 1))
        (clone / "LICENSE-ART.md").unlink()
        problems = ca.check_tree(clone)
        self.assertIn("masters/minecraft/block/face_02.png: SHA-256 differs from the manifest", problems)
        self.assertIn("masters/minecraft/block/stray.png: not in the manifest", problems)
        self.assertIn("LICENSE-ART.md: missing", problems)
        result = subprocess.run([sys.executable, str(SCRIPT), "check-tree", str(clone)], capture_output=True)
        self.assertEqual(result.returncode, ca.FAILED)

    def test_errors_are_sorted_into_what_can_be_retried(self):
        self.assertEqual(ca.classify("fatal: unable to access 'https://x/': Could not resolve host: github.com"),
                         "transient")
        self.assertEqual(ca.classify("error: RPC failed; HTTP 502 curl 22"), "transient")
        self.assertEqual(ca.classify("remote: Permission to x denied to y.\nfatal: ... 403"), "auth")
        self.assertEqual(ca.classify("fatal: Authentication failed for 'https://x/'"), "auth")
        self.assertEqual(ca.classify(" ! [rejected]        a -> b (non-fast-forward)"), "rejected")
        self.assertEqual(ca.classify("fatal: 'x' does not appear to be a git repository"), "other")

    def test_logs_and_messages_never_show_a_token_in_a_url(self):
        self.assertEqual(ca.shown("https://user:ghp_secret@github.com/a/b.git"), "https://github.com/a/b.git")


if __name__ == "__main__":
    unittest.main()
