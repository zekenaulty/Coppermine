"""Capture one predeclared, stationary open-fixture view in a disposable McBotty client."""
import argparse
import json
from pathlib import Path
import sys

from coppermine_client import MARKER
from ui import Session

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))
from art import directed_review as review  # noqa: E402
from art.directed_review import require  # noqa: E402


def selection(game, digest):
    """Check the staged copy, configuration and last logged reload, without claiming provider lookup."""
    filename = f"cc-{digest}.zip"
    name = "file/" + filename
    options = dict(line.split(":", 1) for line in (game / "options.txt").read_text(encoding="utf-8").splitlines()
                   if ":" in line)
    require(json.loads(options["resourcePacks"]) == ["vanilla", "mod_resources", name]
            and review.file_sha(game / "resourcepacks" / filename) == digest, "wrong pack selection or bytes")
    count, stack, atlas = 0, [], False
    with (game / "logs/latest.log").open(encoding="utf-8", errors="replace") as log:
        for line in log:
            if "Reloading ResourceManager: " in line:
                count += 1
                atlas = False
                stack = line.split("Reloading ResourceManager: ", 1)[1].strip().split(", ")
            elif "TextureAtlas/]: Created:" in line and "minecraft:textures/atlas/gui.png-atlas" in line:
                atlas = True
    require(atlas and stack[:2] == ["vanilla", "mod_resources"] and stack[-1] == name
            and all(p.startswith("mod/") for p in stack[2:-1]), "missing or mismatched reload")
    return {"pack": name, "reload": count}, stack[:-1], float(options["fov"])


def snapshot(session, root, case, view):
    assets = review.runtime_inputs(root, case)
    selected, providers, fov = selection(Path(session.game_dir), assets["pack"])
    status, state = session.status(), session.state()
    require(status["in_world"] and status["run_id"] and status["screen"]["present"] is False, "need a world view")
    world, player, window = state["world"], state["player"], status["window"]
    camera = {"pose": [player[k] for k in ("x", "y", "z", "yaw", "pitch")],
              "gamemode": player["gamemode"], "configured_fov": fov,
              "sky": {k: world[k] for k in ("dimension", "day_time", "raining", "thundering", "rain_level",
                                            "thunder_level")},
              "window": {k: window[k] for k in ("width", "height", "gui_scale")},
              "providers": providers}
    return {"inputs": dict(assets, view=view), "run": status["run_id"], "selection": selected,
            "camera": camera}, world["game_time"]


def acquire(plan, alias, view, game):
    require(game.name.startswith("qa-client-") and (game / MARKER).is_file(), "need a disposable QA client")
    root = plan.parent
    case = review.load(plan)["cases"][alias]
    require(case.get("acquisition") == "mcbotty", "declare McBotty acquisition")
    path = (root / case["captures"][view]).resolve()
    require(path.is_relative_to(root.resolve()) and path.suffix == ".png", "need a fresh local PNG path")
    path.parent.mkdir(mode=0o700, exist_ok=False)
    session = Session(game, path.parent)
    before, start = snapshot(session, root, case, view)
    # Bind the preflight in McBotty's own action and native sidecar, before the frame request.
    session.act(review.fingerprint(before), "frame", path.stem)
    _, frame, info = review.capture(path)
    after, end = snapshot(session, root, case, view)
    require(before == after, "capture context changed")
    require(info["step"] == review.fingerprint(before) and info["action"]
            and start <= info["game_time_before"] <= info["game_time_after"] <= end
            and all(info["window"][k] == v for k, v in before["camera"]["window"].items()),
            "frame outside capture context")
    review.write(path.with_suffix(".capture.json"), {"context": before, "frame": frame, "action": info["action"]})


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("alias")
    parser.add_argument("view")
    parser.add_argument("--game-dir", type=Path, required=True)
    args = parser.parse_args(argv)
    acquire(args.plan, args.alias, args.view, args.game_dir.resolve())


if __name__ == "__main__":
    main()
