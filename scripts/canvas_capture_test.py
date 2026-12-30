"""Run McBotty's real frame command and directed review on the open synthetic pair, offline."""
from contextlib import redirect_stdout
import io
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import canvas_directed_review_test as fixtures

with patch.object(sys, "path", [str(Path(__file__).resolve().parents[1] / "tools/mcbotty"), *sys.path]):
    import coppermine_client
    import directed_capture
    import mcbotty
    from art import directed_review as review


class CaptureTest(unittest.TestCase):
    cli = fixtures.DirectedReviewTest.cli

    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.game = self.root / "runs/qa-client-demo"
        (self.game / "logs").mkdir(parents=True)
        (self.game / coppermine_client.MARKER).touch()
        (self.game / "options.txt").write_text("fov:0.0\n")
        self.log = self.game / "logs/latest.log"
        self.plan = fixtures.fixture(self.root)
        self.candidate, self.control = self.plan["cases"]
        for alias, case in self.plan["cases"].items():
            case.update(acquisition="mcbotty", captures={"front": f"{alias}/frame.png"})
        self.save()
        self.status = {"in_world": True, "run_id": "run", "screen": {"present": False},
                       "window": {"width": 48, "height": 48, "gui_scale": 2}}
        self.state = {"player": dict(x=1, y=2, z=3, yaw=90, pitch=0, gamemode="spectator"),
                      "world": dict(game_time=100, day_time=6000, dimension="overworld", raining=False,
                                    thundering=False, rain_level=0, thunder_level=0)}
        self.stamp = self.root / self.candidate / "frame.capture.json"

    def save(self):
        (self.root / "plan.json").write_text(json.dumps(self.plan))

    def acquire(self, alias, *, before=None, during=None):
        pack = self.root / self.plan["cases"][alias]["pack"]
        staged = self.root / f"cc-{review.file_sha(pack)}.zip"
        staged.write_bytes(pack.read_bytes())
        coppermine_client.set_packs("demo", [staged], root=self.root)
        self.log.write_text(f"[INFO] Reloading ResourceManager: vanilla, mod_resources, mod/demo, file/{staged.name}\n"
                            "[TextureAtlas/]: Created: 4096x4096x0 minecraft:textures/atlas/gui.png-atlas\n")
        if before:
            before(self.game / "resourcepacks" / staged.name)

        def transport(method, path, **kwargs):
            self.assertEqual(method, "GET")
            if path == "/control/frame":
                self.assertTrue(kwargs["raw"])
                if during:
                    during()
                return 200, (self.root / (alias + ".png")).read_bytes()
            return 200, {"/control/status": self.status, "/control/state": self.state}[path]

        with patch.object(mcbotty.Bridge, "call", side_effect=transport), redirect_stdout(io.StringIO()):
            directed_capture.main([str(self.root / "plan.json"), alias, "front", "--game-dir", str(self.game)])

    def test_preflight_matches_native_action_and_frame(self):
        self.acquire(self.candidate)
        stamp = review.load(self.stamp)
        folder = self.stamp.parent
        native, action = review.load(folder / "frame.json"), review.load(folder / "actions.jsonl")
        self.assertEqual(native["action"], stamp["action"])
        self.assertEqual(action["action"], stamp["action"])
        self.assertEqual(action["step"], review.fingerprint(stamp["context"]))
        self.assertNotIn("runtime", native)
        for ext, key in (("json", "sidecar"), ("png", "png")):
            self.assertEqual(review.file_sha(folder / ("frame." + ext)), stamp["frame"][key])
        assets = stamp["context"]["inputs"]
        with ZipFile(self.root / (self.candidate + ".zip")) as z:
            self.assertEqual(assets["png"], review.sha(z.read(fixtures.MEMBER)))
            self.assertEqual(assets["mcmeta"], review.sha(z.read(fixtures.MEMBER + ".mcmeta")))
        with self.assertRaises(FileExistsError):
            self.acquire(self.candidate)
        self.assertEqual(review.load(self.stamp), stamp)
        self.acquire(self.control)
        for path in (folder / "frame.png", folder / "frame.json"):
            data = path.read_bytes()
            path.write_bytes(data + b" ")
            self.cli("prepare", error="unassessed")
            path.write_bytes(data)
        original = self.stamp.read_bytes()
        stamp["context"]["camera"]["pose"][0] += 1
        self.stamp.write_text(json.dumps(stamp))
        self.cli("prepare", error="unassessed")
        self.stamp.write_bytes(original)
        self.plan["cases"][self.candidate]["state"] = "other"
        self.save()
        self.cli("prepare", error="unassessed")

    def test_matched_views_and_selective_invalidation(self):
        self.acquire(self.candidate)
        self.status["run_id"] = "different client"
        self.acquire(self.control)
        self.cli("prepare")
        out = self.root / "out"
        tokens = review.load(out / "first/index.json")
        for item in tokens.values():
            self.assertEqual(set(item), {"class", "edition", "views"})
        self.assertFalse((out / "directed").exists())
        self.cli("direct", [{"case": t, "view": "front", "phase": "first", "status": "observed",
                             "observation": "Cube."} for t in tokens])
        for row in self.cli("report")["cases"].values():
            self.assertEqual(row["first"]["unassessed"], ["side"])
            self.assertEqual(row["directed"]["unassessed"], ["front"])
        for path in (self.stamp, self.stamp.parent / "frame.json", self.stamp.parent / "frame.png",
                     self.root / (self.candidate + ".zip")):
            original = path.read_bytes()
            path.write_bytes(original + b" ")
            rows = self.cli("report")["cases"].values()
            self.assertEqual({r["answer"]: (r["source_review"], r["runtime"]) for r in rows},
                             {"candidate": ("current", "stale"), "control": ("current", "current")})
            self.assertTrue(all("first" not in r for r in rows))
            path.write_bytes(original)
        shared = self.root / "renderer"
        renderer = shared.read_bytes()
        shared.write_bytes(b"new renderer")
        for row in self.cli("report")["cases"].values():
            self.assertEqual((row["source_review"], row["runtime"]), ("current", "stale"))
        shared.write_bytes(renderer)
        self.plan["source_events"] = []
        self.save()
        for row in self.cli("report")["cases"].values():
            self.assertEqual((row["source_review"], row["runtime"]), ("unassessed", "current"))

    def test_new_member_metadata_only_invalidates_its_pack(self):
        pack = self.root / (self.candidate + ".zip")
        with ZipFile(pack, "w") as z:
            z.write(self.root / (self.candidate + ".png"), fixtures.MEMBER)
        self.acquire(self.candidate)
        self.assertIsNone(review.load(self.stamp)["context"]["inputs"]["mcmeta"])
        self.acquire(self.control)
        self.cli("prepare")
        with ZipFile(pack, "a") as z:
            z.writestr(fixtures.MEMBER + ".mcmeta", "{}")
        rows = self.cli("report")["cases"].values()
        self.assertEqual({r["answer"]: r["runtime"] for r in rows}, {"candidate": "stale", "control": "current"})

    def test_different_pose_cannot_match(self):
        self.acquire(self.candidate)
        self.state["player"]["yaw"] += 1
        self.acquire(self.control)
        self.cli("prepare", error="matched control")

    def test_midframe_reload_cannot_be_backfilled(self):
        with self.assertRaisesRegex(ValueError, "context changed"):
            self.acquire(self.candidate, during=lambda: self.log.write_text(self.log.read_text() * 2))
        self.assertFalse(self.stamp.exists())
        self.acquire(self.control)
        path = self.stamp.parent / "frame.json"
        native = review.load(path)
        native["runtime"] = review.load(self.root / (self.candidate + ".json"))["runtime"]
        path.write_text(json.dumps(native))
        self.cli("prepare", error="unassessed")
        self.assertFalse((self.root / "out").exists())

    def test_wrong_installed_copy_fails_before_frame(self):
        with self.assertRaisesRegex(ValueError, "wrong pack"):
            self.acquire(self.candidate, before=lambda path: path.write_bytes(b"other"))
        self.assertFalse(any(self.stamp.parent.iterdir()))

    def test_incomplete_reload_has_no_receipt(self):
        def without_atlas(_):
            self.log.write_text(self.log.read_text().splitlines()[0])

        with self.assertRaisesRegex(ValueError, "reload"):
            self.acquire(self.candidate, before=without_atlas)
        self.assertFalse(self.stamp.exists())

    def test_timeout_has_no_receipt(self):
        def timeout():
            raise TimeoutError

        with self.assertRaises(TimeoutError):
            self.acquire(self.candidate, during=timeout)
        self.assertFalse(self.stamp.exists())


if __name__ == "__main__":
    unittest.main()
