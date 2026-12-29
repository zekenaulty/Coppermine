"""K3 counterexamples against the K2 fixture. No K3 code is imported here."""

import json
import subprocess
import sys
from collections import Counter
from itertools import permutations
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase

from expectations import (A, B, C, D, Benefit, CASES, EMPTY, FOUR_A, FOUR_B, RACES, WEST, check)
from scripts.k2.replay import command, snapshot, substitute, trace
from scripts.k2.seal import Vault


def tiles(grants):
    """Each placement counts, including two placements of the same unit."""
    return Counter((g.holder, unit) for g in grants for unit in g.units)


class IndependentCases(TestCase):
    def test_predicted_custody_at_every_observation(self):
        for case, steps in CASES.items():
            for name, result in steps:
                with self.subTest(case=case, step=name):
                    placed = tiles(result.effects)
                    self.assertTrue(all(n == 1 for n in placed.values()))
                    self.assertTrue(all(h == WEST and 0 <= u < 16 for h, u in placed))
                    self.assertEqual(result.timely, 16)
                    if result.available is None:
                        self.assertEqual((result.room, result.covers_eight), (None, None))
                    else:
                        self.assertEqual(result.available + placed.total(), 16)
                        self.assertEqual(result.room, placed.total())
                        self.assertEqual(result.covers_eight, min(8, result.available))
                    check(result, *result)

    def test_order_predictions(self):
        # G and F are mutually exclusive. B can succeed on its first try
        # only after F has won. Otherwise let it retry after both have run.
        self.assertEqual(set(RACES), {"".join(p) for p in permutations("GFB")})
        for order, (first, final) in RACES.items():
            with self.subTest(order=order):
                g, f, b = map(order.index, "GFB")
                self.assertEqual(first, A if g < f else B if f < b else None)
                self.assertEqual(final, A if g < f else B)

    def test_balanced_but_unusable_effects_fail(self):
        for bad in ((A, A), (B,), (A._replace(holder="another guild"),),
                    (A._replace(units=(*range(11), 11, 11)),)):
            with self.assertRaises(AssertionError):
                check(FOUR_A, bad, 4, 12, 4, 16)

    def test_four_more_tiles_can_hide_two_double_uses(self):
        # Route two histories through the *same* quantity-only K2 debit.
        # Independently label which units reached the consumer in each.
        with TemporaryDirectory() as tmp:
            root = Path(tmp) / "lot"
            _, saves = trace(root, ("send", "arrive", "withdraw", "spend"))
            observations = []
            for last in (C, D):
                substitute(root, saves[-1])
                vault = Vault(root)
                command(vault, "spend", amount=len(last.units))
                view = Vault(root).view(WEST)
                self.assertEqual((view["available"], view["room"], view["timely"]), (0, 16, 16))
                self.assertEqual(tiles((A, last)).total(), 16)
                observations.append(snapshot(root))
            self.assertEqual(*observations)
            good, bad = tiles((A, C)), tiles((A, D))
            self.assertEqual(len(good), 16)
            self.assertEqual(len(bad), 14)
            self.assertEqual(bad - good, Counter({(WEST, 10): 1, (WEST, 11): 1}))
            self.assertEqual(good - bad, Counter({(WEST, 14): 1, (WEST, 15): 1}))
            check(EMPTY, (A, C), 0, 16, 0, 16)
            with self.assertRaises(AssertionError):
                check(EMPTY, (A, D), 0, 16, 0, 16)

    def test_negative_read_without_fence_is_insufficient(self):
        # Broken schedule. The old command already has permission to act,
        # but no placement yet. The observer sees none and allows B.
        with TemporaryDirectory() as tmp:
            root = Path(tmp) / "lot"
            _, saves = trace(root, ("send", "arrive", "withdraw"))
            delayed, effects = A, []
            self.assertEqual(tiles(effects).total(), 0)
            substitute(root, saves[-1])
            command(Vault(root), "spend", amount=len(B.units))
            effects.append(B)
            committed = snapshot(root)
            check(FOUR_B, effects, 4, 12, 4, 16)
            # Late external work bypasses the now-current local files.
            effects.append(delayed)
            self.assertEqual(snapshot(root), committed)
            self.assertEqual(Vault(root).view(WEST)["available"], 4)
            self.assertEqual(tiles(effects).total(), 24)
            with self.assertRaises(AssertionError):
                check(FOUR_B, effects, 4, 12, 4, 16)

    def test_observer_cannot_distinguish_split_outcomes(self):
        # Two physical files stand for a deliberately split external intent
        # and an unobservable effect. Stop a private writer on either side.
        child = """
import os, sys
from pathlib import Path
Path("intent").write_bytes(sys.stdin.buffer.read())
if sys.argv[1] == "after":
    Path("tiles").write_bytes(Path("intent").read_bytes())
os._exit(73)
"""
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            local = root / "lot"
            _, images = trace(local, ("send", "arrive", "withdraw", "spend"))
            seen = []
            for cut in ("before", "after"):
                place = root / cut
                place.mkdir()
                substitute(local, images[-1])
                out = subprocess.run([sys.executable, "-I", "-B", "-c", child, cut],
                                     input=json.dumps(A).encode(), cwd=place, timeout=10)
                self.assertEqual(out.returncode, 73)
                substitute(local, images[-2])
                seen.append((snapshot(local), (place / "intent").read_bytes()))
                self.assertEqual(Vault(local).view(WEST)["available"], 16)
                # Only the independent observer can inspect this effect.
                physical = place / "tiles"
                effects = []
                if physical.exists():
                    key, holder, units = json.loads(physical.read_bytes())
                    effects.append(Benefit(key, holder, tuple(units)))
                for _, held in CASES["split " + cut + " effect"]:
                    check(held, effects, None, None, None, 16)
            self.assertEqual(*seen)
