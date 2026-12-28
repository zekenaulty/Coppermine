"""#738: open a quiet Project Table twice and compare the list before and after changing All.

Join a fresh flat disposable server, seed 738, as the only Survival player QA_Conductor.
Use English, GUI scale 2, no open menu. Pass --game-dir CLIENT --server-dir SERVER --evidence OUT.
"""
import argparse
import json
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
from station_tab import go  # noqa: E402

PLAYER = "QA_Conductor"
POS = "37 -60 128"


def prepare(cmd):
    require("738" in cmd("seed") and "1 of " in cmd("list"), "expected fresh solo seed 738")
    require("Test passed" in cmd(f"execute if entity @a[name={PLAYER},gamemode=survival]"), "Survival builder")
    require("Teleported" in cmd(f"tp {PLAYER} 37.5 -60 131.5 180 21"), "aim")
    time.sleep(0.8)
    require("Test passed" in cmd(f"execute if block {POS} air"), "use a fresh test world")
    for op in ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set noon",
               "difficulty peaceful", "weather clear", f"curios clear {PLAYER}", f"clear {PLAYER}"):
        cmd(op)
    put(cmd, POS, 'coppermine:project_table[facing=south]{BarrelDrawerFittings:'
        '[{id:"coppermine:barrel_drawer",count:1}]}')
    require("Modified block data" in cmd(f"data modify block {POS} TableDrawerGroups set value "
            '[{Slot:0,Type:{id:"minecraft:oak_log",count:1},Quantity:7}]'), "table stock")


def inventory(cmd):
    fittings = read(cmd, POS, "BarrelDrawerFittings")
    groups = read(cmd, POS, "TableDrawerGroups")
    require("coppermine:barrel_drawer" in fittings and "oak_log" in groups and "Quantity: 7" in groups, "missing stock")
    return fittings, groups


def count_rows(s):
    require(s.screen_class().endswith("StationComponentsScreen"), "Components did not open")
    controls = shown(s)
    forward, = [w for w in controls if mcbotty.label_of(w) == ">"]
    ejects = [w for w in controls if mcbotty.label_of(w) == "Eject"]
    return dict(tick=s.state()["world"]["game_time"], rows=len(ejects),
                removable=sum(bool(w["active"]) for w in ejects), next_page=forward["active"])


def visit(s, label):
    for _ in range(20):
        hit = s.state()["crosshair"]
        if hit.get("x") == 37 and hit.get("z") == 128 and hit.get("id") == "coppermine:project_table":
            break
        time.sleep(0.2)
    else:
        raise RuntimeError("not facing the staged table")
    s.act("table", "key", "key.use", "click")
    time.sleep(0.8)
    if not s.screen_class().endswith("StationComponentsScreen"):
        require(go(s, "Components"), "cannot reach Components")
    s.act("clear hover", "mouse", "move", "--x", 40, "--y", 220)
    require(named(s, "All")["active"], "open with an empty cursor and All")
    opening = count_rows(s)
    s.frame(label+"-opening", 3)
    time.sleep(6)
    idle = count_rows(s)
    require(idle["tick"] - opening["tick"] >= 100, "insufficient idle interval")
    s.frame(label+"-idle", 3)
    require(press(s, "All") and named(s, "Storage"), "filter did not advance")
    filtered = count_rows(s)
    s.frame(label+"-storage", 3)
    close(s)
    require(not s.screen_class(), "menu did not close")
    return dict(opening=opening, idle=idle, storage=filtered)


def check(s, cmd, out):
    original = inventory(cmd)
    visits = [visit(s, label) for label in ("first", "second")]
    require(inventory(cmd) == original, "table contents changed")
    for v in visits:
        require(v["storage"]["rows"] == 4 and v["storage"]["removable"] == 1
                and not v["storage"]["next_page"], "Storage control failed")
    passed = all(w["rows"] == 4 and w["removable"] == 1 and w["next_page"]
                 for v in visits for w in (v["opening"], v["idle"]))
    report = dict(visits=visits, unchanged_stock=True, passed=passed)
    (out / "report.json").write_text(json.dumps(report, indent=2)+"\n", encoding="utf-8")
    require(passed, "missing opening rows, see report.json")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("game-dir", "server-dir", "evidence"):
        parser.add_argument("--"+name, type=Path, required=True)
    args = parser.parse_args()
    for root in (args.game_dir, args.server_dir):
        require((root / ".mcbotty-disposable").is_file(), "disposable pair required")
    require(rcon.properties(args.server_dir).get("level-seed") == "738", "wrong test seed")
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
