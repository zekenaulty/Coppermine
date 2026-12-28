"""Focused guard and save receipt checks. No live server or process signals."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
from industrial_endurance import Factory, recovery_save
import fold_gallery
import foldroom_map
import wand_protection

PARKED = '''"Worker-Main-1" #41 [222] daemon prio=5 os_prio=0 cpu=58.91ms elapsed=2.1s
   java.lang.Thread.State: TIMED_WAITING (parking)
'''


class QuietTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.world = Path(temp.name)
        (self.world / "region").mkdir()
        self.region = self.world / "region" / "r.0.0.mca"
        self.region.touch()
        self.tick = Mock(return_value=42)
        self.notes = []
        self.pid = self.mock("server_memory.server_pid", 123)
        self.mock("server_memory.tool", "jcmd")
        self.dump = self.mock("subprocess.run", Mock(stdout=PARKED))
        self.sleep = self.mock("time.sleep", None)

    def mock(self, path, value):
        control = patch("recovery_save." + path, return_value=value)
        self.addCleanup(control.stop)
        return control.start()

    def check(self):
        recovery_save.require_quiet(self.world, self.tick, 42, self.notes.append)

    def test_two_quiet_windows(self):
        self.check()
        self.assertEqual([n["sample"] for n in self.notes], [0, 1, 2])
        self.assertEqual([call.args for call in self.sleep.call_args_list], [(5,), (5,)])
        self.pid.assert_called_once_with("jcmd", self.world.parent)

    def test_busy_unknown_and_replaced_workers_defer(self):
        for changed in ("", PARKED.replace("58.91", "59.43"), PARKED.replace("#41", "#42"),
                        PARKED.replace("cpu=", ""), PARKED.replace("TIMED_WAITING (parking)", "RUNNABLE"),
                        PARKED + '"wgen_chunk" #42\n', PARKED + "at net.minecraft.world.level.levelgen.Noise",
                        PARKED + '"noise" #42 prio=5 cpu=1.0ms\n at java.util.concurrent.ForkJoinWorkerThread.run'):
            with self.subTest(changed=changed):
                self.dump.side_effect = [Mock(stdout=PARKED), Mock(stdout=changed)]
                with self.assertRaisesRegex(RuntimeError, "flush deferred"):
                    self.check()
                self.assertIn("deferred", self.notes[-1])

    def test_live_read_requires_two_new_quiet_windows_after_a_write(self):
        self.sleep.side_effect = lambda _: self.region.write_bytes(b"busy") if len(self.notes) == 2 else None
        recovery_save.require_quiet(self.world, self.tick, 42, self.notes.append, settle=True)
        self.assertEqual([n["sample"] for n in self.notes], list(range(5)))

    def test_settling_has_a_limit(self):
        self.sleep.side_effect = lambda _: self.region.write_bytes(b"w" * len(self.notes))
        with self.assertRaisesRegex(RuntimeError, "region writes"):
            recovery_save.require_quiet(self.world, self.tick, 42, self.notes.append, settle=True)
        self.assertEqual(self.sleep.call_count, 6)

    def test_region_changed_in_second_window(self):
        self.sleep.side_effect = lambda _: self.region.write_bytes(b"busy") if len(self.notes) == 2 else None
        with self.assertRaisesRegex(RuntimeError, "region writes"):
            self.check()

    def test_unknown_server_or_timeout(self):
        self.pid.return_value = None
        with self.assertRaisesRegex(RuntimeError, "identify"):
            self.check()
        self.dump.assert_not_called()
        self.pid.return_value = 123
        self.dump.side_effect = subprocess.TimeoutExpired("jcmd", 10)
        with self.assertRaisesRegex(RuntimeError, "deferred"):
            self.check()

    def test_moving_or_slow_server(self):
        self.tick.return_value = 43
        with self.assertRaisesRegex(RuntimeError, "tick advanced"):
            self.check()
        self.tick.return_value = 42
        with patch("recovery_save.time.monotonic", side_effect=[0, 2]):
            with self.assertRaisesRegex(RuntimeError, "slow"):
                self.check()


class SaveCallerTest(unittest.TestCase):
    def test_park_only_records_the_same_live_visit_after_save(self):
        for connected, visit in ((False, "1]"), (True, "2]"), (True, "1]")):
            with self.subTest(connected=connected, visit=visit):
                g = fold_gallery.Gallery.__new__(fold_gallery.Gallery)
                g.pair = g.roster = g.setup = g.enter = g.record = Mock()
                client = Mock()
                client.name = "Visitor"
                client.status.return_value = {"in_world": connected}
                client.state.return_value = {"player": {"name": client.name}}
                g.players = {"alpha": client}
                g.last_visit = "1]"
                g.log = {}
                g.baseline = {"alpha": "control"}
                g.run = Mock(side_effect=["Saved the game", '"coppermine:fold_gallery"', "[I;" + visit,
                                          "There are 1 of a max of 4 players online: Visitor"])
                if connected and visit == g.last_visit:
                    g.execute(["park"])
                    self.assertEqual(g.log["parked"], g.baseline)
                else:
                    with self.assertRaisesRegex((AssertionError, RuntimeError), "visit changed|client not ready"):
                        g.execute(["park"])
                    self.assertNotIn("parked", g.log)

    def test_separate_map_audit_needs_verified_stop(self):
        trial = foldroom_map.Trial.__new__(foldroom_map.Trial)
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        trial.ev = Path(temp.name)
        trial.r = Mock()
        trial.s = Mock()
        trial.s.status.return_value = {"in_world": False}
        trial.cmd = Mock(return_value="There are 0 of a max of 4 players online:")
        trial.policy = Mock()
        trial.sample = lambda label: trial.record(step=label) or {"players": 0, "tick": 100}
        with patch("foldroom_map.stop_and_verify", side_effect=TimeoutError):
            with self.assertRaises(TimeoutError):
                trial.stop("reservations")
        with self.assertRaisesRegex(RuntimeError, "incomplete shutdown"):
            trial.saved("first-stop")
        with patch("foldroom_map.stop_and_verify"):
            trial.stop("reservations")
        last = json.loads((trial.ev / "events.jsonl").read_text().splitlines()[-1])
        self.assertEqual(last, {"step": "reservations-stopped", "players": 0, "tick": 100})

    def test_delayed_team_file_and_ambiguous_name(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        server = Path(temp.name)
        folder = server / "world/ftbteams/server"
        folder.mkdir(parents=True)
        entry = '"ftbteams:display_name": "wandqa"'
        with patch("wand_protection.time.sleep", side_effect=lambda _: (folder / "12345678.snbt").write_text(entry)):
            self.assertEqual(wand_protection.team_id(server), "wandqa#12345678")
        (folder / "87654321.snbt").write_text(entry)
        with self.assertRaisesRegex(SystemExit, "found 2"):
            wand_protection.team_id(server)


class CheckpointTest(unittest.TestCase):
    def setUp(self):
        self.row = dict(tick=42, expected=2304, delivered=45)
        self.factory = f = Factory.__new__(Factory)
        f.players = [Mock(), Mock()]
        f.names = ["north", "south"]
        for client, name in zip(f.players, f.names):
            client.name = name
            client.status.return_value = dict(in_world=True)
            client.state.return_value = dict(player=dict(name=name))
        f.world = Path("world")
        f.online = Mock()
        f.note = Mock()
        f.tick = Mock(return_value=42)
        f.ledger = Mock(return_value=self.row.copy())
        f.cmd = Mock(return_value="Saved the game")
        reader = patch("world_files.read", return_value={"Data": {"Time": 42}})
        self.read = reader.start()
        self.addCleanup(reader.stop)

    @patch("recovery_save.require_quiet")
    def test_only_interruption_controls_flush(self, guard):
        f = self.factory
        f.save_ledger("before_click", self.row)
        guard.assert_not_called()
        f.cmd.assert_called_once_with("save-all")
        self.assertEqual(f.note.call_args.args[0], "before_click_saved")
        f.save_ledger("repeat", self.row, flush=True)
        guard.assert_called_once()
        f.cmd.assert_called_with("save-all flush")

    @patch("recovery_save.require_quiet", side_effect=RuntimeError("deferred"))
    def test_busy_does_not_send_any_save(self, guard):
        with self.assertRaisesRegex(RuntimeError, "deferred"):
            self.factory.save_ledger("carried", self.row, flush=True)
        self.factory.cmd.assert_not_called()

    def test_receipt_cannot_hide_disconnect_wrong_profile_or_drift(self):
        f = self.factory
        f.players[1].status.side_effect = [{"in_world": True}, {"in_world": False}]
        with self.assertRaisesRegex(RuntimeError, "disconnected"):
            f.save_ledger("test", self.row)
        f.players[1].status.side_effect = None
        f.players[0].state.side_effect = [dict(player=dict(name=name)) for name in ("north", "south")]
        with self.assertRaisesRegex(RuntimeError, "disconnected"):
            f.save_ledger("test", self.row)
        f.players[0].state.side_effect = None
        self.read.return_value["Data"]["Time"] = 41
        with self.assertRaisesRegex(RuntimeError, "level saved"):
            f.save_ledger("test", self.row)
        self.read.return_value["Data"]["Time"] = 42
        f.ledger.return_value["delivered"] += 1
        with self.assertRaisesRegex(RuntimeError, "ledger changed"):
            f.save_ledger("test", self.row)
        self.assertFalse(any(call.args[0] == "test_saved" for call in f.note.call_args_list))


class RegionReadTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.world = Path(temp.name) / "world"
        (self.world.parent / ".mcbotty-disposable").touch()
        self.client = Mock()
        self.client.name = "DoorKeeper"
        self.client.status.return_value = {"in_world": True}
        self.client.state.return_value = {"player": {"name": self.client.name}}
        self.responses = {
            "list": "There are 1 of a max of 4 players online: DoorKeeper",
            "tick query": "The game is running normally\nTarget tick rate: 20.0 per second.\n",
            "tick freeze": "The game is frozen\n",
            "tick unfreeze": "The game is running normally",
            "time query gametime": "The time is 42",
            "save-all flush": "Saving the game (this may take a moment!)\nSaved the game\n",
        }
        self.sent = []
        self.read = Mock(return_value="snapshot")
        self.quiet = self.mock("require_quiet")
        self.level = self.mock("world_files.read")
        self.level.return_value = {"Data": {"Time": 42}}

    def mock(self, name):
        control = patch("recovery_save." + name)
        self.addCleanup(control.stop)
        return control.start()

    def command(self, name):
        self.sent.append(name)
        return self.responses[name]

    def snapshot(self):
        return recovery_save.read_live(self.world, self.command, [self.client], self.read)

    def test_record_only_call_never_flushes_and_requires_acknowledgment(self):
        cmd = Mock(return_value="Saved the game\n")
        recovery_save.save_records(cmd)
        cmd.assert_called_once_with("save-all")
        cmd.return_value = "Saving the game (this may take a moment!)"
        with self.assertRaisesRegex(RuntimeError, "save failed"):
            recovery_save.save_records(cmd)

    def test_read_once_while_frozen(self):
        self.read.side_effect = lambda: tuple(self.sent)
        during = self.snapshot()
        self.quiet.assert_called_once()
        self.assertEqual(self.quiet.call_args.args[2], 42)
        self.assertEqual(during.count("save-all flush"), 1)
        self.assertNotIn("tick unfreeze", during)
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_busy_generator_defers_without_command_and_resumes(self):
        self.quiet.side_effect = RuntimeError("generation in progress")
        with self.assertRaisesRegex(RuntimeError, "generation in progress"):
            self.snapshot()
        self.assertNotIn("save-all flush", self.sent)
        self.level.assert_not_called()
        self.read.assert_not_called()
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_wrong_player_or_already_paused_never_changes_tick_state(self):
        self.client.state.return_value = {}
        with self.assertRaisesRegex(RuntimeError, "client not ready"):
            self.snapshot()
        self.client.state.return_value = {"player": {"name": self.client.name}}
        self.responses["tick query"] = "The game is frozen"
        with self.assertRaisesRegex(RuntimeError, "running server"):
            self.snapshot()
        self.assertEqual(self.sent, ["list", "list", "tick query"])

    def test_incomplete_roster_or_negative_freeze_response_never_flushes(self):
        self.responses["list"] = "There are 2 of a max of 4 players online: DoorKeeper"
        with self.assertRaisesRegex(RuntimeError, "player list"):
            self.snapshot()
        self.responses["list"] = "There are 1 of a max of 4 players online: DoorKeeper"
        self.responses["tick freeze"] = "The game is not frozen"
        with self.assertRaisesRegex(RuntimeError, "could not pause"):
            self.snapshot()
        self.quiet.assert_not_called()
        self.assertNotIn("save-all flush", self.sent)
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_roster_change_during_wait_blocks_flush(self):
        self.quiet.side_effect = lambda *a, **kw: self.responses.update(
            {"list": "There are 2 of a max of 4 players online: DoorKeeper, Guest"})
        with self.assertRaisesRegex(RuntimeError, "player list"):
            self.snapshot()
        self.assertNotIn("save-all flush", self.sent)
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_incomplete_save_and_stale_level_both_prevent_reads(self):
        self.responses["save-all flush"] = "Saving the game"
        with self.assertRaisesRegex(RuntimeError, "unconfirmed flush"):
            self.snapshot()
        self.assertEqual(self.sent[-1], "tick unfreeze")
        self.responses["save-all flush"] = "Saved the game"
        self.level.return_value["Data"]["Time"] -= 1
        with self.assertRaisesRegex(RuntimeError, "clock"):
            self.snapshot()
        self.read.assert_not_called()
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_read_error_always_resumes(self):
        self.read.side_effect = OSError("bad region")
        with self.assertRaisesRegex(OSError, "bad region"):
            self.snapshot()
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_slow_final_probe_defers_before_save(self):
        with patch("recovery_save.time.monotonic", side_effect=[0, 2]):
            with self.assertRaisesRegex(RuntimeError, "too slow"):
                self.snapshot()
        self.assertNotIn("save-all flush", self.sent)
        self.assertEqual(self.sent[-1], "tick unfreeze")

    def test_disconnect_during_read_invalidates_result(self):
        self.read.side_effect = lambda: self.client.status.return_value.update(in_world=False)
        with self.assertRaisesRegex(RuntimeError, "not ready"):
            self.snapshot()
        self.assertEqual(self.sent[-1], "tick unfreeze")


if __name__ == "__main__":
    unittest.main()
