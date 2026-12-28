"""Check #740 input requests, live snapshots and the stopped inventory offline.

Run python3 verify.py, optionally passing a directory containing the three receipts.
A request records an attempted input. The adjacent states establish its outcome.
"""
import json
import math
from pathlib import Path
import re
import sys


FE, CU, GOLD = ("minecraft:" + name + "_ingot" for name in ("iron", "copper", "gold"))
BRONZE = "coppermine:bronze_ingot"
IRON_BLOCK, GOLD_BLOCK, BRONZE_BLOCK = "minecraft:iron_block", "minecraft:gold_block", "coppermine:bronze_block"
CHEST = "coppermine:clockwork_chestplate"
CUSTOM = "minecraft:custom_data"


def check(condition, message):
    if not condition:
        raise ValueError(message)


def unique(pairs):
    obj = dict(pairs)
    check(len(obj) == len(pairs), "duplicate key")
    return obj


def inventory(text):
    # Only the observed inventory subset of SNBT. No evaluation of receipt content.
    text = re.sub(r'([{,]\s*)(\w+):', r'\1"\2":', text.replace("[I;", "["))
    text = re.sub(r'(?<=\d)[bL](?=[,}])', '', text)
    return json.loads(text, object_pairs_hook=unique)


def stack(item, count=1):
    return {"id": item, "count": count}


def gear(number, name, capacity, **counts):
    metals = {"iron": FE, "copper": CU, "diamond": "minecraft:diamond", "gold": GOLD}
    paid = {metals[key]: value for key, value in counts.items()}
    data = {"Id": [0, 740, 764, number], "Protection": 144 if number == 5 else 2304,
            "Investments": paid, "ArmorCredits": {key: [0, n] for key, n in paid.items()}}
    if paid.get(FE, 0) >= 4:
        data.update(Core=FE, CoreTier=1)
    return dict(stack("coppermine:clockwork_" + name),
                components={CUSTOM: {"CopperEquipment": data}, "minecraft:max_damage": capacity})


def click(x, y):
    return [("mouse", dict(action="click", button=0, x=x, y=y))]


def key(mapping):
    return [("key", dict(action="click", exact=False, mapping="key." + mapping))]


def raw(name, action):
    return [("raw-key", dict(action=action, key="key.keyboard." + name))]


def shift(events=()):
    return raw("left.shift", "down") + list(events) + raw("left.shift", "up")


