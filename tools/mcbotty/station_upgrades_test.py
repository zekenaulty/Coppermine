"""Offline guard and conservation checks for the two-station #641 fixture."""
from pathlib import Path
from tempfile import TemporaryDirectory
import sys
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
import station_upgrades as run  # noqa: E402


WRITER, PEER = SimpleNamespace(name="West"), SimpleNamespace(name="East")
PORTS = '{item: {west: {ExtractChannel: 3b, Control: "ALWAYS", Extract: 1b, Insert: 0b, RecentService: [I; 0, 0, 0]}}}'
COPY = ('{Arm: "west", Target: "east", Domain: "item", Rule: 1, Extract: 1b, Insert: 0b, '
        'ExtractChannel: 3b, Control: "ALWAYS"}')
OTHER = COPY.replace("Rule: 1", "Rule: 2").replace("3b", "11b")
BEFORE = dict(writer=60, peer=60, paid={"39:14": 1}, settings={"1": [PORTS, f"[{COPY}, {OTHER}]"]})


def hardware(index, tier=1, width=33):
    counts = ", ".join(f"{tier if i == index else 0}B" for i in range(width))
    return "ExtractionStages: {west: [B; " + counts + "]}"


def inventory(count, slot=9):
    return f'West has the following entity data: [{{Slot: {slot}b, id: "{run.PART}", count: {count}}}]'


