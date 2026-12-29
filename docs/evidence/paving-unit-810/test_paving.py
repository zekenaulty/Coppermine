"""The observer can see effects that the settlement code cannot read."""

from dataclasses import replace
from itertools import permutations
from pathlib import Path
import json
import subprocess
import sys
from tempfile import TemporaryDirectory
from unittest import TestCase

from paving import JOB, create, exclusive, free, Hold, repair, resolve, station, take
from replay import attempt, interrupted, observe, replay

CHILD = """
from pathlib import Path
import os, sys
from paving import JOB, Hold, repair, resolve, take
path, operation, stage = sys.argv[1:]
root = Path(path)
def cut(where):
    if where == stage:
        os._exit(71)
try:
    if operation == 'repair':
        repair(root, cut)
    elif operation == 'draw':
        take(root, 'drawer', 'D', cut)
    else:
        resolve(root, JOB, operation, cut)
except Hold:
    sys.exit(72)
"""


def child(root, operation, stage=""):
    return subprocess.run([sys.executable, "-B", "-c", CHILD, str(root), operation, stage],
                          cwd=Path(__file__).parent, timeout=10).returncode


class OneBrick(TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.tmp = Path(directory.name)

    def test_matching_images_opposite_accounting(self):
        records = replay()
        self.assertEqual(records["station"]["restart"], records["helper"]["restart"])
        for payer, quantity, free_units, used, payment in (
            ("station", 67, ("E", "F", "G"), "E", "D"),
            ("helper", 68, ("D", "E", "F", "G"), "D", "personal-1"),
        ):
            result = records[payer]
            self.assertEqual((result["restart"]["quantity"], result["restart"]["block"]), (68, "stone_bricks"))
            self.assertEqual(result["unknown"], ["held"] * 3)
            self.assertEqual((result["quantity"], result["free"]), (quantity, free_units))
            self.assertEqual(result["late"], "held")
            self.assertEqual(result["after"], free_units[1:])
            self.assertEqual(result["placements"], [(JOB.cell, payer, payment)])
            self.assertEqual(result["withdrawals"], [("one", used)])

    def test_builder_only_hold_exposes_the_same_brick(self):
        for payer in ("station", "helper"):
            root = self.tmp / payer
            interrupted(root, payer)
            # Negative control. An unguarded, authorized drawer withdraws from
            # physical stock without consulting the automation reserve or payer.
            stock = json.loads((root / "drawer").read_bytes())["quantity"]
            cursor = []
            while stock:
                cursor.append(min(stock, 64))
                stock -= cursor[-1]
                (root / "drawer").write_bytes(station(stock))
            paid = sum(row[1] == "station" for row in observe(root, "offline")["placements"])
            self.assertEqual(cursor, [64, 4])
            self.assertEqual(sum(cursor) + paid, 69 if payer == "station" else 68)

    def test_no_outcome_and_pending_are_both_unknown(self):
        root = self.tmp / "missing"
        interrupted(root, "helper")
        for _ in range(2):
            for action in ((free,), (repair,), (take, "earlier", "D"), (resolve, JOB, "paid")):
                with self.assertRaises(Hold):
                    action[0](root, *action[1:])
            self.assertEqual((root / "drawer").read_bytes(), station(68))
            self.assertFalse((root / "site.db").exists())
        (root / "offline").rename(root / "site.db")
        with self.assertRaises(Hold):
            repair(root)
        self.assertEqual(child(root, "draw"), 72)
        self.assertEqual(observe(root)["withdrawals"], [])
        resolve(root, JOB, "cancelled")
        self.assertEqual(len(repair(root)), 4)
        self.assertEqual(child(root, "draw"), 0)
        self.assertEqual(child(root, "paid"), 72)
        self.assertEqual(observe(root)["withdrawals"], [("drawer", "D")])

    def test_exit_on_both_sides_of_drawer_publication(self):
        for stage, quantity in (("staged", 68), ("published", 67)):
            root = self.tmp / stage
            interrupted(root, "station")
            (root / "offline").rename(root / "site.db")
            self.assertEqual(child(root, "repair", stage), 71)
            self.assertEqual((root / "drawer").read_bytes(), station(quantity))
            self.assertEqual(child(root, "draw"), 72)
            self.assertEqual(child(root, "paid"), 72)
            if quantity == 68:
                self.assertEqual(attempt(take, root, "unreconciled", "E"), "held")
            for _ in range(2):
                self.assertEqual(repair(root), ("E", "F", "G"))
            self.assertEqual((root / "drawer").read_bytes(), station(67))
            self.assertEqual(observe(root), dict(placements=[(JOB.cell, "station", "D")], withdrawals=[]))

    def test_separate_drawer_process_during_repair(self):
        root = self.tmp / "repair"
        interrupted(root, "station")
        (root / "offline").rename(root / "site.db")
        visited = []

        def probe(stage):
            visited.append(stage)
            self.assertEqual(child(root, "draw"), 72)
            self.assertEqual(child(root, "paid"), 72)

        repair(root, probe)
        self.assertEqual(visited, ["staged", "published"])
        self.assertEqual(take(root, "usable", "E"), "E")
        self.assertEqual(len(repair(root)), 2)

    def test_callback_and_cancellation_exits_on_empty_cell(self):
        # An occupied X must not be the reason the delayed attempt fails.
        for decision in ("paid", "cancelled"):
            for stage in ("deciding", "decided"):
                root = self.tmp / (decision + stage)
                create(root)
                self.assertEqual(child(root, decision, stage), 71)
                if stage == "deciding":
                    self.assertEqual(observe(root)["placements"], [])
                    self.assertEqual(child(root, "draw"), 72)
                    self.assertEqual(child(root, "paid"), 0)
                else:
                    self.assertEqual(child(root, "paid"), 72)
                paid = stage == "deciding" or decision == "paid"
                self.assertEqual(len(repair(root)), 3 if paid else 4)
                self.assertEqual(child(root, "draw"), 72 if paid else 0)
                effects = observe(root)
                self.assertEqual(len(effects["placements"]), int(paid))
                self.assertEqual(len(effects["withdrawals"]), int(not paid))

    def test_take_exits_rewind_and_duplicate(self):
        for stage in ("taking", "taken"):
            root = self.tmp / stage
            interrupted(root, "helper")
            (root / "offline").rename(root / "site.db")
            resolve(root, JOB, "cancelled")
            self.assertEqual(child(root, "draw", stage), 71)
            self.assertEqual(len(observe(root)["withdrawals"]), int(stage == "taken"))
            self.assertEqual(child(root, "draw"), 72 if stage == "taken" else 0)
            repair(root)
            (root / "drawer").write_bytes(station(68))
            self.assertEqual(child(root, "draw"), 72)
            self.assertEqual(len(repair(root)), 3)
            self.assertEqual(attempt(take, root, "drawer", "E"), "held")
            self.assertEqual(attempt(take, root, "other", "D"), "held")
            self.assertEqual(child(root, "paid"), 72)
            self.assertEqual(observe(root)["withdrawals"], [("drawer", "D")])

    def test_all_callback_cancel_and_draw_orders(self):
        for order in permutations(("paid", "cancelled", "draw")):
            root = self.tmp / "-".join(order)
            create(root)
            for action in order:
                if action == "draw":
                    attempt(take, root, "rival", "D")
                else:
                    attempt(resolve, root, JOB, action)
            repair(root)
            attempt(take, root, "rival", "D")
            self.assertEqual(attempt(resolve, root, JOB, "paid"), "held")
            winner = order.index("paid") < order.index("cancelled")
            effects = observe(root)
            self.assertEqual(len(effects["placements"]), int(winner))
            self.assertEqual(len(effects["withdrawals"]), int(not winner))
            self.assertEqual(repair(root), ("E", "F", "G"))

    def test_foreign_or_conflicting_evidence_stays_held(self):
        for field in vars(JOB):
            root = self.tmp / field
            create(root)
            changed = replace(JOB, **{field: 3 if field == "generation" else "other"})
            with self.assertRaises(Hold):
                resolve(root, changed, "paid")
            with exclusive(root) as db:
                db.execute("UPDATE intent SET binding=?, decision='paid'", (changed.key(),))
            self.assertEqual(attempt(repair, root), "held")
            self.assertEqual(attempt(take, root, "rival", "D"), "held")
            self.assertEqual((root / "drawer").read_bytes(), station(68))
        root = self.tmp / "contradiction"
        create(root)
        resolve(root, JOB, "paid")
        with exclusive(root) as db:
            db.execute("INSERT INTO intent VALUES (?, 'cancelled')", (JOB.key(),))
        self.assertEqual(attempt(repair, root), "held")
        self.assertEqual(child(root, "draw"), 72)
        self.assertEqual((root / "drawer").read_bytes(), station(68))

    def test_a_rewound_decision_is_outside_the_proof(self):
        # Negative control. Model a split ledger forgetting a placement that
        # survived. The old pending row now accepts a false cancellation.
        root = self.tmp / "split"
        interrupted(root, "station")
        (root / "offline").rename(root / "site.db")
        with exclusive(root) as db:
            db.execute("UPDATE intent SET decision='pending'")
        resolve(root, JOB, "cancelled")
        self.assertEqual(len(repair(root)), 4)
        self.assertEqual(take(root, "rival", "D"), "D")
        effects = observe(root)
        self.assertEqual(effects["placements"], [(JOB.cell, "station", "D")])
        self.assertEqual(effects["withdrawals"], [("rival", "D")])

    def test_unexplained_debit_is_never_credited(self):
        root = self.tmp / "lower"
        create(root)
        resolve(root, JOB, "paid")
        (root / "drawer").write_bytes(station(66))
        for _ in range(2):
            self.assertEqual(attempt(repair, root), "held")
            self.assertEqual(attempt(take, root, "rival", "E"), "held")
        self.assertEqual((root / "drawer").read_bytes(), station(66))
        self.assertEqual(observe(root)["withdrawals"], [])
