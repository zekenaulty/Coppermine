"""#606: Walk from the farmer's arch across the loft and back to the lower aisle.

See docs/evidence/stairs-606/README.md for disposable setup and independent stat checks.
Start QA_Steps on the street in Survival. Uses only look and forward. A missed waypoint
can reflect input latency. Inspect the frames and receipts before diagnosing a blockage.
"""
import argparse
import json
from pathlib import Path
import sys
import time
import uuid

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402


def sample(session, label):
    state = session.state()
    p = state["player"]
    if p["name"] != "QA_Steps" or p["gamemode"] != "survival" or p["health"] != 20:
        raise RuntimeError(f"{label}: expected healthy QA_Steps in Survival")
    feet = p["x"], p["y"], p["z"]
    tick = state["world"]["game_time"]
    with (session.bridge.evidence / "walk.jsonl").open("a", encoding="utf-8") as log:
        log.write(json.dumps(dict(step=label, feet=feet, tick=tick, grounded=p["on_ground"])) + "\n")
    return feet, tick, p["on_ground"]


def release(bridge, label, tick):
    # Session.act reads the tick again before sending. On slow clients that adds
    # another frame of held movement. Use the latest sample and release immediately.
    body = dict(mapping="key.forward", action="up", exact=False)
    status, reply = bridge.call("POST", "/control/key", body)
    bridge.log(dict(action=uuid.uuid4().hex[:12], cmd="key", step=label, request=body,
                    game_time_before=tick, status=status, reply=reply, wall=time.strftime("%Y-%m-%dT%H:%M:%S")))
    if status != 200 or reply.get("down") is not False:
        raise RuntimeError("Check client before continuing, forward release unconfirmed")


def walk(s):
    ground, high = (-59, -58.93), (-54, -53.93)
    aisle, flight = (4.3, 5.7), (2.3, 2.7)
    foot, top, loft = (19.3, 19.7), (25.3, 26.7), (5.4, 8.7)

    def leg(name, yaw, pitch, target, x, y, z):
        axis, sign = {180: (2, -1), 0: (2, 1), 90: (0, -1), -90: (0, 1)}[yaw]
        s.act(name, "look", yaw, pitch)
        tick = None
        deadline = time.monotonic() + 4
        try:
            s.act(name, "key", "key.forward", "down")
            while time.monotonic() < deadline:
                feet, tick, _ = sample(s, name)
                if sign * (feet[axis] - target) >= 0:
                    break
        finally:
            release(s.bridge, name, tick)
        s.act(name, "settle", 9)
        feet, _, grounded = sample(s, name + "-stop")
        if not grounded or not all(lo - .02 <= v <= hi + .02 for v, (lo, hi) in zip(feet, (x, y, z))):
            raise RuntimeError(f"{name}: missed landing at {feet}")

    def view(name, yaw, pitch):
        s.act(name, "look", yaw, pitch)
        s.frame(name, 4)

    feet, _, grounded = sample(s, "start")
    if s.screen_class() or not grounded or any(abs(a-b) > .02 for a, b in zip(feet, (22.5, -59, 11.5))):
        raise RuntimeError("Start on the street with the screen clear")
    view("01-street", 180, -8)
    leg("entry", 180, 5, 5.55, (22.25, 22.75), ground, aisle)
    view("02-entry", 116, 12)
    leg("west", 90, 9, 19.6, foot, ground, aisle)
    view("03-approach", 180, 6)
    leg("foot", 180, 5, 2.65, foot, ground, flight)
    view("04-base", -90, -30)
    leg("up", -90, -34, 25.37, top, high, flight)
    view("05-turn", 0, 15)
    leg("loft", 0, 9, 5.4, top, high, loft)
    view("06-loft", 115, 14)
    leg("across", 90, 11, 19.6, (18.3, 20.7), high, loft)
    view("07-far", -110, 12)
    leg("back", -90, 6, 25.35, top, high, loft)
    leg("landing", 180, 18, 2.62, top, high, flight)
    view("08-descent", 90, 41)
    leg("down", 90, 40, 19.6, foot, ground, flight)
    view("09-foot", 0, 12)
    leg("lower-aisle", 0, 10, 4.6, foot, ground, aisle)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", type=Path, required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    client = args.game_dir.resolve()
    if (client.parent.name != "runs" or not client.name.startswith("qa-client-")
            or not (client / ".mcbotty-disposable").is_file()
            or "autoJump:false" not in (client / "options.txt").read_text(encoding="utf-8").splitlines()):
        parser.error("Use a disposable McBotty client with auto-jump off")
    args.evidence.mkdir(parents=True, exist_ok=False)
    walk(ui.Session(client, args.evidence))
