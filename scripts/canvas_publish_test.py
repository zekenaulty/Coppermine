"""Offline release staging, trust boundaries and retries for #668."""
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import canvas_publish as cp


class FakeGitHub(cp.GitHub):
    def __init__(self, commit):
        self.commit = commit
        self.draft = None
        self.uploads = []
        self.writes = []

    def request(self, method, endpoint, payload=None, file=None):
        if method == "GET":
            if endpoint.startswith("git/ref/tags/"):
                return {"object": {"type": "tag", "sha": "0" * 40}}
            if endpoint.startswith("git/tags/"):
                return {"object": {"type": "commit", "sha": self.commit}}
            if endpoint.startswith("releases?"):
                return [self.draft] if self.draft else []
            assert endpoint == "releases/5"
            return self.draft
        self.writes.append((method, endpoint))
        if endpoint == "releases":
            assert payload["draft"] is True and payload["make_latest"] == "false"
            self.draft = dict(payload, id=5, assets=[])
        elif file:
            assert self.draft["draft"]
            self.uploads.append(file.name)
            self.draft["assets"].append({"name": file.name, "state": "uploaded",
                                         "digest": "sha256:" + cp.digest(file)})
        else:
            assert endpoint == "releases/5" and method == "PATCH"
            assert payload == {"draft": False, "make_latest": "false"}
            self.draft.update(payload)
        return self.draft


class PublisherTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.tag = "copper-canvas/test/0028"
        self.commit = "1" * 40
        self.api = FakeGitHub(self.commit)
        self.staging, self.assets = root / "stage", root / "downloads"
        self.staging.mkdir()
        self.assets.mkdir()
        self.manifest = root / "spec.json"
        common = dict(version="0028", pipeline="2"*40, artwork="3"*40, channel="test",
                      snapshot_id="4"*64, lock_sha256="5"*64, minecraft="1.21.1", neoforge="21.1.268")
        self.manifest.write_text(json.dumps(dict(common, editions=[16, 64], definition_commit=self.commit)))
        self.rows = []
        for size in (16, 64):
            path = self.assets / f"Copper-and-Canvas-{size}x-0028.zip"
            entries = {}
            with zipfile.ZipFile(path, "w") as pack:
                sprites = {f"assets/{ns}/textures/block/test.png" for ns in ("minecraft", "create", "coppermine")}
                notices = set() if size == 16 else cp.NOTICE_FILES
                for name in sorted(notices | {"pack.mcmeta"} | sprites):
                    content = b'{"pack":{"pack_format":34}}' if name == "pack.mcmeta" else b"test"
                    pack.writestr(name, content)
                    entries[name] = hashlib.sha256(content).hexdigest()
            self.rows.append(dict(size=size, filename=path.name, bytes=path.stat().st_size,
                                  sha256=cp.digest(path), entries=entries))
        self.report = dict(common, schema=1, editions=self.rows)
        self.report_path = self.assets / "build-report.json"
        self.report_path.write_text(json.dumps(self.report))

    def prepare(self):
        return cp.prepare(self.manifest, self.assets, self.tag, self.commit, self.staging)

    def publish(self):
        cp.publish(self.api, self.tag, self.commit, *self.prepare())

    def test_moved_tag_leaves_private_draft(self):
        submit = self.api.request

        def move_on_upload(method, endpoint, payload=None, file=None):
            if file:
                self.api.commit = "0" * 40
            return submit(method, endpoint, payload, file)

        self.api.request = move_on_upload
        with self.assertRaisesRegex(ValueError, "Tag"):
            self.publish()
        self.assertTrue(self.api.draft["draft"])
        self.assertFalse(any(method == "PATCH" for method, _ in self.api.writes))

    def test_stable_is_not_a_prerelease_or_latest(self):
        self.tag = "copper-canvas/release/0028"
        for path in (self.manifest, self.report_path):
            spec = json.loads(path.read_text())
            spec["channel"] = "release"
            path.write_text(json.dumps(spec))
        with self.assertRaisesRegex(ValueError, "approved member"):
            self.publish()
        self.assertFalse(self.api.writes)
        pin = hashlib.sha256(b"test").hexdigest()
        fixture = {"members": {"assets/create/textures/block/test.png": {"16": pin, "64": pin}}}
        with patch.object(cp, "approvals", return_value=fixture):
            self.publish()
        self.assertFalse(self.api.draft["prerelease"])
        self.assertEqual("false", self.api.draft["make_latest"])

    def test_publish_retry_and_preserve(self):
        self.publish()
        self.assertTrue(self.api.draft["prerelease"])
        self.assertFalse(self.api.draft["draft"])
        self.assertEqual(5, len(self.api.uploads))
        self.assertEqual(self.manifest.read_bytes(), (self.staging / "manifest.json").read_bytes())
        writes = self.api.writes.copy()
        self.publish()
        self.assertEqual(writes, self.api.writes)
        self.api.draft["assets"][0]["digest"] = "sha256:conflict"
        with self.assertRaisesRegex(ValueError, "asset"):
            self.publish()
        self.assertEqual(writes, self.api.writes)

    def test_resume_only_matching_draft(self):
        self.publish()
        self.api.draft["draft"] = True
        last = self.api.draft["assets"].pop()
        self.api.uploads.clear()
        self.publish()
        self.assertEqual(self.api.uploads, [last["name"]])
        self.api.draft["draft"] = True
        self.api.draft["body"] = "handwritten release"
        with self.assertRaisesRegex(ValueError, "metadata"):
            self.publish()

    def test_tag_and_report(self):
        self.api.commit = "a" * 40
        with self.assertRaisesRegex(ValueError, "Tag"):
            self.publish()
        self.assertFalse(self.api.writes)
        self.report["artwork"] = "0" * 40
        self.report_path.write_text(json.dumps(self.report))
        with self.assertRaisesRegex(ValueError, "report"):
            self.prepare()

    def test_bad_edition(self):
        self.rows[0]["entries"]["pack.mcmeta"] = "wrong"
        self.report_path.write_text(json.dumps(self.report))
        with self.assertRaisesRegex(ValueError, "contents"):
            self.publish()
        self.assertFalse(self.api.writes)

    def test_symlink_extra_missing(self):
        path = self.assets / self.rows[0]["filename"]
        for unexpected in (True, False):
            if unexpected:
                (self.assets / "other").touch()
            else:
                (self.assets / "other").unlink()
                path.unlink()
            with self.assertRaisesRegex(ValueError, "build output"):
                self.publish()
        path.symlink_to(self.manifest)
        with self.assertRaisesRegex(ValueError, "build output"):
            self.publish()
        self.assertFalse(self.api.writes)


if __name__ == "__main__":
    unittest.main()
