"""#270. A gift, a real rinse, JEI's transfer to the 2×2 grid, Equipment and a save/rejoin.

python tools/mcbotty/scenarios/foldstone_fitting.py --game-dir runs/qa-client-NAME --evidence DIR
Start at the title screen in a fresh disposable client with both bridge patches and a 1280x720 window at
scale 2. Fixtures supply a gift, plain belts, two tables, a mesh and cobblestone. The earned fitting must
come from the stream. The test never grants or revokes a quest, recipe or advancement.
"""
import argparse
import json
import sys
import time
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import equipment_change as equipment  # noqa: E402
import jei  # noqa: E402
import server_profile_jei as bag  # noqa: E402
from belt_reach import command, shift_use, use  # noqa: E402
from project_find_memory import close  # noqa: E402
from quest_glance_cards import open_card  # noqa: E402
from quest_live import SoloSession  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

GRAIN = "coppermine:foldstone_grain"
FITTING = "coppermine:foldstone_fitting"
BELT = "coppermine:work_belt"
TABLE = "coppermine:project_table"
MESH = "coppermine:fiber_mesh"
COPPER = "create:copper_nugget"
IRON = "minecraft:iron_nugget"
STONE = "minecraft:andesite"
COBBLE = "minecraft:cobblestone"
STREAM = "tp @s 1.5 -60 -1.35 0 42.5"


def check(session, rows, step, ok, **data):
    rows[step] = dict(data, passed=bool(ok))
    (session.bridge.evidence / "report.json").write_text(json.dumps(rows, indent=2) + "\n", encoding="utf-8")
    print(step, "PASS" if ok else "FAIL", data, flush=True)
    if not ok:
        session.frame(step + "-failed")
        raise SystemExit(f"{step} failed")


def stock(session):
    player = session.state()["player"]
    items = Counter()
    for item in [*player["inventory"], player["offhand"]]:
        if not item["empty"]:
            items[item["id"]] += item["count"]
    return items


def facts(session, rows, step, found, workshop):
    # Test both signs explicitly. Silence from a malformed selector is never evidence for an absent fact.
    expect = {"quarry/foldstone_grain": found, "toolmaking/belt_socket": True, "toolmaking/belt_workshop": workshop}
    if found:
        expect["recipes/misc/foldstone_fitting"] = True
    selector = ",".join("coppermine:" + k + "=" + str(v).lower() for k, v in expect.items())
    mark = session.chat_mark()
    command(session, f'execute if entity @s[advancements={{{selector}}}] run tellraw @s "Checked {step}"')
    session.act(step, "settle", 6)
    check(session, rows, step, f"Checked {step}" in session.chat_since(mark), expected=expect)


def select(session, key):
    session.act("select", "key", f"key.hotbar.{key}", "click")
    session.act("select", "settle", 4)


def gifted(session, rows):
    command(session, "gamerule sendCommandFeedback false", "difficulty peaceful", "gamerule doMobSpawning false",
            "gamerule doDaylightCycle false", "time set 6000", "weather clear", "gamemode survival",
            "clear @s", "curios clear @s", "tp @s 0.5 -60 4.5 0 29.2", f"setblock 0 -60 6 {TABLE}",
            f"item replace entity @s weapon.offhand with {BELT}", f"item replace entity @s hotbar.0 with {TABLE}",
            f"item replace entity @s hotbar.1 with {FITTING} 2")
    start = stock(session)
    mark = session.chat_mark()
    select(session, 1)
    shift_use(session)
    said = session.chat_since(mark)
    check(session, rows, "no-socket", start[TABLE] == 1 and stock(session) == start and
          any("Foldstone Fitting first" in line for line in said), chat=said, items=start)
    select(session, 2)
    shift_use(session)
    paid = stock(session)
    shift_use(session)
    said = session.chat_since(mark)
    check(session, rows, "gift", paid == start - Counter({FITTING: 1}) == stock(session)
          and any("already has a permanent workshop socket" in line for line in said), chat=said, items=paid)
    session.frame("01-gift", 3)
    facts(session, rows, "gift-facts", False, False)


def discover(session, rows):
    # A shallow channel cut in Superflat grass. Aim one block downstream of the only source.
    command(session, "clear @s", "fill 0 -61 0 5 -61 0 air", "setblock 0 -61 0 water", STREAM,
            f"item replace entity @s hotbar.0 with {MESH}", f"item replace entity @s weapon.offhand with {COBBLE} 12")
    select(session, 1)
    session.frame("02-stream", 30)
    mark = session.chat_mark()
    use(session)
    session.frame("03-find", 4)
    said, held = session.chat_since(mark), stock(session)
    check(session, rows, "find", held[GRAIN] == 1 and held[COBBLE] == 8 and held[MESH] == 1 and held[COPPER] >= 4
          and held[STONE] >= 1 and held[IRON] >= 1 and sum("Two threads a finger" in s for s in said) == 1
          and sum("Ada sent you four copper" in s for s in said) == 1, chat=said, items=held)
    facts(session, rows, "find-facts", True, False)
    open_card(session, "5B252C593E313DDC")
    session.frame("04-quest", 8)
    try:
        close(session)
    except SystemExit:
        # Closing the quest map can outlast the bridge. Confirm arrival without sending a second Escape.
        last = json.loads((session.bridge.evidence / "actions.jsonl").read_text().splitlines()[-1])
        if last["cmd"] != "raw-key" or last.get("reply", {}).get("error") != "minecraft_thread_timeout":
            raise
        session.wait_for("quest closed", lambda v: v.get("in_world") and not v["screen"].get("present"), timeout=45)


