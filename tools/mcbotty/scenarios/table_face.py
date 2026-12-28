"""#737: after JEI, does the next Project Table role edit still target the selected face?

Use a fresh flat disposable server, seed 737, one Survival player named QA_Conductor, English and GUI scale 2.
Join, then run python table_face.py --game-dir CLIENT --server-dir SERVER --evidence OUT.
Stages two tables and a five-page belt. Reads visible controls and the actual saved roles on the live blocks.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_reach import named, press, shown  # noqa: E402
from industrial_line import put, read, require  # noqa: E402
from project_find_memory import close  # noqa: E402
from station_tab import go, task  # noqa: E402

PLAYER = "QA_Conductor"
FACES = ["Top ↑", "Left W", "Right E", "Back N", "Bottom ↓", "Front S"]
STOCK = '"neoforge:attachments"."curios:inventory".Curios[].StacksHandler.Stacks.Items[].components."minecraft:custom_data".Stock'
TABLES = ["37 -60 128", "40 -60 128"]


def aim(cmd, x):
    require("Teleported" in cmd(f"tp {PLAYER} {x}.5 -60 131.5 180 21"), "aim")
    time.sleep(0.8)


def prepare(cmd):
    require("737" in cmd("seed") and "1 of " in cmd("list"), "expected fresh solo seed 737")
    require("Test passed" in cmd(f"execute if entity @a[name={PLAYER},gamemode=survival]"), "Survival builder")
    aim(cmd, 37)
    for pos in TABLES:
        require("Test passed" in cmd(f"execute if block {pos} air"), "use a fresh test world")
    for op in ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set noon",
               "difficulty peaceful", "weather clear", f"curios clear {PLAYER}", f"clear {PLAYER}"):
        cmd(op)
    for pos in TABLES:
        put(cmd, pos, 'coppermine:project_table[facing=south]{BarrelDrawerFittings:'
            '[{id:"coppermine:packed_barrel_drawer",count:1}]}')
        require("Modified block data" in cmd(f"data modify block {pos} TableDrawerGroups set value "
                '[{Slot:0,Type:{id:"minecraft:oak_log",count:1},Quantity:7}]'), "table stock")
    belt = ('coppermine:work_belt[minecraft:custom_data={BeltFormat:1,BeltId:[I;737,40,128,1],'
            'Pages:5,Depth:16126384,Stock:[{Slot:134,Type:{id:"create:brass_sheet",count:1},Quantity:15}]}]')
    require("Replaced slot" in cmd(f"curios replace belt 0 {PLAYER} with {belt}"), "wear belt")


def inventory(cmd):
    stock = cmd(f"data get entity {PLAYER} {STOCK}")
    require("create:brass_sheet" in stock and "Quantity: 15" in stock, "missing fifth-page brass")
    tables = [read(cmd, pos, "TableDrawerGroups") for pos in TABLES]
    require(all("oak_log" in row and "Quantity: 7" in row for row in tables), "missing table stock")
    require("Test passed" in cmd("execute positioned 37 -60 128 unless entity @e[type=item,distance=..12]"),
            "loose items near the tables")
    return stock, tables


def policy(cmd, pos):
    data = read(cmd, pos)
    match = re.search(r'TableItemSides: \{([^{}]*)\}', data)
    if not match:
        require("TableItemSides" not in data, "unrecognized policy")
        return {}
    return dict(re.findall(r'(\w+): "(\w+)"', match[1]))


def selected(s):
    disabled = [mcbotty.label_of(w) for w in shown(s) if not w.get("active")]
    face, = [f for f in FACES if f in disabled]
    role, = [r for r in ("Store", "Input", "Output", "Off") if r in disabled]
    return [face, role]


def select(s, face):
    if selected(s)[0] != face:
        require(press(s, face), face)
    require(selected(s)[0] == face, "selection failed")


def open_sides(s, cmd, x):
    close(s)
    aim(cmd, x)
    target = s.state()["crosshair"]
    require(target.get("x") == x and target.get("id") == "coppermine:project_table", "wrong target")
    s.act("table", "key", "key.use", "click")
    time.sleep(0.8)
    require(task(s) == "Item sides" or go(s, "Item sides"), "cannot reach sides")
    return selected(s)


def check(s, cmd, out):
    first, second = TABLES
    original = inventory(cmd)
    require(open_sides(s, cmd, 37) == ["Front S", "Store"], "unexpected initial face")
    require(press(s, "Belt", 30), "lower Belt")
    for _ in range(4):
        require(press(s, "›", 12), "page forward")
    select(s, "Top ↑")
    require(press(s, "Input"), "input")
    require(policy(cmd, first) == {"top": "input"}, "wrong setup")
    visits = []
    for i, face in enumerate(FACES):
        select(s, face)
        before = selected(s)
        belt = named(s, "Belt", 30)
        # Last slot on the last page, relative to the lower Belt tab.
        s.act("brass", "mouse", "move", "--x", belt["x"]+96, "--y", belt["y"]+57)
        if not i:
            s.frame("before", 4)
        s.act("recipe", "raw-key", "key.keyboard.r", "click")
        time.sleep(0.6)
        require(s.screen_class().endswith("RecipesGui"), "no recipe")
        if not i:
            s.frame("recipe", 3)
        s.act("return", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)
        require(task(s) == "Item sides" and not named(s, "›", 12)["active"]
                and named(s, "‹", 12)["active"], "lost last page or task")
        after = selected(s)
        require(policy(cmd, first) == {"top": "input"}, "recipe changed policy")
        visits.append(dict(before=before, after=after))
        if not i:
            s.frame("return", 4)
            require(press(s, "Output"), "output")
            written = policy(cmd, first)
            s.frame("written", 4)
            # Restore the setup even on an affected build. Log the misdirected write.
            require(press(s, "Store"), "undo output")
            select(s, "Top ↑")
            if selected(s)[1] == "Store":
                require(press(s, "Input"), "restore input")

    select(s, "Top ↑")
    require(press(s, "Reserves"), "open another menu")
    require(not s.screen_class().endswith("ProjectTableScreen"), "menu did not change")
    require(press(s, "Station") and task(s) == "Item sides", "return to task")
    changed = selected(s)
    select(s, "Top ↑")
    other = open_sides(s, cmd, 40)
    select(s, "Back N")
    reopened = open_sides(s, cmd, 37)
    close(s)
    require(policy(cmd, first) == {"top": "input"} and not policy(cmd, second), "unexpected policy")
    require(inventory(cmd) == original, "changed stock")
    passed = (all(v["before"] == v["after"] for v in visits) and written == {"top": "crafted_output"}
              and changed == other == reopened == ["Front S", "Store"])
    report = dict(visits=visits, output=written, changed_menu=changed, other_table=other, reopened=reopened,
                  unchanged_stock=True, passed=passed)
    (out / "report.json").write_text(json.dumps(report, indent=2, ensure_ascii=False)+"\n", encoding="utf-8")
    require(passed, "face continuity failed, see report.json")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("game-dir", "server-dir", "evidence"):
        parser.add_argument("--"+name, type=Path, required=True)
    args = parser.parse_args()
    for root in (args.game_dir, args.server_dir):
        require((root / ".mcbotty-disposable").is_file(), "disposable pair required")
    require(rcon.properties(args.server_dir).get("level-seed") == "737", "wrong test seed")
    args.evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, args.evidence, PLAYER)
    require(not session.screen_class() and session.status().get("in_world"), "join with no menu open")
    conn = rcon.Rcon.for_server(args.server_dir)
    try:
        def cmd(text):
            return conn.command("execute in minecraft:overworld run " + text).strip()
        prepare(cmd)
        check(session, cmd, args.evidence)
    finally:
        conn.close()


if __name__ == "__main__":
    main()
