"""Focused accounting and failure-path checks for the no-client refinery comparison."""
from collections import Counter
import io
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
import industrial_capacity as run  # noqa: E402
from industrial_line import IRON, RAW, WASHED  # noqa: E402

POWER = ('{Speed: 256.0f, Network: {Id: 90159953543268L, Size: 61, Stress: 475136.0f, '
         'Capacity: 1966080.0f, AddedStress: 1856.0f}}')
PLANT = (POWER[:-1] + ', id: "coppermine:advanced_refinery", CopperlineRefiner: {'
         'NoCobble: 1b, NoDeepslate: 1b, Overflow: "STOP", CogCores: [I; 1, 1, 1, 3], '
         'Water: {Fluid: {id: "minecraft:water", amount: 1000}}, '
         'Lava: {Fluid: {id: "minecraft:lava", amount: 1000}}, '
         'SharedTable: {StorageMatrixCounts: [I; 4, 4, 4, 4, 2, 2, 2, 2, 2], '
         'TableItemSides: {left: "input", right: "products"}, TableDrawerGroups: ['
         '{Slot: 0, Quantity: 160, Type: {id: "' + RAW + '", count: 1}}, '
         '{Slot: 1, Type: {count: 1, id: "' + IRON + '"}, Quantity: 96}]}, '
         'WashWork: 303.0f, WashProducts: [' + ', '.join(['{id: "' + WASHED + '", count: 2}'] * 32)
         + '], HeatWork: 153.0f, KilnBay: {Size: 32, Items: [{Slot: 0, id: "' + WASHED + '", count: 64}]}}}')


class SnapshotTest(unittest.TestCase):
    def test_drawer_keys_and_paid_jobs_count_once(self):
        state = run.plant(PLANT, 1, run.power(POWER, 1))
        self.assertEqual(state["stock"], {RAW: 160, WASHED: 128, IRON: 96})
        self.assertEqual(state["drawer"], {RAW: 160, IRON: 96})
        self.assertEqual(state["in_flight"]["WashProducts"], {WASHED: 64})
        self.assertEqual(state["in_flight"]["KilnBay"], {WASHED: 64})
        self.assertFalse(state["waiting_output"])
        ledger = run.ledger(Counter({RAW: 10}), Counter({IRON: 64}), [state], 628)
        self.assertEqual(ledger["total"], {RAW: 170, WASHED: 128, IRON: 160})

    def test_refuses_wrong_network_speed_fittings_fluids_and_stock(self):
        for key, value in [('90159953543268', '44'), ('475136', '32768'), ('1966080', '0'),
                           ('256.0f', '128.0f'), ('1, 1, 1, 3', '1, 1, 1, 2'), ('4, 4, 4, 4', '4, 4, 4, 3'),
                           ('NoCobble: 1b', 'NoCobble: 0b'), ('"STOP"', '"EXCESS"'),
                           ('amount: 1000', 'amount: 999'), ('Quantity: 160', 'Quantity: 160.5')]:
            with self.subTest(changed=key), self.assertRaises(RuntimeError):
                run.plant(PLANT.replace(key, value), 1, run.power(POWER, 1))

    def test_refuses_changed_charge_and_crossed_tables(self):
        for feed, sink in [(Counter({RAW: 9}), Counter()), (Counter({RAW: 11}), Counter()),
                           (Counter({IRON: 20}), Counter()), (Counter(), Counter({RAW: 10}))]:
            with self.subTest(feed=feed, sink=sink), self.assertRaises(RuntimeError):
                run.ledger(feed, sink, [], 20)


class WindowTest(unittest.TestCase):
    def test_port_limited_preloaded_trial(self):
        def row(tick, raw, made, delivered):
            return dict(tick=tick, feed=0, delivered=delivered, total=Counter({RAW: raw, IRON: made}),
                        machines=[dict(waiting_output=False)], network=run.power(POWER, 1), expected=22000)
        first, last = row(10, 10000, 2000, 1000), row(410, 3600, 14800, 6120)
        sample = run.interval(first, last)
        self.assertEqual(sample["delivered_per_20_ticks"], 256)
        self.assertEqual(sample["produced_per_20_ticks"], 640)
        self.assertEqual(sample["su_ticks_per_produced"], 14848)
        self.assertEqual(sample["delivery_backlog_delta"], 7680)
        self.assertEqual(run.constraint(sample, 1, False), "product extraction")
        last["total"][WASHED] = 1
        with self.assertRaises(RuntimeError):
            run.interval(first, last)

    def test_shared_feed_limit_needs_a_full_port_and_bounded_backlog(self):
        sample = dict(ticks=400, input_piles=5120, washed_piles_paid=5120,
                      ingots_produced=10240, ingots_delivered=10240, delivery_backlog_delta=0)
        self.assertEqual(run.constraint(sample, 4, True), "shared feed")
        self.assertEqual(run.constraint(dict(sample, input_piles=4400), 4, True), "unresolved")
        self.assertEqual(run.constraint(dict(sample, delivery_backlog_delta=700), 4, True), "unresolved")

    def test_full_intake_does_not_imply_processing(self):
        for paid in (0, 640):
            sample = dict(ticks=400, input_piles=5120, washed_piles_paid=paid,
                          ingots_produced=2*paid, ingots_delivered=2*paid, delivery_backlog_delta=0)
            self.assertEqual(run.constraint(sample, 4, True), "unresolved")

    def test_zero_output_is_a_stall_not_a_cost_measurement(self):
        data = dict(tick=1, feed=2, total=Counter({RAW: 2}), delivered=0, network=run.power(POWER, 1),
                    expected=4, machines=[dict(waiting_output=True)])
        sample = run.interval(data, dict(data, tick=401))
        self.assertIsNone(sample["su_ticks_per_delivered"])
        self.assertTrue(sample["processing_stalled"] and sample["delivery_stalled"])
        self.assertEqual(sample["held_at_end"], 1)


class CommandTest(unittest.TestCase):
    def test_wont_remove_a_preexisting_force_load(self):
        calls = []

        def cmd(line):
            calls.append(line)
            return {"list": "There are 0 of a max of 20 players online:",
                    "tick query": "The game is running normallyTarget tick rate: 20.0 per second.",
                    f"forceload add {run.CHUNKS[0]}": "Marked chunk [50,20]",
                    f"forceload add {run.CHUNKS[1]}": "No chunks were marked for force loading",
                    f"forceload remove {run.CHUNKS[0]}": "Unmarked chunk [50,20]"}[line]
        with self.assertRaisesRegex(RuntimeError, "No chunks were marked"):
            run.Capacity(cmd, io.StringIO()).run()
        self.assertEqual(calls[-1], f"forceload remove {run.CHUNKS[0]}")

    def test_rejects_wrong_sprint_duration(self):
        answers = iter(("The time is 70", "The game is sprinting", "The game is frozen", "The time is 450"))
        with self.assertRaisesRegex(RuntimeError, "sprint"):
            run.Capacity(lambda _: next(answers), io.StringIO()).advance(400)


if __name__ == "__main__":
    unittest.main()