def verify(folder, scripted=False):
    def rows(name):
        return [json.loads(line, object_pairs_hook=unique)
                for line in (folder / name).read_text(encoding="utf-8").splitlines()]

    ledger, inputs = rows("ledger.jsonl"), rows("inputs.jsonl")
    # The interactive check also inspected seven additional modifier hovers.
    count = 97 if scripted else 111
    check(len(ledger) == 23 and len(inputs) == count, "receipt counts")
    check(len({event["action"] for event in inputs}) == count, "repeated action ID")
    times = [event["game_time_before"] for event in inputs]
    check(times[-2:] == [None, None] and all(a < b for a, b in zip(times[:-3], times[1:-2])),
          "input chronology")
    actions = iter(inputs)
    observations = iter(ledger)
    previous = -1
    items = {0: stack("minecraft:written_book")}

    def expect(requests, label, until=None):
        for cmd, request in requests:
            event = next(actions)
            tick = event["game_time_before"]
            check((cmd, request) == (event["cmd"], event["request"]), label + " input " + event["action"])
            check(tick is None if until is None else previous <= tick <= until, label + " input timing")

    def slots():
        return [dict(items[i], Slot=i) for i in sorted(items)]

    def observe(label, requests=(), armor=0, material=None, preview=False, small=False):
        nonlocal previous
        row = next(observations)
        check(row["label"] == label and previous < row["time"], label + " order")
        expect(requests, label, row["time"])
        previous = row["time"]
        window = row["window"]
        size = (320, 240) if small else (550, 342)
        check((window["gui_width"], window["gui_height"]) == size and window["active"], label + " window")
        live = float(row["armor"].split()[-1])
        check(math.isclose(live, armor, rel_tol=0, abs_tol=1e-10)
              and math.floor(live) == math.floor(armor), label + " armor")
        check(inventory(row["inventory"]) == slots(), label + " live inventory")
        # Material is physically in the menu. Slots 2 and 39 mirror the preview and worn item.
        bag = {}
        if material is not None:
            bag = {str(i + 30 if i < 9 else i - 6): [s["id"], s["count"]]
                   for i, s in items.items() if i < 36}
            bag["39"] = [CHEST, 1]
            if material:
                bag["1"] = list(material)
            if preview:
                bag["2"] = [CHEST, 1]
        check(row["bag"] == bag, label + " menu slots")

    ctrl = raw("left.control", "down") + raw("left.control", "up")
    extra_ctrl = [] if scripted else ctrl
    extra_shift = [] if scripted else shift()
    escape = raw("escape", "click")
    open_table = key("hotbar.9") + key("use") + click(132, 93) + click(132, 75) + click(298, 78)
    load = shift(click(239, 259))
    apply = click(199, 116)

    def refusal(metal, armor, material):
        for suffix, events in (("before", extra_ctrl if metal == "bronze" else ctrl), ("ordinary", apply), ("shift", shift(apply))):
            observe(metal + "_refusal_" + suffix, events, armor, material, small=True)

    observe("starter")
    items[3] = stack(IRON_BLOCK, 2)
    items[103] = gear(1, "helmet", 388, copper=1)
    items[102] = gear(2, "chestplate", 614, iron=31)
    items[101] = gear(3, "leggings", 517, iron=1, copper=2)
    items[100] = gear(4, "boots", 600, iron=4, copper=10)
    observe("threshold", armor=16.99991851977217)
    del items[3]
    observe("threshold_quote", open_table + click(328, 98) + load, 16.99991851977217, (IRON_BLOCK, 2), True)
    items[102] = gear(2, "chestplate", 614, iron=32)
    items[1] = stack(FE)
    observe("threshold_paid", extra_ctrl + apply, 17.000166107780025, (), small=True)
    stow = ctrl + extra_ctrl * 2 + escape + key("inventory")
    for i in range(4):
        items[9 + i] = items.pop(103 - i)
        stow += shift(click(203, 104 + i * 18))
    observe("stowed_4", stow + escape)

    items[102] = gear(5, "chestplate", 766, iron=31, copper=15, diamond=2)
    items[3], items[4] = stack(IRON_BLOCK, 4), stack(GOLD_BLOCK)
    observe("terminal", armor=6.999965975897144)
    del items[3]
    observe("cap_quote", open_table + load, 6.999965975897144, (IRON_BLOCK, 4), True)
    items[102] = gear(5, "chestplate", 766, iron=32, copper=15, diamond=2)
    items[1] = stack(FE, 2)
    observe("cap_paid", shift() + shift(apply), 7, (IRON_BLOCK, 2), small=True)
    refusal("iron", 7, (IRON_BLOCK, 2))
    items[8] = stack(IRON_BLOCK, 2)
    del items[4]
    unload = shift(click(248, 134))
    observe("gold_quote", ctrl + unload + shift(click(257, 259)), 7, (GOLD_BLOCK, 1), True)
    items[102] = gear(5, "chestplate", 766, iron=32, copper=15, diamond=2, gold=1)
    items[2] = stack(GOLD, 8)
    observe("gold_paid", click(298, 167), 7, ())
    items[13] = items.pop(102)
    observe("stowed_1", escape + key("inventory") + shift(click(203, 122)) + escape)

    worn = {"minecraft:max_damage": 380, "minecraft:damage": 379}
    items[102] = dict(stack(CHEST), components=worn)
    items[3] = stack(BRONZE_BLOCK, 3)
    observe("core")
    del items[3]
    observe("core_quote", open_table + load, material=(BRONZE_BLOCK, 3), preview=True)
    # This fresh worn piece gets an identity on the first payment. Neither payment earns a stat.
    uid = inventory(ledger[16]["inventory"])[-1]["components"][CUSTOM]["CopperEquipment"]["Id"]
    check(len(uid) == 4 and all(type(v) is int and -(2**31) <= v < 2**31 for v in uid)
          and any(uid) and uid not in [[0, 740, 764, i] for i in range(1, 6)], "bronze identity")
    for n, change, left, events in [(1, 8, 2, extra_shift + apply),
                                      (4, 10, 1, extra_shift * 2 + shift() * 5 + shift(apply))]:
        worn[CUSTOM] = {"CopperEquipment": {"Id": uid, "Investments": {BRONZE: n}}}
        items[3] = stack(BRONZE, change)
        observe(f"bronze_{n}", events, material=(BRONZE_BLOCK, left), preview=n == 1, small=True)
    refusal("bronze", 0, (BRONZE_BLOCK, 1))
    items[7] = stack(BRONZE_BLOCK)
    observe("returned", ctrl + shift() + unload, material=())
    observe("closed", escape)
    expect(escape + click(326, 233), "untimed exit")
    check(next(actions, None) is None and next(observations, None) is None, "unconsumed receipts")
    saved = json.loads((folder / "saved.json").read_text(encoding="utf-8"), object_pairs_hook=unique)
    check(saved == slots(), "stopped inventory differs from final live state")
    print(f"23 observations and {count} input requests match. Both iron purchases cost 17, gold cost 1, "
          "four bronze steps cost 8 with no stat credit. Both refusal pairs and the stopped inventory match.")


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("folder", type=Path, nargs="?")
    parser.add_argument("--scripted", action="store_true")
    args = parser.parse_args()
    verify(args.folder or Path(__file__).with_name("repeat" if args.scripted else "receipts"), args.scripted)