def look(session, item, key, frame):
    index = next(s["menu_index"] for s in session.screen()["slots"]
                 if s["menu_index"] >= 9 and s["item"].get("id") == item)
    x, y = bag.point(session, index)
    session.act(frame, "mouse", "move", "--x", x, "--y", y)
    session.frame(frame, 5)
    session.act(frame, "raw-key", f"key.keyboard.{key}", "click")
    session.wait_for(frame, lambda _: bool((jei.report(session) or {}).get("recipes")), timeout=45)
    session.act(frame, "mouse", "move", "--x", 4, "--y", 4)


def craft(session, rows):
    before = stock(session)
    bag.open_inventory(session, "craft")
    look(session, GRAIN, "u", "05-grain")
    transfer(session, rows, before)


def transfer(session, rows, before):
    session.wait_for("JEI +", lambda _: jei.find(session, "transfer", recipe=FITTING)["state"] == "enabled", timeout=45)
    jei.press(session, "fit-recipe", "transfer", recipe=FITTING, hover="06-recipe")
    session.wait_for("crafted", lambda _: any(s["menu_index"] == 0 and s["item"].get("id") == FITTING
                                              for s in session.screen().get("slots", ())), timeout=45)
    session.frame("07-craft", 8)
    grid = [s["item"] for s in session.screen()["slots"] if s["menu_index"] <= 4]
    check(session, rows, "personal-grid", grid[0].get("id") == FITTING and grid[0]["count"] == 1 and
          sorted((s["id"], s["count"]) for s in grid[1:] if not s["empty"]) == sorted([(GRAIN, 1), (STONE, 1), (IRON, 1)]),
          grid=grid)
    bag.shift_click(session, "craft", 0)
    after = stock(session)
    check(session, rows, "craft", after == before - Counter([GRAIN, STONE, IRON]) + Counter([FITTING]), items=after)
    look(session, FITTING, "r", "08-fitting")
    # Recipe order includes Create's automatic shapeless page. Shift + Page Down changes categories.
    for _ in range(5):
        categories = jei.categories(session)
        if "jei:information" in categories or jei.find(session, "next_category")["state"] != "enabled":
            break
        session.act("notes", "raw-key", "key.keyboard.left.shift", "down")
        try:
            session.act("notes", "raw-key", "key.keyboard.page.down", "click")
        finally:
            session.act("notes", "raw-key", "key.keyboard.left.shift", "up")
        time.sleep(1)
    session.frame("09-notes")
    check(session, rows, "notes", "jei:information" in categories, categories=sorted(categories))
    close(session)


def install(session, rows):
    expected = stock(session) + Counter([BELT, TABLE])
    command(session, f"give @s {BELT}", f"give @s {TABLE}")
    session.wait_for("belt and spare table delivered", lambda _: stock(session) == expected, timeout=45)
    equipment.open_bench(session)
    origin = equipment.origin(session)
    for item, step in ((FITTING, "10-socket"), (TABLE, "11-donor")):
        expected = fit_part(session, rows, origin, item, step, expected)
    close(session)
    facts(session, rows, "paid-facts", True, True)


def fit_part(session, rows, origin, item, step, before):
    equipment.load(session, origin, BELT, item)
    session.frame(step + "-preview", 7)
    preview = equipment.bench(session)
    check(session, rows, step + "-preview", preview == {0: "1 " + BELT, 1: "1 " + item, 2: "1 " + BELT}, bench=preview)
    equipment.take(session, origin)
    return paid_belt(session, rows, item, step, before)


def paid_belt(session, rows, item, step, before):
    expected = before - Counter([item])
    session.wait_for(step, lambda _: stock(session) == expected, timeout=45)
    paid, bench = stock(session), equipment.bench(session)
    check(session, rows, step + "-taken", paid == expected and not any(bench.values()), items=paid, bench=bench)
    return paid


def reload_and_replace(session, rows):
    before = stock(session)
    rejoin(session)
    session.act("back", "settle", 20)
    after = stock(session)
    belt = equipment.say(session, "belt", 'data get entity @s Inventory[{id:"coppermine:work_belt"}].components')
    check(session, rows, "rejoined", after == before and "BeltSocket: 1b" in str(belt) and "BeltTable:" in str(belt),
          items=after, components=belt)
    facts(session, rows, "saved-facts", True, True)
    bag.open_inventory(session, "belt")
    index = next(s["menu_index"] for s in session.screen()["slots"] if s["item"].get("id") == BELT)
    x, y = bag.point(session, index)
    session.act("belt", "mouse", "move", "--x", x, "--y", y)
    session.frame("12-rejoined", 5)
    close(session)
    command(session, STREAM)
    select(session, 1)
    mark = session.chat_mark()
    use(session)
    ordinary = stock(session)
    check(session, rows, "ordinary", ordinary[COBBLE] == 4 and not ordinary[GRAIN] and
          ordinary[IRON] > after[IRON] and ordinary[STONE] > after[STONE], items=ordinary)
    session.act("cooldown", "settle", 45)
    shift_use(session)
    fresh, said = stock(session), session.chat_since(mark)
    session.frame("13-replace", 4)
    check(session, rows, "replacement", fresh[COBBLE] == 0 and fresh[GRAIN] == 1 and fresh[MESH] == 1 and
          fresh[IRON] > ordinary[IRON] and fresh[STONE] > ordinary[STONE] and fresh[BELT] == 1 and
          not any("Two threads a finger" in line or "Ada sent you four copper" in line for line in said), items=fresh, chat=said)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = SoloSession(args.game_dir, args.evidence)
    # The bridge can be listening for several minutes while a cold cloud client bakes models.
    session.wait_for("title", lambda s: (s.get("screen", {}).get("class") or "").endswith("TitleScreen"), timeout=1200)
    session.create_world("270")
    rows = {}
    for step in (gifted, discover, craft, install, reload_and_replace):
        step(session, rows)


if __name__ == "__main__":
    main()
