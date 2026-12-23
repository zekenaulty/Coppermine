"""Scripted-run helpers on top of mcbotty: find screen widgets by their labels, never by fixed positions.

Session(game_dir, evidence) wraps one disposable client. Every helper goes through mcbotty's CLI entry point, so each
step lands in actions.jsonl with its action ID and step label. Nothing here knows about any particular mod.
"""
import time

import mcbotty


class Session:
    def __init__(self, game_dir, evidence):
        self.game_dir = str(game_dir)
        self.bridge = mcbotty.Bridge(game_dir, evidence)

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
        raise SystemExit(f"{step}: no widget starting {prefix!r} on {self.screen_class()}")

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

    def wait_for(self, step, test, timeout=300):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            status = self.status()
            if test(status):
                return status
            time.sleep(1)
        raise SystemExit(f"{step}: timed out after {timeout}s")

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
        self.wait_for("title", lambda s: (s["screen"].get("class") or "").endswith("TitleScreen"))
        self.click("world", "Singleplayer")
        # With saves present, Singleplayer opens the world list first.
        self.wait_for("world", lambda s: (s["screen"].get("class") or "").endswith(("CreateWorldScreen", "SelectWorldScreen")))
        if self.screen_class().endswith("SelectWorldScreen"):
            self.click("world", "Create New World")
            self.wait_for("world", lambda s: (s["screen"].get("class") or "").endswith("CreateWorldScreen"))
        self.cycle_until("world", "Game Mode:", "Game Mode: Creative")
        self.cycle_until("world", "Allow Commands:", "Allow Commands: ON")
        self.click_tab("world", 1, 3)
        self.cycle_until("world", "World Type:", f"World Type: {world_type}", modifier="key.keyboard.left.alt")
        self.click("world", "Seed for the world generator")
        self.act("world", "text", seed)
        self.click("world", "Create New World")
        time.sleep(2)
        if self.screen_class().endswith("ConfirmScreen"):
            self.click("world", "Yes")
        self.wait_for("world", lambda s: s["in_world"] and not s["screen"].get("present"), timeout=600)
