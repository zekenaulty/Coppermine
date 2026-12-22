"""Publishing to the orphan builds branch: layout, immutability, ordering and idempotent reruns (#374)."""
import hashlib
import json
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path

import guidance
import publish_builds


def git(repo, *args):
    return subprocess.run(["git", "-C", str(repo), *args], check=True, capture_output=True, text=True).stdout.strip()


class PublishBuildsTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.base, _ = guidance.lock_data()
        self.meta = (guidance.PROFILES[guidance.GAME] / "src/main/resources/META-INF/neoforge.mods.toml").read_text(encoding="utf-8")
        # A tiny stand-in for main: three commits in order, so builds can be older or newer than each other.
        self.source = self.root / "source"
        self.source.mkdir()
        git(self.source, "init", "-q")
        self.commits = []
        for n in range(3):
            (self.source / "n.txt").write_text(str(n))
            git(self.source, "add", "n.txt")
            git(self.source, "-c", "user.name=t", "-c", "user.email=t@example.invalid", "commit", "-q",
                "-m", f"c{n}", "--date", f"2026-12-0{n + 1}T00:00:00+00:00")
            self.commits.append(git(self.source, "rev-parse", "HEAD"))
        self.builds = self.root / "builds"
        self.builds.mkdir()

    def jar(self, payload=b"fixture", metadata=None):
        path = self.root / f"jar-{hashlib.sha256(payload + (metadata or '').encode()).hexdigest()[:8]}.jar"
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr("META-INF/neoforge.mods.toml", metadata or self.meta)
            archive.writestr("dev/zythis/coppermine/Copperline.class", payload)
            for config in ("coppermine.mixins.json", "coppermine.sorting.mixins.json"):
                archive.writestr(config, "{}")
        return path

    def stage(self, jar, commit):
        return publish_builds.stage(jar, commit, self.source, self.builds, self.root / "message.txt")

    def latest(self):
        return json.loads((self.builds / "latest/build.json").read_text())

    def test_a_first_publish_lays_out_latest_and_a_versioned_copy(self):
        jar = self.jar()
        data = jar.read_bytes()
        changed = self.stage(jar, self.commits[1])
        version, short = self.base["version"], self.commits[1][:12]
        folder = self.builds / "versions" / version / short
        name = f"coppermine-{version}.jar"
        digest = hashlib.sha256(data).hexdigest()
        self.assertEqual((self.builds / "latest/coppermine.jar").read_bytes(), data)
        self.assertEqual((folder / name).read_bytes(), data)
        self.assertEqual((self.builds / "latest/coppermine.jar.sha256").read_text(), f"{digest}  coppermine.jar\n")
        self.assertEqual((folder / f"{name}.sha256").read_text(), f"{digest}  {name}\n")
        info = self.latest()
        self.assertEqual((info["version"], info["commit"], info["sha256"], info["size"]),
                         (version, self.commits[1], digest, len(data)))
        self.assertEqual((info["minecraft"], info["neoforge"]), (self.base["minecraft"], self.base["neoforge"]))
        self.assertIn({"id": "create", "range": "[6.0.10,6.1)", "side": "BOTH", "pinned": "6.0.10"}, info["requires"])
        readme = (self.builds / "README.md").read_text()
        for text in (short, digest, "latest/coppermine.jar", "git clone --single-branch", "mods.lock.json",
                     f"/versions/{version}/{short}/{name}.sha256", "up to five minutes"):
            self.assertIn(text, readme)
        self.assertEqual(sorted(changed), sorted([
            ".gitattributes", "README.md", "latest/build.json", "latest/coppermine.jar", "latest/coppermine.jar.sha256",
            f"versions/{version}/{short}/build.json", f"versions/{version}/{short}/{name}",
            f"versions/{version}/{short}/{name}.sha256"]))
        self.assertTrue((self.root / "message.txt").read_text().startswith(f"Publish Coppermine {version} from {short}"))

    def test_an_identical_rerun_or_a_rebuild_of_the_same_commit_changes_nothing(self):
        first = self.jar()
        self.stage(first, self.commits[1])
        self.assertEqual(self.stage(first, self.commits[1]), [])
        # A rebuild whose bytes differ (timestamps, say) keeps the build first published for that commit.
        self.assertEqual(self.stage(self.jar(b"rebuilt"), self.commits[1]), [])
        self.assertEqual((self.builds / "latest/coppermine.jar").read_bytes(), first.read_bytes())

    def test_a_newer_build_moves_latest_and_the_older_build_stays(self):
        older, newer = self.jar(b"older"), self.jar(b"newer")
        self.stage(older, self.commits[0])
        self.stage(newer, self.commits[2])
        version = self.base["version"]
        self.assertEqual(self.latest()["commit"], self.commits[2])
        self.assertEqual((self.builds / "latest/coppermine.jar").read_bytes(), newer.read_bytes())
        kept = self.builds / "versions" / version / self.commits[0][:12] / f"coppermine-{version}.jar"
        self.assertEqual(kept.read_bytes(), older.read_bytes())
        rows = [line for line in (self.builds / "README.md").read_text().splitlines() if line.startswith(f"| [{version}]")]
        self.assertEqual(len(rows), 2)
        self.assertIn(self.commits[2][:12], rows[0])  # newest first

    def test_a_delayed_older_run_never_replaces_a_newer_latest(self):
        newer = self.jar(b"newer")
        self.stage(newer, self.commits[2])
        changed = self.stage(self.jar(b"older"), self.commits[0])
        self.assertEqual(self.latest()["commit"], self.commits[2])
        self.assertEqual((self.builds / "latest/coppermine.jar").read_bytes(), newer.read_bytes())
        self.assertFalse(any(path.startswith("latest/") for path in changed))
        self.assertTrue((self.root / "message.txt").read_text().startswith("Add older build"))

    def test_a_jar_that_fails_the_package_check_leaves_the_branch_unchanged(self):
        self.stage(self.jar(), self.commits[0])
        before = {p: p.read_bytes() for p in self.builds.rglob("*") if p.is_file()}
        wrong = self.meta.replace(f'version="{self.base["version"]}"', 'version="0.0.1"', 1)
        with self.assertRaises(ValueError):
            self.stage(self.jar(b"bad", wrong), self.commits[2])
        with self.assertRaises(ValueError):
            self.stage(self.jar(), "not-a-commit")
        after = {p: p.read_bytes() for p in self.builds.rglob("*") if p.is_file()}
        self.assertEqual(before, after)

    def test_a_damaged_published_build_is_refused(self):
        self.stage(self.jar(), self.commits[0])
        (self.builds / "latest/coppermine.jar").write_bytes(b"tampered")
        with self.assertRaises(ValueError):
            self.stage(self.jar(), self.commits[1])


if __name__ == "__main__":
    unittest.main()
