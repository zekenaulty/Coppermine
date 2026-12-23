import contextlib
import io
import json
import sys
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import blind  # noqa: E402
import coppermine_client  # noqa: E402
import mcbotty  # noqa: E402

TOKEN = "token-that-must-never-be-logged"
PNG = b"\x89PNG\r\n\x1a\nnot-really-an-image"


class FakeBridge(BaseHTTPRequestHandler):
    """Answers like MineClient Bridge: every request needs the token, and game time moves on each state read."""
    tick = 100
    requests = []

    def _reply(self, code, body, kind="application/json"):
        data = body if isinstance(body, bytes) else json.dumps(body).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _handle(self):
        length = int(self.headers.get("Content-Length") or 0)
        body = json.loads(self.rfile.read(length)) if length else None
        FakeBridge.requests.append((self.command, self.path, body))
        if self.headers.get("Authorization") != "Bearer " + TOKEN:
            return self._reply(401, {"error": "unauthorized"})
        if self.path == "/control/state":
            FakeBridge.tick += 3
            return self._reply(200, {"world": {"game_time": FakeBridge.tick}})
        if self.path == "/control/status":
            return self._reply(200, {"in_world": True, "window": {"width": 854}, "screen": {"present": False}})
        if self.path == "/control/frame":
            return self._reply(200, PNG, "image/png")
        if self.path == "/control/screen":
            return self._reply(200, {"class": "a.b.TitleScreen", "title": "Title", "children": [
                {"class": "x.Button", "message": "Singleplayer", "x": 1, "y": 2, "width": 3, "height": 4,
                 "children": [{"class": "x.Inner", "text": "inner"}]}]})
        return self._reply(200, {"ok": True})

    do_GET = do_POST = _handle

    def log_message(self, *args):
        pass


class BridgeCli(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), FakeBridge)
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        root = Path(self.temp.name)
        self.game = root / "game"
        (self.game / "config").mkdir(parents=True)
        (self.game / "config/mineclient-bridge.json").write_text(
            json.dumps({"host": "127.0.0.1", "port": self.server.server_address[1]}), encoding="utf-8")
        (self.game / "config/mineclient-bridge.token").write_text(TOKEN, encoding="utf-8")
        self.evidence = root / "evidence"
        FakeBridge.requests = []

    def tearDown(self):
        self.temp.cleanup()

    def run_cli(self, *args):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = mcbotty.main(["--game-dir", str(self.game), "--evidence", str(self.evidence), "--step", "s", *args])
        return code, out.getvalue()

    def test_a_remote_bridge_host_is_refused(self):
        (self.game / "config/mineclient-bridge.json").write_text(json.dumps({"host": "10.0.0.5"}), encoding="utf-8")
        with self.assertRaises(SystemExit):
            mcbotty.Bridge(self.game, self.evidence)

    def test_commands_are_logged_with_an_id_and_never_the_token(self):
        code, out = self.run_cli("command", "time set 6000")
        self.assertEqual(code, 0)
        self.assertIn(("POST", "/control/command", {"command": "time set 6000"}), FakeBridge.requests)
        log = (self.evidence / "actions.jsonl").read_text(encoding="utf-8")
        entry = json.loads(log)
        self.assertEqual((entry["cmd"], entry["step"], entry["status"]), ("command", "s", 200))
        self.assertEqual(len(entry["action"]), 12)
        self.assertIsNotNone(entry["game_time_before"])
        self.assertNotIn(TOKEN, log)
        self.assertNotIn(TOKEN, out)

    def test_a_frame_is_saved_with_its_game_ticks(self):
        code, _ = self.run_cli("frame", "F0", "--settle", "5")
        self.assertEqual(code, 0)
        self.assertEqual((self.evidence / "F0.png").read_bytes(), PNG)
        meta = json.loads((self.evidence / "F0.json").read_text(encoding="utf-8"))
        self.assertEqual((meta["image"], meta["step"]), ("F0.png", "s"))
        self.assertLess(meta["game_time_before"], meta["game_time_after"])
        self.assertEqual(meta["window"], {"width": 854})
        self.assertNotIn(TOKEN, (self.evidence / "actions.jsonl").read_text(encoding="utf-8"))

    def test_widgets_lists_nested_labels(self):
        code, out = self.run_cli("widgets")
        self.assertEqual(code, 0)
        self.assertIn("TitleScreen | Title", out)
        self.assertIn("Button 'Singleplayer' 1,2 3x4", out)
        self.assertIn("  Inner 'inner'", out)


