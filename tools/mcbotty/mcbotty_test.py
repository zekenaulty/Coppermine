import contextlib
import io
import json
import os
import shutil
import socket
import struct
import sys
import tempfile
import threading
import time
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import blind  # noqa: E402
import coppermine_client  # noqa: E402
import jei  # noqa: E402
import mcbotty  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402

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


class TwoPlayers(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.template = self.root / "template"
        (self.template / "config").mkdir(parents=True)
        (self.template / "config/mineclient-bridge.json").write_text('{"enabled":true,"host":"127.0.0.1","port":38121}',
                                                                     encoding="utf-8")
        (self.template / "options.txt").write_text("guiScale:2\n", encoding="utf-8")
        self.jar = self.root / "bridge.jar"
        self.jar.write_bytes(b"jar")
        self.eula = self.root / "accepted-eula.txt"
        self.eula.write_text("#By changing the setting below to TRUE you are indicating your agreement\neula=true\n",
                             encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def test_each_client_gets_its_own_player_name_and_bridge_port(self):
        target = coppermine_client.prepare("bravo", self.jar, self.root, self.template, user="QA_Bravo", bridge_port=38123)
        self.assertEqual(json.loads((target / "config/mineclient-bridge.json").read_text(encoding="utf-8"))["port"], 38123)
        self.assertEqual(coppermine_client.client_user(target), "QA_Bravo")
        self.assertEqual(mcbotty.Bridge(target, self.root / "ev").base, "http://127.0.0.1:38123")
        plain = coppermine_client.prepare("pilot", self.jar, self.root, self.template)
        self.assertIsNone(coppermine_client.client_user(plain))
        self.assertEqual(json.loads((plain / "config/mineclient-bridge.json").read_text(encoding="utf-8"))["port"], 38121)
        for user in ("QA Bravo", "ab", "x" * 17, "bravo-1"):
            with self.assertRaises(SystemExit):
                coppermine_client.prepare("bravo", self.jar, self.root, self.template, user=user)
        for bad in (80, 70000, "38123"):
            with self.assertRaises(SystemExit):
                coppermine_client.prepare("bravo", self.jar, self.root, self.template, bridge_port=bad)

    def test_a_server_folder_needs_an_accepted_eula_and_stays_on_loopback(self):
        unaccepted = self.root / "eula.txt"
        unaccepted.write_text("eula=false\n", encoding="utf-8")
        with self.assertRaises(SystemExit):
            coppermine_client.prepare_server("pair", unaccepted, self.root)
        with self.assertRaises(SystemExit):
            coppermine_client.prepare_server("pair", self.root / "missing.txt", self.root)
        self.assertFalse((self.root / "runs/qa-server-pair").exists())
        target = coppermine_client.prepare_server("pair", self.eula, self.root, seed="263")
        self.assertEqual(target, self.root / "runs/qa-server-pair")
        self.assertEqual((target / "eula.txt").read_bytes(), self.eula.read_bytes())
        values = rcon.properties(target)
        self.assertEqual((values["server-ip"], values["online-mode"], values["enable-rcon"]), ("127.0.0.1", "false", "true"))
        self.assertEqual((values["server-port"], values["rcon.port"], values["level-type"], values["level-seed"]),
                         ("25601", "25611", "coppermine:hub", "263"))
        first = values["rcon.password"]
        self.assertGreaterEqual(len(first), 24)
        self.assertIn("maxThreads = 1", (target / "config/fml.toml").read_text(encoding="utf-8"))
        target = coppermine_client.prepare_server("pair", self.eula, self.root)
        self.assertNotEqual(rcon.properties(target)["rcon.password"], first)

    def test_a_server_folder_mcbotty_did_not_make_is_never_replaced(self):
        played = self.root / "runs/qa-server-pair"
        (played / "world").mkdir(parents=True)
        with self.assertRaises(SystemExit):
            coppermine_client.prepare_server("pair", self.eula, self.root)
        self.assertTrue((played / "world").is_dir())
        for name in ("../coppermine-server", "Pair", ""):
            with self.assertRaises(SystemExit):
                coppermine_client.server_dir(name, self.root)
        for bad in ({"server_port": 25601, "rcon_port": 25601}, {"level_type": "hub; op"}, {"seed": "1 2"}):
            with self.assertRaises(SystemExit):
                coppermine_client.prepare_server("fresh", self.eula, self.root, **bad)

    def test_launches_need_a_prepared_folder_a_digest_and_a_sane_heap(self):
        with self.assertRaises(SystemExit):
            coppermine_client.launch_server("pair", "0" * 64, root=self.root)
        coppermine_client.prepare_server("pair", self.eula, self.root)
        with self.assertRaises(SystemExit):
            coppermine_client.launch_server("pair", "not-a-digest", root=self.root)
        for bad in ("3", "3g", "0G", "100G", "512M", "3.5G"):
            with self.assertRaises(SystemExit):
                coppermine_client.heap_size(bad)
        self.assertEqual(coppermine_client.heap_size("3G"), "3G")
        self.assertEqual(coppermine_client.heap_size("3584M"), "3584M")

    def test_together_runs_steps_at_once_and_raises_after_all_finish(self):
        started, finished = [], []

        def step(name, fail=False):
            started.append(name)
            time.sleep(0.2)
            finished.append(name)
            if fail:
                raise SystemExit(f"{name} failed")
            return name

        begin = time.monotonic()
        self.assertEqual(ui.together(lambda: step("a"), lambda: step("b")), ["a", "b"])
        self.assertLess(time.monotonic() - begin, 0.39)
        finished.clear()
        with self.assertRaises(SystemExit):
            ui.together(lambda: step("c", fail=True), lambda: step("d"))
        self.assertEqual(sorted(finished), ["c", "d"])


class FakeHold(ui.Session):
    """A Session whose bridge counts one drag event for each move while a button is held."""
    def __init__(self, closes_after=None):  # noqa: super().__init__ would look for a client folder
        self.steps, self.closes_after = [], closes_after
        self.hold = {"held_button": -1, "drag_events": 0, "ended": ""}

    def status(self):
        return {"mouse": {"screen_hold": dict(self.hold)}}

    def act(self, step, cmd, *args):
        action = args[0] if cmd == "mouse" else cmd
        self.steps.append((action, *(args[2:5:2] if cmd == "mouse" else ())))
        if action == "hold":
            self.hold = {"held_button": args[6], "drag_events": 0, "ended": ""}
        elif action == "move" and self.hold["held_button"] >= 0:
            self.hold["drag_events"] += 1
            if self.hold["drag_events"] == self.closes_after:
                self.hold.update(held_button=-1, ended="screen_changed")
        elif action in ("up", "release-all") and self.hold["held_button"] >= 0:
            self.hold.update(held_button=-1, ended="released" if action == "up" else "release_all")

    def count(self, action):
        return sum(step[0] == action for step in self.steps)


class Drag(unittest.TestCase):
    def test_one_press_moves_through_every_point_and_one_release(self):
        session, seen = FakeHold(), []
        hold = session.drag("d", [(0, 0), (8, 0), (8, 4)], button=1, moves=2, at=lambda i, h: seen.append((i, h["held_button"])))
        self.assertEqual((hold["drag_events"], hold["trail"], hold["ended"]), (4, [0, 2, 4], "released"))
        self.assertEqual(seen, [(0, 1), (1, 1), (2, 1)])
        self.assertEqual([s for s in session.steps if s[0] != "settle"],
                         [("move", 0, 0), ("hold", 0, 0), ("move", 4, 0), ("move", 8, 0), ("move", 8, 2), ("move", 8, 4), ("up", 8, 4)])

    def test_a_press_and_release_is_not_a_drag(self):
        with self.assertRaises(ui.NoDrag):
            FakeHold().drag("d", [(3, 3)])

    def test_the_button_is_released_when_a_check_fails_or_the_screen_goes(self):
        def fail(index, hold):
            raise ValueError("check")

        session = FakeHold()
        with self.assertRaises(ValueError):
            session.drag("d", [(0, 0), (8, 0)], at=fail)
        self.assertEqual((session.hold["held_button"], session.count("release-all"), session.count("up")), (-1, 1, 0))
        session = FakeHold(closes_after=1)
        with self.assertRaisesRegex(ui.NoDrag, "screen_changed"):
            session.drag("d", [(0, 0), (8, 0)])
        self.assertEqual((session.count("release-all"), session.count("up")), (1, 0))

    def test_a_bridge_without_the_patch_is_named(self):
        session = FakeHold()
        session.status = lambda: {"mouse": {}}
        with self.assertRaisesRegex(SystemExit, "screen-hold.patch"):
            session.drag("d", [(0, 0), (8, 0)])


class Jei(unittest.TestCase):
    """The locator against a made-up report: two recipes, one of them without its ingredients, and one scrolled away."""
    def session(self, screen_class="mezz.jei.gui.recipes.RecipesGui", **changes):
        def control(role, recipe, y, visible=True, active=True):
            return {"role": role, "x": 10, "y": y, "width": 12, "height": 12, "visible": visible, "active": active,
                    "context": {"recipe": recipe, "category": "minecraft:crafting", "outputs": [recipe]}}

        session = FakeHold()
        session.screen = lambda: {"class": screen_class, "jei": {"controls": [
            {"role": "next_page", "x": 0, "y": 0, "width": 13, "height": 13, "visible": True, "active": True},
            control("transfer", "a:one", 20), control("recipe_button", "a:one", 5),
            control("transfer", "a:two", 60, active=False), control("transfer", "a:far", 900, visible=False)]}, **changes}
        return session

    def test_each_state_is_told_apart(self):
        session = self.session()
        for context, state in (({"recipe": "a:one"}, "enabled"), ({"output": "a:two"}, "disabled"), ({"recipe": "a:far"}, "absent"),
                               ({"recipe": "a:three"}, "absent"), ({}, "ambiguous"), ({"category": "minecraft:smelting"}, "absent")):
            self.assertEqual(jei.find(session, "transfer", **context)["state"], state, context)
        self.assertEqual(jei.find(session, "next_page")["state"], "enabled")
        self.assertEqual(jei.find(self.session("a.OtherScreen"), "transfer")["state"], "absent")

    def test_a_recipe_on_a_later_page_is_found_and_the_last_page_ends_the_search(self):
        pages = [["a:one"], ["a:two"], ["a:three"]]
        session = FakeHold()
        session.page = 0
        session.screen = lambda: {"class": "mezz.jei.gui.recipes.RecipesGui", "jei": {"page": session.page, "controls": [
            {"role": "next_page", "x": 0, "y": 0, "width": 13, "height": 13, "visible": True, "active": True}] + [
            {"role": "transfer", "x": 0, "y": 40, "width": 13, "height": 13, "visible": True, "active": False,
             "context": {"recipe": recipe}} for recipe in pages[session.page]]}}
        act = session.act

        def turning(step, cmd, *args):
            act(step, cmd, *args)
            if args[:1] == ("up",):
                session.page = (session.page + 1) % 3

        session.act = turning
        self.assertEqual((jei.turn_to(session, "t", "transfer", recipe="a:three")["state"], session.page), ("disabled", 2))
        self.assertEqual((jei.turn_to(session, "t", "transfer", recipe="a:none")["state"], session.page), ("absent", 0))

    def test_a_press_is_one_real_click_on_the_button_with_shift_held_around_it(self):
        session = self.session()
        jei.press(session, "craft", "transfer", recipe="a:one", shift=True)
        self.assertEqual([step for step in session.steps if step[0] != "settle"],
                         [("raw-key",), ("move", 16.0, 26.0), ("hold", 16.0, 26.0), ("up", 16.0, 26.0), ("raw-key",)])

    def test_anything_but_one_enabled_button_is_refused_with_evidence_and_no_click(self):
        with tempfile.TemporaryDirectory() as folder:
            session, frames = self.session(), []
            session.bridge = type("Bridge", (), {"evidence": Path(folder)})
            session.frame = lambda name, settle=0: frames.append(name)
            for step, context, state in (("vague one", {}, "ambiguous"), ("short", {"recipe": "a:two"}, "disabled")):
                with self.assertRaisesRegex(jei.NoControl, state):
                    jei.press(session, step, "transfer", **context)
            self.assertEqual((session.steps, frames), ([], ["vague-one", "short"]))
            self.assertEqual(len(json.loads((Path(folder) / "vague-one-controls.json").read_text())["matches"]), 2)

    def test_a_bridge_that_cannot_report_is_not_mistaken_for_an_absent_button(self):
        session = FakeHold()
        session.screen = lambda: {"class": "mezz.jei.gui.recipes.RecipesGui"}
        with self.assertRaisesRegex(SystemExit, "jei-controls.patch"):
            jei.find(session, "transfer")
        with self.assertRaisesRegex(SystemExit, "can't be read"):
            jei.find(self.session(jei={"error": "NoSuchFieldException", "controls": []}), "transfer")


class FakeRcon(threading.Thread):
    """Answers like a vanilla server: a login packet, then one reply per command, split into 4096-character parts."""
    PASSWORD = "secret-that-must-never-print"

    def __init__(self):
        super().__init__(daemon=True)
        self.listener = socket.socket()
        self.listener.bind(("127.0.0.1", 0))
        self.listener.listen(1)
        self.port = self.listener.getsockname()[1]
        self.commands = []

    @staticmethod
    def exactly(conn, count):
        data = b""
        while len(data) < count:
            chunk = conn.recv(count - len(data))
            if not chunk:
                raise OSError("client left")
            data += chunk
        return data

    def read(self, conn):
        size = struct.unpack("<i", self.exactly(conn, 4))[0]
        data = self.exactly(conn, size)
        request_id, kind = struct.unpack("<ii", data[:8])
        return request_id, kind, data[8:-2].decode("utf-8")

    def run(self):
        while True:
            try:
                conn, _ = self.listener.accept()
            except OSError:
                return
            with conn:
                try:
                    request_id, kind, text = self.read(conn)
                    conn.sendall(rcon.packet(request_id if text == self.PASSWORD else -1, 2, ""))
                    while True:
                        request_id, kind, text = self.read(conn)
                        self.commands.append(text)
                        reply = "x" * 5000 if text == "long" else f"ran {text}"
                        for start in range(0, len(reply), 4096):
                            conn.sendall(rcon.packet(request_id, 0, reply[start:start + 4096]))
                except (OSError, struct.error):
                    continue


class Rcon(unittest.TestCase):
    def setUp(self):
        self.server = FakeRcon()
        self.server.start()
        self.temp = tempfile.TemporaryDirectory()
        self.dir = Path(self.temp.name)

    def tearDown(self):
        self.server.listener.close()
        self.temp.cleanup()

    def write(self, ip="127.0.0.1", password=FakeRcon.PASSWORD):
        (self.dir / "server.properties").write_text(
            f"server-ip={ip}\nenable-rcon=true\nrcon.port={self.server.port}\nrcon.password={password}\n", encoding="utf-8")

    def test_commands_and_long_replies_come_back_whole(self):
        self.write()
        client = rcon.Rcon.for_server(self.dir, timeout=5)
        self.assertEqual(client.command("list"), "ran list")
        self.assertEqual(client.command("long"), "x" * 5000)
        client.close()
        self.assertEqual(self.server.commands, ["list", "long"])

    def test_a_wrong_password_or_a_public_server_is_refused(self):
        self.write(password="wrong")
        with self.assertRaises(SystemExit):
            rcon.Rcon.for_server(self.dir, timeout=5).command("list")
        self.write(ip="")
        with self.assertRaises(SystemExit):
            rcon.Rcon.for_server(self.dir)
        self.write(ip="0.0.0.0")
        with self.assertRaises(SystemExit):
            rcon.Rcon.for_server(self.dir)

    def test_the_cli_prints_the_reply_and_never_the_password(self):
        self.write()
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            rcon.main(["--server-dir", str(self.dir), "time", "query", "daytime"])
        self.assertEqual(out.getvalue().strip(), "ran time query daytime")
        self.assertNotIn(FakeRcon.PASSWORD, out.getvalue())

    @unittest.skipUnless(sys.platform == "win32" or shutil.which("lsof"), "needs netstat or lsof")
    def test_a_hung_server_is_found_only_by_holding_both_of_its_ports(self):
        game = socket.socket()
        game.bind(("127.0.0.1", 0))
        game.listen()
        try:
            port = game.getsockname()[1]
            self.write()
            with (self.dir / "server.properties").open("a", encoding="utf-8") as out:
                out.write(f"server-port={port}\n")
            self.assertEqual(rcon.server_process(self.dir), os.getpid())
            game.close()
            self.assertIsNone(rcon.server_process(self.dir))
        finally:
            game.close()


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
