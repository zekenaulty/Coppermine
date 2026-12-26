"""Evaluator for one disposable Linux Survival trial. See player_trial.md before starting."""
import argparse
import fcntl
import json
import re
import shutil
import socketserver
import threading
import time
from pathlib import Path

import coppermine_client as client
import ui

MOVE = dict(forward="w", back="s", left="a", right="d", jump="space", sprint="left.control", sneak="left.shift")
BUTTON = {"attack": 0, "use": 1}
SLOTS = set("123456789")
WORLD = {**MOVE, "inventory": "e", "quests": "grave.accent", "swap": "f", "drop": "q"}
MENU = {"escape", "r", "u", "backspace", "tab", "page-up", "page-down", "space", "equal", "minus",
        "left", "right", "up", "down"}
CONTAINER = "net.minecraft.client.gui.screens.inventory."
INVENTORY = CONTAINER + "InventoryScreen"
BOOK = CONTAINER + "BookViewScreen"
SCREENS = {INVENTORY, BOOK, CONTAINER + "CraftingScreen", CONTAINER + "ContainerScreen", CONTAINER + "FurnaceScreen",
           "mezz.jei.gui.recipes.RecipesGui", "dev.ftb.mods.ftblibrary.ui.ScreenWrapper"}
SCREENS.update("dev.zythis.coppermine.client." + name + "Screen" for name in
               ("TieredStorage", "ProjectTable", "OmniFunction", "OmniMaintenance", "Station", "Kiln", "Belt"))


class Unsupported(ValueError):
    pass


class Cancelled(Exception):
    pass


def require(ok, message="unsupported input"):
    if not ok:
        raise Unsupported(message)


def bounded(value, limit, low=1, cast=int):
    try:
        number = cast(value)
    except ValueError as error:
        raise Unsupported from error
    require(low <= number <= limit)
    return number


