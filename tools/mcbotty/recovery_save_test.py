"""Focused guard and save receipt checks. No live server or process signals."""
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
from industrial_endurance import Factory, recovery_save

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


if __name__ == "__main__":
    unittest.main()
