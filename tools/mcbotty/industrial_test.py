"""Offline accounting checks for the industrial endurance scenarios."""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
import industrial_line as line  # noqa: E402
import industrial_portable as portable  # noqa: E402
import industrial_wheels as wheels  # noqa: E402


class IronTest(unittest.TestCase):
    def test_drawer_samples_and_in_flight_stock(self):
        stock = line.stocks(
            '{CopperlineRefiner: {SharedTable: {TableDrawerGroups: ['
            '{Slot: 0, Type: {count: 1, id: "coppermine:iron_fines_pile"}, Quantity: 72}, '
            '{Quantity: 8, Type: {id: "minecraft:iron_ingot", count: 1}, Slot: 1}]}, '
            'WashWork: 32.0f, WashProducts: [{id: "coppermine:washed_iron_grain_pile", count: 2}], '
            'HeatWork: 5.0f, KilnBay: {Size: 32, Items: ['
            '{Slot: 0, count: 6, id: "coppermine:washed_iron_grain_pile"}]}}}')
        self.assertEqual(stock, {line.RAW: 72, line.WASHED: 8, line.IRON: 8})
        self.assertEqual(line.units(stock), 160)

    def test_held_and_delivered_ingots_equal_raw_charge(self):
        held = line.stocks('{HeatProducts: [{count: 6, id: "minecraft:iron_ingot"}]}')
        delivered = line.stocks('[{Slot: 0b, id: "minecraft:iron_ingot", count: 64}, '
                                '{Slot: 1b, count: 2, id: "minecraft:iron_ingot"}]')
        self.assertEqual(held + delivered, {line.IRON: 72})
        self.assertEqual(line.units(held + delivered), line.units({line.RAW: 36}))

    def test_malformed_iron_stock(self):
        for data in ('{Type: {count: 1, id: "minecraft:iron_ingot"}, Slot: 0}',
                     '{Type: {count: 1, id: "minecraft:iron_ingot"}, Quantity: 2.5}',
                     '{Quantity: 64, Slot: 0}', '{id: "coppermine:iron_fines_pile"}',
                     '{Slot: 0b, count: 3}', '{id: "minecraft:iron_ingot", count: 1.5}',
                     '[{id: "minecraft:iron_ingot", count: 2}',
                     '{HeatProducts: [{id: "minecraft:iron_ingot", count: 2}]',
                     '{id: "minecraft:iron_ingot", components: {custom: 1}, count: 2}'):
            with self.subTest(data=data), self.assertRaises(RuntimeError):
                line.stocks(data)

    def test_machine_and_fluid_ids_are_not_stock(self):
        data = ('{id: "coppermine:advanced_refinery", CopperlineRefiner: {'
                'Water: {id: "minecraft:water", amount: 1000}, '
                'WaterEngines: {Mills: [{id: "coppermine:industrial_heavy_water_mill", count: 1}]}}}')
        self.assertEqual(line.stocks(data), {})


class PortableTest(unittest.TestCase):
    def test_engine_speed_must_match_the_full_value(self):
        tray = ('{WaterEngines: {Rpm: 16, Mills: [{id: "coppermine:industrial_heavy_water_mill", count: 1}]}, '
                'Water: {Fluid: {id: "minecraft:water", amount: 1000}}, '
                'Lava: {Fluid: {id: "minecraft:lava", amount: 1000}}, '
                'TrayIn: {Items: [{id: "minecraft:kelp", count: 29}]}}')
        self.assertEqual(portable._sample(tray, False)["rpm"], 16)
        for changed in (tray.replace("Rpm: 16", "Rpm: 160"), tray.replace("count: 29", "count: 29.5")):
            with self.assertRaises(RuntimeError):
                portable._sample(changed, False)


class WheelsTest(unittest.TestCase):
    def test_only_new_rolls_can_change_gold(self):
        before = dict(paid=44, consumed=40, gold_fines=5)
        wheels.check_progress(before, dict(paid=44, consumed=44, gold_fines=7))
        for paid, consumed, gold in [(44, 40, 4), (48, 44, 10), (44, 39, 5), (40, 40, 5)]:
            with self.subTest(paid=paid, consumed=consumed, gold=gold), self.assertRaises(RuntimeError):
                wheels.check_progress(before, dict(paid=paid, consumed=consumed, gold_fines=gold))

    def snapshot(self, sink, gap="{}", depot="{}"):
        blocks = {
            wheels.SOURCE + " Items": '[{Slot: 0b, id: "minecraft:sand", count: 3}]',
            wheels.GAP + " Inventory": gap,
            wheels.DEPOT: depot,
            wheels.SINK + " Items": sink,
        }

        def cmd(command):
            if command == "time query gametime":
                return "The time is 200"
            if command.startswith("execute if entity "):
                return "Test failed"
            key = command.removeprefix("data get block ")
            pos = ", ".join(key.split()[:3])
            return f"{pos} has the following block data: {blocks[key]}"

        return wheels.snap(cmd, {"source": 10})

    def test_sand_in_controller_is_paid_but_unprocessed(self):
        state = self.snapshot(
            '[{Slot: 0b, count: 4, id: "minecraft:clay_ball"}, '
            '{Slot: 1b, count: 2, id: "coppermine:gold_fines"}]',
            gap='{Items: [{Slot: 0, id: "minecraft:sand", count: 2}]}',
            depot='{HeldItem: {Item: {id: "minecraft:clay_ball", count: 1}}}')
        self.assertEqual((state["paid"], state["sand_in_flight"], state["consumed"]), (7, 2, 5))
        self.assertEqual((state["clay"], state["gold_fines"]), (5, 2))

    def test_zero_or_all_gold_rolls_are_valid(self):
        clay = '{count: 7, id: "minecraft:clay_ball"}'
        self.assertEqual(self.snapshot('[' + clay + ']')["gold_fines"], 0)
        full = self.snapshot('[' + clay + ', {id: "coppermine:gold_fines", count: 7}]')
        self.assertEqual(full["gold_fines"], 7)

    def test_bad_or_unbalanced_wheel_stock(self):
        for sink in ('[{count: 6, id: "minecraft:clay_ball"}]',
                     '[{count: 8, id: "minecraft:clay_ball"}]',
                     '[{count: 7.5, id: "minecraft:clay_ball"}]',
                     '[{count: 7, id: "minecraft:clay_ball"}',
                     '[{count: 7, id: "minecraft:clay_ball"}, {count: 8, id: "coppermine:gold_fines"}]',
                     '[{count: 7, id: "minecraft:clay_ball"}, {count: 1}]',
                     '[{count: 7, id: "minecraft:clay_ball"}, {count: 1, id: "minecraft:dirt"}]'):
            with self.subTest(sink=sink), self.assertRaises(RuntimeError):
                self.snapshot(sink)

    def test_invalid_controller_data_cannot_hide_in_a_balanced_snapshot(self):
        for gap in ('{Items: [{id: "minecraft:sand"}]}', '{Items: []'):
            with self.subTest(gap=gap), self.assertRaises(RuntimeError):
                self.snapshot('[{count: 7, id: "minecraft:clay_ball"}]', gap=gap)


if __name__ == "__main__":
    unittest.main()
