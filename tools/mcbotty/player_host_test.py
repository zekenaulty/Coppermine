"""The player protocol must stay narrower than McBotty even for hand-written requests."""
import json
import sys
import tempfile
import threading
import unittest
from pathlib import Path
from unittest.mock import Mock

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

    def test_cancel_releases_and_rechecks(self):
        self.trial.wait.side_effect = [host.Cancelled(), None]
        receipt = self.trial.handle(["2", "hold", "attack", "3"])
        self.assertIn("interrupted", receipt["result"])
        self.trial.bridge.call.assert_any_call("POST", "/control/release-all", {}, timeout=5)
        self.status["input_isolation"]["held_keys"] = 1
        with self.assertRaises(RuntimeError):
            self.trial.handle(["3", "see"])
        self.assertTrue(self.trial.done)

    def test_target_change_disarms_before_dispatch(self):
        self.status["player"]["uuid"] = "someone else"
        with self.assertRaises(RuntimeError):
            self.trial.handle(["2", "key", "drop"])
        self.assertEqual(self.sent(), [])
        self.assertTrue(self.trial.done)
