"""Scripted-run helpers on top of mcbotty: find screen widgets by their labels, never by fixed positions.

Session(game_dir, evidence) wraps one disposable client. Every helper goes through mcbotty's CLI entry point, so each
step lands in actions.jsonl with its action ID and step label. Nothing here knows about any particular mod.

Two players: make one Session per client, each with its own evidence folder, and drive them from one script. Steps
run one after the other unless wrapped in together(), which runs them at once and waits for all of them:

    alpha = Session("runs/qa-client-alpha", evidence / "alpha", "Alpha")
    bravo = Session("runs/qa-client-bravo", evidence / "bravo", "Bravo")
    together(lambda: alpha.join_server("127.0.0.1:25601"), lambda: bravo.join_server("127.0.0.1:25601"))
"""
import threading
import time
from pathlib import Path
from urllib.error import URLError

import mcbotty

BRIDGE_INTERRUPTION = (TimeoutError, ConnectionError, URLError)


class NoDrag(SystemExit):
    """A drag the screen never saw, or one that ended before its last point."""


def together(*steps):
    """Run each step in its own thread and return their results in order. The first failure is raised after all
    steps have finished, so no client is left mid-step."""
    results, errors = [None] * len(steps), [None] * len(steps)

    def run(index, step):
        try:
            results[index] = step()
        except BaseException as error:  # noqa: B902 - SystemExit from a helper must reach the caller too
            errors[index] = error

    threads = [threading.Thread(target=run, args=(i, step), daemon=True) for i, step in enumerate(steps)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    for error in errors:
        if error is not None:
            raise error
    return results


class Session:
    def __init__(self, game_dir, evidence, name=None):
        self.game_dir = str(game_dir)
        self.bridge = mcbotty.Bridge(game_dir, evidence)
        self.name = name or Path(game_dir).name
        self.disconnects = 0

    def act(self, step, cmd, *args):
        code = mcbotty.main(["--game-dir", self.game_dir, "--evidence", str(self.bridge.evidence), "--step", step,
                             cmd, *map(str, args)])
        if code not in (0, None):
            raise SystemExit(f"{step}: {cmd} {args} failed")

    def status(self):
        return self.bridge.call("GET", "/control/status")[1]

    def screen(self):
        return self.bridge.call("GET", "/control/screen")[1]

    def state(self):
        """The player, the crosshair target (block id, face and hit point) and the world tick."""
        return self.bridge.call("GET", "/control/state")[1]

    def screen_class(self):
        return self.screen().get("class") or ""

    def widgets(self):
        return [widget for _, widget in mcbotty.walk(self.screen())]

    def click(self, step, prefix):
        """Click the first active widget whose label starts with prefix."""
        for widget in self.widgets():
            if widget.get("active") is not False and mcbotty.label_of(widget).startswith(prefix):
                self.act(step, "mouse", "click", "--x", widget["x"] + widget["width"] / 2,
                         "--y", widget["y"] + widget["height"] / 2)
                time.sleep(0.4)
                return mcbotty.label_of(widget)
        raise SystemExit(f"{self.name} {step}: no widget starting {prefix!r} on {self.screen_class()}")

    def held(self):
        """The bridge's record of the current or last held button: held_button (-1 for none), drag_events and ended."""
        hold = (self.status().get("mouse") or {}).get("screen_hold")
        if hold is None:
            raise SystemExit("this bridge can't hold a button on a screen; build it with bridge/screen-hold.patch")
        return hold

    def press(self, step, x, y, button=0):
        """Click through Minecraft's own mouse handling: arrive, press, release a tick later.

        mouse click calls the screen directly, which skips the events other mods listen for, JEI's among them. Use this
        wherever a mod draws its own buttons. The screen may close on the release, or already on the press.
        """
        self.held()
        self.act(step, "mouse", "move", "--x", x, "--y", y)
        self.act(step, "settle", 2)
        try:
            self.act(step, "mouse", "hold", "--x", x, "--y", y, "--button", button)
            self.act(step, "settle", 1)
        except BaseException:
            self.act(step, "release-all")
            raise
        if self.held()["held_button"] == button:
            self.act(step, "mouse", "up", "--x", x, "--y", y, "--button", button)

    def drag(self, step, points, button=0, moves=4, ticks=1, at=None):
        """Drag on the open screen: press at the first point, move through the others, release at the last.

        Points are screen coordinates, as widgets reports them. Each leg takes moves steps of ticks game ticks. The
        press, the movement and the release all pass through Minecraft's own mouse handling, which sends the screen
        its drag events. at(index, hold) runs at each point with the button still down, for frames and checks.
        Returns the bridge's record and the drag events seen by each point ("trail"). Raises NoDrag if the screen
        saw no drag event, or if something else let the button go first. The button never stays down, whatever at()
        raises. The world must be ticking.
        """
        self.held()
        # Arrive before pressing, so that getting here is not counted as part of the drag.
        self.act(step, "mouse", "move", "--x", points[0][0], "--y", points[0][1])
        self.act(step, "settle", 2)
        trail = []
        try:
            self.act(step, "mouse", "hold", "--x", points[0][0], "--y", points[0][1], "--button", button)
            for index, (x, y) in enumerate(points):
                if index:
                    x0, y0 = points[index - 1]
                    for n in range(1, moves + 1):
                        self.act(step, "mouse", "move", "--x", x0 + (x - x0) * n / moves, "--y", y0 + (y - y0) * n / moves)
                        self.act(step, "settle", ticks)
                hold = self.held()
                if hold["held_button"] != button:
                    raise NoDrag(f"{step}: the button went up before point {index} ({hold['ended']})")
                trail.append(hold["drag_events"])
                if at:
                    at(index, hold)
            if self.held()["held_button"] != button:
                raise NoDrag(f"{step}: the button went up before the release ({self.held()['ended']})")
            self.act(step, "mouse", "up", "--x", points[-1][0], "--y", points[-1][1], "--button", button)
        except BaseException as error:
            try:
                hold = self.held()
            finally:
                self.act(step, "release-all")
            if isinstance(error, SystemExit) and not isinstance(error, NoDrag) and hold["ended"] not in ("", "released"):
                raise NoDrag(f"{step}: the button went up before the release ({hold['ended']})") from error
            raise
        hold = self.held()
        if not hold["drag_events"]:
            raise NoDrag(f"{step}: the screen saw no drag event")
        return dict(hold, trail=trail)

    def click_tab(self, step, index, count):
        """Tab bars report one widget, so click the centre of the index-th of count equal tabs."""
        bar = next(w for w in self.widgets() if "TabNavigationBar" in (w.get("class") or w.get("type") or ""))
        width = bar["width"] / count
        self.act(step, "mouse", "click", "--x", bar["x"] + width * (index + 0.5), "--y", bar["y"] + bar["height"] / 2)
        time.sleep(0.5)

    def cycle_until(self, step, prefix, wanted, modifier=None, limit=16):
        """Click a cycling button until its label reads wanted, holding a raw modifier key if given."""
        if modifier:
            self.act(step, "raw-key", modifier, "down")
        try:
            for _ in range(limit):
                current = next(mcbotty.label_of(w) for w in self.widgets() if mcbotty.label_of(w).startswith(prefix))
                if current == wanted:
                    return
                self.click(step, prefix)
            raise SystemExit(f"{step}: {prefix!r} never reached {wanted!r}")
        finally:
            if modifier:
                self.act(step, "raw-key", modifier, "up")

    def wait_for(self, step, test, timeout=300, *, retry_transport=False):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            try:
                status = self.status()
            except BRIDGE_INTERRUPTION:
                if not retry_transport:
                    raise
            else:
                if test(status):
                    return status
            time.sleep(1)
        raise SystemExit(f"{self.name} {step}: timed out after {timeout}s")

    def frame(self, name, settle=0):
        """Save NAME.png in the evidence folder and return its path."""
        self.act(name, "frame", name, "--settle", settle)
        return self.bridge.evidence / f"{name}.png"

    def create_world(self, seed, world_type="Superflat"):
        """Make a Creative world with commands from the title screen, through Minecraft 1.21.1's ordinary screens.

        A client with saves shows the world list first; Create New World goes on from there. Alt shows the extended
        world types (Superflat, Debug) on the World Type button. A pack with custom world
        generation shows an experimental-settings notice before the world opens; accept it.
        """
        def transition(label, arrived, timeout=300):
            # Building a world list or preparing registries can block the render
            # thread beyond the bridge reply window. Never click a second time.
            try:
                self.click("world", label)
            except BRIDGE_INTERRUPTION:
                pass  # The POST may have succeeded. Retry only read-only status requests.
            except SystemExit as error:
                if not str(error).startswith("world: mouse "):
                    raise
            return self.wait_for("world", arrived, timeout=timeout, retry_transport=True)

        def screen(status):
            return (status.get("screen") or {}).get("class") or ""

        def entered(status):
            return status.get("in_world") and not status["screen"].get("present")

        self.wait_for("title", lambda s: screen(s).endswith("TitleScreen"))
        # With saves present, Singleplayer opens the world list first.
        opened = transition("Singleplayer", lambda s: screen(s).endswith(("CreateWorldScreen", "SelectWorldScreen")))
        if screen(opened).endswith("SelectWorldScreen"):
            transition("Create New World", lambda s: screen(s).endswith("CreateWorldScreen"))
        self.cycle_until("world", "Game Mode:", "Game Mode: Creative")
        self.cycle_until("world", "Allow Commands:", "Allow Commands: ON")
        self.click_tab("world", 1, 3)
        self.cycle_until("world", "World Type:", f"World Type: {world_type}", modifier="key.keyboard.left.alt")
        self.click("world", "Seed for the world generator")
        self.act("world", "text", seed)
        opened = transition("Create New World", lambda s: screen(s).endswith("ConfirmScreen") or entered(s), 600)
        if screen(opened).endswith("ConfirmScreen"):
            transition("Yes", entered, 600)

    def chat_mark(self):
        """A place in the client's log; chat_since(mark) returns the chat lines written after it."""
        return len(self._log())

    def chat_since(self, mark):
        return [line.split("[CHAT] ", 1)[1] for line in self._log()[mark:].splitlines() if "[CHAT] " in line]

    def _log(self):
        log = Path(self.game_dir) / "logs" / "latest.log"
        return log.read_text(encoding="utf-8", errors="replace") if log.is_file() else ""

    def join_server(self, address, timeout=600):
        """Join a multiplayer server by Direct Connection from the title screen, the server list or a disconnect
        screen, and wait until the player is in the world. A client already in a world stays there."""
        deadline = time.monotonic() + timeout
        typed = False
        while time.monotonic() < deadline:
            status = self.status()
            # While connecting, the bridge can answer without a screen.
            screen = status.get("screen") or {}
            if status.get("in_world") and not screen.get("present"):
                return
            name = (screen.get("class") or "").rsplit(".", 1)[-1]
            if name == "TitleScreen":
                self.click("join", "Multiplayer")
            elif name == "JoinMultiplayerScreen":
                self.click("join", "Direct Connection")
            elif name == "DirectJoinServerScreen" and not typed:
                # The address box has focus and may hold the last address; clear it before typing.
                self.act("join", "raw-key", "key.keyboard.left.control", "down")
                self.act("join", "raw-key", "key.keyboard.a", "click")
                self.act("join", "raw-key", "key.keyboard.left.control", "up")
                self.act("join", "raw-key", "key.keyboard.backspace", "click")
                self.act("join", "text", address)
                self.click("join", "Join Server")
                typed = True
            elif name == "DisconnectedScreen":
                # Numbered after any frames already in the folder, so a resumed scenario keeps the earlier ones.
                self.disconnects += 1
                while (self.bridge.evidence / f"{self.name.lower()}-disconnected-{self.disconnects}.png").exists():
                    self.disconnects += 1
                self.frame(f"{self.name.lower()}-disconnected-{self.disconnects}")
                self.click("join", "Back")
                typed = False
            time.sleep(1.5)
        raise SystemExit(f"{self.name} join: not in the world after {timeout}s")

    def disconnect(self, timeout=120):
        """Leave a multiplayer server through the pause menu and wait for the menu screens."""
        if self.status().get("in_world"):
            self.act("disconnect", "raw-key", "key.keyboard.escape", "click")
            time.sleep(1)
            self.click("disconnect", "Disconnect")
        self.wait_for("disconnect", lambda s: not s.get("in_world"), timeout=timeout)
