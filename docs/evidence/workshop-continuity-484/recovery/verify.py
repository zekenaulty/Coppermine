"""Check the recorded two-belt comparison without connecting to the game."""
from pathlib import Path
import json
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "held"))
from check import stock, stack, SAND, BELT

if not __debug__:
    raise RuntimeError("Run without -O")

OPEN = [23, 254, 0, 0, 0]
LIFT = [0, 254, 23, 0, 0]
SPLIT = [0, 256, 21, 0, 0]
RETURN = [21, 256, 0, 0, 0]
DROP = [0, 256, 0, 0, 21]
BAG = [0, 256, 0, 21, 0]


def payload(data, split, ground):
    h, w, cursor, bag, loose = split
    assert sum(split) == 277
    stock(data["held"], 12, True, h)
    stock(data["worn"], 12, False, w)
    assert data["loose"] == ([dict(stack(bag), Slot=1)] if bag else [])
    assert data["recovery"] == (stack(cursor) if cursor else None)
    assert ground == ([stack(loose)] if loose else [])
    assert data["pos"] == [0.5, -60.0, 0.5]


def live(row, label, split, opened):
    h, w, c, bag, loose = split
    assert row["step"] == label and row["split"] == split
    payload(row, split, row["ground"])
    assert row["mirror"] == row["worn"] and row["componentCounts"] == [c, 0]
    assert row["cursor"] == c and row["totals"] == {"Alpha": 277, "Beta": 10}
    assert (row["menu"] is not None) == opened
    slots = ([[10, SAND, h]] if h else []) + [[11, SAND, 3], [64, BELT, 1]]
    if bag:
        slots.append([65, SAND, bag])
    assert row["active"] == (slots if opened else [])
    assert row["ticks"][0] <= row["ticks"][1]
    return row["menu"]


def saved(row, split):
    assert row["player"]["mirrors"] in (0, 1)
    if "items" in row:
        for item in row["items"]:
            assert sum((v - b)**2 for v, b in zip(item["pos"], [0, -60, 0])) <= 14**2
        ground = [v["item"] for v in row["items"]]
    else:
        ground = row["ground"]
    payload(row["player"], split, ground)


def run(folder):
    seen = set()
    def read(label):
        seen.add(label)
        return json.loads((folder / (label + ".json")).read_text())

    def route(case, end):
        last = 0
        menu = None
        def open_step(name, split, opened=True):
            nonlocal last, menu
            label = case + "-" + name
            data = read(label)
            assert last <= data["ticks"][0], label
            current = live(data, label, split, opened)
            if opened:
                if menu is None:
                    menu = current
                assert menu == current, label
            last = data["ticks"][1]

        def save_step(name, split):
            nonlocal last
            label = case + "-" + name
            data = read(label)
            assert last <= data["tick"], label
            last = data["tick"]
            saved(data, split)
            return data["player"]

        open_step("open", OPEN)
        open_step("both", OPEN)
        open_step("lift", LIFT)
        if (folder / (case + "-before-save.json")).exists():
            open_step("before-save", SPLIT)
        else:
            # The original Escape frame used the same basename as this optional read.
            assert case == "escape"
        written = save_step("live-save", SPLIT)
        open_step("after-save", SPLIT)
        if case == "escape":
            copy = read("checkpoint-saved")
            saved(copy, SPLIT)
            assert copy["player"] == written and copy["tick"] >= last
            assert copy["files"] > 0 and len(copy["sha256"]) == 64
            resumed = read("checkpoint-resumed")
            assert live(resumed, "checkpoint-resumed", SPLIT, True) == menu
            assert resumed["ticks"][0] >= copy["tick"]
            last = resumed["ticks"][1]
            open_step("returned", RETURN, False)
            save_step("closed-save", RETURN)
        after = save_step("departed", end)
        assert save_step("stopped", end) == after

    route("escape", RETURN)
    route("kick", DROP)
    assert read("escape-live-save")["player"] == read("kick-live-save")["player"]

    for case, target in (("escape", RETURN), ("kick", DROP), ("checkpoint", BAG)):
        prev = read("checkpoint-saved" if case == "checkpoint" else case + "-stopped")
        for number in (1, 2):
            prefix = case + str(number) + "-"
            first = read(prefix + "prejoin")
            assert first["player"] == prev["player"] and first["tick"] >= prev["tick"]
            before = SPLIT if case == "checkpoint" and number == 1 else target
            saved(first, before)
            last = first["tick"]
            for step in ("joined", "reopened", "closed"):
                label = prefix + step
                row = read(label)
                assert row["ticks"][0] >= last, label
                live(row, label, target, step == "reopened")
                last = row["ticks"][1]
            for step in ("saved", "offline", "stopped"):
                row = read(prefix + step)
                saved(row, target)
                assert row["tick"] >= last
                last = row["tick"]
            assert row["player"] == read(prefix + "saved")["player"] == read(prefix + "offline")["player"]
            if case == "kick":
                assert len(row["items"]) == 1 and row["items"][0]["age"] > prev["items"][0]["age"]
                assert row["items"][0]["pos"] == prev["items"][0]["pos"]
            prev = row
        print(case, "after two logins", target)
    print(len(seen), "records. Two belt IDs, 277 Alpha and 10 Beta throughout.")


if __name__ == "__main__":
    run(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