class Blind(unittest.TestCase):
    def test_labels_hide_which_build_is_which_until_a_verdict_exists(self):
        with tempfile.TemporaryDirectory() as temp:
            run = Path(temp) / "run"
            builds = {"before": {"commit": "a" * 40, "digest": "1" * 64}, "after": {"commit": "b" * 40, "digest": "2" * 64}}
            public = blind.seal(builds, run)
            self.assertEqual(sorted(public), ["A", "B"])
            self.assertEqual(sorted(public.values()), ["1" * 64, "2" * 64])
            self.assertNotIn("before", (run / blind.LABELS).read_text(encoding="utf-8"))
            with self.assertRaises(FileExistsError):
                blind.seal(builds, run)
            verdict = Path(temp) / "verdict.md"
            with self.assertRaises(SystemExit):
                blind.unseal(run, verdict)
            verdict.write_text("  \n", encoding="utf-8")
            with self.assertRaises(SystemExit):
                blind.unseal(run, verdict)
            verdict.write_text("A keeps the marker.\n", encoding="utf-8")
            sealed = blind.unseal(run, verdict)
            self.assertEqual({sealed[label]["digest"] for label in sealed}, set(public.values()))
            for label, record in sealed.items():
                self.assertEqual(builds[record["name"]]["digest"], public[label])

    def test_one_build_is_not_a_comparison(self):
        with tempfile.TemporaryDirectory() as temp, self.assertRaises(ValueError):
            blind.seal({"only": {"digest": "1" * 64}}, temp)


