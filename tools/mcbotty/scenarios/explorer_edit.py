"""#232: two viewers stage a channel change, one applies, the other must lose its stale proposal.

Use a disposable loopback server with the setup in docs/evidence/explorer-edit-232. Start both English
clients on the barrel's existing Items rule 4, one at each GUI scale. Leave other RCON readers idle.
The script clicks real widgets, checks the unchanged settings and barrel contents and saves the frames.
Inspect the frames for the current and proposed colors, the warning and the refreshed value.
"""
import argparse
import json
import re
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def controls(session, label):
    screen = session.screen()
    require(screen["class"].endswith(".StationExplorerScreen"), "Open both Explorers first")
    return [w for _, w in mcbotty.walk(screen)
            if w.get("visible") and mcbotty.label_of(w) == label and w.get("width")]


def click(session, label):
    # Zoom also uses + and -. The rule card is to the right of the camera controls.
    buttons = controls(session, label)
    require(buttons, f"Missing {label} on {session.name}")
    widget = max(buttons, key=lambda w: w["x"])
    window = session.status()["window"]
    for axis, size in (("x", "width"), ("y", "height")):
        require(0 <= widget[axis] <= window["gui_" + size] - widget[size], f"Clipped {label}")
    require(widget.get("active"), f"Disabled {label}")
    session.act("choose", "mouse", "click", "--x", widget["x"] + widget["width"] // 2,
                "--y", widget["y"] + widget["height"] // 2)
    time.sleep(.65)


def frame(session, name):
    session.act("clear-hover", "mouse", "move", "--x", 6, "--y", 6)
    session.frame(name, settle=3)


def sample(server, step):
    def read(pos, path):
        raw = server.command(f"execute in minecraft:overworld run data get block {pos} {path}").strip()
        prefix = f"{pos.replace(' ', ', ')} has the following block data: "
        require(raw.startswith(prefix), f"Ambiguous {pos} {path} read: {raw[:160]}")
        return raw[len(prefix):]

    return dict(stage=step, tick=int(server.command("time query gametime").strip().split()[-1]),
                supply=read("42 -59 39", "Items"), receiver=read("42 -59 41", "Items"),
                exit=read("41 -59 40", "Ports"), ports=read("42 -59 40", "Ports"),
                rule=read("42 -59 40", "BlockFaces"))


def stacks(items):
    result = sorted((key, int(count)) for stack in re.findall(r"\{([^{}]+)\}", items)
                    for key in re.findall(r'id: "minecraft:([a-z_]+)"', stack)
                    for count in re.findall(r"count: (\d+)(?=,|$)", stack))
    require(len(result) == items.count("Slot: ") and all(1 <= count <= 64 for _, count in result),
            "Expected plain stacks in each occupied barrel slot")
    return result


def verify_fixture(before):
    # Both fixtures use flat primary item faces. A setting on a different arm or domain doesn't count.
    item = re.search(r"\bitem: \{((?:[^{}]|\{[^{}]*\})*)\}", before["ports"])
    north = item and re.search(r"\bnorth: \{([^{}]*)\}", item[1])
    require(north and {"Extract: 1b", "ExtractChannel: 4b", "RoundRobin: 0b"}.issubset(north[1].split(", ")),
            "Need the north item source on yellow with round robin disabled")
    require(before["rule"].count("InsertChannel: 3b") == 1 and "Rule: 3" in before["rule"]
            and before["receiver"] == "[]" and stacks(before["supply"]) == [("copper_ingot", 12), ("iron_ingot", 5)],
            "Wrong fixture")


def verify_settings(before, row, changed):
    # Fixed-order extraction leaves even a pre-existing receiver cursor untouched.
    rule = before["rule"].replace("InsertChannel: 3b", "InsertChannel: 4b") if changed else before["rule"]
    require((row["ports"], row["exit"], row["rule"]) == (before["ports"], before["exit"], rule),
            f"Unexpected channel, cursor or settings at {row['stage']}")


def check(server, writer, peer, evidence):
    before = sample(server, "before")
    verify_fixture(before)
    click(peer, "Edit")
    click(peer, "-")
    click(peer, "Cancel")

    def propose(session, sign):
        click(session, "Edit")
        buttons = controls(session, "Apply")
        require(len(buttons) == 1 and not buttons[0].get("active"), "Missing or enabled no-op Apply")
        click(session, sign)
        frame(session, "proposal")

    with ThreadPoolExecutor(2) as pool:
        list(pool.map(propose, (writer, peer), ("+", "-")))
    draft = sample(server, "staged")
    for key in ("rule", "ports", "exit", "supply", "receiver"):
        require(draft[key] == before[key], f"{key} changed before Apply")
    require(any(w.get("active") for w in controls(peer, "Apply")), "Peer proposal expired before the save")
    click(writer, "Apply")
    time.sleep(.65)
    with ThreadPoolExecutor(2) as pool:
        list(pool.map(frame, (peer, writer), ("competing", "saved")))
    for session in (writer, peer):
        require(not controls(session, "Apply") and any(w.get("active") for w in controls(session, "Edit")),
                f"Missing refreshed rule on {session.name}")
    after = sample(server, "after")
    (evidence / "samples.json").write_text(json.dumps([before, draft, after], indent=2) + "\n", encoding="utf-8")
    require("InsertChannel: 4b" in after["rule"], "No confirmed save. Check for a stale view or changed connection.")
    verify_settings(before, after, changed=True)
    require(stacks(after["receiver"]) == [("copper_ingot", 12)] and stacks(after["supply"]) == [("iron_ingot", 5)],
            "Check whether the filtered route delivered")
    print("One channel changed. 12 copper delivered and 5 iron retained. Inspect refresh messages and colors.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--server-dir", required=True)
    parser.add_argument("--writer", required=True)
    parser.add_argument("--peer", required=True)
    parser.add_argument("--evidence", required=True, type=Path)
    args = parser.parse_args()
    check(rcon.Rcon.for_server(args.server_dir), ui.Session(args.writer, args.evidence / "writer"),
          ui.Session(args.peer, args.evidence / "peer"), args.evidence)