class Trial(ui.Session):
    """Only this process knows the target, credentials or private evidence path."""

    def __init__(self, game, evidence, public):
        name = game.name.removeprefix("qa-client-")
        require(game == client.client_dir(name, game.parent.parent), "disposable QA clients only")
        self.marker = (game / client.MARKER).open()
        fcntl.flock(self.marker, fcntl.LOCK_EX | fcntl.LOCK_NB)
        super().__init__(game, evidence)
        self.public = public
        self.pins = [game / client.MARKER, self.bridge.token_file, game / "config/mineclient-bridge.json"]
        self.files = self.fingerprint()
        self.identity = None
        self.cancel = threading.Event()
        self.busy = threading.Lock()
        self.history = {}
        self.done = False
        self.previous = None
        self.limit = 240
        first = self.check()
        require(Path(f"/proc/{first['process_id']}/cwd").resolve() == game, "wrong QA process")
        require(first["player"]["name"] == client.client_user(game), "prepare with a matching --user")
        self.check_release(first)
        self.bridge.log(dict(phase="start", target=self.identity, port=self.bridge.base, wall=time.time()))

    def fingerprint(self):
        return [(p.stat().st_ino, p.stat().st_mtime_ns) if p.is_file() else None for p in self.pins]

    def check(self, cleanup=False):
        if self.files != self.fingerprint():
            raise RuntimeError("QA client files changed")
        s = self.status()
        iso = s["input_isolation"]
        identity = (s["process_id"], s["run_id"], s["player"].get("uuid"), s["world"].get("dimension"))
        if not iso["enabled"] or iso["mode"] != "process_local_virtual" or (
                self.identity and identity[:2] != self.identity[:2]):
            raise RuntimeError("lost process or isolation")
        if cleanup:
            return s
        if not s["in_world"] or (self.identity and self.identity != identity) or (
                self.state()["player"]["gamemode"] != "survival"):
            raise RuntimeError("lost Survival player or dimension")
        self.identity = identity
        return s

    @staticmethod
    def check_release(s):
        if (s["input_isolation"]["held_keys"] or s["mouse"]["held_world_buttons"]
                or s["mouse"]["screen_hold"]["held_button"] != -1 or s["held_mappings"]):
            raise RuntimeError("unreleased input")

    def post(self, route, **body):
        s = self.check(cleanup=route == "release-all")
        if route != "release-all":
            if self.cancel.is_set() or self.view(s) != self.view_at_start:
                raise Cancelled
        code, reply = self.bridge.call("POST", "/control/" + route, body, timeout=5)
        self.bridge.log(dict(step=self.step, tick=s["world"].get("game_time"), route=route,
                             request=body, status=code))
        if route == "text" and (code == 409 or (code == 200 and not reply.get("handled"))):
            self.result = "text not received"
        elif code != 200:
            raise RuntimeError(f"bridge {route} failed ({code})")

    def wait(self, ticks):
        stop = time.monotonic() + 9
        goal = self.status()["world"]["game_time"] + ticks
        while self.status()["world"]["game_time"] < goal:
            if self.cancel.wait(.03):
                raise Cancelled
            if time.monotonic() >= stop:
                raise TimeoutError

    def act(self, step, cmd, *args):
        # Delegate the real click/drag sequence to ui.Session, checking each dispatch.
        if cmd == "settle":
            return self.wait(args[0])
        if cmd == "release-all":
            return self.post(cmd)
        action, _, x, _, y, *button = args
        self.post("mouse", action=action, x=x, y=y, button=button[-1] if button else 0)

    def press_key(self, key, action="click"):
        if key in BUTTON:
            self.post("mouse", action=action, button=BUTTON[key])
        else:
            self.post("raw-key", action=action, key="key.keyboard." + key)

    def dispatch(self, args, window):
        action, *params = args
        gui = self.view_at_start[0].get("class")
        if gui == BOOK:
            # Page with the keyboard. A click on written text can invoke a link or command.
            require(action in ("see", "bookmark", "finish", "wait") or
                    (action == "key" and len(params) == 1 and params[0] in ("escape", "page-up", "page-down")))
        if action in ("see", "bookmark", "finish") and not params:
            self.done = action == "finish"
        elif action == "wait" and len(params) == 1:
            self.wait(bounded(params[0], 80))
        elif action == "look" and not gui and len(params) == 2:
            self.post("look", relative=True, yaw=bounded(params[0], 180, -180, float),
                      pitch=bounded(params[1], 90, -90, float))
        elif action == "hold" and not gui and len(params) == 2:
            keys = params[0].split("+")
            ticks = bounded(params[1], 80)
            require(len(keys) <= 4 and len(set(keys)) == len(keys) and set(keys) <= MOVE.keys() | BUTTON.keys())
            for key in keys:
                self.press_key(MOVE.get(key, key), "down")
            self.wait(ticks)
        elif action == "key" and len(params) == 1:
            key = params[0]
            if gui and key in ("shift+page-up", "shift+page-down"):
                self.press_key("left.shift", "down")
                key = key[6:]
            if not gui and key in ("drop-stack", "sneak+use"):
                self.press_key("left.control" if key == "drop-stack" else "left.shift", "down")
                key = "drop" if key == "drop-stack" else "use"
                self.wait(2)
            require(key in SLOTS or (key in MENU if gui else key in WORLD or key in BUTTON))
            # Movement polls isDown each tick. Keep a tap down until execute's guaranteed release.
            # Other actions consume queued clicks, which also need a tick before release-all.
            self.press_key(key.replace("-", ".") if gui else WORLD.get(key, key),
                           "down" if not gui and key in MOVE else "click")
            self.wait(2)
        elif action == "text" and gui == INVENTORY:
            text = " ".join(params)
            require(re.fullmatch(r"[A-Za-z0-9 @_-]{1,32}", text))
            self.post("text", text=text, submit=False)
        elif gui and action in ("hover", "shift-hover", "click", "drag", "scroll"):
            require(params)
            button = params.pop(0) if action in ("click", "drag", "scroll") else "left"
            require(len(params) in (range(4, 19, 2) if action == "drag" else [2]))

            def axis(raw, name):
                pixels = window[name]
                return bounded(raw, pixels - 1, 0) * window["gui_" + name] / pixels

            points = [(axis(x, "width"), axis(y, "height")) for x, y in zip(params[::2], params[1::2])]
            x, y = points[0]
            if action == "scroll":
                self.post("mouse", action="scroll", x=x, y=y, button=0, scrollY=bounded(button, 4, -4))
            elif action == "drag":
                require(button in ("left", "right"))
                self.drag(self.step, points, int(button == "right"), moves=2)
            elif action == "click":
                require(button in ("left", "right", "shift-left", "shift-right"))
                if button.startswith("shift-"):
                    self.press_key("left.shift", "down")
                self.press(self.step, x, y, int(button.endswith("right")))
            else:
                if action == "shift-hover":
                    self.press_key("left.shift", "down")
                self.post("mouse", action="move", x=x, y=y, button=0)
        else:
            raise Unsupported

    def execute(self, args):
        before = self.check()
        self.check_release(before)
        initial = self.view(before)
        self.view_at_start = initial
        self.bridge.log(dict(step=self.step, phase="intent", action=args, wall=time.time(),
                             tick=before["world"]["game_time"]))
        self.result = "inspect frame"
        capture = None
        try:
            try:
                if args[0] not in ("see", "finish", "bookmark"):
                    require(self.previous == initial)
                self.dispatch(args, before["window"])
                if args[0] == "shift-hover":
                    self.wait(5)
                    capture = self.capture()
            except Unsupported:
                self.result = "unsupported input or changed view"
            except (Cancelled, ui.NoDrag):
                self.result = "interrupted, check frame before continuing"
        finally:
            self.post("release-all")
            self.check_release(self.check(cleanup=True))
        if capture is None:
            self.cancel.clear()
            self.wait(4)
            capture = self.capture()
        png, view = capture
        # The bridge reads status and pixels separately. Discard a frame if either the
        # player or the view changed during capture, including release after a shift-hover.
        after = self.check()
        if view != self.view(after):
            raise RuntimeError("view changed during capture")
        self.previous = view
        frame = f"{self.step:04d}.png"
        for root in (self.bridge.evidence, self.public):
            with (root / frame).open("xb") as out:
                out.write(png)
        self.done |= self.step >= self.limit
        receipt = dict(step=self.step, result=self.result, frame=frame, next=None if self.done else self.step + 1)
        self.bridge.log(dict(**receipt, phase="result", wall=time.time(), tick=after["world"]["game_time"]))
        return receipt

    @staticmethod
    def view(s):
        screen = s["screen"]
        if screen.get("class") not in SCREENS and (screen.get("present") or "class" in screen):
            raise RuntimeError("unsupported screen")
        return screen.copy(), s["window"].copy()

    def capture(self):
        view = self.view(self.check())
        status, data = self.bridge.call("GET", "/control/frame", raw=True, timeout=10)
        if status != 200 or not data.startswith(b"\x89PNG\r\n\x1a\n"):
            raise RuntimeError("missing PNG")
        return data, view

    def handle(self, args):
        if not isinstance(args, list) or not all(isinstance(s, str) for s in args):
            return {"error": "invalid request"}
        if args == ["cancel"]:
            self.cancel.set()
            return {"result": "cancel requested"}
        if not self.busy.acquire(False):
            return {"error": "busy"}
        try:
            # A lost response does not prove that a request even reached this host.
            # Looking it up must never dispatch it or clear a cancellation.
            if args[:1] == ["receipt"]:
                if len(args) != 2 or not re.fullmatch("[1-9][0-9]{0,3}", args[1]):
                    return {"error": "receipt requires a step"}
                previous = self.history.get(int(args[1]))
                return previous[1] if previous else {"error": "no completed receipt, consult operator"}
            self.cancel.clear()
            if len(args) < 2 or not re.fullmatch("[1-9][0-9]{0,3}", args[0]):
                return {"error": "step and action required"}
            self.step = int(args[0])
            if self.step in self.history:
                previous, receipt = self.history[self.step]
                return receipt if args == previous else {"error": "step already used"}
            if self.step != len(self.history) + 1 or self.done:
                return {"error": "out of sequence"}
            try:
                receipt = self.execute(args[1:])
            except (Exception, SystemExit) as error:
                self.done = True
                self.bridge.log(dict(phase="gap", step=self.step, reason=type(error).__name__))
                raise
            self.history[self.step] = (args, receipt)
            return receipt
        finally:
            self.busy.release()


