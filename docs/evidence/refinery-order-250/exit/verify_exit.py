"""Audit #250 recorded changes, inventory snapshots, stopped banks and physical receipts offline."""
from collections import Counter
import json
from pathlib import Path
from statistics import median
import sys

from cases import B, CASES, clicked, expected, visible

ROOT = Path(__file__).resolve().parent / "records"
EMPTY = "-#0"
WATCH = (1, 3, 36, 42, 75)


def need(test, detail):
    if not test:
        raise ValueError(detail)


def cells(station, bag):
    slots = {**station, **bag}
    return ["#".join(map(str, slots[str(i)])) if str(i) in slots else EMPTY for i in WATCH] + [EMPTY]


def check_live(row, station, stock):
    need((row["a"], row["b"], row["bag"]) == (station, B, stock), row)
    need(row["ticks"][0] <= row["ticks"][1] and row["cursor"] is None and row["drops"] == 0, row)


def verify(d):
    i = d["index"]
    view, move, second, delay = CASES[i]
    x = 18 + 4*i
    need([d[k] for k in ("x", "view", "move", "second", "oneWayMs")] == [x, view, move, second, delay], i)
    a0, p0 = expected(view, move, False)
    a1, p1 = expected(view, move, True)
    need([s["step"] for s in d["states"]] == ["start", "next", "reopened"], i)
    menus = [s["menu"] for s in d["states"]]
    need(len(set(menus)) == 3, (i, menus))
    for j, row in enumerate(d["states"]):
        station, bag = (a0, p0) if j == 0 else (a1, p1)
        check_live(row, station, bag)
        seen = B if j == 1 and second else station
        need(row["client"] == {**visible(view, seen), **bag}, row)
    for key in ("after", "closed", "end"):
        check_live(d[key], a1, {} if key == "end" else p1)
    need(d["receipt"] == list(p1.values()), (i, "receipt"))
    records = [row.split() for row in d["observer"]]
    times = [int(row[0]) for row in records]
    need(sorted(times) == times, (i, "time order"))

    def events(kind, menu=None):
        return [r for r in records if r[1] == kind and (menu is None or int(r[2]) == menu)]

    click, = events("click")
    need(click[2:] == [str(menus[0]), "1", "QUICK_MOVE", str(clicked(view, move)), "0", "0", EMPTY],
         (i, "proposal", click))
    use = events("use")
    sites = [x, x + int(second), x] + ([x-1] if p1 else [])
    need([r[4:] for r in use] == [[str(a), "-60", "128", "MAIN_HAND"] for a in sites], (i, use))
    opened = [e for e in events("open") if e[4] == "coppermine:advanced_refinery"]
    need([int(e[2]) for e in opened] == menus, (i, opened))
    first = menus[0]
    need(all(len(events("close", mid)) == 1 for mid in menus), (i, "missing close"))
    closes = [events("close", mid)[0] for mid in menus]
    need(d["opened"].endswith("PlantScreen"), (i, "unexpected quick-open screen"))
    slots = events("slot")
    start = cells(a0, p0)
    end = cells(a1, p1)
    change = [(slot, end[k]) for k, slot in enumerate(WATCH) if start[k] != end[k]]
    need(len(slots) == len(change) == (0 if move == "refuse" else 2), (i, slots))
    expected_states = [start.copy()]
    for step, (row, (index, value)) in enumerate(zip(slots, change), 2):
        need(row[2:] == [str(first), str(step), str(index), value, "false"], (i, row))
        changed = expected_states[-1].copy()
        changed[WATCH.index(index)] = value
        expected_states.append(changed)
    need(expected_states[-1] == end, (i, "final state"))
    draws = []
    for j, mid in enumerate(menus):
        full, = events("full", mid)
        target = [start, cells(B, p1) if second else end, end][j]
        need(full[3:] == ["1", *target, "false"], (i, "initial contents", full))
        frames = events("frame", mid)
        away, = events("away", mid)
        need(frames and int(opened[j][0]) <= int(full[0]) <= int(frames[0][0]) <= int(away[0]),
             (i, "open and draw order", opened[j], full, frames))
        need(frames[0][3:-1] == ["1", *target], (i, "first draw", frames[0], target))
        draws.append(frames)
        for row in frames + [away]:
            state = int(row[3])
            states = [target] if j else expected_states
            need(1 <= state <= len(states) and row[4:-1] == states[state-1], (i, "draw", row, states))
    need(sum(map(len, draws)) == len(events("frame")), (i, "extra draw"))
    need(len(events("away")) == len(events("full")) == 3, (i, "extra close or full"))
    elapsed = lambda row: (int(row[0]) - int(click[0])) / 1e6
    close = elapsed(closes[0])
    away = elapsed(events("away", first)[0])
    requested = elapsed(use[1])
    opened_at = elapsed(opened[1])
    need(0 <= close < requested < opened_at, (i, "request order"))
    need(0 <= away < requested, (i, "screen transition"))
    if slots:
        need(0 <= elapsed(slots[0]) <= elapsed(slots[-1]) < opened_at, (i, "reply order"))
        if delay:
            need(requested < elapsed(slots[0]), (i, "not in flight"))
        else:
            need(elapsed(slots[-1]) < min(close, away), (i, "baseline"))
    need([len(frames) for frames in draws] == [1, 1, 1], (i, "unexpected changed draw"))
    need(int(events("away", first)[0][3]) == (2 if i in (12, 32) else 1), (i, "closing callback"))
    return dict(i=i, delay=delay, view=view, move=move, second=second, close=close, away=away,
                use=requested, first=elapsed(slots[0]) if slots else None,
                last=elapsed(slots[-1]) if slots else None, opened=opened_at,
                draw=elapsed(draws[1][0]), states=[int(f[3]) for f in draws[0]],
                ending=int(events("away", first)[0][3]), next_draws=len(draws[1]), back_draws=len(draws[2]))


