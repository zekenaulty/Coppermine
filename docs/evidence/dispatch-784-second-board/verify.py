"""Offline checks of the two-board evidence. Reads saved traces only."""
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent


def load(name):
    return json.loads((ROOT / name).read_text())


def verify():
    actions = list(map(json.loads, (ROOT / "actions.jsonl").read_text().splitlines()))
    by_id = {a["action"]: a for a in actions}
    frames = load("images.json")
    for name, entry in frames.items():
        action = by_id[entry["action"]]
        assert (action["cmd"], action["step"], action["game_time_before"]) == ("frame", name, entry["tick"])
        assert hashlib.sha256((ROOT / "images" / action["image"]).read_bytes()).hexdigest() == entry["sha256"]
    assert len(frames) == len(list((ROOT / "images").glob("*.png")))
    assert all(a["step"] == "world" for a in actions if a.get("error"))
    clicks = [a for a in actions if a["cmd"] == "mouse" and a["step"] != "world"
              and a["request"]["action"] == "click"]
    assert [a["step"] for a in clicks] == ["accept-once", "inspect-once"]
    assert all(a["screen"] == "VillageBoardScreen" and a["handled"] and a["ok"] for a in clicks)
    assert all(a["request"]["mapping"] in ("key.hotbar.1", "key.hotbar.9", "key.use", "key.inventory")
               for a in actions if a["cmd"] == "key")
    assert all(a["request"]["key"] == ("key.keyboard.left.alt" if a["step"] == "world" else "key.keyboard.escape")
               for a in actions if a["cmd"] == "raw-key")
    commands = [a["request"]["command"] for a in actions if a["cmd"] == "command"]
    assert not any("survey_cord" in c or "village inspect" in c or "village board" in c for c in commands)
    assert commands.count("execute unless entity @e[type=item,distance=..48]") == 6
    buttons = load("buttons.json")
    for name, expected in {
        "square-open": {"Accept"},
        "square-accepted": {"Replace lost", "Set aside"},
        "work-accepted": {"Replace lost", "Set aside"},
        "work-active": {"Inspect", "Cancel job"},
        "work-result": set(),
        "square-final": set(),
    }.items():
        labels = {b["message"] for b in buttons[name] if b["visible"] and b["active"]}
        assert labels - {"Tier: All", "Kind: All", "Show: All", ""} == expected, name
    for click, view, label in zip(clicks, ["square-open", "work-active"], ["Accept", "Inspect"]):
        b, = [b for b in buttons[view] if b["message"] == label and b["visible"]]
        assert b["x"] <= click["request"]["x"] < b["x"] + b["width"]
        assert b["y"] <= click["request"]["y"] < b["y"] + b["height"]

    checks = load("checks.json")
    messages = (ROOT / "messages.txt").read_text()
    assert messages.count("Footpath lanterns accepted · Survey Cord") == 1
    assert all(line in messages for rows in checks.values() for line in rows)
    assert all('<bell-village>' in line for line in checks["settlement"][1:3])
    assert checks["settlement"][5].endswith("<Farmer>")
    assert checks["trust"][1].endswith("{<Farmer>: 40}") and checks["last"][1] == checks["trust"][1]
    assert checks["last"][2].endswith(": 256L")
    snapshots = ["initial", "accepted", "second-pending", "at-inspection", "after-inspect", "after-return"]
    for step in snapshots:
        lines = checks[step]
        assert len(lines) == 11 and [lines[i] for i in (6, 9, 10)] == ["Test passed"] * 3
        inv, ledger, xp = lines[5], lines[7], lines[8]
        assert 'Slot: 94b' in inv and inv.count('"coppermine:work_belt"') == 1
        pending = step in ("accepted", "second-pending")
        paid = step in ("after-inspect", "after-return")
        assert inv.count("Slot:") == 1 + int(pending) + int(paid)
        assert inv.count("coppermine:construction_blueprint") == int(pending)
        assert inv.count('id: "coppermine:survey_cord"}, Slot: 0, Quantity: 1') == int(paid)
        assert inv.count("Quantity:") == int(paid)
        assert xp.endswith(": 384" if paid else ": 0")
        assert ("Contact: <Farmer>" in ledger) == (step != "initial")
        assert ("Requester: <Farmer>" in ledger) == (pending or step == "at-inspection")
        assert ("Trust:" in ledger) == paid and ("Paid:" in ledger) == paid
        if paid:
            assert "Trust: {<Farmer>: 40}" in ledger and "Reputation: {<bell-village>: 100}" in ledger
            assert "Paid: {<bell-village>: {WALK: 1b}}" in ledger and "ActiveProject" not in ledger
    assert checks["accepted"][7] == checks["second-pending"][7]
    assert "Built: 1b" in checks["at-inspection"][7] and 'Plan: "WALK"' in checks["at-inspection"][7]
    assert checks["after-inspect"][5:] == checks["after-return"][5:]
    assert checks["at-inspection"][2:5] == checks["after-inspect"][2:5]
    assert [line.split("data: ")[1] for line in checks["at-inspection"][2:5]] == [
        "[18.5d, 80.0d, -2.5d]", "[22.5d, 80.0d, 1.5d]", "[19.5d, 80.0d, 0.5d]"]
    print(len(frames), "images and six item checks verified. One board claim, one cord, 40 Farmer trust.")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Use Python without -O to enable assertions.")
    verify()
