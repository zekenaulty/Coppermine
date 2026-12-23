"""#426: a finished kit repaints the container it upgrades at once, and the look survives a reload.

python scenarios/storage_kit_repaint.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in a Creative world with commands. Four containers stand in a row at z 6, from x 0 to 6. The camera faces
south, so A is on the right of the frame and D on the left:
  A  Copper barrel, upgraded with a bronze Iron kit        expect bronze hoops, 54 slots, contents kept
  B  Copper chest, upgraded with a bronze Iron kit         expect bronze trim, 54 slots, contents kept
  C  Iron barrel, upgraded with a plain Gold kit           expect Gold's own look, 81 slots
  D  bronze Iron barrel placed from its item               the direct-craft look, to compare with A
Frames: row-before, row-after (two ticks after the last kit), row-reloaded (after Save and Quit and rejoining),
and open-<a|b|c>-reloaded with each upgraded container's screen. A JSON report holds the contents and titles.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import storage_slots  # noqa: E402
import ui  # noqa: E402
from storage_slots import close, stored  # noqa: E402

Y, Z = -60, 6
ROW = {"a": 0, "b": 2, "c": 4, "d": 6}
BRONZE_KIT = 'coppermine:iron_storage_upgrade[coppermine:storage_finish="bronze"]'


def at(key):
    storage_slots.POS = (ROW[key], Y, Z)  # stored() reads the block at POS


def face(session, key, pitch=40):
    session.act("aim", "command", f"tp @s {ROW[key] + 0.5} {Y} {Z - 1.5} 0 {pitch}")
    time.sleep(0.4)


def hold(session, item):
    session.act("hold", "command", f"item replace entity @s hotbar.0 with {item}")
    session.act("hold", "key", "key.hotbar.1", "click")
    time.sleep(0.3)


def use(session):
    session.act("use", "key", "key.use", "click")
    time.sleep(0.8)


def row_frame(session, name):
    session.act("frame", "command", f"tp @s 3.5 {Y + 1} 2.5 0 22")
    session.act("frame", "raw-key", "key.keyboard.f1", "click")  # no chat or hand in the shot
    session.frame(name, 3)
    session.act("frame", "raw-key", "key.keyboard.f1", "click")


def rejoin(session):
    """Save and Quit to Title, then open the first world in the list again."""
    session.act("reload", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1)
    session.click("reload", "Save and Quit")
    for _ in range(60):
        time.sleep(1)
        if (session.screen_class() or "").endswith("TitleScreen"):
            break
    session.click("reload", "Singleplayer")
    time.sleep(2)
    screen = session.screen()
    session.act("reload", "mouse", "click", "--x", str(screen.get("gui_width", 640) // 2), "--y", "68")
    time.sleep(0.8)
    session.click("reload", "Play Selected World")
    for _ in range(90):
        time.sleep(2)
        if session.status().get("in_world") and not session.screen_class():
            return
    raise SystemExit("did not get back into the world")


def run(session):
    for command in ("gamemode creative", "gamerule sendCommandFeedback false", "time set 6000", "clear @s",
                    f"fill -2 {Y} 4 8 {Y + 3} 8 minecraft:air", f"fill -2 {Y - 1} 1 8 {Y - 1} 8 minecraft:smooth_stone"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    report = {}
    setups = {"a": ("coppermine:copper_barrel[facing=up]", 44), "b": ("coppermine:copper_chest[facing=north]", 44),
              "c": ("coppermine:iron_barrel[facing=up]", 53)}
    for key, (block, last) in setups.items():
        x = ROW[key]
        session.act("place", "command", f"setblock {x} {Y} {Z} {block}")
        for slot, item_id in ((0, "minecraft:cobblestone"), (last, "minecraft:diamond")):
            session.act("place", "command", f'data modify block {x} {Y} {Z} Items append value {{Slot:{slot}b,id:"{item_id}",count:7}}')
    hold(session, 'coppermine:iron_barrel[coppermine:storage_finish="bronze"]')
    session.act("aim", "command", f"tp @s {ROW['d'] + 0.5} {Y} {Z - 1.2} 0 50")  # onto the floor, looking down: lid up
    time.sleep(0.4)
    use(session)
    row_frame(session, "row-before")

    for key, kit in (("a", BRONZE_KIT), ("b", BRONZE_KIT), ("c", "coppermine:gold_storage_upgrade")):
        at(key)
        report[f"{key}_before"] = stored(session)
        hold(session, kit)
        face(session, key)
        use(session)
    row_frame(session, "row-after")
    session.act("clear", "command", "clear @s")

    rejoin(session)
    row_frame(session, "row-reloaded")
    for key in ("a", "b", "c"):
        at(key)
        report[f"{key}_after"] = stored(session)
        face(session, key)
        use(session)
        screen = session.screen()
        report[f"{key}_screen"] = {"title": screen.get("title"), "rows": max(0, screen.get("slots_total", 0) - 36) // 9}
        session.frame(f"open-{key}-reloaded", 3)
        close(session)
    session.act("done", "release-all")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    result = run(ui.Session(args.game_dir, args.evidence))
    (Path(args.evidence) / "report.json").write_text(json.dumps(result, indent=1), encoding="utf-8")
    print(json.dumps(result, indent=1))
    print("scenario complete")
