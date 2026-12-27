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
    def test_mode_change_requires_confirmation_from_the_server(self):
        for mode in ("adventure", "survival"):
            commands = []

            def answer(command):
                commands.append(command)
                return "Set game mode" if command.startswith("gamemode ") else "Test failed"

            with self.subTest(mode=mode), self.assertRaisesRegex(SystemExit, mode):
                run.peer_mode(answer, "Guest", mode)
            self.assertEqual(commands, [f"gamemode {mode} Guest", f"execute if entity @a[name=Guest,gamemode={mode}]"])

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


class ExplorerCopyTest(unittest.TestCase):
    south = ('{InsertFilter: {Items: [{count: 1, Slot: 0b, id: "minecraft:copper_ingot"}]}, Speed: 3b, '
             'ExtractChannel: 11b, Target: "up", Priority: 7, InsertChannel: 4b, Extract: 1b, Rule: 3, '
             'Insert: 1b, Domain: "item", Arm: "south"}')
    north = ('{ExtractChannel: 4b, Target: "south", RoundRobin: 0b, Extract: 1b, Rule: 1, '
             'Insert: 0b, Domain: "item", Arm: "north"}')
    drained = dict(SAVED, stage="drained", receiver=barrel(1676), rule=f"[{south}]")
    copied = dict(drained, stage="copy", rule=f"[{north}, {south}]")

    def test_accepts_either_rule_order_and_reordered_copy_fields(self):
        reversed_fields = "{" + ", ".join(reversed(self.north[1:-1].split(", "))) + "}"
        for rule in (self.copied["rule"], f"[{self.south}, {reversed_fields}]"):
            with self.subTest(rule=rule):
                run.verify_copy(self.drained, dict(self.copied, rule=rule))

    def test_rejects_changes_outside_the_copy(self):
        for change in (dict(supply=barrel(0, 4)), dict(receiver=barrel(1675)),
                       dict(ports=self.drained["ports"].replace("RoundRobin: 0b", "RoundRobin: 1b")),
                       dict(exit=self.drained["exit"].replace("12b", "13b")),
                       dict(rule=self.copied["rule"].replace("Priority: 7", "Priority: 6")),
                       dict(rule=self.copied["rule"].replace("copper_ingot", "iron_ingot"))):
            with self.subTest(change=change), self.assertRaises(SystemExit):
                run.verify_copy(self.drained, dict(self.copied, **change))

    def test_requires_one_original_and_exactly_one_well_formed_copy(self):
        for rule in (self.drained["rule"], f"[{self.north}]", f"[{self.south}, {self.south}]",
                     f"[{self.north}, {self.south}, {self.north}]", f"[{self.south}, {self.north[:-1]}]"):
            with self.subTest(rule=rule), self.assertRaises(SystemExit):
                run.verify_copy(self.drained, dict(self.copied, rule=rule))

    def test_rejects_altered_missing_duplicate_or_extra_copy_fields(self):
        for old, new in (("ExtractChannel: 4b", "ExtractChannel: 3b"), ('Target: "south"', 'Target: "up"'),
                         ("RoundRobin: 0b", "RoundRobin: 1b"), ("Extract: 1b", "Extract: 0b"),
                         ("Rule: 1", "Rule: 2"), ("Insert: 0b", "Insert: 1b"),
                         ('Domain: "item"', 'Domain: "fluid"'), ('Arm: "north"', 'Arm: "south"'),
                         ("Insert: 0b, ", ""), ("Rule: 1", "Rule: 1, Rule: 1"), ("Rule: 1", "Rule: 1, Speed: 3b")):
            copy = self.north.replace(old, new)
            with self.subTest(copy=copy), self.assertRaises(SystemExit):
                run.verify_copy(self.drained, dict(self.copied, rule=f"[{copy}, {self.south}]"))


if __name__ == "__main__":
    unittest.main()
