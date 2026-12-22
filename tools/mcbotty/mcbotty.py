"""McBotty: a small, mod-agnostic command line for driving one disposable Minecraft client through MineClient Bridge.

Every call is one action with an ID. Actions, game ticks and replies go to <evidence>/actions.jsonl. A frame is saved
with a JSON sidecar holding the action ID, the game tick before and after the capture, the window size, the GUI scale
and the open screen, so a picture can be tied to the step that produced it.

Usage: python mcbotty.py --game-dir DIR --evidence DIR <command> [args]
  status | state | screen | keymaps          read the client
  widgets                                    list the open screen's widgets: class, label, x, y, width, height
  wait-ready [--timeout S]                   wait for the bridge to answer
  settle TICKS                               wait until the client's game time has advanced TICKS
  frame NAME [--settle TICKS]                save NAME.png and NAME.json in the evidence folder
  key MAPPING down|up|click [--exact]        drive a KeyMapping (key.attack, key.hotbar.1, ...)
  raw-key KEY down|up|click                  send a keyboard key (escape, f1, key.keyboard.enter)
  look YAW PITCH [--relative]                set the player's view
  mouse ACTION [--x X --y Y --button B --scroll S]
  text TEXT [--submit]                       type into the focused screen
  command TEXT                               run a command as the client player
  release-all | close
It reads the bridge token from DIR/config/mineclient-bridge.token and never prints or logs it.
"""
import argparse
import json
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path


class Bridge:
    def __init__(self, game_dir, evidence):
        self.game_dir = Path(game_dir).resolve()
        config = self.game_dir / "config"
        settings = json.loads((config / "mineclient-bridge.json").read_text(encoding="utf-8")) \
            if (config / "mineclient-bridge.json").is_file() else {}
        host = settings.get("host", "127.0.0.1")
        if host not in ("127.0.0.1", "localhost", "::1"):
            raise SystemExit(f"refusing a non-loopback bridge host: {host}")
        self.base = f"http://127.0.0.1:{int(settings.get('port', 38121))}"
        self.token_file = config / "mineclient-bridge.token"
        self.evidence = Path(evidence).resolve()
        self.evidence.mkdir(parents=True, exist_ok=True)

    def _token(self):
        return self.token_file.read_text(encoding="utf-8").strip()

    def call(self, method, path, body=None, raw=False, timeout=30):
        data = None if body is None else json.dumps(body).encode("utf-8")
        request = urllib.request.Request(self.base + path, data=data, method=method)
        request.add_header("Authorization", "Bearer " + self._token())
        if data is not None:
            request.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                payload = response.read()
                return response.status, payload if raw else json.loads(payload or b"{}")
        except urllib.error.HTTPError as error:
            text = error.read()
            try:
                return error.code, json.loads(text)
            except ValueError:
                return error.code, {"error": text[:200].decode("utf-8", "replace")}

    def game_time(self):
        status, state = self.call("GET", "/control/state")
        if status != 200:
            return None
        return (state.get("world") or {}).get("game_time")

    def log(self, entry):
        with (self.evidence / "actions.jsonl").open("a", encoding="utf-8") as out:
            out.write(json.dumps(entry, sort_keys=True) + "\n")


def label_of(widget):
    return widget.get("message") or widget.get("text") or widget.get("label") or ""


def walk(node, depth=0):
    """Every widget under a /control/screen node, depth first, with its depth."""
    for child in node.get("children", []):
        yield depth, child
        yield from walk(child, depth + 1)


def settle(bridge, ticks, timeout=30.0):
    start = bridge.game_time()
    if start is None:
        raise SystemExit("not in a world: no game time to wait on")
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        now = bridge.game_time()
        if now is not None and now - start >= ticks:
            return start, now
        time.sleep(0.05)
    raise SystemExit(f"game time did not advance {ticks} ticks in {timeout}s (paused or frozen?)")


