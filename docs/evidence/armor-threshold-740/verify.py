"""Independently recompute the six #740 receipts from the pinned defaults. Python 3.10+."""
import itertools
import json
import math
from pathlib import Path
import struct

ROOT = Path(__file__).resolve().parent / "receipts"
NAMES = {"Fe": "iron", "Cu": "copper", "Au": "gold"}


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def f32(value):
    return struct.unpack("f", struct.pack("f", value))[0]


def weight(n):
    return (1 - 0.8 ** n) / (1 - 0.8)


def bonus(iron, copper):
    return min(2.0, 12 * 0.05 + 0.25 * weight(iron) + f32(0.05) * weight(copper))


def search():
    """Other three slots, up to 16 steps each. Price breaks ties. Check legality in the game."""
    pieces = [(i, c) for c in range(17) for i in range(17 - c)]
    scores = {p: bonus(*p) for p in pieces}
    prices = [sum(1 + (j + 1) // 2 for j in range(n)) for n in range(17)]
    hits = []
    lo, hi = bonus(31, 0), bonus(32, 0)
    for triple in itertools.combinations_with_replacement(pieces, 3):
        other = 12 + sum(scores[p] for p in triple)
        if math.floor(other + lo) < math.floor(other + hi):
            hits.append((sum(prices[n] for p in triple for n in p), triple))
    return min(hits, key=lambda entry: entry[0])


# Explicit order of single-step settlements and refused quotes.
BASE = [(0, "Cu"), (2, "Fe")] + [(2, "Cu")] * 2 + [(3, "Fe")] * 4 + [(3, "Cu")] * 10 + [(1, "Fe")] * 31
IRON = [(1, "Fe"), "refuse Cu 1 14 32", "refuse Fe 17 14 32"]
EXTRA = [(0, "Cu")]
TAILS = [[], IRON, EXTRA, IRON + EXTRA, [(1, "Cu"), "refuse Fe 17 14 32"], [(1, "Au"), "refuse Fe 17 14 32"]]


def verify(n, path):
    rows = iter((path / "events.rows").read_text().splitlines())

    def read(tag, size):
        fields = next(rows, "").split()
        require(len(fields) == size + 1 and fields[0] == tag, f"malformed or missing {tag}")
        return fields[1:]

    def exact(text):
        require(next(rows, "") == text, f"expected {text}")

    def close(a, b, tolerance=1e-12):
        require(abs(float(a) - b) < tolerance, f"{a} vs {b}")

    exact(f"trial {n} 740801 NORMAL 2.0 1.0 0.5 0.8 32")
    counts = [dict.fromkeys(NAMES, 0) for _ in range(4)]
    spend = dict.fromkeys(NAMES, 0)
    step = 0
    for action in BASE + ["refuse Fe 16 6 31"] + TAILS[n]:
        if isinstance(action, str):
            exact(action)
            continue
        step += 1
        slot, metal = action
        ledger = counts[slot]
        ledger[metal] += 1
        paid = ledger[metal]
        price = 1 + paid // 2
        spend[metal] += price
        # Core deposit, reforge, ordinary investment.
        status = (29 if paid < 4 else 3) if metal == "Fe" and paid <= 4 else 2
        *actual, raw = read("paid", 8)
        expected = [step, slot, metal, paid, price, status, sum(ledger.values())]
        require(actual == list(map(str, expected)), f"payment {step}")
        close(raw, bonus(ledger["Fe"], ledger["Cu"]))

    saved = json.loads((path / "saved.json").read_text())
    require((saved["unique"], saved["tickets"], saved["playerCount"], len(saved["gear"])) == (4, 0, 1, 4), "save")
    total, tough = 12, 0
    for slot, base in enumerate([220, 320, 300, 260]):
        ledger = counts[slot]
        iron, copper, gold = (ledger[k] for k in ("Fe", "Cu", "Au"))
        tier = int(iron >= 4)
        cap = base + 12 * 12 + math.floor(30 * weight(iron) + 24 * weight(copper) + 0.5)
        ench = 12 + math.floor(weight(copper) + 4 * weight(gold) + 0.5)
        *prefix, raw, hardness = read("piece", 11)
        require(list(map(int, prefix)) == [slot, 12, tier, iron, copper, gold, iron+copper+gold, cap, ench], "piece")
        close(raw, bonus(iron, copper))
        close(hardness, 0.4 * tier)
        total += bonus(iron, copper)
        tough += 0.4 * tier
        history = {"minecraft:" + NAMES[k] + "_ingot": v for k, v in ledger.items() if v}
        require(saved["gear"][slot] == dict(core=tier, maximum=cap, protection=2306, wear=1, investments=history), "saved gear")

    delay, hp, raw, applied, toughness, *extras = read("before", 10)
    require(20 <= int(delay) <= 1600 and hp == "20.0" and extras == ["0.0", "0", "0", "0", "0"], "defenses")
    close(raw, total)
    close(toughness, tough)
    armor = math.floor(total)
    require(int(applied) == armor, "floor")
    exact("incoming mob 3.0 3.0 false")
    effective = min(20, max(armor / 5, armor - 3 / (2 + tough / 4)))
    damage = 3 * (1 - effective / 25)
    pre, health = read("pre", 2)
    post, remaining, reduction, absorbed, cooldown = read("post", 5)
    after, *wear = read("after", 5)
    require((health, absorbed, cooldown, wear) == ("20.0", "0.0", "0.0", ["1"] * 4), "hit")
    for value in (pre, post):
        close(value, damage, 5e-7)
    close(reduction, 3 - damage, 5e-7)
    for value in (remaining, after):
        close(value, 20 - damage, 2e-6)
    require(float(after) - 1e-6 <= saved["health"] <= 20, "later health")
    require(next(rows, None) is None, "trailing events")
    return step, spend, float(raw), armor, float(post), float(after)


if __name__ == "__main__":
    price, match = search()
    require(match == ((0, 1), (1, 2), (4, 10)) and price == 48, "candidate")
    print("Other slots (Fe, Cu)", match, "loose ingots", price)
    for case in range(6):
        print(f"t{case}", *verify(case, ROOT / f"t{case}"))
