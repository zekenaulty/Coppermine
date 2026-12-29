"""Reopen fixed snapshots at real process exits. No order execution or repair engine."""

import json
import subprocess
import sys
import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Barrier, Lock

from cases import ARRIVED, EDGES, EXPECTED, FILES, USED, WITHDRAWN, mixed_saves


def fixture(image):
    """Give each synthetic participant the same generation, even for zero delta."""
    r = EXPECTED[image]
    parts = {
        "north": dict(total=image.north, lot_units=r.source_lot),
        "book": dict(stamps=r.stamps, transit=r.transit, account=r.account, received=r.received, held=r.held),
        "west": dict(booked=r.booked, local=r.local, free=r.free, spent=r.spent),
        "witness": {},
    }
    return {name: json.dumps(dict(lot="ford-A", phase=image.book, **fields)).encode()
            for name, fields in parts.items()}


def read(root):
    return {name: (root / name).read_bytes() for name in FILES}


def replace_files(root, files):
    for name, data in files.items():
        pending = root / "pending"
        pending.write_bytes(data)
        pending.replace(root / name)


def openings(files):
    """Offline oracle. Which *exact* known complete publication did we reopen?"""
    return [i for i in EXPECTED if files == fixture(i)]


# The child has only a list of whole-file replacements and a working directory
# supplied by the test. No input path or server. Exit without normal unwinding.
PUBLISH = """
from pathlib import Path
import json, os, sys
for name, data in json.load(sys.stdin):
    p = Path("pending")
    p.write_bytes(data.encode())
    p.replace(name)
os._exit(73)
"""


def exit_after(root, after, *names):
    payload = json.dumps([(n, after[n].decode()) for n in names])
    return subprocess.run([sys.executable, "-I", "-B", "-c", PUBLISH],
                          cwd=root, input=payload, text=True, timeout=10).returncode


class ReopenChecks(unittest.TestCase):
    def test_independently_saved_files(self):
        snapshots = {i: fixture(i) for i in EXPECTED}
        trials = list(mixed_saves(snapshots))
        self.assertEqual(len(trials), 16 + 6 * 16)
        self.assertEqual(sum(state is None for _, _, state in trials), 12 + 6 * 14)
        for name, files, state in trials:
            with self.subTest(name=name):
                self.assertEqual(openings(files), [] if state is None else [state])
        for edge in EDGES:
            before, after = snapshots[edge.before], snapshots[edge.after]
            # Rolling all three locals back after acknowledgment remains visible.
            rollback = dict(before, witness=after["witness"])
            self.assertEqual(openings(rollback), [])
            # If even the separate witness rolls back, this is indistinguishable
            # from a genuine old save. Only the test retained the later evidence.
            self.assertEqual(openings(before), [edge.before])
            self.assertNotEqual(before["witness"], after["witness"])

    def test_second_exit_during_recovery(self):
        for edge in EDGES:
            before, after = fixture(edge.before), fixture(edge.after)
            other = "west" if edge.peer == "north" else "north"
            for first, second in (("book", edge.peer), (edge.peer, "book")):
                with self.subTest(action=edge.name, first=first), TemporaryDirectory() as tmp:
                    root = Path(tmp)
                    replace_files(root, before)
                    cached = read(root)
                    self.assertEqual(exit_after(root, after, "witness", first), 73)
                    reopened = read(root)
                    self.assertEqual(reopened, {**before, "witness": after["witness"], first: after[first]})
                    self.assertEqual(openings(reopened), [])
                    self.assertNotEqual(reopened, cached)
                    self.assertEqual(exit_after(root, after, second), 73)
                    again = read(root)
                    self.assertEqual(again, {**after, other: before[other]})
                    self.assertEqual(openings(again), [])
                    # Both active participants match, yet the third has not
                    # acknowledged this generation. A two-file check would open.
                    self.assertEqual((again[first], again[second]), (after[first], after[second]))
                    replace_files(root, {other: after[other]})
                    self.assertEqual(openings(read(root)), [edge.after])
                    self.assertNotEqual(read(root), cached)

    def test_two_promises_can_leave_one_perfect_image(self):
        # A deliberately broken control. Two distinct callers read the last lot
        # before either publishes. The lock covers writes in BOTH trials. Only
        # the second trial checks the originally authorized image inside it.
        for start, end, units in ((ARRIVED, WITHDRAWN, 16), (WITHDRAWN, USED, 12)):
            for recheck in (False, True):
                with self.subTest(command=end.book, recheck=recheck), TemporaryDirectory() as tmp:
                    root = Path(tmp)
                    replace_files(root, fixture(start))
                    both_quoted, writer = Barrier(2), Lock()

                    def attempt(request):
                        quote = read(root)
                        both_quoted.wait(timeout=10)
                        with writer:
                            if recheck and read(root) != quote:
                                return None
                            replace_files(root, fixture(end))
                            return request

                    with ThreadPoolExecutor(max_workers=2) as callers:
                        winners = set(callers.map(attempt, ("manual", "automation"))) - {None}
                    self.assertEqual(openings(read(root)), [end])
                    self.assertEqual(len(winners), 1 if recheck else 2)
                    self.assertEqual(len(winners) * units > 16, not recheck)

    def test_delayed_repair_after_another_caller_finishes_and_spends(self):
        # One caller plans the missing West write. While it waits, a second
        # finishes the exact same repair and the recipient uses twelve.
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            target, spent = fixture(WITHDRAWN), fixture(USED)
            replace_files(root, dict(target, west=fixture(ARRIVED)["west"]))
            queued = read(root)
            self.assertEqual(openings(queued), [])
            replace_files(root, {"west": target["west"]})
            self.assertEqual(openings(read(root)), [WITHDRAWN])
            replace_files(root, spent)
            self.assertNotEqual(read(root), queued)
            # Deliberately force the obsolete write. Checking the balance on
            # the local file alone would expose twelve already spent units.
            replace_files(root, {"west": target["west"]})
            conflict = read(root)
            self.assertEqual(openings(conflict), [])
            self.assertEqual(json.loads(conflict["west"])["local"], 16)
            self.assertEqual(json.loads(conflict["book"])["received"], 16)
            self.assertEqual(EXPECTED[USED].local, 4)
