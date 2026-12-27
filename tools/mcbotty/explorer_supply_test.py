"""Offline receipts for both Explorer fixtures with fixed-order extraction (#232)."""
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
import explorer_supply as run  # noqa: E402


def barrel(copper, iron=0):
    slots = []
    if iron:
        slots.append(f'{{count: {iron}, Slot: 1b, id: "minecraft:iron_ingot"}}')
    for slot in (0, *range(2 if iron else 1, 27)):
        if copper <= 0:
            break
        slots.append(f'{{count: {min(copper, 64)}, Slot: {slot}b, id: "minecraft:copper_ingot"}}')
        copper -= 64
    return "[" + ", ".join(slots) + "]"


BEFORE = dict(stage="before", supply=barrel(12, 5), receiver="[]", exit="{item: {west: {InsertChannel: 12b}}}",
              ports="{item: {south: {InsertChannel: 2b}, north: {ExtractChannel: 4b, RoundRobin: 0b, Extract: 1b}}}",
              rule='[{Speed: 3b, ExtractChannel: 11b, Target: "up", Priority: 7, InsertChannel: 3b, Rule: 3}]')
SAVED = dict(BEFORE, stage="saved", supply=barrel(0, 5), receiver=barrel(12),
             rule=BEFORE["rule"].replace("InsertChannel: 3b", "InsertChannel: 4b"))


class ExplorerSupplyTest(unittest.TestCase):
    def test_one_edit_and_five_full_pulls_then_drain(self):
        run.verify_fixture(BEFORE)
        run.verify(BEFORE, dict(BEFORE, stage="staged"), 0)
        run.verify(BEFORE, SAVED, 1)
        run.verify(BEFORE, dict(SAVED, supply=barrel(26 * 64, 5)), 1, 26)
        run.verify(BEFORE, dict(SAVED, supply=barrel(21 * 64, 5), receiver=barrel(332)), 6, 26)
        run.verify(BEFORE, dict(SAVED, receiver=barrel(1676)), 27, 26)

    def test_rejects_incorrect_stocks_even_if_the_sum_matches(self):
        for source, received in ((barrel(1, 5), barrel(11)), (barrel(0, 4), barrel(12)), (barrel(0, 5), barrel(13)),
                                 (barrel(0, 5), barrel(12, 1).replace("minecraft:iron_ingot", "other:metal"))):
            with self.subTest(source=source, received=received), self.assertRaises(SystemExit):
                run.verify(BEFORE, dict(SAVED, supply=source, receiver=received), 1)


if __name__ == "__main__":
    unittest.main()
