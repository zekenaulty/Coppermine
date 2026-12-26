"""Offline #402 reconstruction from a synthetic unfiltered four-chip, one-dust trial."""
import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import ui

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
from incident_basin import CHIPS, DUST, QUARTZ, SEAL, hud_frames, reconstruct  # noqa: E402

RECIPE = "coppermine:quartz_from_quartz_chips"


class HudReceipts(unittest.TestCase):
    @patch("incident_basin.time.sleep")
    @patch("builtins.print")
    def test_delayed_frames_have_actions_and_tick_bounds(self, *_):
        png = b"\x89PNG\r\n\x1a\n"
        replies = []
        for start in (20, 40):
            replies.extend([(200, {"window": {"active": True}}), (200, {"world": {"game_time": start}}),
                            (200, png), (200, {"world": {"game_time": start + 1}})])
        with tempfile.TemporaryDirectory() as folder, patch.object(ui.mcbotty.Bridge, "call", side_effect=replies):
            evidence = Path(folder) / "evidence"
            session = ui.Session(folder, evidence)
            self.assertEqual(len(hud_frames(session, "trial", 0)), 2)
            actions = [json.loads(line) for line in (evidence / "actions.jsonl").read_text().splitlines()]
            self.assertEqual([a["image"] for a in actions], ["trial-mark.png", "trial-confirm.png"])
            for receipt, tick in zip(actions, (20, 40)):
                image = evidence / receipt["image"]
                self.assertEqual(image.read_bytes(), png)
                details = json.loads(image.with_suffix(".json").read_text())
                self.assertEqual(details["action"], receipt["action"])
                self.assertEqual((details["game_time_before"], details["game_time_after"]), (tick, tick + 1))


def state(chips=0, dust=0, basin=None, quartz=6, output=None, rpm=0):
    stacks = [(0, CHIPS, chips), (1, DUST, dust), (4, QUARTZ, quartz), (5, SEAL, 1), (6, "minecraft:clay_ball", 3)]
    return {"in": basin or {}, "out": output or {}, "drops": {}, "overflow": {}, "filter": "", "rpm": rpm,
            "player": {item: n for _, item, n in stacks if n},
            "slots": [dict(slot=i, item=item, count=n) for i, item, n in stacks if n]}


class IncidentReconstruction(unittest.TestCase):
    def setUp(self):
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.bundle = Path(scratch.name) / "ABC234"
        self.bundle.mkdir()
        self.identity = dict(schema=1, session_id="ABC234DEF567", incident_id=self.bundle.name)
        self.rows = []

        def add(tick, kind, snapshot, phase="result", outcome="observed", **extra):
            seq = len(self.rows) + 1
            action = seq - 1 if kind == "apply" and phase == "result" else seq
            self.rows.append(dict(**self.identity, side="server", seq=seq, tick=tick, kind=kind,
                                  phase=phase, outcome=outcome, action_id=str(action),
                                  evidence=dict(state=snapshot, **extra)))

        load = {CHIPS: 4, DUST: 1}
        before = state(basin=load, rpm=32)
        after = state(basin={DUST: 1}, output={QUARTZ: 1}, rpm=32)
        collected = state(dust=1, quartz=7)
        add(1, "baseline", state(4, 1))
        add(5, "state", state(dust=1, basin={CHIPS: 4}))
        add(10, "state", state(basin=load))
        for tick in range(20, 50, 8):
            add(tick, "crank", before, outcome="accepted", face="east", hand="MAIN_HAND")
        add(50, "apply", before, "pre", "pending", recipe=RECIPE)
        add(50, "apply", after, "result", "committed", recipe=RECIPE)
        for tick in range(52, 80, 8):
            add(tick, "crank", after, outcome="accepted", face="east", hand="MAIN_HAND")
        add(90, "state", collected)
        add(91, "bookmark", collected, outcome="queued", client_tick=85)
        add(191, "end", collected)

    def write(self, gaps=None):
        data = b"".join(json.dumps(row).encode() + b"\n" for row in self.rows)
        manifest = dict(**self.identity, profile="expert", press_facing="east", allow_square_compaction=True,
                        partial=bool(gaps), gaps=gaps or [], records=len(self.rows), coppermine_sha256="a" * 64,
                        events_sha256=hashlib.sha256(data).hexdigest())
        (self.bundle / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
        (self.bundle / "events.jsonl").write_bytes(data)
        (self.bundle / "timeline.txt").write_text("Synthetic uneven trial\n", encoding="utf-8")

    def test_reconstructs_competing_conversion_and_stack_growth(self):
        self.write()
        report = reconstruct(self.bundle)
        self.assertEqual((report["case"], report["recipe"], report["apply_tick"]), ("uneven", RECIPE, 50))
        self.assertEqual((report["before"][QUARTZ], report["after"][QUARTZ], report["after"][DUST]), (6, 7, 1))
        self.assertTrue(report["test"].endswith(".oneSealsWorthWithExtraChipsIsRecordedAndConserved"))

    def test_rejects_tampering(self):
        self.write()
        events = self.bundle / "events.jsonl"
        events.write_bytes(events.read_bytes().replace(b"committed", b"refused"))
        with self.assertRaisesRegex(RuntimeError, "digest mismatch"):
            reconstruct(self.bundle)

    def test_rejects_reported_gaps(self):
        self.write(["history_expired"])
        with self.assertRaisesRegex(RuntimeError, "incomplete incident"):
            reconstruct(self.bundle)

    def test_rejects_unreported_sequence_gap(self):
        del self.rows[3]
        self.write()
        with self.assertRaisesRegex(RuntimeError, "discontinuous incident"):
            reconstruct(self.bundle)

    def test_rejects_missing_outcome_even_with_valid_digest_and_sequence(self):
        self.rows = [row for row in self.rows if row["outcome"] != "committed"]
        for seq, row in enumerate(self.rows, 1):
            row.update(seq=seq, action_id=str(seq))
        self.write()
        with self.assertRaisesRegex(RuntimeError, "missing or unexpected actions"):
            reconstruct(self.bundle)
