"""The player protocol must stay narrower than McBotty even for hand-written requests."""
import json
import sys
import tempfile
import threading
import unittest
from pathlib import Path
from unittest.mock import Mock, call, patch

if sys.platform == "linux":
    import player_host as host


@unittest.skipUnless(sys.platform == "linux", "Linux-only trial host")
class PlayerControls(unittest.TestCase):
    def setUp(self):
        root = tempfile.TemporaryDirectory()
        self.addCleanup(root.cleanup)
        view = Path(root.name)
        self.trial = t = host.Trial.__new__(host.Trial)
        t.limit, t.done, t.history, t.public = 100, False, {}, view
        t.busy, t.cancel = threading.Lock(), threading.Event()
        t.bridge = Mock(evidence=view / "private")
        t.bridge.evidence.mkdir()
        t.bridge.call.side_effect = lambda method, *a, **kw: (200, b"\x89PNG\r\n\x1a\n" if method == "GET" else {})
        t.wait = Mock()
        t.fingerprint, t.files = Mock(return_value=[]), []
        t.identity = None
        self.status = dict(in_world=True, process_id=1, run_id="run", player=dict(uuid="hidden", x=101),
                           world=dict(game_time=100, dimension="private"), screen={},
                           window=dict(width=800, height=600, gui_width=400, gui_height=300),
                           input_isolation=dict(enabled=True, mode="process_local_virtual", held_keys=0),
                           held_mappings=[], mouse=dict(held_world_buttons=[], screen_hold=dict(held_button=-1)))
        t.status = Mock(return_value=self.status)
        t.state = Mock(return_value={"player": {"gamemode": "survival"}})
        t.previous = None
        t.handle(["1", "see"])

    def sent(self):
        return [(path, body) for (method, path, *params), _ in self.trial.bridge.call.call_args_list
                if method == "POST" and path != "/control/release-all" for body in params]

    def test_receipt_lookup_cannot_submit_or_cancel_input(self):
        t = self.trial
        received = t.handle(["2", "key", "use"])
        t.bridge.reset_mock()
        t.cancel.set()
        with t.busy:
            self.assertEqual(t.handle(["receipt", "2"]), {"error": "busy"})
        self.assertEqual(t.handle(["receipt", "2"]), received)
        for invalid in (["receipt", "3"], ["receipt", "2", "key", "use"], ["receipt", "02"], ["receipt"]):
            self.assertIn("error", t.handle(invalid))
        self.assertTrue(t.cancel.is_set())
        self.assertEqual(t.step, 2)
        self.assertEqual(len(t.history), 2)
        self.assertEqual(t.bridge.mock_calls, [])
        self.assertEqual(t.handle(["3", "see"])["next"], 4)

    def test_lost_socket_reply_preserves_the_completed_action(self):
        handler = host.Handler.__new__(host.Handler)
        handler.server = Mock(trial=self.trial)
        handler.rfile = Mock()
        handler.rfile.readline.return_value = b'["2","key","use"]\n'
        handler.wfile = Mock()
        handler.wfile.write.side_effect = BrokenPipeError()
        handler.request = Mock()
        with patch("builtins.print"):
            handler.handle()
        self.assertEqual(self.trial.handle(["receipt", "2"])["next"], 3)
        self.assertEqual(len(self.sent()), 1)

    def test_written_book_is_read_only(self):
        self.status["screen"] = {"class": host.BOOK}
        t = self.trial
        t.handle(["2", "see"])
        for step, action in enumerate(("click left 100 100", "text run", "key space", "key shift+page-up"), 3):
            result = t.handle([str(step), *action.split()])
            self.assertIn("unsupported", result["result"])
        self.assertFalse(self.sent())
        for step, key in enumerate(("page-down", "page-up", "escape"), 7):
            t.handle([str(step), "key", key])
        self.assertEqual([args["key"] for _, args in self.sent()],
                         ["key.keyboard.page.down", "key.keyboard.page.up", "key.keyboard.escape"])

    def test_no_unrestricted_routes_or_hidden_results(self):
        probes = ["command list", "state", "key f3", "key escape", "key slash", "hold use+t 2",
                  "key chat", "hold forward 81", "look nan 0", "text name", "frame ../x"]
        for step, probe in enumerate(probes, 2):
            receipt = self.trial.handle([str(step), *probe.split()])
            self.assertIn("unsupported", receipt["result"])
            self.assertEqual(set(receipt), {"step", "next", "result", "frame"})
            self.assertNotIn("hidden", json.dumps(receipt))
        self.assertEqual(self.sent(), [])

    def test_visible_pixels_and_inventory_text_only(self):
        self.status["screen"] = {"class": host.INVENTORY}
        self.trial.handle(["2", "click", "left", "0", "0"])  # changed screen
        self.trial.handle(["3", "text", "/give"])
        self.trial.handle(["4", "click"])
        self.trial.handle(["5", "hover", "800", "0"])
        self.trial.handle(["6", "hover", "60", "40"])
        self.trial.handle(["7", "text", "stick"])
        self.assertEqual(self.sent(), [("/control/mouse", dict(action="move", x=30, y=20, button=0)),
                                      ("/control/text", dict(text="stick", submit=False))])

    def test_lost_receipt_does_not_move_again(self):
        move = ["2", "hold", "forward", "5"]
        receipt = self.trial.handle(move)
        self.assertEqual(receipt, self.trial.handle(move))
        self.assertIn("error", self.trial.handle(["2", "key", "use"]))
        self.assertIn("error", self.trial.handle(["4", "key", "use"]))
        self.assertEqual(self.sent(), [("/control/raw-key", dict(action="down", key="key.keyboard.w"))])

    def test_movement_taps_stay_down_across_ticks_but_menu_arrows_click(self):
        actions = Mock()
        actions.attach_mock(self.trial.bridge.call, "bridge")
        actions.attach_mock(self.trial.wait, "wait")
        for step, (key, physical) in enumerate(host.MOVE.items(), 2):
            with self.subTest(key=key):
                self.trial.handle([str(step), "key", key])
                actions.assert_has_calls([
                    call.bridge("POST", "/control/raw-key", dict(key="key.keyboard." + physical, action="down"), timeout=5),
                    call.wait(2),
                    call.bridge("POST", "/control/release-all", {}, timeout=5),
                ])
                actions.reset_mock()
        self.status["screen"] = {"class": host.INVENTORY}
        self.trial.handle([str(step + 1), "see"])
        self.trial.handle([str(step + 2), "key", "left"])
        self.assertEqual(self.sent(), [("/control/raw-key", dict(action="click", key="key.keyboard.left"))])

    def test_capture_discards_changed_target_or_view_before_writing_png(self):
        self.status["screen"] = {"class": host.INVENTORY, "title": "Inventory"}
        self.trial.handle(["2", "see"])
        self.trial.step = 3
        for group, key, value in [("player", "uuid", "other"), ("world", "dimension", "elsewhere"),
                                  ("screen", "class", "ChatScreen"), ("screen", "title", "Different"),
                                  ("window", "width", 1600)]:
            with self.subTest(field=key), patch.dict(self.status[group]):
                def changed(method, *args, **kwargs):
                    if method == "GET":
                        self.status[group][key] = value
                        return 200, b"\x89PNG\r\n\x1a\n"
                    return 200, {}

                self.trial.bridge.call.side_effect = changed
                with self.assertRaises(RuntimeError):
                    self.trial.execute(["see"])
                for folder in (self.trial.public, self.trial.bridge.evidence):
                    self.assertFalse((folder / "0003.png").exists())

    def test_shift_hover_rechecks_view_after_releasing_shift(self):
        self.status["screen"] = {"class": host.INVENTORY}
        self.trial.handle(["2", "see"])

        def changed(method, path, *args, **kwargs):
            if path == "/control/release-all":
                self.status["screen"] = {}
            return 200, b"\x89PNG\r\n\x1a\n" if method == "GET" else {}

        self.trial.bridge.call.side_effect = changed
        with self.assertRaises(RuntimeError):
            self.trial.handle(["3", "shift-hover", "20", "20"])
        self.assertTrue(self.trial.done)
        self.assertFalse((self.trial.public / "0003.png").exists())

    def test_cancel_releases_and_rechecks(self):
        self.trial.wait.side_effect = [host.Cancelled(), None]
        receipt = self.trial.handle(["2", "hold", "attack", "3"])
        self.assertIn("interrupted", receipt["result"])
        self.trial.bridge.call.assert_any_call("POST", "/control/release-all", {}, timeout=5)
        self.status["input_isolation"]["held_keys"] = 1
        with self.assertRaises(RuntimeError):
            self.trial.handle(["3", "see"])
        self.assertTrue(self.trial.done)

    def test_same_class_drift_blocks_dispatch_but_allows_release(self):
        self.status["screen"] = {"class": host.INVENTORY, "title": "Inventory"}
        self.trial.view_at_start = self.trial.view(self.status)
        for group, key, value in [("window", "width", 1400), ("screen", "title", "Other")]:
            with self.subTest(field=key), patch.dict(self.status[group], {key: value}):
                with self.assertRaises(host.Cancelled):
                    self.trial.post("mouse", action="click", x=10, y=10, button=0)
                self.trial.post("release-all")
        self.assertEqual(self.sent(), [])

    def test_target_change_disarms_before_dispatch(self):
        self.status["player"]["uuid"] = "someone else"
        with self.assertRaises(RuntimeError):
            self.trial.handle(["2", "key", "drop"])
        self.assertEqual(self.sent(), [])
        self.assertTrue(self.trial.done)
