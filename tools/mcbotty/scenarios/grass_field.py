"""Film the superflat grass from above and from near the ground, a few frames apart (#504 motion trial).

Opens the latest world, spectator at noon, HUD hidden. Shots: grass-down-fN (looking down at the field) and
grass-low-fN (a low view across it), FRAMES each, half a second apart, so a moving grass top shows whether it moves
and how a field reads. Run it in a disposable QA client only.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

VIEWS = [("grass-down", (60, -54, 20, 200, 55)), ("grass-low", (60, -59.2, 20, 200, 12))]


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--game-dir", required=True)
    p.add_argument("--evidence", required=True)
    p.add_argument("--frames", type=int, default=6)
    args = p.parse_args(argv)
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 6000")
    for name, (x, y, z, yaw, pitch) in VIEWS:
        session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        time.sleep(6)
        session.act("camera", "raw-key", "key.keyboard.f1", "click")
        session.frame(f"{name}-f1", 60)
        for n in range(2, args.frames + 1):
            time.sleep(0.5)
            session.frame(f"{name}-f{n}", 1)
        session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    print("scenario complete")
    return 0


if __name__ == "__main__":
    sys.exit(main())
