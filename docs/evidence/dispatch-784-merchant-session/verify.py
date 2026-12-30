"""Offline consistency checks for #784. Reads the recorded files only."""
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent
EMERALDS = "minecraft:emerald*12"
PRICE = "minecraft:emerald*6"
BREAD = "minecraft:bread*6"
DRAWER = "coppermine:barrel_drawer*1"


def read_run(name):
    path = ROOT / name
    frames = json.loads((path / "frames.json").read_text())
    events = list(map(json.loads, (path / "events.jsonl").read_text().splitlines()))
    actions = {a["action"]: a for a in map(json.loads, (path / "inputs.jsonl").read_text().splitlines())}
    samples = {}
    pictures = set()
    for step, frame in frames.items():
        action = actions[frame["action"]]
        tick = frame["frameTick"]
        assert (action["cmd"], action["step"], action["game_time_before"]) == ("frame", step, tick)
        if "sha256" in frame:
            picture = path / (step + ".png")
            assert hashlib.sha256(picture.read_bytes()).hexdigest() == frame["sha256"], step
            pictures.add(picture)
        sample = frame["sample"]
        if sample is None:
            assert (name, step) == ("control", "control-refund")
            continue
        assert sample == [e for e in events if e["tick"] <= tick][-1], step
        assert sample["event"] == "sample" and tick - sample["tick"] <= 45, step
        samples[step] = sample
    assert pictures == set(path.glob("*.png"))
    print(name, len(pictures), "images verified,", len(samples), "linked samples")
    return samples, events


def state(row):
    return {k: v for k, v in row.items() if k not in ("tick", "hover", "covered")}


def check():
    control, _ = read_run("control")
    first, leak = control["hover-input"], control["click-input"]
    assert first["covered"] and leak["covered"] and first["hover"] == leak["hover"] == 0
    assert (first["slot0"], first["slot2"], first["cursor"]) == (EMERALDS, DRAWER, "-")
    assert state(leak) == dict(state(first), slot0="-", slot2="-", cursor=EMERALDS)
    assert state(first) == state(control["control-return"])

    s, events = read_run("guarded")
    assert s["open"]["inventory"] == {"0": EMERALDS, "1": BREAD}
    before = s["before"]
    assert before["sameMenu"] and (before["session"], before["id"], before["selected"]) == (1, 1, 2)
    assert (before["price"], before["result"], before["uses"]) == (PRICE, DRAWER, 0)
    assert (before["slot0"], before["slot1"], before["slot2"]) == (EMERALDS, "-", DRAWER)
    assert before["inventory"] == {"1": BREAD} and before["cursor"] == "-"
    for step in ("before", "during", "mouse-guard", "hotkey-guard", "output-guard",
                 "output-key", "after", "direct-guard", "direct-return", "ready"):
        assert state(s[step]) == state(before), step
        assert s[step]["covered"] == (step not in ("before", "after", "direct-return", "ready"))
    blocked = [(e["event"], e["hover"]) for e in events
               if before["tick"] < e["tick"] < s["after"]["tick"] and e["covered"] and
               e["event"].startswith("blocked-")]
    assert blocked == [(kind, slot) for slot in (0, 2) for kind in ("blocked-mouse-0", "blocked-key-53")]
    for step in ("cursor-before", "cursor-during", "cursor-mouse", "cursor-after"):
        assert state(s[step]) == dict(state(before), cursor=BREAD, inventory={}), step
    assert any(e["event"] == "blocked-mouse-0" and e["hover"] == 0 and e["cursor"] == BREAD
               for e in events)

    stored = {"1": BREAD, "9": DRAWER}
    paid = dict(state(before), uses=1, slot0=PRICE)
    assert state(s["bought"]) == dict(paid, cursor=DRAWER)
    assert state(s["unspent"]) == dict(paid, inventory=stored)
    assert s["reopened"]["id"] != before["id"] and s["reopened"]["slot0"] == "-"
    second = state(s["second-input"])
    assert second["slot0"] == PRICE and second["inventory"] == stored
    assert state(s["transfer-open"]) == dict(second, slot0="-", slot2="-", inventory={"4": PRICE, **stored})
    assert state(s["back-in-input"]) == second == state(s["close-covered"])
    assert s["close-covered"]["covered"] and any(e["event"] == "pass-key-256" and e["covered"]
                                                 for e in events)

    press = s["split-press"]
    assert state(s["split-start"]) == state(press)
    assert press["covered"] and (press["slot0"], press["cursor"]) == (PRICE, BREAD)
    assert s["split-release"]["covered"] and not s["split-return"]["covered"]
    assert state(s["split-release"]) == state(s["split-return"]) == dict(
        state(press), slot0=BREAD, cursor=PRICE, slot2="-")
    assert state(s["final-input"]) == dict(state(press), cursor="-", inventory=stored)
    for step in ("closed", "reopened", "closed-covered", "settled", "final"):
        assert s[step]["inventory"] == {"0": PRICE, **stored} and s[step]["cursor"] == "-", step
    server = (ROOT / "guarded/server.txt").read_text().splitlines()
    assert len(server) == 6
    for player, merchant in zip(server[::2], server[1::2]):
        assert player.count("Slot:") == 4 and 'Slot: 94b' in player
        for fragment in ('count: 6, Slot: 0b, id: "minecraft:emerald"',
                         'count: 6, Slot: 1b, id: "minecraft:bread"',
                         'count: 1, Slot: 9b, id: "coppermine:barrel_drawer"'):
            assert fragment in player
        assert 'uses: 1,' in merchant and 'sell: {count: 1, id: "coppermine:barrel_drawer"}' in merchant
        assert 'buy: {count: 6, id: "minecraft:emerald"}' in merchant
    print("Same menu and offer, covered inputs, direct bypasses, one trade and three closes verified.")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable assertions.")
    check()
