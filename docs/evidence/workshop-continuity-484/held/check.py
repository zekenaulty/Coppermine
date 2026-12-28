"""Audit #484 held-host cases offline. Python 3, no game or network."""
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parent
SAND = "minecraft:sand"
BELT = "coppermine:work_belt"
CASES = [(254, "held", "escape"),
         (220, "worn", "escape"), (256, "worn", "escape"), (254, "worn", "escape"),
         (220, "worn", "disconnect"), (256, "worn", "disconnect"), (254, "worn", "disconnect")]


def check(test, detail):
    if not test:
        raise ValueError(detail)


def stack(n, name="Alpha"):
    return dict(id=SAND, count=n, components={
        "minecraft:custom_name": json.dumps(name),
        "minecraft:custom_data": {"Case": 1 if name == "Alpha" else 2}})


def stock(tag, i, held, count):
    check(tag["BeltId"] == [484,i,250,1 if held else 2], "identity")
    check(tag["Pages"] == (1 if held else 5), "pages")
    check(("BeltTable" in tag) == held and tag["BeltFormat"] == 1, "host")
    if held:
        check(tag["BeltSocket"] and not tag["BeltTable"].get("Items")
              and not tag["BeltTable"].get("TableDrawerGroups"), "extra stock")
    expect = [dict(Slot=1 if held else 133, Quantity=3 if held else 7, Type=stack(1,"Beta"))]
    if count:
        expect.append(dict(Slot=0 if held else 134, Quantity=count, Type=stack(1)))
    check(sorted(tag["Stock"],key=lambda g:g["Slot"]) == sorted(expect,key=lambda g:g["Slot"]), "stock")


def verify(run, i):
    n, target, how = CASES[i-1]
    check([run[k] for k in ("index","n","target","how")] == [i,n,target,how], i)
    to_held = target == "held"
    exit_game = how == "disconnect"
    added = 0 if to_held else min(23,256-n)
    rest = 0 if to_held else 23-added
    initial = [23,n,0,0,0]
    offer = [23 if to_held else 0,n+added,rest,0,0]
    arrived = [23-added if not exit_game else 0,n+added,0,0,rest if exit_game else 0]
    final = [arrived[0],n+added,0,rest if exit_game else 0,0]
    states = {"open":initial, "locked":initial}
    if not to_held:
        states["both"] = initial
    states.update(lift=[0,n,23,0,0],offered=offer)
    if rest:
        states["retry"] = offer
        if not exit_game:
            states.update(reverse=offer,guard=offer)
    states["return"] = arrived
    if exit_game:
        check(run["offlineDrops"] == ([stack(rest)] if rest else []), "offline drop")
        if rest:
            states["collected"] = final
    states.update(reopen=final, closed=final)
    if exit_game:
        states["second-login"] = final
    check(list(states) == [r["step"] for r in run["rows"]], "coverage")
    menu = run["rows"][0]["menu"]
    previous = 0
    for r in run["rows"]:
        step = r["step"]
        check(previous <= r["ticks"][0] <= r["ticks"][1], "server time")
        previous = r["ticks"][1]
        check(r["split"] == states[step], (i,step,r["split"],states[step]))
        h,w,c,bag,drop = r["split"]
        check(sum(r["split"]) == n+23 and r["totals"] == {"Alpha":n+23,"Beta":10}, "balance")
        stock(r["held"],i,True,h)
        stock(r["worn"],i,False,w)
        check(r["worn"] == r["mirror"], "Curios mirror")
        check(r["cursor"] == c and r["componentCounts"] == [c,0], "actual cursor")
        check(r["recovery"] == (stack(c) if c else None), "cursor attachment")
        check(r["loose"] == ([dict(stack(bag),Slot=1)] if bag else []), "bag")
        check(r["ground"] == ([stack(drop)] if drop else []), "ground")
        if step in ("return","collected","closed","second-login"):
            check(r["menu"] is None and not r["active"], "closed")
        else:
            check(r["menu"] is not None, "open")
            if step != "reopen":
                check(r["menu"] == menu, "same session")
            elif not exit_game:
                check(r["menu"] != menu, "ordinary reopen")
            active = ([[10,SAND,h]] if h else []) + [[11,SAND,3],[64,BELT,1]]
            if bag:
                active.append([65,SAND,bag])
            check(r["active"] == active, (step,"visible slots",r["active"]))
    return final


def audit(root):
    total = 0
    for i in range(1,len(CASES)+1):
        run = json.loads((root / f"case-{i}.json").read_text())
        result = verify(run,i)
        total += len(run["rows"])
        print(i, run["how"], run["target"], "initial worn", run["n"], "end", result)
    print(total,"checkpoints passed")
    last = run["rows"][-1]
    stopped = json.loads((root / "stopped.json").read_text())
    for key in ("held","worn","loose","recovery"):
        check(stopped[key] == last[key], ("stopped",key))
    check(stopped["mirrors"] in (0,1), "mirror count")
    print("stopped save matched")


if __name__ == "__main__":
    audit(Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT)
