"""Offline checks for the original #740 controls, additional hovers and placed refusal."""
import json
from pathlib import Path
import struct
import sys

root = Path(__file__).resolve().parent
sys.path.insert(0, str(root.parent))
import check_frames
from verify import verify, check, click, shift, raw, key


def extra_actions(source, destination):
    """Extract only the supplementary virtual inputs from the private McBotty log."""
    with destination.open("x") as out:
        for event in map(json.loads, source.read_text().splitlines()):
            if event.get("step") != "extra":
                continue
            check(event["status"] == 200 and event["reply"]["ok"], "rejected action")
            check(event["cmd"] in ("mouse", "key", "raw-key"), "unexpected request")
            row = {k: event[k] for k in ("action", "cmd", "request", "game_time_before")}
            print(json.dumps(row, sort_keys=True), file=out)


def validate(folder, shots):
    verify(folder, scripted=True)
    check_frames.check(folder, shots, scripted=True)
    rows = list(map(json.loads, (folder / "ledger.jsonl").read_text().splitlines()))
    expected = dict(rows[-2]["bag"])
    expected["0"] = expected.pop("7")
    expected["1"] = expected.pop("38")
    del expected["39"]
    placed = json.loads((folder / "placed.json").read_text())
    check(placed == dict(unchanged=True, refusal=expected) and "2" not in expected, "placed slots")
    actions = list(map(json.loads, (folder / "extra.jsonl").read_text().splitlines()))
    check(len(actions) == len({a["action"] for a in actions}) == 37, "extra actions")
    ticks = [a["game_time_before"] for a in actions]
    check(all(a < b for a, b in zip(ticks, ticks[1:])), "order")
    moves = [(i, a["request"]) for i, a in enumerate(actions) if a["request"]["action"] == "move"]
    names = [
        ("threshold-ctrl", 212, 83), ("cap-disabled", 199, 116), ("cap-disabled-shift", 199, 116),
        ("core-apply", 199, 116), ("core-mid-result", 249, 83), ("bronze-ctrl", 113, 83),
        ("bronze-empty", 212, 83), ("placed-line", 128, 99), ("placed-refusal", 212, 83),
        ("placed-history", 113, 83),
    ]
    check(len(moves) == len(names), "hovers")
    for (index, request), (name, x, y) in zip(moves, names):
        check((request["x"], request["y"]) == (x, y), name + " pointer")
        meta = json.loads((shots / (name + ".json")).read_text())
        size = (854 if name == "core-mid-result" else 640, 480)
        data = (shots / (name + ".png")).read_bytes()
        check(meta["screen"]["class"].endswith("ToolmakingClient$Bench")
              and meta["image"] == name + ".png" and meta["window"]["gui_scale"] == 2
              and struct.unpack(">II", data[16:24]) == size
              and ticks[index] <= meta["game_time_before"] <= meta["game_time_after"] <= ticks[index+1], name)
    events = [(a["cmd"], a["request"]) for a in actions if a["request"]["action"] != "move"]
    ctrl = raw("left.control", "down") + raw("left.control", "up")
    open_table = key("hotbar.9") + key("use") + click(132, 93) + click(132, 75)
    put_gear = click(158, 150) + click(113, 83)
    put_iron = click(230, 208) + click(149, 83)
    attempt = click(212, 83)
    check(ticks[14] < rows[-1]["time"] <= ticks[15], "placed check after original control")
    check(events == ctrl + shift() * 2 + ctrl + open_table + put_gear + put_iron + ctrl
          + attempt + shift(attempt) + put_iron[::-1] + put_gear[::-1] + raw("escape", "click"), "gestures")
    print("Ten more bench frames matched. Ordinary and Shift placed attempts left both inputs intact.")


if __name__ == "__main__":
    if len(sys.argv) == 2:
        data = Path(sys.argv[1])
        if not (data / "extra.jsonl").exists():
            extra_actions(data / "actions.jsonl", data / "extra.jsonl")
        validate(data, data)
    else:
        validate(root / "receipts", root / "frames")
