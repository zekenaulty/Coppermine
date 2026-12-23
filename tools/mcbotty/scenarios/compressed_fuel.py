"""#379: compressed fuel in furnaces, smokers and blast furnaces, in a running client.

python scenarios/compressed_fuel.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen or in any world (it saves and quits first). It makes a Creative Superflat world (seed 379)
and plays in survival. Burns run at /tick rate 100 (five times normal) so slice boundaries pass in seconds; every tick
count below is game ticks, read back from the block with /data get. Cases, in order:
  shift-click   a furnace takes cobblestone and one Compressed Charcoal (9 charcoal) by shift-click, and refuses a
                Compressed Iron Block
  slices        the furnace runs through at least one base burn and draws the next from its reserve
  idle          its input and output are taken out; the flame runs down and the reserve stays
  reopen        Save and Quit, rejoin: the reserve is unchanged
  unload        a second furnace 200 blocks out, past the spawn chunks: away 5,000 blocks it is not loaded, and back
                again its reserve is unchanged
  relight       cobblestone back in an empty-fuel furnace lights it from the reserve alone
  removal       the furnace is broken: its reserve drops as charcoal adding up to what it held
  hopper        a hopper feeds a Compressed Coal Block into a smoker's side; the smoker burns half a coal block a time
  blast         a blast furnace takes a Compressed Coal Block by shift-click
  tier-9        a furnace takes a tier 9 Compressed Coal Block: 387,420,489 coal blocks, one lit and the rest reserved
  ordinary      a furnace with plain coal still burns its 1,600 ticks
  non-fuel      a hopper holding a Compressed Iron Block does not feed it into a furnace
report.json holds every reading. Frames show each screen with its flame gauge.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

FURNACE, SMOKER, BLAST, TIER9, PLAIN, IRON = (0, -60, 3), (3, -60, 3), (6, -60, 3), (9, -60, 3), (12, -60, 3), (15, -60, 3)
FAR = (200, -60, 203)
SCENE = ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
         "time set 6000", "weather clear", "kill @e[type=item]",
         "setblock 0 -60 3 minecraft:furnace[facing=north]",
         "setblock 3 -60 3 minecraft:smoker[facing=north]",
         "setblock 4 -60 3 minecraft:hopper[facing=west]",
         "setblock 6 -60 3 minecraft:blast_furnace[facing=north]",
         "setblock 9 -60 3 minecraft:furnace[facing=north]",
         "setblock 12 -60 3 minecraft:furnace[facing=north]",
         "setblock 15 -60 3 minecraft:furnace[facing=north]",
         "setblock 16 -60 3 minecraft:hopper[facing=west]",
         "item replace block 15 -60 3 container.0 with minecraft:cobblestone 8",
         "item replace block 16 -60 3 container.0 with coppermine:compressed_iron_block_1",
         "item replace block 3 -60 3 container.0 with minecraft:beef 16",
         "item replace block 4 -60 3 container.0 with coppermine:compressed_coal_block_1",
         "item replace block 9 -60 3 container.0 with minecraft:cobblestone 64",
         "item replace block 9 -60 3 container.1 with coppermine:compressed_coal_block_9",
         "item replace block 12 -60 3 container.0 with minecraft:cobblestone 64",
         "item replace block 12 -60 3 container.1 with minecraft:coal"]


def read(session, at):
    """The block's saved burn and cook times and its compressed-fuel reserve, from /data get."""
    line = " ".join(say(session, "read", "data get block %d %d %d" % at))
    found = {key: re.search(rf"\b{key}: (-?\d+)", line) for key in ("BurnTime", "CookTime", "CookTimeTotal")}
    block = re.search(r'fuel_reserve": \{([^}]*)\}', line)
    base = re.search(r'base: "([^"]+)"', block.group(1)) if block else None
    units = re.search(r"units: (\d+)L", block.group(1)) if block else None
    items = re.findall(r'\{count: (\d+), Slot: (\d)b, id: "([^"]+)"', line)
    return {**{k: int(m.group(1)) for k, m in found.items() if m},
            "reserve": {"base": base.group(1), "units": int(units.group(1))} if base and units else None,
            "slots": {int(slot): f"{count} {item}" for count, slot, item in items},
            "raw": line.split("block data: ", 1)[-1][:500]}


def face(session, at):
    session.act("aim", "command", f"tp @s {at[0] + .5} -60 {at[2] - 2.5} 0 20")
    time.sleep(0.8)


def open_block(session, at):
    face(session, at)
    session.act("open", "key", "key.use", "click")
    time.sleep(1.2)
    return session.screen_class().split(".")[-1]


def close(session):
    for _ in range(3):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def slots(session):
    screen = session.screen()
    left, top = (screen["gui_width"] - 176) // 2, (screen["gui_height"] - 166) // 2
    return left, top, screen.get("slots", [])


def shift_click(session, item, menu_range=range(3, 39)):
    """Shift-click the first player-inventory slot holding item; False if there is none."""
    left, top, found = slots(session)
    slot = next((s for s in found if s["menu_index"] in menu_range and s["item"]["id"] == item), None)
    if slot is None:
        return False
    session.act("shift", "raw-key", "key.keyboard.left.shift", "down")
    session.act("shift", "mouse", "click", "--x", left + slot["x"] + 8, "--y", top + slot["y"] + 8)
    session.act("shift", "raw-key", "key.keyboard.left.shift", "up")
    time.sleep(0.5)
    return True


