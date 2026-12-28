"""Shutdown checks with synthetic fixtures and no server or network access."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, call, patch

import coppermine_client
from recovery_stop import released, stop_and_verify

STOP = b"[10:32:21] [Server thread/INFO] [minecraft/MinecraftServer]: Stopping server\r\n"
SAVED = (b"[10:32:22] [Server thread/INFO] [minecraft/MinecraftServer]: "
         b"ThreadedAnvilChunkStorage: All dimensions are saved\r\n")


class StopTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.server = Path(temp.name).resolve() / "runs/qa-server-test"
        self.lock = self.server / "world/session.lock"
        self.log = self.server / "logs/latest.log"
        self.lock.parent.mkdir(parents=True)
        self.log.parent.mkdir()
        self.lock.write_bytes("☃".encode())
        self.log.write_bytes(STOP + SAVED)
        self.marker = self.server / coppermine_client.MARKER
        self.marker.write_text("Made by tools/mcbotty. Deleted and rebuilt by every prepare-server.\n")
        self.props = self.server / "server.properties"
        self.props.write_text(coppermine_client.SERVER_PROPERTIES.format(
            port=25565, rcon_port=25575, password="test", level_type="minecraft:flat", seed=396))
        self.remote = Mock(address=("127.0.0.1", 25575))
        self.remote.command.return_value = "There are 0 of a max of 4 players online: "
        self.remote.stop.side_effect = self.shutdown
        self.tail = STOP + SAVED

    def shutdown(self):
        with self.log.open("ab") as stream:
            stream.write(self.tail)
        return True

    @patch("recovery_stop.time.sleep")
    @patch("recovery_stop.released", side_effect=[False, False, True])
    def test_waits_for_lock_without_a_flush(self, probe, sleep):
        self.assertTrue(stop_and_verify(self.server, self.remote))
        self.assertEqual(self.remote.method_calls, [call.command("list"), call.stop()])
        sleep.assert_called_once()

    @patch("recovery_stop.released")
    def test_stale_incomplete_or_reordered_log(self, probe):
        for self.tail in (b"", STOP, SAVED, SAVED + STOP):
            probe.side_effect = [False, True]
            with self.subTest(tail=self.tail), patch("recovery_stop.time.monotonic", side_effect=[0, 181]):
                with self.assertRaises(TimeoutError):
                    stop_and_verify(self.server, self.remote)

    @patch("recovery_stop.released", return_value=False)
    def test_closed_port_and_complete_log_but_lock_still_held(self, probe):
        with patch("recovery_stop.time.monotonic", side_effect=[0, 181]), self.assertRaises(TimeoutError):
            stop_and_verify(self.server, self.remote)
        self.remote.stop.assert_called_once()

    @patch("recovery_stop.released", side_effect=[False, True])
    def test_save_after_watchdog_rejected(self, probe):
        self.tail = b"[Server Watchdog/ERROR] stalled\n" + STOP + SAVED
        with self.assertRaisesRegex(RuntimeError, "error during shutdown"):
            stop_and_verify(self.server, self.remote)

    @patch("recovery_stop.released", side_effect=[False, True])
    def test_completed_shutdown_with_io_failure_rejected(self, probe):
        self.tail = STOP + b"[IO-Worker-3/ERROR] Failed to save chunk\n" + SAVED
        with self.assertRaisesRegex(RuntimeError, "error during shutdown"):
            stop_and_verify(self.server, self.remote)

    @patch("recovery_stop.released", return_value=False)
    def test_refuses_players_unrecognized_roster_and_wrong_fixture(self, probe):
        for reply in ("There are 1 of a max of 4 players online: QA", "There are 0 ", ""):
            self.remote.command.return_value = reply
            with self.assertRaisesRegex(RuntimeError, "empty"):
                stop_and_verify(self.server, self.remote)
        self.remote.address = ("127.0.0.1", 25576)
        with self.assertRaisesRegex(RuntimeError, "loopback"):
            stop_and_verify(self.server, self.remote)
        self.remote.address = ("0.0.0.0", 25575)
        self.props.write_text(self.props.read_text().replace("127.0.0.1", "0.0.0.0"))
        with self.assertRaisesRegex(RuntimeError, "loopback"):
            stop_and_verify(self.server, self.remote)
        self.marker.write_text("unknown")
        with self.assertRaisesRegex(RuntimeError, "disposable"):
            stop_and_verify(self.server, self.remote)
        self.remote.stop.assert_not_called()

    def test_cross_process_lock_and_unowned_world(self):
        with self.lock.open("r+b") as handle:
            if os.name == "nt":
                import msvcrt
                msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
            else:
                import fcntl
                fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
            # POSIX record locks belong to the process, so probe from a different one.
            code = "import pathlib, recovery_stop, sys; print(recovery_stop.released(pathlib.Path(sys.argv[1])))"
            probe = subprocess.run([sys.executable, "-B", "-c", code, str(self.lock)],
                                   cwd=Path(__file__).resolve().parent, capture_output=True, check=True, timeout=10)
            self.assertEqual(probe.stdout.strip(), b"False")
        self.assertTrue(released(self.lock))
        with self.assertRaisesRegex(RuntimeError, "does not hold"):
            stop_and_verify(self.server, self.remote)
        self.remote.stop.assert_not_called()


if __name__ == "__main__":
    unittest.main()
