"""#222: the Builder's Wand's modes, preview and placement, cost, Building credit, grades, anvil repair and relog.

python scenarios/wand_modes.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--scroll]
Start at the title screen or in any world (it saves and quits first). A Creative Superflat world, seed 222, played in
survival with Stone Bricks (one Building mark each; cobblestone earns none). Following #414's two wand lines:
  choose     Shift-use a placed Stone Bricks block with the wand: the wand keeps Stone Bricks
  modes      Shift-use in the air four times: Line, Column, Surface, Single. With --scroll (a build with #499), crouch
             and scroll down four times and up twice as well
  placement  each case aims at one face, checks the crosshair is on it, takes a frame with the preview outline, clicks,
             takes another, and checks the expected blocks and the first spot past the end:
               line-floor-east, line-floor-north   Line from the top of the floor, facing east, then north: 5 each
               line-unsupported                    Line out from the west face of a floating block, over air: 5
               column-top, column-bottom           Column up from a top face, down from a bottom face: 5 each
               column-side-level                   Column from a side face, looking level: up, 5
               column-side-down                    the same off a ledge, looking steeply down: down, 3 (the floor stops it)
             For each: Stone Bricks used (survival cost), the Building marks gained, and the wand's work
  grade      a wand at 495 blocks of work places a Line of 5: "reached Grade II" in chat, with subtitles on for the
             chime; the next Line is 9
  creative   the same wand in creative: the blocks are placed, but no Stone Bricks, marks or work change
  anvil      the worn wand and a copper ingot on an anvil: less damage, the same block, mode and work
  two wands  a second wand (Oak Planks, Column) used beside the first, then Save and Quit and rejoin: each keeps its own
             block, mode, work and damage
Every reading is in report.json.
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

WAND, BRICKS, PLANKS = "coppermine:builders_wand", "minecraft:stone_bricks", "minecraft:oak_planks"
FACES = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
FLOOR = -61  # the Superflat grass layer; players stand at -60


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def face_centre(block, face):
    offset = FACES[face]
    return tuple(block[i] + 0.5 + 0.5 * offset[i] for i in range(3))


def look(stand, target):
    eye = (stand[0], stand[1] + 1.62, stand[2])
    dx, dy, dz = (target[i] - eye[i] for i in range(3))
    return math.degrees(math.atan2(-dx, dz)), -math.degrees(math.atan2(dy, math.hypot(dx, dz)))


def command(session, *texts):
    for text in texts:
        say(session, "cmd", text)


def reply(session, text, marker="has the following entity data"):
    for line in reversed(say(session, "read", text)):
        if marker in line or "Found no elements" in line or "No items were found" in line or "Found " in line:
            return line
    return ""


def slot_components(session, slot):
    """The wand components and damage of the item in inventory slot SLOT."""
    line = reply(session, f"data get entity @s Inventory[{{Slot:{slot}b}}].components")
    found = {"block": re.search(r'"coppermine:wand_block": \{id: "([^"]+)"', line),
             "mode": re.search(r'"coppermine:wand_mode": "([a-z]+)"', line),
             "work": re.search(r'"coppermine:wand_work": (\d+)', line),
             "damage": re.search(r'"minecraft:damage": (\d+)', line)}
    out = {k: (m.group(1) if m else None) for k, m in found.items()}
    out["mode"] = out["mode"] or "single"
    out["work"] = int(out["work"] or 0)
    out["damage"] = int(out["damage"] or 0)
    return out


def count(session, item):
    line = reply(session, f"clear @s {item} 0")
    found = re.search(r"Found (\d+)", line)
    return int(found.group(1)) if found else 0


def marks(session):
    line = reply(session, "data get entity @s NeoForgeData.PlayerPersisted.CoppermineCopperline.Building.Marks")
    found = re.search(r"data: (\d+)L", line)
    return int(found.group(1)) if found else 0


def xp_points(session):
    found = re.search(r"has (\d+) experience points", reply(session, "xp query @s points", "experience points"))
    return int(found.group(1)) if found else 0


def reserve_ledger(session, item):
    """Building's reserve for item, in hundredths of a block, across every profile's ledger. Each placement adds the
    profile's reserve percent, and a payout takes 100 per block it hands back (BuilderRewards.Reserve)."""
    line = reply(session, "data get entity @s NeoForgeData.PlayerPersisted.CoppermineCopperline.Building.Reserves")
    name = item.split(":", 1)[1]
    return sum(int(v) for v in re.findall(r'%s"?: (\d+)' % re.escape(name), line))


def is_block(session, pos, block):
    return "Test passed" in " ".join(say(session, "test", "execute if block %d %d %d %s" % (*pos, block)))