class DisposableClients(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.template = self.root / "template"
        (self.template / "config").mkdir(parents=True)
        (self.template / "options.txt").write_text("guiScale:2\n", encoding="utf-8")
        self.jar = self.root / "bridge.jar"
        self.jar.write_bytes(b"jar")

    def tearDown(self):
        self.temp.cleanup()

    def test_names_cannot_leave_the_qa_folders(self):
        for name in ("../coppermine-client", "Pilot", "", "a/b", "x" * 41):
            with self.assertRaises(SystemExit):
                coppermine_client.client_dir(name, self.root)
        self.assertEqual(coppermine_client.client_dir("pilot", self.root), self.root / "runs/qa-client-pilot")

    def test_prepare_never_replaces_a_folder_it_did_not_make(self):
        played = self.root / "runs/qa-client-pilot"
        (played / "saves/My World").mkdir(parents=True)
        with self.assertRaises(SystemExit):
            coppermine_client.prepare("pilot", self.jar, self.root, self.template)
        self.assertTrue((played / "saves/My World").is_dir())

    def test_prepare_rebuilds_its_own_folder_from_the_template(self):
        target = coppermine_client.prepare("pilot", self.jar, self.root, self.template)
        (target / "saves/Old").mkdir(parents=True)
        target = coppermine_client.prepare("pilot", self.jar, self.root, self.template)
        self.assertFalse((target / "saves").exists())
        self.assertTrue((target / coppermine_client.MARKER).is_file())
        self.assertEqual((target / "options.txt").read_text(encoding="utf-8"), "guiScale:2\n")
        self.assertEqual((target / "mods/bridge.jar").read_bytes(), b"jar")

    def test_builds_must_share_both_lock_files_with_this_checkout(self):
        tree = self.root / "tree"
        for base in (self.root, tree):
            (base / "coppermine").mkdir(parents=True, exist_ok=True)
            (base / "pack.lock.json").write_bytes(b'{"minecraft": "1.21.1"}\n')
            (base / "coppermine/mods.lock.json").write_bytes(b'{"mods": ["create"]}\n')
        (tree / "pack.lock.json").write_bytes(b'{"minecraft": "1.21.1"}\r\n')
        self.assertEqual(coppermine_client.lock_mismatches(tree, self.root), [])
        (tree / "coppermine/mods.lock.json").write_bytes(b'{"mods": ["create", "jei"]}\n')
        self.assertEqual(coppermine_client.lock_mismatches(tree, self.root), ["coppermine/mods.lock.json"])
        (tree / "pack.lock.json").unlink()
        self.assertEqual(coppermine_client.lock_mismatches(tree, self.root),
                         ["pack.lock.json", "coppermine/mods.lock.json"])

    def test_the_window_size_reaches_the_early_window_and_the_options(self):
        target = coppermine_client.prepare("pilot", self.jar, self.root, self.template)
        (target / "config/fml.toml").write_text("earlyWindowControl = true\nearlyWindowWidth = 854\nearlyWindowHeight = 480\n",
                                                encoding="utf-8")
        (target / "options.txt").write_text("guiScale:3\noverrideWidth:0\n", encoding="utf-8")
        coppermine_client.size_window(target, 1280, 720)
        fml = (target / "config/fml.toml").read_text(encoding="utf-8")
        self.assertIn("earlyWindowWidth = 1280\n", fml)
        self.assertIn("earlyWindowHeight = 720\n", fml)
        self.assertIn("earlyWindowControl = true", fml)
        self.assertEqual((target / "options.txt").read_text(encoding="utf-8").splitlines(),
                         ["guiScale:3", "overrideWidth:1280", "overrideHeight:720"])
        (target / "config/fml.toml").unlink()
        coppermine_client.size_window(target, 960, 720)
        self.assertEqual((target / "config/fml.toml").read_text(encoding="utf-8"),
                         "earlyWindowWidth = 960\nearlyWindowHeight = 720\n")
        self.assertEqual(coppermine_client.window_size("1280x720"), (1280, 720))
        for bad in ("1280", "big", "12x7", None):
            with self.assertRaises(SystemExit):
                coppermine_client.window_size(bad)

    def test_launch_needs_a_prepared_folder_and_a_real_digest(self):
        with self.assertRaises(SystemExit):
            coppermine_client.launch("pilot", "not-a-digest", root=self.root)
        with self.assertRaises(SystemExit):
            coppermine_client.launch("pilot", "0" * 64, root=self.root)


try:
    import PIL  # noqa: F401
    HAVE_PIL = True
except ImportError:
    HAVE_PIL = False


@unittest.skipUnless(HAVE_PIL, "framediff needs Pillow")
class FrameDiff(unittest.TestCase):
    def test_counts_pixels_past_the_threshold_in_any_channel(self):
        from PIL import Image
        import framediff
        with tempfile.TemporaryDirectory() as temp:
            a, b, c = (Path(temp) / name for name in ("a.png", "b.png", "c.png"))
            Image.new("RGB", (4, 4), (10, 10, 10)).save(a)
            image = Image.new("RGB", (4, 4), (10, 10, 10))
            image.putpixel((2, 1), (10, 10, 60))
            image.save(b)
            faint = Image.new("RGB", (4, 4), (10, 10, 10))
            faint.putpixel((0, 0), (20, 20, 20))
            faint.save(c)
            count, box, _ = framediff.compare(a, b)
            self.assertEqual((count, box), (1, (2, 1, 3, 2)))
            self.assertEqual(framediff.compare(a, c)[:2], (0, None))
            self.assertEqual(framediff.compare(a, a)[:2], (0, None))


if __name__ == "__main__":
    unittest.main()