def check_pixels(d, images):
    from hashlib import sha256
    from PIL import Image

    # Classify only the cells visible on each tab. A tooltip can obscure an otherwise empty cell.
    labels = {
        "e5e9199c5371": "-", "22fc485022ff": "-",
        "b75c9379dad0": "mesh", "a32de5f5d12e": "mesh",
        "011f5dbbbf1c": "mesh", "62da3c9ece88": "mesh", "a1f60a413493": "mesh",
        "83219a0263c1": "iron_mesh", "d3206adace64": "gold",
        "897715981281": "ore", "7957bc36d72e": "ore",
        "ac937b11e533": "ore", "f68adabcf6b8": "ore", "515be5b5fa08": "ore",
        "ac605dcf32d8": "sticks", "be16514d9356": "sticks",
        "e98667c3b2f3": "tooltip", "e4f0ecde3c92": "tooltip",
    }
    i = d["index"]
    p = d["pixels"]
    need(p[0][0] < 0 < p[-1][0] and len(p) < d["reads"], (i, "sampling coverage"))
    # These offsets are outside the active tab. RGB PNGs omit the native fourth byte.
    backgrounds = {"3120c1158546": "45a72e30735ee4f8", "a11a9a3970e7": "7515662e743c20be",
                   "b8219179e6f1": "00b309da1a399e36", "c3bceaa5abbf": "921b683db9d888fe",
                   "dbde7ffbe82e": "8ed68b78a0cd651d"}
    for k in {k for _, _, *keys in p for k in keys}:
        with Image.open(images / f"{k}.png") as image:
            need(image.size == (42, 42) and image.mode == "RGB", k)
            digest = sha256(image.convert("RGBA").tobytes("raw", "BGRA")).hexdigest()
            if k in backgrounds:
                need(sha256(image.tobytes()).hexdigest()[:16] == backgrounds[k], k)
            else:
                need(digest[:12] == k, ("crop", k))
    # The two menu intervals are separated by the Escape-to-use world view.
    gap, = [n for n in range(1, len(p)) if p[n][0] - p[n-1][1] > 70]
    need(p[gap-1][0] > 0, (i, "pre-exit samples"))
    mesh = d["view"] == "Refine"
    item = "mesh" if mesh else "ore"
    initial = {"in": ["-", item, "-"], "out": [item, "-", "-"],
               "refuse": ["-", "sticks", "-"]}[d["move"]]
    hand = {"in": ["-", "-"], "out": ["-", item], "refuse": ["sticks", "-"]}[d["move"]]
    covered = 0
    smelt = False
    for j, (a, b, *crop) in enumerate(p):
        need(a <= b, "crop order")
        one, three, source, dest, tray = [labels.get(k, "other") for k in crop]
        if j < gap:
            chosen = [one if mesh else tray, source, dest]
            if "tooltip" in chosen or (mesh and three == "tooltip"):
                covered += 1
            need(all(v in (want, "tooltip") for v, want in zip(chosen, initial)), (i, j, chosen))
            if mesh:
                need(three in ("-", "tooltip"), (i, j, three))
        else:
            need([source, dest] == hand, (i, j, "bag", source, dest))
            if not mesh and tray == "gold":
                smelt = True
            if smelt:
                need(tray == "gold", (i, j, "tray", tray))
            else:
                need([one, three] == ["-", "iron_mesh"], (i, j, "other refinery", crop))
    need(smelt == (not mesh), (i, "did not reach expected tab"))
    return len(p), gap, covered


def report(rows):
    for group, sample in [("primary", rows[:24]), ("extra with screen reads", rows[24:])]:
        for delay in (0, 100):
            trials = [a for a in sample if a["delay"] == delay]
            moved = [a for a in trials if a["first"] is not None]
            waiting = [a for a in moved if max(a["close"], a["away"], a["use"]) < a["first"]]
            after = [a for a in moved if a["last"] > a["opened"]]
            print(group, delay, "ms each way,", len(trials), "cases,", len(moved), "accepted,",
                  len(waiting), "closed and requested before response,", len(after), "after open")
            print("median ms from outbound click",
                  {k: round(median(a[k] for a in moved), 2)
                   for k in ("close", "use", "first", "last", "opened", "draw")})
            print("old menu at close", dict(Counter(a["ending"] for a in moved)),
                  "draw sequences", dict(Counter(tuple(a["states"]) for a in moved)))
    print("intermediate at closing", [r["i"] for r in rows if r["ending"] == 2])
    print("intermediate drawn", [r["i"] for r in rows if 2 in r["states"]])


def audit(root):
    stopped = json.loads((root / "stopped.json").read_text())
    need(stopped["bag"] == {} and stopped["cursor"] is None, "player save")
    need(len(stopped["sites"]) == len(CASES), "saved site count")
    rows = []
    samples = []
    for i, saved in enumerate(stopped["sites"]):
        d = json.loads((root / f"trial-{i:02}.json").read_text())
        need(i == d["index"], i)
        rows.append(verify(d))
        if i >= 24:
            samples.append(check_pixels(d, root / "pixels"))
        need(saved == dict(x=d["x"], a=d["end"]["a"], b=B, receipt=d["receipt"]), ("save", i))
    print("sampled, before exit, with tooltip", [sum(v) for v in zip(*samples)])
    report(rows)
    print("matched", len(rows), "stopped station pairs and receipt chests")
    return rows


if __name__ == "__main__":
    audit(Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT)
