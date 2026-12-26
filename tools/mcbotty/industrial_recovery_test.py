"""Checks for the stopped-world side of the dedicated industrial recovery probe."""
from collections import Counter
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
from industrial_recovery import RAW, TOTAL, check_disk, check_reopen, line, saved_stock


class RecoveryTest(unittest.TestCase):
    def test_only_quantities_and_physical_items_count(self):
        raw = {"id": RAW, "count": 1}
        tag = {"TableDrawerGroups": [{"Type": raw, "Quantity": 8}],
               "WashProducts": [{"id": line.WASHED, "count": 6}],
               "KilnBay": {"Items": [{"id": line.WASHED, "count": 9}]},
               "HeatProducts": [{"id": line.IRON, "count": 2}]}
        self.assertEqual(saved_stock(tag), {RAW: 8, line.WASHED: 15, line.IRON: 2})
        for malformed in ({"Quantity": 4}, {"id": RAW}, {"Type": raw, "Quantity": -1},
                          {"TableDrawerGroups": [{"Type": raw, "Slot": 0}]}):
            with self.assertRaises(RuntimeError):
                saved_stock(malformed)

    def test_full_bags_must_drop_then_recover_once(self):
        players = [dict(filler=2304, bag={}, other={}) for _ in range(2)]
        row = dict(players=players, units=TOTAL, drops={RAW: 128})
        check_disk(row, "carried", True, {})
        with self.assertRaises(RuntimeError):
            check_disk(row, "return_1", True, {})
        for p in players:
            p.update(filler=2240, bag={RAW: 64})
        row["drops"] = {}
        live = {"players": {"a": {"bag": {RAW: 64}}, "b": {"bag": {RAW: 64}}}}
        check_disk(row, "return_1", True, live)
        # One pile may already have fallen into the running plant's top intake.
        players[1]["bag"] = {}
        with self.assertRaises(RuntimeError):
            check_disk(row, "return_1", True, live)
        live["players"]["b"]["bag"] = {}
        check_disk(row, "return_1", True, live)
        players[0]["other"] = {RAW: 64}
        with self.assertRaises(RuntimeError):
            check_disk(row, "return_2", True, live)

    def test_failed_checkpoint_is_for_diagnostic_replay_only(self):
        row = dict(phase="disk_carried", error="failed balance")
        with self.assertRaises(RuntimeError):
            check_reopen(row, "first", False)
        check_reopen(row, "first", True)
        with self.assertRaises(RuntimeError):
            check_reopen(row, "second", True)

    def test_hard_stop_requires_the_exact_saved_lane_contents_and_tick(self):
        job = dict(wash=10, heat=25, bay=True)
        checkpoint = dict(tick=21, feeds=[{RAW: 512}] * 2, machines=[dict(stock={}, **job)] * 2,
                          buffers=[{}, {}], sinks=[{}, {}], shared={})
        by_pos = {pos: {} for pos in [line.TABLE, *line.SINKS]}
        for z in line.LANES:
            for x in (98, 100, 102):
                by_pos[f"{x} 100 {z}"] = Counter({RAW: 512}) if x == 98 else Counter()
        players = [dict(filler=0, bag={}, other={RAW: 64}, cursor={RAW: 64}) for _ in range(2)]
        row = dict(tick=21, chunk_tick=21, blocks=by_pos, jobs=[job, job], players=players, drops={}, units=TOTAL)
        check_disk(row, "carried", False, checkpoint)
        with self.assertRaises(RuntimeError):
            check_disk(row, "return_1", False, checkpoint)
        for change in (dict(tick=23), dict(chunk_tick=23), dict(units=TOTAL-256), dict(units=TOTAL+256),
                       dict(players=[dict(players[0], cursor={}), players[1]]),
                       dict(jobs=[dict(job, heat=26), job])):
            with self.assertRaises(RuntimeError):
                check_disk({**row, **change}, "carried", False, checkpoint)
        by_pos["98 100 100"][RAW] -= 1
        by_pos["98 100 104"][RAW] += 1
        with self.assertRaises(RuntimeError):
            check_disk(row, "carried", False, checkpoint)


if __name__ == "__main__":
    unittest.main()