class FixtureGuards(unittest.TestCase):
    def test_invalid_world_and_operators_stop_before_connection(self):
        clients = ("runs/qa-client-west", "runs/qa-client-east")
        props = {"level-seed": "641", "level-type": "minecraft:flat", "view-distance": "3"}
        with patch.object(run, "rcon") as rcon, patch.object(Path, "is_file", return_value=True), \
                patch.object(Path, "read_text") as ops, \
                patch.object(run.mc, "client_user", side_effect=lambda p: p.name.rsplit("-", 1)[1].title()):
            for operators, change in (("[{}]", {}), ("[]", {"level-seed": "1"}),
                                      ("[]", {"level-type": "normal"}), ("[]", {"view-distance": "2"})):
                ops.return_value = operators
                rcon.properties.return_value = props | change
                reason = "flat world" if change else "operators"
                with self.subTest(operators=operators, change=change), self.assertRaisesRegex(SystemExit, reason), \
                        run.attach("runs/qa-server-test", WRITER, PEER, client_dirs=clients):
                    self.fail("accepted an unsuitable server")
            rcon.Rcon.for_server.assert_not_called()

    def test_wrong_players_or_difficulty_prevent_setup(self):
        replies = {"list": "There are 2 of a max of 20 players online: West, East",
                   "difficulty": "Peaceful", "coppermine difficulty": "Normal"}
        for key, bad in (("list", replies["list"].replace("East", "Other")), ("difficulty", "Easy"),
                         ("coppermine difficulty", "Hard")):
            with self.subTest(key=key), self.assertRaises(SystemExit):
                run._Fixture((replies | {key: bad}).__getitem__, WRITER, PEER, (60, 60)).reserve()

    def test_cut_refuses_fitted_configured_and_paid_links_without_a_write(self):
        at = run.pipe(run.GAP)
        prefix = at.replace(" ", ", ") + ' has the following block data: {id: "' + run.CONDUIT + '", '
        for data in ("Ports: {}, WorldFittings: {}", "Ports: " + PORTS, "Ports: {}, " + hardware(3)):
            cmd = Mock(return_value=prefix + data + "}")
            rig = run._Fixture(cmd, WRITER, PEER, (60, 60))
            rig.baseline = BEFORE
            with self.subTest(data=data), self.assertRaises(SystemExit):
                rig.split()
            cmd.assert_called_once_with(f"data get block {at}")

    def test_completed_order_cannot_trigger_an_interruption(self):
        cmd = Mock(return_value=inventory(10))
        rig = run._Fixture(cmd, WRITER, PEER, (60, 60))
        rig.baseline = BEFORE
        with self.assertRaisesRegex(SystemExit, "Missed interruption"):
            rig.interrupt(BEFORE, rig.split, selected=50)
        cmd.assert_called_once_with("data get entity West Inventory")


    def test_expiry_and_recovery_require_server_ticks_with_a_deadline(self):
        with patch.object(run, "time") as clock, patch.object(run, "tick", return_value=5) as tick:
            clock.monotonic.side_effect = [0, 1, 3]
            with self.assertRaisesRegex(SystemExit, "did not advance"):
                run._ticks(Mock(), 205, 2)
            self.assertEqual(tick.call_count, 2)
            clock.monotonic.side_effect = [0, 1]
            tick.side_effect = [6, 5]
            with self.assertRaisesRegex(SystemExit, "backwards"):
                run._ticks(Mock(), 100, 2)

    def test_worker_saves_debit_and_action_if_click_acknowledgement_is_lost(self):
        cmd = Mock(side_effect=[inventory(58), "The time is 900"])
        rig = run._Fixture(cmd, WRITER, PEER, (60, 60))
        stop = Mock()
        with TemporaryDirectory() as temp, run.ThreadPoolExecutor(1) as pool, \
                patch.object(run, "_confirm", side_effect=ConnectionError) as click:
            out = Path(temp)
            with self.assertRaises(ConnectionError):
                run._interrupt_order(pool, rig, BEFORE, stop, out, "cold", {})
            click.assert_called_once()
            stop.assert_called_once()
            self.assertEqual(run._load(out, "cold-interrupt"), {"observed_spent": 2, "observed_tick": 900})
            self.assertEqual(run._load(out, "cold-action"), {"completed": True})

    def test_slow_reads_cannot_trigger_a_late_stop(self):
        cmd = Mock(side_effect=[inventory(58), "The time is 900"])
        rig = run._Fixture(cmd, WRITER, PEER, (60, 60))
        stop = Mock()
        with patch.object(run.time, "monotonic", side_effect=[0, 1, 30]), self.assertRaisesRegex(SystemExit, "deadline"):
            rig.interrupt(BEFORE, stop)
        stop.assert_not_called()

    def test_resume_requires_original_world_even_in_same_folder(self):
        with TemporaryDirectory() as temp:
            out = Path(temp)
            cmd = Mock(return_value="Test passed")
            run._world(cmd, out, create=True)
            check = cmd.call_args
            self.assertIn(run._load(out, "world"), check.args[0])
            cmd.reset_mock()
            run._world(cmd, out)
            self.assertEqual(cmd.call_args_list, [check])
            cmd.reset_mock()
            cmd.return_value = "Test failed"
            rig = Mock(cmd=cmd)
            with self.assertRaisesRegex(SystemExit, "Wrong QA world"):
                run._resume(rig, out)
            self.assertEqual(cmd.call_args_list, [check])
            rig.sample.assert_not_called()

    def test_wrong_world_tick_cannot_pass_restart(self):
        rig = run._Fixture(Mock(), WRITER, PEER, (60, 60))
        rig.sample = Mock(return_value=dict(BEFORE, tick=899))
        with TemporaryDirectory() as temp, patch.object(run, "guard"), patch.object(run, "_chunks"):
            out = Path(temp)
            rig.cmd.return_value = "Test passed"
            run._world(rig.cmd, out, create=True)
            run._save(out, "departure", dict(BEFORE, end=880))
            run._save(out, "cold-action", {"completed": True})
            run._save(out, "cold-interrupt", {"observed_tick": 900, "observed_spent": 2})
            with self.assertRaisesRegex(SystemExit, "Wrong world time"):
                run._resume(rig, out)
            self.assertFalse((out / "resumed.json").exists())

    def test_resume_binds_roles_and_paths(self):
        clients = [Path("runs/qa-client-west"), Path("runs/qa-client-east")]
        server = Path("runs/qa-server-test")
        with patch.object(run.mc, "client_user", side_effect=["West", "East", "East", "West", "West", "East"]):
            first = run._session(server, clients)
            self.assertNotEqual(first, run._session(server, clients))
            self.assertNotEqual(first, run._session(Path("other") / server, clients))

    def test_survey_refreshes_only_a_back_only_read(self):
        def widget(name):
            return {"message": name, "visible": True, "active": True, "width": 40}

        def panel(*names):
            return {"class": run.UPGRADES, "children": [widget(name) for name in names]}

        user = Mock()
        for bad in ("Confirm", "Stop", "Preview", None):
            user.screen.side_effect = [panel("Back", bad) if bad else panel("Back"), panel("Install", "Recover")]
            with self.subTest(bad=bad), patch.object(run, "_press") as press, \
                    patch.object(run, "wait", return_value={"Gear stages": widget("Gear stages")}), \
                    patch.object(run, "time") as clock:
                clock.monotonic.side_effect = [0, 19, 20]
                if bad:
                    with self.assertRaisesRegex(SystemExit, "No fresh survey"):
                        run._survey(user)
                    labels = ["Gear stages"]
                else:
                    run._survey(user)
                    labels = ["Gear stages", "Back", "Gear stages"]
                self.assertEqual([call.args[1]["message"] for call in press.call_args_list], labels)

    def test_close_leaves_a_different_screen_untouched(self):
        user = Mock()
        user.screen_class.return_value = "DisconnectedScreen"
        with self.assertRaisesRegex(SystemExit, "Unexpected screen"):
            run._close(user)
        user.act.assert_not_called()
        user.screen_class.side_effect = ["StationExplorerScreen", "ProjectTableScreen", "ProjectTableScreen", ""]
        with patch.object(run.time, "sleep"):
            run._close(user)
        self.assertEqual(user.act.call_count, 3)

    def test_broken_preview_frame_stops_before_any_confirmation(self):
        user = Mock()
        user.bridge.call.return_value = (200, b"truncated")
        with patch.object(run, "tick", side_effect=[70, 71]), self.assertRaisesRegex(SystemExit, "preview"):
            run._quote_frame(Mock(), user, "cut-preview")
        user.act.assert_not_called()

    def test_preview_lands_between_confirm_and_change(self):
        for edge in (311, 470):
            user = Mock()
            preview = dict(x=edge - 83, y=216, width=83, height=16)
            controls = {"Confirm": dict(x=edge - 170, width=83), "Change": dict(x=edge - 72)}
            with patch.object(run, "_button", return_value=preview), patch.object(run, "wait", return_value=controls):
                self.assertIs(run._quote(user), controls["Confirm"])
                user.act.assert_called_once_with("preview", "mouse", "click", "--x", edge - 78, "--y", 224)
                controls["Change"]["x"] = edge - 78
                with self.assertRaisesRegex(SystemExit, "bounds"):
                    run._quote(user)


