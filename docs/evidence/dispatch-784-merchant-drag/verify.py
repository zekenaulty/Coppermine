"""Check the saved #784 drag evidence offline. No live client is needed."""
import hashlib
import json
from pathlib import Path

RUN = Path(__file__).resolve().parent / "observations"
EMERALDS = "minecraft:emerald*12"
BREAD = "minecraft:bread*6"
DRAWER = "coppermine:barrel_drawer*1"


def check():
    events = list(map(json.loads, (RUN / "events.jsonl").read_text().splitlines()))
    inputs = list(map(json.loads, (RUN / "inputs.jsonl").read_text().splitlines()))
    frames = json.loads((RUN / "frames.json").read_text())
    actions = {a["action"]: a for a in inputs}
    pictures = set()
    samples = {}
    for name, f in frames.items():
        action = actions[f["action"]]
        assert (action["cmd"], action["step"], action["game_time_before"]) == ("frame", name, f["frameTick"])
        recent = [e for e in events if e["tick"] <= f["frameTick"]][-1]
        assert recent == f["sample"] and recent["event"] == "sample"
        assert f["frameTick"] - recent["tick"] <= 45
        samples[name] = recent
        if "sha256" in f:
            picture = RUN / (name + ".png")
            assert hashlib.sha256(picture.read_bytes()).hexdigest() == f["sha256"]
            pictures.add(picture)
    assert pictures == set(RUN.glob("*.png"))
    print(len(pictures), "images verified,", len(samples), "samples linked")

    def stacks(row):
        return row["slot0"], row["slot2"], row["cursor"], row["inventory"]

    pending = (EMERALDS, DRAWER, "-", {"1": BREAD})
    carrying = (EMERALDS, DRAWER, BREAD, {})
    swapped = (BREAD, "-", EMERALDS, {})
    merchant = [e for e in events if e.get("session")]
    assert len({(e["screenRef"], e["menuRef"]) for e in merchant}) == 1
    for e in merchant:
        assert e["sameMenu"] and e["session"] == e["id"] == 1 and e["slot1"] == "-"
        if e["tick"] >= samples["before"]["tick"]:
            assert (e["selected"], e["price"], e["result"], e["uses"]) == (2, "minecraft:emerald*6", DRAWER, 0)
            assert stacks(e) in (pending, carrying, swapped)
    refused = [e for e in events if e["event"].startswith("refuse-")]
    assert [(e["event"], e["held"], e["dragEvents"], e["hover"], e["cursor"]) for e in refused] == [
        ("refuse-down", 1, 0, -1, "-"), ("refuse-down", 1, 6, 2, "-"),
        ("refuse-cursor", 0, 0, -1, BREAD), ("refuse-down", 1, 6, 2, BREAD),
        ("refuse-down", 1, 6, 0, BREAD)]
    assert all(not e["covered"] for e in merchant if e["tick"] <= samples["hover-before"]["tick"])
    gestures = json.loads((RUN / "gestures.json").read_text())
    for name, sample, target, before, after in (
        ("empty", "empty", 410, pending, pending), ("bread", "bread", 410, carrying, carrying),
        ("occupied", "input", 326, carrying, swapped), ("visible", "visible", 326, carrying, swapped)
    ):
        g = gestures[name]
        assert (g["held_button"], g["ended"], g["trail"], g["drag_events"]) == (-1, "released", [0, 6], 6)
        assert (g["last_drag_x"], g["last_drag_y"]) == (target, 142)
        drag, up = samples[sample + "-drag"], samples[sample + "-up"]
        assert (drag["held"], up["held"], stacks(drag), stacks(up)) == (1, 0, before, after)
    assert stacks(samples["refused-cursor"]) == stacks(samples["restored"]) == carrying
    mouse = [a for a in inputs if a["cmd"] == "mouse" and a["step"] != "join"]
    assert all(a["request"]["action"] in ("move", "hold", "up") for a in mouse)
    assert [a["request"] for a in mouse if a["step"] == "occupied"] == [
        a["request"] for a in mouse if a["step"] == "visible"]
    assert not any(3901 < a["game_time_before"] < 4168 for a in mouse)

    transitions = [e for e in events if e["event"] in ("cover", "return", "pass-key-256")]
    assert [e["event"] for e in transitions] == ["cover", "return", "cover", "pass-key-256"]
    assert all(e["held"] == 0 and stacks(e) == pending for e in transitions)
    for name in ("before", "hover-before", "hidden", "hidden-later", "hover-back", "esc-ready"):
        assert stacks(samples[name]) == pending
    for name in ("hover-before", "hover-back"):
        assert samples[name]["hover"] == 2 and not samples[name]["covered"]
    for name in ("hidden", "hidden-later", "esc-ready"):
        assert samples[name]["hover"] == -1 and samples[name]["covered"]
    for start, stop in zip(transitions[::2], transitions[1::2]):
        assert start["covered"] and start["tooltips"] == stop["tooltips"] and stop["hover"] == -1
        print(stop["renders"] - start["renders"], "covered renders with zero new tooltip events")
    assert samples["hover-before"]["tooltips"] < transitions[0]["tooltips"] < samples["hover-back"]["tooltips"]
    assert samples["closed"]["cursor"] == "-"
    assert samples["open"]["inventory"] == samples["closed"]["inventory"] == {"0": EMERALDS, "1": BREAD}
    server = (RUN / "server.txt").read_text().splitlines()
    assert len(server) == 4
    for inv, offer in zip(server[::2], server[1::2]):
        assert inv.count("Slot:") == 3 and "Slot: 94b" in inv
        assert 'count: 12, Slot: 0b, id: "minecraft:emerald"' in inv
        assert 'count: 6, Slot: 1b, id: "minecraft:bread"' in inv
        assert 'sell: {count: 1, id: "coppermine:barrel_drawer"}' in offer
        assert 'buy: {count: 6, id: "minecraft:emerald"}' in offer and "uses:" not in offer
    print("Five refusals, matched visible swap, one session, zero purchases, one refund verified.")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable assertions.")
    check()
