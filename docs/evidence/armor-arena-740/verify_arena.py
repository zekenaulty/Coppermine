"""Reconcile the sanitized #740 arena records offline. Requires Python 3.10+."""
from collections import Counter
import json
import math
from pathlib import Path
import sys

ORDER = "p10 p32 p0 p4 r4 r0 r32 r10 s10 s32 s0 s4".split()
BASE = (220, 320, 300, 260)
METAL = {0: 0, 4: 71, 10: 530, 32: 835}
COST = {0: 0, 4: 8, 10: 17, 32: 60}
COMMON = {"minecraft:iron_ingot": 4, "minecraft:diamond": 3,
          "coppermine:steel_ingot": 2, "minecraft:netherite_ingot": 1}
COPPER = {"minecraft:copper_ingot": 4}
ROUTE = {0: {}, 4: COPPER, 10: COMMON, 32: {
    **COMMON, **COPPER, "coppermine:tin_ingot": 4, "create:andesite_alloy": 4,
    "coppermine:rose_gold_ingot": 4, "create:brass_ingot": 4, "create:zinc_ingot": 2}}
POOL = {"minecraft:zombie": (1, 20), "minecraft:spider": (2, 16),
        "minecraft:skeleton": (3, 20), "minecraft:husk": (5, 20)}


def check(ok, why):
    if not ok:
        raise ValueError(why)


def near(x, y):
    check(math.isclose(x, y, abs_tol=0.00002), f"{x} vs {y}")


def fields(parts):
    data = dict(piece.split("=", 1) for piece in parts)
    check(len(data) == len(parts), "duplicate key")
    return data