class Handler(socketserver.StreamRequestHandler):
    def handle(self):
        self.request.settimeout(3)
        try:
            args = json.loads(self.rfile.readline(1024))
        except (ValueError, OSError):
            return
        try:
            receipt = self.server.trial.handle(args)
        except (Exception, SystemExit) as error:
            print(f"Trial stopped: {error!r}. Verify release and review evidence.", flush=True)
            receipt = {"error": "trial stopped, consult operator"}
        try:
            self.wfile.write(json.dumps(receipt).encode() + b"\n")
        except (ConnectionError, TimeoutError):
            print("Reply lost. Check the numbered receipt and release evidence.", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ("game-dir", "evidence", "session"):
        parser.add_argument("--" + flag, type=Path, required=True)
    parser.add_argument("--limit", type=int, default=240)
    args = parser.parse_args()
    args.evidence.mkdir(mode=0o700)
    args.session.mkdir(mode=0o700)
    trial = Trial(args.game_dir.resolve(), args.evidence, args.session)
    trial.limit = bounded(args.limit, 9999)
    with socketserver.ThreadingUnixStreamServer(str(args.session / "input.sock"), Handler) as server:
        server.trial = trial
        server.timeout = .25
        play = shutil.copy(Path(__file__).with_name("play.py"), args.session)
        print("Ready: python3", play, "1 see", flush=True)
        while not trial.done:
            server.handle_request()


if __name__ == "__main__":
    main()
