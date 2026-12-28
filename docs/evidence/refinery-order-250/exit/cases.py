"""Expected fixture and conserved counts for the menu exit comparison."""
MESH = "coppermine:copper_mesh"
IRON = "coppermine:iron_mesh"
ORE = "minecraft:raw_iron"
GOLD = "minecraft:raw_gold"
STICK = "minecraft:stick"
B = {"3": [IRON, 1], "75": [GOLD, 7]}
REF = {"1": [MESH, 1]}
SMELT = {"75": [ORE, 31]}
CASES = [(v, m, second, delay)
         for delay in (100, 0) for second in (True, False)
         for m in ("in", "out", "refuse") for v in ("Refine", "Smelt")]
# Extra paired display samples, held separate from the primary comparison.
CASES += CASES[:6] + CASES[12:18]


def expected(view, move, done):
    target, fixed = (REF, SMELT) if view == "Refine" else (SMELT, REF)
    lot, = target.values()
    if move == "refuse":
        return fixed.copy(), {"36": [STICK, 4]}
    if (move == "in") == done:
        return {**REF, **SMELT}, {}
    return fixed.copy(), {"42" if done else "36": lot}


def clicked(view, move):
    return 36 if move != "out" else (1 if view == "Refine" else 75)


def station(module):
    stock = {}
    for name, start in (("Meshes", 0), ("TrayIn", 75)):
        for item in module.get(name, {}).get("Items", []):
            key = str(start + item["Slot"])
            if key in stock:
                raise ValueError("duplicate station slot")
            stock[key] = [item["id"], item["count"]]
    for name in ("TrayOut", "KilnBay"):
        if module.get(name, {}).get("Items"):
            raise ValueError("unexpected output")
    if any(module.get(k) for k in ("HeatWork", "TrayProducts", "WashProducts", "HeatProducts")):
        raise ValueError("unexpected processing")
    return stock


def inventory(rows):
    return {str(item["Slot"] + 34 if 0 <= item["Slot"] < 9 else item["Slot"] - 2):
            [item["id"], item["count"]] for item in rows if item.get("count")}


def visible(view, cells):
    active = ("1", "3") if view == "Refine" else ("75",)
    return {k: v for k, v in cells.items() if k in active}
