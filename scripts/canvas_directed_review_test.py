"""Synthetic, local CLI checks. No game files, art library or online service."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from PIL import Image, ImageDraw, PngImagePlugin

SCRIPT = Path(__file__).resolve().parent / "art/directed_review.py"
MEMBER = "assets/demo/textures/entity/cube.png"
SECRET = "hint-missing-left-eye"


def fixture(root):
    def sha(name):
        return hashlib.sha256((root / name).read_bytes()).hexdigest()

    cases = {}
    (root / "model").write_bytes(b"mesh")
    (root / "renderer").write_bytes(b"renderer")
    for answer in ("candidate", "control"):
        name = f"{SECRET}-{answer}"
        im = Image.new("RGB", (48, 48), "navy")
        draw = ImageDraw.Draw(im)
        draw.rectangle((8, 8, 39, 39), fill="orange")
        draw.rectangle((28, 16, 31, 19), fill="black")
        draw.rectangle((16, 30, 31, 31), fill="black")
        if answer == "control":
            draw.rectangle((16, 16, 19, 19), fill="black")
        meta = PngImagePlugin.PngInfo()
        meta.add_text("history", name)
        im.save(root / (name + ".png"), pnginfo=meta)
        with ZipFile(root / (name + ".zip"), "w") as pack:
            pack.write(root / (name + ".png"), MEMBER)
            pack.writestr(MEMBER + ".mcmeta", "{}")
        runtime = {"pack": sha(name + ".zip"), "edition": 64, "scene": "studio", "state": "neutral",
                   "view": "front", "model": {"id": "cube", "sha256": sha("model")},
                   "renderer": {"id": "demo", "sha256": sha("renderer")}}
        info = {"image": name + ".png", "screen": {"present": False}, "window": {"width": 48, "height": 48},
                "history": SECRET, "runtime": runtime}
        (root / (name + ".json")).write_text(json.dumps(info))
        cases[name] = {"texture": "demo:entity/cube", "master": "master.png", "member": MEMBER,
                       "model": {"id": "cube", "file": "model"}, "renderer": {"id": "demo", "file": "renderer"},
                       "class": "entity", "edition": 64, "pack": name + ".zip", "answer": answer,
                       "expected": SECRET if answer == "candidate" else "intact",
                       "scene": "studio", "state": "neutral", "history": SECRET, "required": ["front", "side"],
                       "captures": {"front": name + ".png"}, "crops": {"front": [12, 12, 36, 24]}}
    im.save(root / "master.png")
    event = {"stage": "visual", "textures": {"demo:entity/cube": sha("master.png")}}
    plan = {"cases": cases, "source_events": [event]}
    (root / "plan.json").write_text(json.dumps(plan))
    return plan


class DirectedReviewTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.out = self.root / "out"
        self.plan = fixture(self.root)
        self.cli("prepare")
        self.key = json.loads((self.out / "scorer.json").read_bytes())["cases"]
        self.token = next(t for t, c in self.key.items() if c["answer"] == "candidate")
        self.name = self.key[self.token]["alias"]
        self.first = [{"case": t, "phase": "first", "view": "front", "status": "observed",
                       "observation": "Orange cube."} for t in self.key]

    def cli(self, action, rows=None, error=None):
        args = [sys.executable, "-B", str(SCRIPT), action, "plan.json", "out"]
        if rows is not None:
            (self.root / "answers.json").write_text(json.dumps(rows))
            args.append("answers.json")
        result = subprocess.run(args, cwd=self.root, text=True, capture_output=True)
        if error:
            self.assertNotEqual(result.returncode, 0)
            self.assertIn(error, result.stderr)
        else:
            self.assertEqual(result.returncode, 0, result.stderr)
            if result.stdout:
                return json.loads(result.stdout)

    def test_only_unannotated_pixels_and_closed_context_leave_first(self):
        first = self.out / "first"
        self.assertFalse((self.out / "directed").exists())
        index = json.loads((first / "index.json").read_bytes())
        self.assertEqual(set(index), set(self.key))
        self.assertEqual({p.name for p in first.iterdir()}, {"index.json"} | {t + "-front.png" for t in index})
        for token, item in index.items():
            self.assertRegex(token, r"^[0-9a-f]{32}$")
            self.assertEqual(item, {"class": "entity", "edition": 64, "views": {"front": token + "-front.png"}})
            with Image.open(first / item["views"]["front"]) as image:
                self.assertEqual(image.info, {})
                self.assertEqual(image.size, (48, 48))
                self.assertEqual(image.getpixel((16, 16)), (255, 165, 0) if token == self.token else (0, 0, 0))
        for path in first.iterdir():
            for hint in (SECRET, "candidate", "control", "master.png", "studio"):
                self.assertNotIn(hint.encode(), path.read_bytes())

    def test_followup_cannot_backfill_a_missed_defect(self):
        row = {"case": self.token, "view": "front", "phase": "directed", "status": "defect",
               "observation": "One eye.", "expected": "Two eyes.", "severity": "visible",
               "confidence": "high", "region": [4, 4, 8, 8]}
        self.cli("direct", [row], "wrong review phase")
        self.cli("direct", self.first)
        self.cli("direct", self.first, "once")
        self.cli("report", [dict(row, region=[0, 0, 25, 8])], "outside image")
        self.cli("report", [dict(row, view="side")], "no exported view")
        result = self.cli("report", [row])["cases"]
        case = result[self.token]
        self.assertEqual(case["first"]["findings"][0]["status"], "observed")
        self.assertEqual(case["first"]["unassessed"], ["side"])
        self.assertEqual(case["directed"]["findings"][0]["screen_region"], [16, 16, 20, 20])
        self.assertEqual(next(r for r in result.values() if r["answer"] == "control")["directed"]["unassessed"],
                         ["front"])
        (self.out / "first-responses.json").write_text("[]")
        self.cli("report", error="changed responses")

    def test_drift_invalidates_runtime_independently(self):
        self.cli("direct", self.first)
        self.assertEqual(self.cli("report")["cases"][self.token]["source_review"], "current")
        spec = self.plan["cases"][self.name]
        plan = self.root / "plan.json"

        def stale(source="current"):
            result = self.cli("report")
            self.assertEqual(result["status"], "stale")
            case = result["cases"][self.token]
            self.assertEqual((case["source_review"], case["runtime"]), (source, "stale"))
            self.assertNotIn("first", case)

        for key, change in (("scene", "wall"), ("state", "held"), ("edition", 16), ("required", ["front"]),
                            ("model", {"id": "other", "file": "model"}), ("crops", {"front": [0, 0, 5, 5]})):
            before, spec[key] = spec[key], change
            plan.write_text(json.dumps(self.plan))
            stale()
            spec[key] = before
        plan.write_text(json.dumps(self.plan))
        for filename in ("model", "renderer", self.name + ".json", self.name + ".png",
                         self.name + ".zip", "master.png"):
            path = self.root / filename
            data = path.read_bytes()
            path.write_bytes(data + b" ")
            stale("stale" if filename == "master.png" else "current")
            path.write_bytes(data)
        with ZipFile(self.root / spec["pack"], "w") as pack:
            pack.write(self.root / (self.name + ".png"), MEMBER)
        stale()
        self.cli("direct", self.first, "stale runtime")

    def test_exact_member_and_sidecar_and_missing_capture(self):
        record = self.key[self.token]["record"]
        with ZipFile(self.root / (self.name + ".zip")) as pack:
            self.assertEqual(record["png"], hashlib.sha256(pack.read(MEMBER)).hexdigest())
            self.assertEqual(record["mcmeta"], hashlib.sha256(pack.read(MEMBER + ".mcmeta")).hexdigest())
        self.cli("direct", self.first)
        (self.root / (self.name + ".json")).unlink()
        result = self.cli("report")["cases"][self.token]
        self.assertEqual(result["runtime"], "stale")
        self.assertEqual(result["source_review"], "current")

    def test_no_source_credit_from_runtime_or_abstention(self):
        self.plan["source_events"][0]["stage"] = "in_game"
        (self.root / "plan.json").write_text(json.dumps(self.plan))
        unseen = dict(self.first[0], case=self.token, status="unassessed", observation="Unclear.")
        self.cli("direct", self.first + [unseen, dict(unseen, view="side")])
        row = self.cli("report")["cases"][self.token]
        self.assertEqual(row["source_review"], "unassessed")
        self.assertEqual(row["first"]["unassessed"], ["front", "side"])
        self.assertEqual(len(row["first"]["findings"]), 3)

    def test_control_match_and_file_integrity(self):
        self.out.rename(self.root / "prior")
        spec = self.plan["cases"][self.name]
        spec["required"] = ["front"]
        (self.root / "plan.json").write_text(json.dumps(self.plan))
        self.cli("prepare", error="matched control")
        spec["state"] = "other"
        (self.root / "plan.json").write_text(json.dumps(self.plan))
        self.cli("prepare", error="context mismatch")
        (self.root / "prior").rename(self.out)
        (self.out / "first/note.txt").write_text(SECRET)
        self.cli("direct", self.first, "changed first")


if __name__ == "__main__":
    unittest.main()