def main(argv):
    parser = argparse.ArgumentParser(prog="mcbotty")
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--step", help="scenario step label recorded with the action")
    sub = parser.add_subparsers(dest="cmd", required=True)
    for name in ("status", "state", "screen", "keymaps", "widgets", "release-all", "close"):
        sub.add_parser(name)
    p = sub.add_parser("wait-ready"); p.add_argument("--timeout", type=float, default=600)
    p = sub.add_parser("settle"); p.add_argument("ticks", type=int)
    p = sub.add_parser("frame"); p.add_argument("name"); p.add_argument("--settle", type=int, default=0)
    p = sub.add_parser("key"); p.add_argument("mapping"); p.add_argument("action"); p.add_argument("--exact", action="store_true")
    p = sub.add_parser("raw-key"); p.add_argument("key"); p.add_argument("action")
    p = sub.add_parser("look"); p.add_argument("yaw", type=float); p.add_argument("pitch", type=float)
    p.add_argument("--relative", action="store_true")
    p = sub.add_parser("mouse"); p.add_argument("action"); p.add_argument("--x", type=float); p.add_argument("--y", type=float)
    p.add_argument("--button", type=int, default=0); p.add_argument("--scroll", type=float)
    p = sub.add_parser("text"); p.add_argument("text"); p.add_argument("--submit", action="store_true")
    p = sub.add_parser("command"); p.add_argument("text")
    args = parser.parse_args(argv)

    bridge = Bridge(args.game_dir, args.evidence)
    action_id = uuid.uuid4().hex[:12]
    entry = {"action": action_id, "cmd": args.cmd, "step": args.step, "wall": time.strftime("%Y-%m-%dT%H:%M:%S")}

    if args.cmd == "wait-ready":
        deadline = time.monotonic() + args.timeout
        while time.monotonic() < deadline:
            try:
                if bridge.token_file.is_file():
                    status, body = bridge.call("GET", "/control/status", timeout=5)
                    if status == 200:
                        entry["result"] = body; bridge.log(entry); print(json.dumps(body, indent=1)); return 0
            except (urllib.error.URLError, ConnectionError, TimeoutError, OSError):
                pass
            time.sleep(2)
        raise SystemExit("bridge did not answer in time")

    if args.cmd == "widgets":
        _, screen = bridge.call("GET", "/control/screen")
        print(screen.get("class", "").split(".")[-1], "|", screen.get("title"))
        for depth, widget in walk(screen):
            kind = (widget.get("class") or widget.get("type") or "?").split(".")[-1].split("$")[-1]
            state = "" if widget.get("active", True) else " inactive"
            print(f"{'  ' * depth}{kind} {label_of(widget)!r} {widget.get('x')},{widget.get('y')} "
                  f"{widget.get('width')}x{widget.get('height')}{state}")
        return 0

    if args.cmd == "settle":
        entry["game_time_before"], entry["game_time_after"] = settle(bridge, args.ticks)
        bridge.log(entry); print(json.dumps(entry)); return 0

    if args.cmd == "frame":
        if args.settle:
            settle(bridge, args.settle)
        _, before = bridge.call("GET", "/control/status")
        tick_before = bridge.game_time()
        status, png = bridge.call("GET", "/control/frame", raw=True, timeout=60)
        tick_after = bridge.game_time()
        if status != 200:
            entry["error"] = png if isinstance(png, dict) else str(png[:200]); bridge.log(entry); raise SystemExit(f"frame failed: {entry['error']}")
        image = bridge.evidence / f"{args.name}.png"
        image.write_bytes(png)
        meta = {"action": action_id, "step": args.step, "image": image.name, "game_time_before": tick_before,
                "game_time_after": tick_after, "window": before.get("window"), "screen": before.get("screen"),
                "wall": entry["wall"]}
        (bridge.evidence / f"{args.name}.json").write_text(json.dumps(meta, indent=1, sort_keys=True), encoding="utf-8")
        entry.update({k: meta[k] for k in ("image", "game_time_before", "game_time_after")}); bridge.log(entry)
        print(json.dumps(meta)); return 0

    routes = {
        "status": ("GET", "/control/status", None), "state": ("GET", "/control/state", None),
        "screen": ("GET", "/control/screen", None), "keymaps": ("GET", "/control/keymaps", None),
        "release-all": ("POST", "/control/release-all", {}), "close": ("POST", "/control/close", {}),
    }
    if args.cmd in routes:
        method, path, body = routes[args.cmd]
    elif args.cmd == "key":
        method, path, body = "POST", "/control/key", {"mapping": args.mapping, "action": args.action, "exact": args.exact}
    elif args.cmd == "raw-key":
        method, path, body = "POST", "/control/raw-key", {"key": args.key, "action": args.action}
    elif args.cmd == "look":
        method, path, body = "POST", "/control/look", {"yaw": args.yaw, "pitch": args.pitch, "relative": args.relative}
    elif args.cmd == "mouse":
        body = {"action": args.action, "button": args.button}
        if args.x is not None: body.update(x=args.x, y=args.y)
        if args.scroll is not None: body["scrollY"] = args.scroll
        method, path = "POST", "/control/mouse"
    elif args.cmd == "text":
        method, path, body = "POST", "/control/text", {"text": args.text, "submit": args.submit}
    else:
        method, path, body = "POST", "/control/command", {"command": args.text}
    entry["request"] = body
    entry["game_time_before"] = bridge.game_time() if method == "POST" else None
    status, reply = bridge.call(method, path, body)
    entry.update(status=status, reply=reply)
    bridge.log(entry)
    print(json.dumps(reply, indent=1))
    return 0 if status == 200 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