def menu(session):
    """The furnace menu's input, fuel and result slots."""
    return {s["menu_index"]: ("" if s["item"]["empty"] else f'{s["item"]["count"]} {s["item"]["id"]}')
            for s in slots(session)[2] if s["menu_index"] in (0, 1, 2)}


def give(session, *commands):
    for command in commands:
        session.act("give", "command", command)
        time.sleep(0.3)


def run(session, report):
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("379")
    give(session, *SCENE)
    give(session, "gamemode survival", "effect give @s minecraft:saturation infinite 0 true", "clear @s",
         "give @s minecraft:cobblestone 64", "give @s coppermine:compressed_charcoal_1",
         "give @s coppermine:compressed_iron_block_1", "give @s coppermine:compressed_coal_block_1",
         "tick rate 100")

    # shift-click: cobblestone to the input, Compressed Charcoal to the fuel slot, Compressed Iron Block nowhere.
    report["furnace_screen"] = open_block(session, FURNACE)
    shift_click(session, "minecraft:cobblestone")
    shift_click(session, "coppermine:compressed_charcoal_1")
    shift_click(session, "coppermine:compressed_iron_block_1")
    time.sleep(0.5)
    report["after_shift_click"] = menu(session)
    session.frame("1-lit", 3)
    close(session)
    report["lit"] = read(session, FURNACE)

    # slices: 1,600 ticks per charcoal; wait past at least one boundary.
    time.sleep(24)
    report["after_2000_ticks"] = read(session, FURNACE)
    time.sleep(16)
    report["after_3200_ticks"] = read(session, FURNACE)

    # idle: take the input and the stone out, let the flame run down.
    open_block(session, FURNACE)
    for index in (2, 0):
        left, top, found = slots(session)
        slot = next(s for s in found if s["menu_index"] == index)
        if not slot["item"]["empty"]:
            session.act("take", "raw-key", "key.keyboard.left.shift", "down")
            session.act("take", "mouse", "click", "--x", left + slot["x"] + 8, "--y", top + slot["y"] + 8)
            session.act("take", "raw-key", "key.keyboard.left.shift", "up")
            time.sleep(0.5)
    report["emptied"] = menu(session)
    close(session)
    time.sleep(36)
    report["idle"] = read(session, FURNACE)
    open_block(session, FURNACE)
    session.frame("2-idle", 3)
    close(session)

    # reopen and unload.
    give(session, "tick rate 20")
    quit_to_title(session)
    join_latest(session)
    time.sleep(3)
    report["reopened"] = read(session, FURNACE)
    # A furnace beyond the spawn chunks, which singleplayer keeps loaded, so this one really unloads.
    give(session, "tp @s 200.5 -60 200.5", "setblock 200 -60 203 minecraft:furnace[facing=north]",
         "item replace block 200 -60 203 container.0 with minecraft:cobblestone 64",
         "item replace block 200 -60 203 container.1 with coppermine:compressed_charcoal_1")
    time.sleep(3)
    unload = {"before": read(session, FAR)}
    give(session, "tp @s 5000 -60 5000")
    time.sleep(10)
    unload["while_away"] = say(session, "unload", "data get block %d %d %d" % FAR)[-1:]
    give(session, "tp @s 200.5 -60 200.5")
    time.sleep(10)
    unload["after"] = read(session, FAR)
    report["unload"] = unload
    give(session, "tp @s 0.5 -60 0.5")
    time.sleep(3)

    # relight from the reserve alone: the fuel slot is empty.
    give(session, "tick rate 100", "give @s minecraft:cobblestone 8")
    open_block(session, FURNACE)
    shift_click(session, "minecraft:cobblestone")
    time.sleep(1)
    report["relit_menu"] = menu(session)
    session.frame("3-relit", 3)
    close(session)
    report["relit"] = read(session, FURNACE)

    # removal: break it and count what drops.
    give(session, "kill @e[type=item]")
    before = report["relit"]["reserve"]
    give(session, "setblock 0 -60 3 minecraft:air destroy")
    time.sleep(1.5)
    drops = []
    for _ in range(12):
        line = " ".join(say(session, "drops", "data get entity @e[type=item,limit=1,sort=nearest] Item"))
        match = re.search(r'\{count: (\d+), id: "([^"]+)"', line)
        if not match:
            break
        drops.append(f"{match.group(1)} {match.group(2)}")
        give(session, "kill @e[type=item,limit=1,sort=nearest]")
    report["removal"] = {"reserve_before": before, "drops": drops}

    # hopper into a smoker's side.
    time.sleep(4)
    report["smoker"] = read(session, SMOKER)
    report["smoker_hopper"] = " ".join(say(session, "hopper", "data get block 4 -60 3 Items"))

    # blast furnace by shift-click.
    give(session, "item replace block 6 -60 3 container.0 with minecraft:raw_iron 8")
    open_block(session, BLAST)
    shift_click(session, "coppermine:compressed_coal_block_1")
    time.sleep(1)
    report["blast_menu"] = menu(session)
    session.frame("4-blast", 3)
    close(session)
    report["blast"] = read(session, BLAST)

    report["tier9"] = read(session, TIER9)
    open_block(session, TIER9)
    session.frame("5-tier9", 3)
    close(session)
    report["ordinary"] = read(session, PLAIN)
    report["non_fuel"] = read(session, IRON)
    report["non_fuel_hopper"] = " ".join(say(session, "hopper", "data get block 16 -60 3 Items"))
    give(session, "tick rate 20")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    try:
        run(session, report)
    finally:
        out = Path(args.evidence) / "report.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
