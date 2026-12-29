"""K1 counterexamples. Frozen observations only. No freight implementation or save access."""

import json
import subprocess
import sys
import tempfile
import unittest
from collections import Counter
from dataclasses import asdict, fields, replace
from itertools import product
from pathlib import Path

from replay_cases import OPEN, PAID, RECALLED, RECEIVED, REVOKED

# Optional combined revoke-and-hold. If separate, prohibit receipt and new
# work under the revoked grant even before the hold is processed.
COMMITS = (
    (OPEN, PAID, 32, 14),
    (PAID, RECEIVED, 16, 6),
    (PAID, RECALLED, 16, 6),
    (PAID, REVOKED, 32, 14),
)


def cuts(before, after):
    """Every distinguished subset of changed fields, irrespective of flush order."""
    changed = [f.name for f in fields(before) if getattr(before, f.name) != getattr(after, f.name)]
    for bits in product((False, True), repeat=len(changed)):
        yield replace(before, **{k: getattr(after, k) for k, new in zip(changed, bits) if new})


class SplitSaveTest(unittest.TestCase):
    def test_book_must_publish_the_whole_transition(self):
        # Each row describes one logical commit, including the deduplication result.
        # Only the exact pre- and post-image match the independent observations.
        for a, b, count, balanced_mixtures in COMMITS:
            with self.subTest(commit=b.records[0].state, grant=b.grant):
                images = set(cuts(a, b))
                self.assertEqual(len(images), count)
                self.assertTrue({a, b} <= images)
                mixed = images - {a, b}
                self.assertEqual(sum(i.stone() == 64 for i in mixed), balanced_mixtures)
                self.assertTrue(all(i.stone() in (48, 64, 80) for i in mixed))

    def test_balanced_does_not_mean_committed(self):
        # A checker looking only at stone would accept every one of these.
        for start, end, bad in (
            (OPEN, PAID, replace(PAID, wallet=4)),           # free trip
            (OPEN, PAID, replace(PAID, booked=0)),           # oversell the last berth
            (OPEN, PAID, replace(PAID, records=())),         # retry can pay again
            (PAID, RECEIVED, replace(RECEIVED, booked=16)),   # stuck space
            (PAID, RECEIVED, replace(RECEIVED, records=PAID.records)),
            (PAID, REVOKED, replace(REVOKED, grant=1)),      # stale permission
        ):
            with self.subTest(image=bad):
                self.assertIn(bad, cuts(start, end))
                self.assertNotIn(bad, (start, end))
                self.assertEqual(bad.stone(), 64)

    def test_book_and_chunks_can_disagree_even_when_each_save_is_whole(self):
        # Hypothetical physical import and later collection. The book column
        # below already includes its fee, deduplication record and booking.
        # Keys distinguish spent receipts from no transfer even at zero balance.
        account_stone = {"none": 0, "outbound": 16, "confirmed": 16, "collected": 0}
        coherent = {
            (64, "none", 0),
            (48, "outbound", 0),
            (48, "confirmed", 0),
            (48, "collected", 16),
        }
        observations = {
            (north, phase, west): north + account_stone[phase] + west
            for north, phase, west in product((64, 48), account_stone, (0, 16))
        }
        self.assertEqual({observations[k] for k in coherent}, {64})
        mismatches = {k: n for k, n in observations.items() if k not in coherent}
        self.assertEqual(Counter(mismatches.values()), {48: 2, 64: 2, 80: 6, 96: 2})
        self.assertEqual({k for k, n in mismatches.items() if n == 64}, {
            (64, "collected", 0),   # paid terminal record, old stock still spendable
            (48, "none", 16),       # apparently delivered without any trip or fee
        })
        # The first and last boundaries each fail in BOTH write orders.
        self.assertEqual(mismatches[48, "none", 0], 48)
        self.assertEqual(mismatches[64, "outbound", 0], 80)
        self.assertEqual(mismatches[48, "collected", 0], 48)
        self.assertEqual(mismatches[48, "confirmed", 16], 80)


# Publish opaque bytes only. The child writes only in a private scratch
# directory. No book logic runs here. The old image is already complete.
WRITER = """
import os, sys
data = sys.stdin.buffer.read()
def cut(name):
    if sys.argv[1] == name:
        os._exit(73)
cut('before')
with open('pending', 'xb') as out:
    out.write(data[:len(data) // 2])
    out.flush()
    cut('partial')
    out.write(data[len(data) // 2:])
    out.flush()
    os.fsync(out.fileno())
    cut('synced')
os.replace('pending', 'current')
cut('renamed')
fd = os.open('.', os.O_RDONLY)
os.fsync(fd)
os.close(fd)
cut('before-ack')
print('ack')
"""

READER = """
import json
from pathlib import Path
print(json.dumps(json.loads(Path('current').read_bytes()), sort_keys=True))
"""


@unittest.skipUnless(sys.platform.startswith("linux"), "directory sync and process exits on Linux")
class PublishTest(unittest.TestCase):
    def test_exit_then_two_cold_reads(self):
        for a, b, _, _ in COMMITS:
            old, new = [json.dumps(asdict(image), sort_keys=True).encode() for image in (a, b)]
            for cut, expected, pending in (
                ("before", old, None),
                ("partial", old, new[:len(new) // 2]),
                ("synced", old, new),
                ("renamed", new, None),
                ("before-ack", new, None),
                ("complete", new, None),
            ):
                with self.subTest(commit=b.records[0].state, grant=b.grant, cut=cut), tempfile.TemporaryDirectory() as root:
                    directory = Path(root)
                    (directory / "current").write_bytes(old)
                    cmd = [sys.executable, "-I", "-B", "-c"]
                    result = subprocess.run(cmd + [WRITER, cut], cwd=root, input=new, stdout=subprocess.PIPE)
                    self.assertEqual((result.returncode, result.stdout),
                                     (0, b"ack\n") if cut == "complete" else (73, b""))
                    files = {"current": expected}
                    if pending is not None:
                        files["pending"] = pending
                    for _ in range(2):
                        read = subprocess.check_output(cmd + [READER], cwd=root).strip()
                        self.assertEqual(read, expected)
                        self.assertEqual({p.name: p.read_bytes() for p in directory.iterdir()}, files)
