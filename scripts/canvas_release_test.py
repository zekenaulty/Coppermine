"""Offline selection and replay of release definitions."""
import json
from pathlib import Path
import tempfile
import unittest

from canvas_release import resolve, ROOT


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.tag = "copper-canvas/test/0028"
        _, self.recipe = resolve(self.tag, ROOT)

    def write(self, tag, spec):
        f = self.root / "releases" / (tag + ".json")
        f.parent.mkdir(exist_ok=True, parents=True)
        f.write_text(json.dumps(spec))
        return f

    def test_only_explicit_requests(self):
        self.write(self.tag, self.recipe)
        for ref in (self.tag, "refs/tags/" + self.tag, "refs/heads/canvas-request/test/0028"):
            self.assertEqual(resolve(ref, self.root), (self.tag, self.recipe))
        for ref in ("refs/heads/main", "refs/tags/copper-canvas-test-27", self.tag + "/../../x",
                    "refs/heads/canvas-request/release/1.2.3", self.tag + "\nx=y", "refs/heads/" + self.tag):
            with self.subTest(ref=ref), self.assertRaises(ValueError):
                resolve(ref, self.root)

    def test_new_recipe_can_reuse_art(self):
        self.write(self.tag, self.recipe)
        stable = "copper-canvas/release/1.2.0"
        new = dict(self.recipe, version="1.2.0", channel="release", pipeline="1" * 40, editions=[16, 64])
        self.write(stable, new)
        self.assertEqual(resolve(stable, self.root)[1], new)
        self.assertEqual(resolve(self.tag, self.root)[1], self.recipe)

    def test_invalid_definition(self):
        for change in (dict(schema=True), dict(channel="release"), dict(version="0027"),
                       dict(artwork="latest"), dict(pipeline="main"), dict(snapshot_id="0"),
                       dict(inventory="../snapshot-0001.json"), dict(lock_sha256="0"),
                       dict(editions=[]), dict(editions=[64, 64]), dict(editions=[512]),
                       dict(editions=[64.0]), dict(minecraft="1.21.2"), dict(command="paint")):
            self.write(self.tag, {**self.recipe, **change})
            with self.subTest(change=change), self.assertRaises(ValueError):
                resolve(self.tag, self.root)
        self.write(self.tag, self.recipe).write_text('{"schema":1,"schema":2}')
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            resolve(self.tag, self.root)


if __name__ == "__main__":
    unittest.main()
