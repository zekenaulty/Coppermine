"""Operator side. Run with the project's tools/mcbotty on PYTHONPATH."""
import json
import os
from pathlib import Path
import shutil
import socket
import time
import traceback

from ui import Session


def translate(args):
    """Translate literal screen pixels and ordinary inputs only."""
    if not isinstance(args, list) or not args or not all(isinstance(a, str) for a in args):
        raise ValueError
    op, *p = args
    if op == "screen" and not p:
        return []
    if op in ("click", "right", "move", "scroll") and len(p) == 2 + (op == "scroll"):
        x, y = map(int, p[:2])
        if 0 <= x < 1280 and 0 <= y < 720:
            mouse = ["mouse", "click" if op == "right" else op, "--x", x/2,
                     "--y", y/2, "--button", int(op == "right")]
            if op == "scroll":
                if not -8 <= int(p[2]) <= 8:
                    raise ValueError
                mouse.extend(["--scroll", int(p[2])])
            return [mouse]
    if op == "look" and len(p) == 2:
        yaw, pitch = map(float, p)
        if abs(yaw) <= 180 and abs(pitch) <= 180:
            return [["look", yaw, pitch, "--relative"]]
    if op == "key" and len(p) == 1 and p[0] in "escape e f1 f5 space tab enter up down left right 1 2 3 4 5 6 7 8 9".split():
        return [["raw-key", "key.keyboard." + p[0], "click"]]
    if op == "walk" and len(p) == 2 and p[0] in ("w", "a", "s", "d", "space", "shift") and 1 <= int(p[1]) <= 60:
        key = "key." + dict(w="forward", a="left", s="back", d="right", space="jump", shift="sneak")[p[0]]
        return [["key", key, "down"], ["settle", int(p[1])], ["key", key, "up"]]
    raise ValueError


def handle(session, root, args, seq):
    # Controls are locked before the first seal and during each operator measurement.
    if not (Path(os.environ["S"]) / "enabled").exists():
        return "Unavailable"
    try:
        actions = translate(args)
    except ValueError:
        return "Invalid input"
    name = f"f{seq:03d}"
    if (root / (name + ".png")).exists():
        raise FileExistsError
    print("Input", name, json.dumps(args), flush=True)
    if len(actions) == 3:
        if session.screen_class():
            return "Unavailable"
        try:
            for action in actions[:2]:
                session.act(name, *action)
        finally:
            session.act(name, *actions[-1])
    elif actions:
        session.act(name, *actions[0])
    time.sleep(.65)
    session.act(name, "frame", name)
    shutil.copyfile(session.bridge.evidence / (name + ".png"), root / (name + ".png"))
    return name + ".png"


def serve():
    root = Path(os.environ["O"])
    game = Path(os.environ["G"])
    if not (game / ".mcbotty-disposable").is_file():
        raise RuntimeError("Require a disposable client")
    session = Session(game, game / "qa-818")
    with socket.socket(socket.AF_UNIX) as server:
        server.bind(str(root / "input"))
        server.listen(1)
        server.settimeout(2)
        seq = 0
        while not (Path(os.environ["S"]) / "done").exists():
            try:
                conn, _ = server.accept()
            except TimeoutError:
                continue
            with conn:
                conn.settimeout(4)
                try:
                    seq += 1
                    reply = handle(session, root, json.loads(conn.recv(512)), seq)
                except (Exception, SystemExit):
                    traceback.print_exc()
                    reply = "No frame available."
                conn.sendall(reply.encode())
    (root / "input").unlink()


if __name__ == "__main__":
    serve()