def gear(text, units):
    pieces = [tuple(map(int, s.split("/"))) for s in text.split(",")]
    check(len(pieces) == 4, "missing armor")
    for base, piece in zip(BASE, pieces):
        damage, cap, rem, rank, protection, travel, tier, steps, fits, ench, worn = piece
        check(rank == min(12, math.isqrt(protection + travel) // 4), "rank")
        check(steps == units and tier == (3 if units >= 10 else 0), "route")
        check(cap == base + METAL[units] + rank * 12 and 0 <= damage < cap - 1, "life")
        check(rem == fits == ench == worn == 0, "extra defenses")
        check(piece[:1] + piece[2:] == pieces[0][:1] + pieces[0][2:], "set mismatch")
    return pieces


def fixture(rows, units):
    for i, (_, kind, f) in enumerate(rows[:4]):
        check(kind == "piece" and int(f["slot"]) == i and int(f["units"]) == units, "piece")
        check(int(f["cost"]) == COST[units], "cost")
        core = "netherite" if units >= 10 else "copper"
        check(f["core"] == f"minecraft:{core}_ingot", "core")
        parts = f["route"].removeprefix("{").removesuffix("}")
        invested = {k: int(v) for k, v in fields(parts.split(",") if parts else []).items()}
        check(invested == ROUTE[units], "materials")
        near(float(f["armorBonus"]), {0: 0, 4: .1476, 10: 2, 32: 2}[units])
        near(float(f["toughnessBonus"]), 2 if units >= 10 else 0)
        check(int(f["max"]) == BASE[i] + METAL[units] + (144 if units >= 10 else 0), "capacity")
    _, kind, f = rows[4]
    check(kind == "stage" and int(f["units"]) == units and int(f["starter"]) == 1, "stage")
    entered, kind, start = rows[5]
    check(kind == "entered" and start["normal"] == start["claim"] == "true", "entry")
    check(f["gear"] == start["gear"], "pre-entry training")
    check(float(start["hp"]) == 20 and float(start["sat"]) == 5 and int(start["food"]) == 20, "vitals")
    check(int(start["defense"]) == int(start["wear"]) == 0, "prior defense or wear")
    pieces = gear(start["gear"], units)
    check(pieces[0][0] == pieces[0][5] == 0 and pieces[0][4] == (2304 if units >= 10 else 0), "training")
    near(float(start["armor"]), {0: 12, 4: 12.5904, 10: 20, 32: 20}[units])
    near(float(start["toughness"]), 8 if units >= 10 else 0)
    return entered, pieces


def read(path):
    rows = []
    for n, line in enumerate(path.read_text().splitlines(), 1):
        seq, tick, kind, *parts = line.split()
        check(int(seq) == n and int(tick) >= (rows[-1][0] if rows else 0), "order")
        rows.append((int(tick), kind, fields(parts)))
    check(12 < len(rows) < 5000 and rows[-1][1] == "return", "incomplete observation")
    return rows


def inputs(path, outcome):
    attacks = []
    walking = False
    kind = None
    for line in path.read_text().splitlines():
        check(kind != "end", "input after exit")
        tick, kind, *parts = line.split()
        if kind == "walk":
            walking = not walking
            check(parts == [str(int(walking))], "walk")
        elif kind in ("attack", "pursue"):
            check(parts[0] in POOL and math.isfinite(float(parts[1])), "target")
            if kind == "attack":
                check(not attacks or int(tick) - attacks[-1] >= 13, "attack interval")
                attacks.append(int(tick))
        else:
            check(kind == "end" and parts == [outcome], "exit")
    check(kind == "end" and attacks, "control")
    return len(attacks)


def disk(path, finish, units):
    saved = json.loads(path.read_text())
    check(saved["tickets"] == 0 and saved["playerCount"] == 1 and saved["unique"] == 4, "save")
    check(saved["sword"] == int(finish["wear"]) and saved["health"] == float(finish["hp"]), "saved actor")
    want = [dict(damage=p[0], max=p[1], protection=p[4], travel=p[5],
                 core=p[6], investments=ROUTE[units]) for p in gear(finish["gear"], units)]
    check(saved["gear"] == want, "saved gear")


def trial(folder):
    units = int(folder.name[1:])
    rows = read(folder / "events.rows")
    entered, pieces = fixture(rows, units)
    marks = hits = clears = strikes = 0
    wave = -1
    death_tick = lethal_tick = None
    hp = 20
    prior = 0
    healing = lost = nominal = 0
    mobs = {}
    summary = {}
    for tick, kind, f in rows[5:]:
        if kind in ("entered", "wave", "clear", "sample", "hit", "return"):
            check(f["main"] == "minecraft:netherite_sword" and f["off"] == "minecraft:air", "gear")
            check(float(f["max"]) == 20 and float(f["absorption"]) == 0, "health modifiers")
            check(not f["effects"] and int(f["spent"]) == 0, "perk or effect")
            check(int(f["defense"]) >= marks, "defense went down")
            marks = int(f["defense"])
            before = gear(f["gear"], units)
            check(before[0][0] == pieces[0][0] and before[0][4] == pieces[0][4]
                  and before[0][5] >= pieces[0][5], "unobserved wear or training")
            pieces = before
            current = float(f["hp"])
            if kind != "return" or death_tick is None:
                check(hp <= current + .00002 and current <= 20, "unexplained HP loss")
                healing += current - hp
                hp = current
        if kind == "entered":
            check(tick == entered and wave == -1, "unexpected entry")
            continue
        if kind == "wave":
            wave += 1
            check(wave == int(f["wave"]) <= 5 and int(f["cleared"]) == clears == max(0, wave-1), "wave")
            summary[wave] = Counter(start=tick)
            continue
        check(wave >= 0 and int(f["wave"]) == wave, "wrong wave")
        w = summary[wave]
        if kind == "spawn":
            who = int(f["who"])
            mob = f["mob"]
            check(who == len(mobs)+1 and wave >= POOL[mob][0], "spawn")
            near(float(f["max"]), POOL[mob][1] * (1 + .15 * (wave - 1)))
            mobs[who] = (wave, mob)
            w[mob] += 1
            w["count"] += 1
            w.setdefault("first", tick)
        elif kind == "strike":
            check(mobs[int(f["who"])][0] == wave and float(f["hp"]) >= 0, "outgoing")
            strikes += 1
        elif kind == "clear":
            clears += 1
            check(wave == clears and w["count"] == int(f["made"]) == 4 + (wave-1)//2
                  and int(f["total"]) == len(mobs), "wave size")
            w["end"] = tick
            w["remaining"] = hp
            w["wear"] = pieces[0][0]
        elif kind == "death":
            check(death_tick is None and f["canceled"] == f["run"] == f["ending"] == "true"
                  and f["reason"] == "defeated" and int(f["cleared"]) == clears
                  and float(f["restored"]) == 20, "defeat")
            death_tick = tick
        elif kind == "hit":
            hits += 1
            w["incoming"] += 1
            if hits == 1:
                check(wave == 1 and f["owner"] == "minecraft:zombie" and float(f["raw"]) == 3
                      and int(f["cooldown"]) == 0 and hp == 20, "first contact")
            check(int(f["n"]) == hits and f["run"] == "true" and f["canceled"] == "false", "event")
            source_wave, mob = mobs[int(f["who"])]
            check(source_wave == int(f["sourceWave"]) and f["owner"] == mob, "attacker")
            arrow = f["direct"] == "minecraft:arrow"
            check((arrow and f["type"] == "arrow") or (f["direct"] == mob and f["type"] == "mob"), "source")
            w["arrows"] += arrow
            scaled = float(f["scaled"])
            near(scaled, float(f["raw"]) * (1 + .06 * (source_wave-1)))
            check(float(f["blocked"]) == float(f["absorbed"]) == 0, "shield or absorption")
            cooldown = int(f["cooldown"]) > 10
            if f["value"] == "NaN":
                check(cooldown and scaled <= prior and f["afterGear"] == "-"
                      and f["pre"] == f["beforeHealth"] == f["afterHealth"] == "NaN", "no Post")
                w["unresolved"] += 1
                continue
            value = float(f["value"])
            invul = float(f["invul"])
            near(invul, prior if cooldown else 0)
            check(scaled > invul, "cooldown")
            prior = scaled
            near(float(f["beforeHealth"]), hp)
            near(scaled - invul - float(f["reduction"]), float(f["pre"]))
            near(float(f["pre"]), value)
            # LivingEntity.getArmorValue floors the sum. No bypass or enchantment on these hits.
            armor = math.floor(float(f["armor"]))
            toughness = float(f["toughness"])
            net = scaled - invul
            protection = min(20, max(armor / 5, armor - net / (2 + toughness / 4)))
            near(value, net * (1 - protection / 25))
            if hits == 1:
                near(value, .69 if units >= 10 else 1.74)
            after = float(f["afterHealth"])
            near(after, max(0, hp - value))
            new = gear(f["afterGear"], units)
            wear = new[0][0] - pieces[0][0]
            check(wear >= 1 and new[0][4] >= pieces[0][4], "damage or training")
            pieces = new
            nominal += value
            lost += hp - after
            w["loss"] += hp - after
            w["post"] += 1
            w["partial"] += cooldown
            w["wear_delta"] += wear
            w.setdefault("initial", value)
            hp = after
            if hp == 0:
                check(lethal_tick is None, "double defeat")
                lethal_tick = tick
                w["end"] = tick
                w["remaining"] = hp
                w["wear"] = pieces[0][0]
        elif kind == "return":
            check(f is rows[-1][2] and f["overworld"] == "true" and float(f["distance"]) == 0
                  and int(f["pending"]) == 0 and clears == int(f["best"]) == int(f["cleared"]), "return")
        else:
            check(kind == "sample", "unrecognized event " + kind)

    check(hits and strikes and death_tick == lethal_tick, "missing hits or lethal event")
    if death_tick is not None:
        check(wave == clears+1 and float(f["hp"]) == 20 and hp == 0, "restoration")
        outcome = "defeat"
    else:
        check(clears == 5 and hp > 0, "early exit")
        outcome = "clear5"
    near(20 + healing - lost, hp)
    disk(folder / "saved.json", f, units)
    clicks = inputs(folder / "inputs.rows", outcome)
    out = Counter()
    details = []
    for number in range(1, wave+1):
        w = summary[number]
        check(w["first"] >= w["start"] and w["end"] > w["first"] and w["count"] > 0, "timeline")
        out.update(w)
        details.append(dict(wave=number, roster=[w[m] for m in POOL], t=w["end"]-w["first"],
                            shots=w["arrows"], incoming=w["incoming"], post=w["post"],
                            partial=w["partial"], first=w["initial"], loss=round(w["loss"], 6),
                            hp=w["remaining"], wear=w["wear"]))
    check(out["wear_delta"] == pieces[0][0] and hits == out["post"] + out["unresolved"], "totals")
    return dict(id=folder.name, wave=wave, cleared=clears, result=outcome, attempts=hits, post=out["post"],
                partial=out["partial"], cooldown=out["unresolved"], wear=pieces[0][0], rank=pieces[0][3],
                defense=marks, clicks=clicks, strikes=strikes, first=summary[1]["initial"],
                loss=round(lost, 6), recovered=round(healing, 6), nominal=round(nominal, 6),
                ticks=tick-entered, waves=details)


if __name__ == "__main__":
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).parent / "receipts"
    for name in sys.argv[2:] or ORDER:
        check(name in ORDER, "trial id")
        try:
            result = trial(root / name)
        except Exception as exc:
            raise ValueError(f"{name}: {exc}") from exc
        print(json.dumps(result, separators=(",", ":"), allow_nan=False))
