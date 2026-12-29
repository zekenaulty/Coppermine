"""Private fixtures only. Run from this directory with python3 -B test_pilot.py."""
import json
from multiprocessing import get_context
import unittest

from pilot import ACK, BAGS, CREDIT, CUTS, EMPTY, EXPECTED, FITTED, RETURNED, interrupted


def files(folder):
    return {entry.name: entry.read_bytes() for entry in folder.iterdir()}


def cold_read(trial, pipe):
    pipe.send(trial.inspect())


class ReturnTest(unittest.TestCase):
    def restart(self, trial, expected):
        before = files(trial.world)
        report = trial.inspect()
        self.assertEqual(report.verdict, expected)
        journal = files(trial.log)
        self.assertEqual("hold" in journal, expected == "HOLD")
        context = get_context("spawn")
        receive, send = context.Pipe(duplex=False)
        with receive, send:
            reader = context.Process(target=cold_read, args=(trial, send))
            reader.start()
            reader.join()
            self.assertEqual(reader.exitcode, 0)
            self.assertEqual(receive.recv(), report)
        self.assertEqual(files(trial.world), before)
        self.assertEqual(files(trial.log), journal)
        return report

    def test_cuts(self):
        # fitted, maker, buddy, witnessed debit, witnessed return, unmatched debit, ack
        rows = {
            "before_debit": (1, 2, 1, 0, 0, 0, 0),
            "after_debit":  (0, 2, 1, 1, 0, 1, 0),
            "stock_only":   (1, 2, 2, 0, 0, 0, 0),
            "player_first": (1, 2, 2, 0, 1, 0, 0),
            "before_ack":   (0, 2, 2, 1, 1, 0, 0),
            "redirect":     (0, 2, 2, 1, 0, 1, 0),
            "complete":     (0, 2, 2, 1, 1, 0, 1),
        }
        self.assertEqual(set(CUTS), rows.keys())
        for cut, expected in rows.items():
            with self.subTest(cut=cut), interrupted(cut) as trial:
                verdict = "CONFIRMED" if cut == "complete" else "HOLD"
                result = self.restart(trial, verdict)
                self.assertEqual(result[1:], expected)
                if cut == "redirect":
                    observed = json.loads((trial.log / "credit").read_bytes())[2]
                    self.assertEqual(observed["recipient"], "maker")
                    self.assertEqual(observed["after"]["maker"], 3)
                if verdict == "CONFIRMED":
                    self.assertEqual(result.fitted + result.maker + result.buddy, 4)
            self.assertFalse(trial.world.parent.exists())

    def test_duplicate_then_conflicting_recipient(self):
        with interrupted("complete") as trial:
            before = files(trial.world), files(trial.log)
            for key, value in EXPECTED.items():
                self.assertEqual(trial.replay(key, trial.encode(key, value)), "duplicate")
            self.restart(trial, "CONFIRMED")
            self.assertEqual((files(trial.world), files(trial.log)), before)
            wrong = trial.encode("credit", dict(CREDIT, recipient="maker"))
            self.assertEqual(trial.replay("credit", wrong), "HOLD")
            self.assertEqual(trial.replay("credit", before[1]["credit"]), "duplicate")
            self.restart(trial, "HOLD")
            self.assertEqual(files(trial.world), before[0])

    def test_late_receipts_cannot_clear_disputes(self):
        for cut, key in (("after_debit", "credit"), ("before_ack", "ack")):
            with self.subTest(cut=cut), interrupted(cut) as trial:
                self.restart(trial, "HOLD")
                before = files(trial.world), files(trial.log)
                self.assertEqual(trial.replay(key, trial.encode(key, EXPECTED[key])), "HOLD")
                self.restart(trial, "HOLD")
                self.assertEqual((files(trial.world), files(trial.log)), before)

    def test_foreign_and_late_receipts_before_first_read(self):
        with interrupted("before_ack") as trial, interrupted("complete") as other:
            self.assertEqual(trial.replay("credit", files(other.log)["credit"]), "HOLD")
            self.restart(trial, "HOLD")
        with interrupted("before_ack") as trial:
            self.assertEqual(trial.replay("ack", trial.encode("ack", ACK)), "HOLD")
            self.restart(trial, "HOLD")

    def test_restore_and_replay_against_stale_or_different_saves(self):
        for key, saved in (("source", FITTED), ("stock", BAGS),
                           ("source", dict(EMPTY, revision=9)), ("stock", dict(RETURNED, maker=1, buddy=3)),
                           ("source", dict(EMPTY, arm="other")), ("stock", dict(RETURNED, buddy=2.0))):
            with self.subTest(saved=saved), interrupted("complete") as trial:
                trial.checkpoint(key, saved)
                self.assertEqual(trial.replay("ack", trial.encode("ack", ACK)), "duplicate")
                self.restart(trial, "HOLD")
                trial.checkpoint(key, EMPTY if key == "source" else RETURNED)
                self.restart(trial, "HOLD")

    def test_unload_then_reload(self):
        with interrupted("complete") as trial:
            before = files(trial.world)
            detached = trial.world.parent / "unloaded"
            source = trial.world / "source"
            source.rename(detached)
            unloaded = self.restart(trial, "HOLD")
            self.assertIsNone(unloaded.fitted)
            detached.rename(source)
            self.restart(trial, "HOLD")
            self.assertEqual(files(trial.world), before)

    def test_missing_and_torn_evidence(self):
        for key in ("source", "stock", *EXPECTED):
            for missing in (True, False):
                with self.subTest(key=key, missing=missing), interrupted("complete") as trial:
                    path = (trial.world if key in ("source", "stock") else trial.log) / key
                    if missing:
                        path.unlink()
                    else:
                        path.write_bytes(path.read_bytes()[:-1])
                    self.restart(trial, "HOLD")
                    self.assertEqual(path.exists(), not missing)


if __name__ == "__main__":
    unittest.main()
