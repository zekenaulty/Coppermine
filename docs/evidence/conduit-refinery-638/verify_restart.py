"""Check #638 stack receipts against the live ledgers and both offline Anvil reads."""

from collections import Counter, defaultdict
import csv
import json
from pathlib import Path
import sys

from verify_plant import IRON, RAW, WASHED, check, validate_stock

LANES = (332, 330, 328, 326)
INPUT = 96000


def read(path):
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines()]


def check_disk(path, row, turn):
    disk, = read(path)
    check(disk["tick"] == row["tick"] == turn["tick"] and disk["ports"] == turn["cursors"], "saved turns")
    source, sink, *machines = disk["inventories"]
    check(Counter(source) == Counter({RAW: row["feed"]}) and sink == {IRON: row["delivered"]}, "saved tables")
    check(machines == [m["stock"] for m in row["machines"]], "saved inventories")
    check(disk["work"] == [[m["wash"], m["heat"]] for m in row["machines"]], "saved progress")


def main(root):
    before, after = (read(root / (part + ".jsonl")) for part in ("before", "after"))
    tickets = [r["command"] for r in before + after if r["phase"] == "edit" and r["command"].startswith("forceload")]
    check(len(tickets) == 10 and tickets[:5] == [s.replace("remove", "add") for s in reversed(tickets[5:])], "tickets")
    before, after = ([r for r in part if r["phase"] != "edit"] for part in (before, after))
    seed, warm, held, hold = before[-4:]
    first, reopened = after[:2]
    settled, final, saved = after[-3:]
    check([r["phase"] for r in (seed, warm, held, hold, first, reopened, settled, final, saved)] ==
          "seed warm held hold first reopened settled final saved".split(), "phase order")
    check(seed["expected"] == INPUT * 2 and warm["tick"] - seed["tick"] == 200 and
          held["tick"] - warm["tick"] == 413, "interruption")
    check(first["tick"] == reopened["tick"] == held["tick"] and first["cursors"] == hold["cursors"], "resumed turns")
    check(all(held[k] == reopened[k] for k in ("machines", "network", "feed", "delivered", "total")), "cold load")
    check_disk(root / "hold.json", held, hold)
    check_disk(root / "settled.json", settled, final)
    check(saved["tick"] == settled["tick"] and settled["delivered"] == INPUT * 2, "final sink")
    check(all("Saved the game" in r["flush"] for r in (hold, saved)), "save")
    check(all(m["heat"] or m["wash"] for m in held["machines"]), "no in-flight jobs")

    totals = Counter()
    bursts = defaultdict(Counter)
    rows = []
    for part, start, end, series in (("before", seed, held, before), ("after", reopened, settled, after)):
        moves = []
        last = start["tick"]
        for line in (root / (part + ".csv")).read_text(encoding="utf-8").splitlines():
            prefix, time, face, lane, size = line.split(",")
            time, lane, size = int(time), int(lane), int(size)
            check(prefix == "LINE638" and face in ("feed", "out") and lane in LANES and 0 < size <= 64, line)
            check(start["tick"] < time <= end["tick"] and time >= last, line)
            bursts["feed" if face == "feed" else lane][time] += size
            last = time
            moves.append((time, face, lane, size))
        offset = 0
        for r in series:
            if r["phase"] not in ("warm", "held", "reopened", "sample", "drain", "settled"):
                continue
            validate_stock(r, INPUT * 2)
            while offset < len(moves) and moves[offset][0] <= r["tick"]:
                _, face, lane, size = moves[offset]
                totals[face, lane] += size
                offset += 1
            check(sum(totals["feed", z] for z in LANES) == INPUT - r["feed"], "feed receipts")
            check(sum(totals["out", z] for z in LANES) == r["delivered"], "outlet receipts")
            for lane, m in zip(LANES, r["machines"], strict=True):
                stock = Counter(m["stock"])
                paid, sent = totals["feed", lane], totals["out", lane]
                held_units = 2 * stock[RAW] + stock[WASHED] + stock[IRON]
                check(2 * paid == sent + held_units, (lane, r["tick"]))
                rows.append([r["phase"], r["tick"], lane, paid, sent, held_units, m["wash"], m["heat"]])
        check(offset == len(moves), "unmatched moves")
    for arm in ("feed", *LANES):
        ticks = sorted(bursts[arm])
        check(ticks and max(bursts[arm].values()) <= (320 if arm == "feed" else 192), arm)
        check(all(b - a >= 5 for a, b in zip(ticks, ticks[1:])), ("cadence", arm))
    samples = [reopened] + [r for r in after if r["phase"] == "sample"]
    windows = [r for r in after if r["phase"] == "window"]
    check(len(windows) == 2 and len(samples) == 3, "two resumed windows")
    for i, w in enumerate(windows):
        a, b = samples[i:i+2]
        check(b["tick"] - a["tick"] == w["ticks"] == 400 and a["feed"] - b["feed"] == w["input_piles"] and
              b["delivered"] - a["delivered"] == w["ingots_delivered"] and
              b["total"][IRON] - a["total"][IRON] == w["ingots_produced"], "window")
    check(all(totals["feed", z] == INPUT // 4 and totals["out", z] == INPUT // 2 for z in LANES), "distribution")
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["phase", "tick", "laneZ", "rawReceived", "finishedSent", "inPlantIngotsEquivalent", "wash", "heat"])
    writer.writerows(rows)


if __name__ == "__main__":
    main(Path(sys.argv[1]))