def chat_lines(session, since):
    text = (Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace")
    return [line.split("[CHAT] ", 1)[1] for line in text[since:].splitlines() if "[CHAT] " in line], len(text)


def log_mark(session):
    return len((Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace"))


def aim(session, stand, block, face):
    """Stand, look at the middle of the face, and return what the crosshair reports."""
    yaw, pitch = look(stand, face_centre(block, face))
    session.act("aim", "command", f"tp @s {stand[0]} {stand[1]} {stand[2]} {yaw:.3f} {pitch:.3f}")
    hair = {}
    for _ in range(4):  # the first reading after a game-mode change can come before the client has picked again
        time.sleep(0.8)
        hair = session.state().get("crosshair", {})
        if hair.get("type") == "block":
            break
    return {"yaw": round(yaw, 1), "pitch": round(pitch, 1), "block": [hair.get("x"), hair.get("y"), hair.get("z")],
            "face": hair.get("face"), "on_target": [hair.get("x"), hair.get("y"), hair.get("z")] == list(block)
            and hair.get("face") == face}


def use(session, sneak=False):
    if sneak:
        session.act("sneak", "key", "key.sneak", "down")
        time.sleep(0.3)
    session.act("use", "key", "key.use", "click")
    time.sleep(0.6)
    if sneak:
        session.act("sneak", "key", "key.sneak", "up")
        time.sleep(0.3)


def set_mode(session, wanted, slot=0):
    """Shift-use in the air until the held wand's mode is WANTED; returns the modes seen on the way."""
    seen = []
    session.act("sky", "command", "tp @s 200.5 -60 196.5 0 -90")
    time.sleep(0.5)
    for _ in range(4):
        mode = slot_components(session, slot)["mode"]
        if mode == wanted:
            return seen
        use(session, sneak=True)
        seen.append(slot_components(session, slot)["mode"])
    return seen


RESERVE_PERCENT = 35  # Normal's default reservePercent (ProgressionConfig); this world stays on Normal
MAX_RESERVE = 1200  # BuilderRewards.MAX_RESERVE


def readings(session, item, slot):
    return {"stock": count(session, item), "marks": marks(session), "wand": slot_components(session, slot),
            "xp": xp_points(session), "reserve": reserve_ledger(session, item)}


def place(session, report, name, stand, block, face, expected, past, mode="line", slot=0, item=BRICKS,
          creative=False):
    """One placement case: preview frame, click, result frame, and the readings around it. The verdict covers the
    placement and its accounting: in survival every placed block is paid for, earns one Building mark and one block of
    wand work, and the click wears the wand once; in creative none of that happens."""
    set_mode(session, mode, slot)
    case = {"mode": mode, "aim": aim(session, stand, block, face)}
    before = readings(session, item, slot)
    session.frame(f"{name}-preview", 1)
    use(session)
    time.sleep(0.6)
    session.frame(f"{name}-placed", 1)
    after = readings(session, item, slot)
    case["placed"] = [is_block(session, p, item) for p in expected]
    case["past_end_empty"] = not is_block(session, past, item)
    n = sum(case["placed"])
    case["used"] = before["stock"] - after["stock"]
    case["marks_gained"] = after["marks"] - before["marks"]
    case["work_gained"] = after["wand"]["work"] - before["wand"]["work"]
    case["wear"] = after["wand"]["damage"] - before["wand"]["damage"]
    # Building's reserve can hand some of the block back mid-click ("Builder's reserve" on the action bar). It is
    # established apart from the stock count: each payout gives exactly 1 XP, the only XP a placement gives, and takes
    # 100 per block from the reserve ledger. The ledger figure is exact when no clamp at MAX_RESERVE can have applied.
    case["reserve_payouts"] = after["xp"] - before["xp"]
    exact = before["reserve"] + n * RESERVE_PERCENT <= MAX_RESERVE
    case["reserve_back_ledger"] = (before["reserve"] + n * RESERVE_PERCENT - after["reserve"]) / 100 if exact else None
    back = n - case["used"]
    if creative:
        accounted = case["used"] == 0 and case["marks_gained"] == 0 and case["work_gained"] == 0 \
            and case["wear"] == 0 and case["reserve_payouts"] == 0
    else:
        refund_ok = back == 0 if case["reserve_payouts"] == 0 else \
            0 < back <= 3 * case["reserve_payouts"] and case["reserve_back_ledger"] in (None, back)
        accounted = refund_ok and case["marks_gained"] == n and case["work_gained"] == n and case["wear"] == 1
    case["reserve_back"] = back if not creative else 0
    case["accounted"] = accounted
    case["pass"] = case["aim"]["on_target"] and all(case["placed"]) and case["past_end_empty"] and accounted
    report[name] = case
    return case


def line(start, way, n):
    return [add(start, tuple(c * i for c in way)) for i in range(n)]


def subtitles_on(session):
    """Turn on subtitles, so a frame can show the grade-up chime. The setting is saved in options.txt, so a second run
    leaves it alone. Option rows are not reported as widgets: Show Subtitles is the first row's right-hand button."""
    options = Path(session.game_dir) / "options.txt"
    if "showSubtitles:true" in options.read_text(encoding="utf-8", errors="replace"):
        return "already on"
    session.act("menu", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.8)
    session.click("menu", "Options")
    session.click("menu", "Accessibility")
    rows = next(w for w in session.widgets() if (w.get("class") or "").endswith("OptionsList"))
    session.act("menu", "mouse", "click", "--x", rows["x"] + rows["width"] / 2 + 80, "--y", rows["y"] + 13)
    time.sleep(0.5)
    session.click("menu", "Done")
    session.click("menu", "Done")
    session.act("menu", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.8)
    return "on" if "showSubtitles:true" in options.read_text(encoding="utf-8", errors="replace") else "still off"


def scroll_modes(session):
    """Crouch and scroll over the held wand (#499): four notches down, then two up."""
    seen = []
    session.act("sneak", "key", "key.sneak", "down")
    time.sleep(0.3)
    for notch in (-1, -1, -1, -1, 1, 1):
        session.act("scroll", "mouse", "scroll", "--x", "320", "--y", "180", "--scroll", str(notch))
        time.sleep(0.6)
        seen.append(slot_components(session, 0)["mode"])
    session.act("sneak", "key", "key.sneak", "up")
    return seen


def run(session, report, scroll=False):
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("222")
    # The scenes are about 280 blocks from spawn: go there first, so their chunks are loaded before /fill and /setblock.
    command(session, "tp @s 235.5 -60 205.5")
    time.sleep(5)
    command(session, "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule doWeatherCycle false",
            "time set 6000", "weather clear", "fill 195 -60 195 235 -45 225 air", "fill 236 -60 195 275 -45 225 air",
            "clear @s",
            "effect give @s minecraft:resistance infinite 4 true", "effect give @s minecraft:saturation infinite 0 true",
            f"item replace entity @s hotbar.0 with {WAND}", f"give @s {BRICKS} 192",
            # the scenes: a chosen-from block, a floating block, two floating blocks above a gap, a wall and a ledge
            "setblock 198 -60 198 minecraft:stone_bricks",
            "setblock 220 -57 210 minecraft:stone_bricks",
            "setblock 240 -55 210 minecraft:stone_bricks",
            "fill 250 -60 210 250 -56 210 minecraft:stone_bricks",
            "fill 260 -60 210 260 -56 210 minecraft:stone_bricks", "setblock 260 -56 212 minecraft:stone_bricks")
    session.act("slot", "key", "key.hotbar.1", "click")
    command(session, "gamemode survival")

    # choose: Shift-use the placed Stone Bricks.
    report["choose_aim"] = aim(session, (198.5, -60, 200.5), (198, -60, 198), "up")
    use(session, sneak=True)
    report["chosen"] = slot_components(session, 0)
    session.frame("chosen", 1)

    # modes: Shift-use in the air, four times round.
    report["shift_use_modes"] = set_mode(session, "none-such")
    if scroll:
        report["scroll_modes"] = scroll_modes(session)

    place(session, report, "line-floor-east", (200.5, -60, 210.5), (203, FLOOR, 210), "up",
          line((203, -60, 210), (1, 0, 0), 5), (208, -60, 210))
    place(session, report, "line-floor-north", (210.5, -60, 215.5), (210, FLOOR, 212), "up",
          line((210, -60, 212), (0, 0, -1), 5), (210, -60, 207))
    place(session, report, "line-unsupported", (217.5, -60, 210.5), (220, -57, 210), "west",
          line((219, -57, 210), (-1, 0, 0), 5), (214, -57, 210))
    place(session, report, "column-top", (230.5, -60, 213.5), (230, FLOOR, 210), "up",
          line((230, -60, 210), (0, 1, 0), 5), (230, -55, 210), mode="column")
    place(session, report, "column-bottom", (240.5, -60, 212.5), (240, -55, 210), "down",
          line((240, -56, 210), (0, -1, 0), 5), (240, -61, 210), mode="column")
    place(session, report, "column-side-level", (250.5, -60, 213.5), (250, -59, 210), "south",
          line((250, -59, 211), (0, 1, 0), 5), (250, -54, 211), mode="column")
    place(session, report, "column-side-down", (260.5, -55, 212.5), (260, -58, 210), "south",
          line((260, -58, 211), (0, -1, 0), 3), (260, -61, 211), mode="column")

    # grade: a wand at 495 blocks of work reaches Grade II with a Line of 5; the next Line is 9.
    report["subtitles_was"] = subtitles_on(session)
    held = slot_components(session, 0)
    command(session, f'item replace entity @s hotbar.0 with {WAND}[coppermine:wand_block={{id:"{BRICKS}"}},'
                     f'coppermine:wand_mode="line",coppermine:wand_work=495,minecraft:damage={held["damage"]}]')
    mark = log_mark(session)
    place(session, report, "grade-ii", (200.5, -60, 220.5), (203, FLOOR, 220), "up",
          line((203, -60, 220), (1, 0, 0), 5), (208, -60, 220))
    session.frame("grade-ii-chime", 0)
    report["grade_chat"] = [l for l in chat_lines(session, mark)[0] if "Grade" in l]
    place(session, report, "line-of-9", (200.5, -60, 223.5), (203, FLOOR, 223), "up",
          line((203, -60, 223), (1, 0, 0), 9), (212, -60, 223))

    # creative: blocks placed, nothing paid, no marks, no work.
    command(session, "gamemode creative")
    place(session, report, "creative", (200.5, -60, 226.5), (203, FLOOR, 226), "up",
          line((203, -60, 226), (1, 0, 0), 9), (212, -60, 226), creative=True)
    command(session, "gamemode survival")

    # anvil: the worn wand and a copper ingot.
    command(session, "setblock 205 -60 198 minecraft:anvil", "give @s minecraft:copper_ingot 4", "xp add @s 30 levels")
    before = slot_components(session, 0)
    session.act("slot", "key", "key.hotbar.9", "click")
    aim(session, (205.5, -60, 200.5), (205, -60, 198), "up")
    use(session)
    time.sleep(0.8)
    anvil = {"screen": session.screen_class().split(".")[-1], "before": before}
    screen = session.screen()
    left, top = (screen["gui_width"] - 176) // 2, (screen["gui_height"] - 166) // 2
    slots = screen.get("slots", [])

    def click_slot(index, shift=False):
        slot = next(s for s in session.screen().get("slots", []) if s["menu_index"] == index)
        if shift:
            session.act("anvil", "raw-key", "key.keyboard.left.shift", "down")
        session.act("anvil", "mouse", "click", "--x", left + slot["x"] + 8, "--y", top + slot["y"] + 8)
        if shift:
            session.act("anvil", "raw-key", "key.keyboard.left.shift", "up")
        time.sleep(0.5)

    wand_index = next(s["menu_index"] for s in slots if s["menu_index"] >= 3 and s["item"]["id"] == WAND)
    click_slot(wand_index, shift=True)
    copper_index = next(s["menu_index"] for s in session.screen().get("slots", [])
                        if s["menu_index"] >= 3 and s["item"]["id"] == "minecraft:copper_ingot")
    click_slot(copper_index, shift=True)
    session.frame("anvil-repair", 1)
    anvil["result"] = next(s["item"] for s in session.screen().get("slots", []) if s["menu_index"] == 2)
    click_slot(2, shift=True)
    session.act("close", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.8)
    repaired_slot = next(s["slot"] for s in session.state()["player"]["inventory"] if s["id"] == WAND)
    anvil["after"] = slot_components(session, repaired_slot)
    if repaired_slot != 0:
        name = f"hotbar.{repaired_slot}" if repaired_slot < 9 else f"inventory.{repaired_slot - 9}"
        command(session, f"item replace entity @s hotbar.0 from entity @s {name}", f"item replace entity @s {name} with minecraft:air")
    anvil["pass"] = (anvil["after"]["damage"] < before["damage"] and
                     all(anvil["after"][k] == before[k] for k in ("block", "mode", "work")))
    report["anvil"] = anvil

    # two wands: a second one with Oak Planks in Column mode, used, then swap back, Save and Quit, rejoin.
    command(session, f'item replace entity @s hotbar.1 with {WAND}[coppermine:wand_block={{id:"{PLANKS}"}},'
                     f'coppermine:wand_mode="column"]', f"give @s {PLANKS} 16")
    session.act("slot", "key", "key.hotbar.2", "click")
    place(session, report, "second-wand", (270.5, -60, 213.5), (270, FLOOR, 210), "up",
          line((270, -60, 210), (0, 1, 0), 5), (270, -55, 210), mode="column", slot=1, item=PLANKS)
    session.act("slot", "key", "key.hotbar.1", "click")
    wands = {"before_relog": {"first": slot_components(session, 0), "second": slot_components(session, 1)}}
    quit_to_title(session)
    join_latest(session)
    time.sleep(10)
    wands["after_relog"] = {"first": slot_components(session, 0), "second": slot_components(session, 1)}
    wands["pass"] = wands["before_relog"] == wands["after_relog"] and \
        wands["after_relog"]["first"]["block"] != wands["after_relog"]["second"]["block"]
    report["two_wands"] = wands


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--scroll", action="store_true", help="also crouch-scroll the modes (a build with #499)")
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, evidence)
    report = {}
    try:
        run(session, report, args.scroll)
    finally:
        (evidence / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