class StationReceipts(unittest.TestCase):
    def test_fifty_distinct_active_keys_and_one_paid_only_color(self):
        self.assertEqual((len(run.ACTIVE), len(set(run.ACTIVE))), (50, 50))
        self.assertNotIn(run.DORMANT, run.ACTIVE)
        for i, colors in run.PULLS.items():
            spec = run.source(i)
            self.assertEqual(spec.count('Control:"ALWAYS"'), len(colors))
            self.assertLess(len(f"setblock {run.pipe(i)} {spec} keep".encode()), 1400)
            self.assertEqual(run._hardware(i, spec), BEFORE["paid"] if i == 39 else {})

    def test_rejects_wrong_paid_domain_arm_width_and_tier(self):
        self.assertEqual(run._hardware(1, hardware(3, 4)), {"1:3": 4})
        for raw in (hardware(19), hardware(32), hardware(5), hardware(3, 5), hardware(3, width=32),
                    hardware(3, width=34), hardware(3).replace("west", "east"), hardware(3) * 2):
            with self.subTest(raw=raw), self.assertRaises(SystemExit):
                run._hardware(1, raw)

    def test_first_barrel_requires_the_alias_and_second_color(self):
        raw = f"Ports: {PORTS}, BlockFaces: [{COPY}, {OTHER}]"
        self.assertEqual(run._settings(1, raw), BEFORE["settings"]["1"])
        for bad in (raw.replace(COPY + ", ", ""), raw.replace(COPY, COPY + ", " + COPY),
                    raw.replace('"item"', '"fluid"'), raw.replace('Target: "east"', 'Target: "up"'),
                    raw.replace("11b", "3b"), raw.replace("ALWAYS", "NEVER")):
            with self.subTest(bad=bad), self.assertRaises(SystemExit):
                run._settings(1, bad)

    def test_primary_source_must_use_the_item_domain(self):
        raw = f"Ports: {PORTS.replace('item:', 'fluid:')}, BlockFaces: [{COPY}, {OTHER}]"
        with self.assertRaises(SystemExit):
            run._settings(1, raw)

    def test_root_requires_both_station_arms_in_the_item_domain(self):
        port = "{InsertChannel: 15b, Insert: 1b, Extract: 0b}"
        raw = "Ports: {item: {east: " + port + ", west: " + port + "}}"
        run._settings(0, raw)
        for bad in (raw.replace("east:", "north:"), raw.replace("west:", "south:"), raw.replace("item:", "fluid:")):
            with self.subTest(bad=bad), self.assertRaises(SystemExit):
                run._settings(0, bad)

    def test_counts_only_plain_stages_and_checks_the_cursor_without_clearing(self):
        replies = {"data get entity West Inventory": inventory(17), f"clear West {run.PART} 0": "Found 17 items"}
        self.assertEqual(run._balance(replies.__getitem__, "West"), 17)
        replies[f"clear West {run.PART} 0"] = "Found 18 items"
        with self.assertRaises(SystemExit):
            run._balance(replies.__getitem__, "West")
        for bad in (inventory(1, -106), inventory(1, 36), inventory(65),
                    inventory(1).replace("Slot:", 'components: {"minecraft:custom_name": "spare"}, Slot:')):
            with self.subTest(bad=bad), self.assertRaises(SystemExit):
                run._units(bad)

    def test_exact_actor_and_key_deltas_survive_interrupt_and_refund(self):
        after = dict(BEFORE, writer=58, paid={"1:3": 1, "1:11": 1, "39:14": 1}, split=True)
        run.verify(BEFORE, after, "writer", ["1:3", "1:11"])
        run.verify(after, dict(after, split=False), "peer", [])
        run.verify(after, dict(after, peer=61, paid={"1:3": 1, "1:11": 1}), "peer", ["39:14"], -1)
        for bad in (dict(after, writer=60, peer=58), dict(after, paid={"1:3": 2, "39:14": 1}),
                    dict(after, paid={"1:3": 1, "7:11": 1, "39:14": 1}), dict(after, settings={})):
            with self.subTest(bad=bad), self.assertRaises(SystemExit):
                run.verify(BEFORE, bad, "writer", ["1:3", "1:11"])
        for keys in (["1:3", "1:3"], ["39:14"]):
            key = keys[0]
            paid = BEFORE["paid"] | {key: BEFORE["paid"].get(key, 0) + len(keys)}
            with self.subTest(keys=keys), self.assertRaises(SystemExit):
                run.verify(BEFORE, dict(BEFORE, paid=paid, writer=60 - len(keys)), "writer", keys)


if __name__ == "__main__":
    unittest.main()
