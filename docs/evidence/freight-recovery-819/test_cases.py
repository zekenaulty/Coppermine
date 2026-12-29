"""Static checks and rejection examples independent of the service under test."""

import unittest
from collections import Counter

from cases import (ARRIVED, BALANCED_HOLDS, COHERENT, CUTS, EDGES, EXPECTED, FILES,
                   HOME, K1, PAID, RECALLED, RETURNED, USED, WITHDRAWN, Image, total)


class IndependentChecks(unittest.TestCase):
    def test_all_original_images_including_both_false_positives(self):
        self.assertEqual(len(set(K1)), 16)
        self.assertEqual(set(K1) & EXPECTED.keys(), set(COHERENT))
        bad = set(K1) - set(COHERENT)
        self.assertEqual(Counter(map(total, bad)), {48: 2, 64: 2, 80: 6, 96: 2})
        self.assertEqual({i for i in bad if total(i) == 64}, set(BALANCED_HOLDS))
        # Matching ONLY a peer and the receipt opens both of the wrong doors.
        self.assertEqual({i for i in bad if i.north == 64 and total(i) == 64},
                         {Image(64, "collected", 0)})
        self.assertEqual({i for i in bad if i.west == 16 and total(i) == 64},
                         {Image(48, "none", 16)})

    def test_economics_by_custodian(self):
        for image, r in EXPECTED.items():
            with self.subTest(image=image):
                self.assertEqual(total(image), 64)
                self.assertEqual(image.north, 48 + r.source_lot)
                self.assertEqual(image.west, r.local)
                self.assertEqual(r.source_lot + r.transit + r.account + r.local + r.held + r.spent, 16)
                self.assertEqual(r.stamps, 4 if image == HOME else 3)
                self.assertEqual(r.received, r.local + r.account + r.spent)
                self.assertEqual(r.booked, r.transit)
                self.assertEqual(r.free + r.booked + r.account + r.local, 16)
        self.assertEqual(EXPECTED[RETURNED].stamps, EXPECTED[RECALLED].stamps)
        self.assertEqual(EXPECTED[USED].free - EXPECTED[WITHDRAWN].free, 12)

    def test_rollback_counterexamples(self):
        # Even a coherent local point in time may predate an acknowledged move.
        self.assertEqual(len(set(CUTS)), 16)
        for edge in EDGES:
            with self.subTest(edge=edge.name):
                self.assertEqual(total(edge.before), total(edge.after))
                self.assertNotEqual(EXPECTED[edge.before], EXPECTED[edge.after])
                self.assertIn(frozenset(("witness",)), CUTS)
                self.assertIn(frozenset(FILES[:-1]), CUTS)
        # Both endpoint counts are identical. The booking, rights and journal differ.
        self.assertEqual({(i.north, i.west) for i in (PAID, ARRIVED, RECALLED)}, {(48, 0)})
        self.assertEqual({(i.north, i.west) for i in (HOME, RETURNED)}, {(64, 0)})
        self.assertEqual(EXPECTED[HOME].stamps - EXPECTED[RETURNED].stamps, 1)
