"""#148 · Shift-click one repair in a stalled Compact Reactor and audit the next ten ticks.

See docs/compact-reactor.md for the two disposable bays. Open the corresponding gauges first.
This pauses the QA server briefly, spends the next cartridge and disables that reactor.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client as mc  # noqa: E402
import mcbotty  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402

FRESH = "coppermine:verdant_cartridge"
SPENT = "coppermine:spent_verdant_cartridge"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def wait_for(test, message):
    deadline = time.monotonic() + 15
    while not test():
        require(time.monotonic() < deadline, message)
        time.sleep(.15)


def repair(session, supply):
    screen = session.screen()
    slots = {s["menu_index"]: s for s in screen["slots"]}
    items = {i: s["item"] for i, s in slots.items() if s["item"].get("id") and not s["item"].get("empty")}
    require(items.get(2, {}).get("id") == SPENT and items[2].get("count", 1) == (1 if supply else 64),
            "Check the open bay and shell count")
    if supply:
        fuel = [i for i, item in items.items() if i >= 4 and item.get("id") == FRESH]
        require(0 not in items and len(fuel) == 1 and items[fuel[0]].get("count", 1) == 1,
                "Start with empty Fuel and a single replacement in your inventory")
        slot = slots[fuel[0]]
    else:
        require(items.get(0, {}).get("id") == FRESH
                and any(i >= 4 and i not in items for i in slots)
                and not any(i >= 4 and item.get("id") == FRESH for i, item in items.items()),
                "Start with one spare in Fuel and an empty inventory slot")
        slot = slots[2]
    x = (screen["gui_width"] - 176) // 2 + slot["x"] + 8
    y = (screen["gui_height"] - 200) // 2 + slot["y"] + 8
    session.act("repair", "raw-key", "key.keyboard.left.shift", "down")
    try:
        session.act("repair", "mouse", "click", "--x", x, "--y", y)
    finally:
        session.act("repair", "raw-key", "key.keyboard.left.shift", "up")


def run(client, server, evidence, case):
    require(all((p / mc.MARKER).is_file() for p in (client, server)), "Use a disposable McBotty pair")
    require(not evidence.exists(), "Use a new evidence directory")
    player = mc.client_user(client)
    session = ui.Session(client, evidence, player)
    remote = rcon.Rcon.for_server(server)
    cmd = remote.command
    supply = case == "fuel"
    x = 4 if supply else 10
    pos = f"{x} -60 -8"
    rows = []

    def passed(check):
        return "Test passed" in cmd("execute if " + check)

    def data(tag):
        return passed("data block " + pos + " " + tag)

    def ticks():
        return int(cmd("time query gametime").split()[-1])

    def step():
        target = ticks() + 10
        cmd("tick step 10")
        wait_for(lambda: ticks() >= target, "Server did not advance")
        require(ticks() == target, "Expected one settlement")

    def record(stage, credit, fresh, shells, completed, heat, enabled):
        raw = cmd("data get block " + pos)
        require(data(f"{{Credit:{credit},Enabled:{int(enabled)}b,Cycle:{completed + 1}}}")
                and (data("{Completed:1}") if completed else "Completed:" not in raw),
                f"{stage} credit, mastery, cycle or enable switch changed")
        require("Slot1:" not in raw and "Slot3:" not in raw, "Use an unmodified base reactor")
        for slot, item, count in ((0, FRESH, fresh), (2, SPENT, shells)):
            require(data(f'{{Slot{slot}:{{id:"{item}",count:{count}}}}}') if count else f"Slot{slot}:" not in raw,
                    f"{stage} expected {count} × {item}")
        for rx, rz in ((x - 1, -8), (x + 1, -8), (x, -7)):
            require(passed(f"block {rx} -60 {rz} coppermine:solar_heat_receiver[blaze={heat}]"),
                    f"{stage} expected {heat} at {rx}, {rz}")
        rows.append(dict(stage=stage, tick=ticks(), credit=credit, fresh=fresh, spent=shells,
                         completed=completed, heat=heat, enabled=enabled))

    def capture(stage):
        session.act(stage, "mouse", "move", "--x", 4, "--y", 4)
        time.sleep(.6)  # A normal settle waits on the frozen game clock.
        session.frame(stage)

    frozen = False
    try:
        require(session.state()["player"]["name"] == player
                and re.search(rf"There are 1 .*: {re.escape(player)}\s*$", cmd("list")), "Expected one QA player")
        require(passed(f"entity @a[name={player},gamemode=survival,x={x + .5},y=-60,z=-7.5,distance=..4]")
                and session.screen_class().endswith(".CompactReactorScreen"), "Stand at this reactor with gauges open")
        require(passed(f"block {pos} coppermine:compact_reactor[facing=north,jacket=0,lit=false]")
                and "The game is running" in cmd("tick query"), "Start on a ticking server at the cold bay")
        require(not passed(f'entity @a[name={player},nbt={{Inventory:[{{id:"{SPENT}"}}]}}]'), "Put away old shells")
        session.act("sync", "settle", 12)
        controls = {mcbotty.label_of(w) for w in session.widgets() if w.get("visible") and w.get("active")}
        require({"Jacket", "Disable"} <= controls, "Open the enabled reactor's gauges with an empty cursor")
        require("frozen" in cmd("tick freeze"), "Could not pause QA server")
        frozen = True
        record("stalled", 3_000, int(not supply), 1 if supply else 64, 0, "none", True)
        capture("stalled")
        repair(session, supply)
        wait_for(lambda: data("Slot0") and (supply or not data("Slot2")), "The shift-click did not reach the server")
        record("moved", 3_000, 1, int(supply), 0, "none", True)
        require(not passed(f'entity @a[name={player},nbt={{Inventory:[{{id:"{FRESH}"}}]}}]'), "Duplicate spare")
        if not supply:
            require("Found 64 matching item" in cmd(f"clear {player} {SPENT} 0"), "Check all 64 returned shells")
        step()
        record("resumed", 3_000 + 12_000_000 - 13_500, 0, 1 + int(supply), 1, "kindled", True)
        capture("resumed")
        session.click("disable", "Disable")
        wait_for(lambda: data("{Enabled:0b}"), "Reactor stayed on")
        step()
        record("off", 11_989_500, 0, 1 + int(supply), 1, "none", False)
    finally:
        if frozen:
            cmd("tick unfreeze")
        remote.close()
    (evidence / "ledger.json").write_text(json.dumps(rows, indent=2) + "\n", encoding="utf-8")
    print(f"Verified {case} repair. Compare the stalled and resumed gauges with ledger.json.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ("--game-dir", "--server", "--evidence"):
        parser.add_argument(flag, required=True, type=Path)
    parser.add_argument("--case", choices=("fuel", "spent"), required=True)
    args = parser.parse_args()
    run(args.game_dir, args.server, args.evidence, args.case)
