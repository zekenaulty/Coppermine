"""Put loot chests into Copperline's generated structures and write their loot tables.

Each chest carries only a LootTable, never items, so the treasure mod Lootr claims it when the structure is
placed and every player opens their own copy. Without Lootr it is an ordinary loot chest. The script is
idempotent. scripts/expedition_templates.py places the same chests when it rebuilds a template, so run this
one again only after changing a loot table or a chest's place.

Developer dependency: nbtlib 2. Run from anywhere: python scripts/structure_loot.py
"""
import json
from pathlib import Path

import nbtlib as n

ROOT = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources/data/coppermine"

# Template -> (position, chest facing, loot table under coppermine:chests/).
DUNGEON = [((12, 1, 1), "south", "expedition/workroom"),
           ((14, 1, 28), "north", "expedition/gallery"),
           ((24, 1, 25), "west", "expedition/hidden_cache")]
PLACEMENTS = {
    "expedition/v1/tide_pump": DUNGEON,
    "expedition/v1/relay_archive": DUNGEON,
    "expedition/v1/lost_foundry": DUNGEON,
    "expedition/v1/fitters_shop": [((2, 1, 2), "south", "village/fitters_shop")],
}


def item(name, weight, low=1, high=1):
    entry = {"type": "minecraft:item", "name": name, "weight": weight}
    if high > 1:
        entry["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]
    return entry


def pool(low, high, *entries):
    return {"rolls": {"type": "minecraft:uniform", "min": low, "max": high}, "bonus_rolls": 0, "entries": list(entries)}


TABLES = {
    # A machinist's bench in the side workroom: the parts a young Create line runs short of.
    "expedition/workroom": [pool(3, 5,
        item("create:copper_sheet", 20, 2, 6), item("create:andesite_alloy", 20, 2, 5),
        item("create:cogwheel", 12, 1, 3), item("create:shaft", 12, 2, 6),
        item("minecraft:iron_nugget", 10, 3, 9), item("create:zinc_ingot", 10, 1, 3),
        item("coppermine:red_alloy_wire", 8, 2, 6), item("create:brass_ingot", 5, 1, 2),
        item("create:electron_tube", 4), item("create:precision_mechanism", 1))],
    # The service gallery's stores: food, light and raw stock for the trip home.
    "expedition/gallery": [pool(3, 6,
        item("minecraft:bread", 15, 2, 5), item("minecraft:copper_ingot", 15, 2, 6),
        item("minecraft:torch", 12, 4, 10), item("minecraft:coal", 12, 3, 8),
        item("minecraft:raw_iron", 10, 1, 4), item("minecraft:cooked_beef", 8, 1, 3),
        item("minecraft:string", 8, 2, 5), item("minecraft:leather", 8, 1, 3),
        item("minecraft:glowstone_dust", 8, 2, 6), item("coppermine:red_alloy_wire", 6, 2, 5))],
    # Tucked away off the maintenance loop, for crews who explore every passage.
    "expedition/hidden_cache": [
        pool(2, 3,
             item("create:brass_ingot", 15, 2, 5), item("create:electron_tube", 12, 1, 2),
             item("minecraft:emerald", 8, 2, 4), item("create:precision_mechanism", 6),
             item("minecraft:diamond", 5, 1, 2), item("coppermine:storage_matrix", 4),
             item("coppermine:barrel_drawer", 4), item("coppermine:belt_magnet", 3),
             item("minecraft:golden_apple", 2)),
        pool(1, 1, item("minecraft:experience_bottle", 1, 2, 5))],
    # The expedition fitter's spare parts.
    "village/fitters_shop": [pool(2, 4,
        item("create:copper_sheet", 15, 1, 4), item("create:iron_sheet", 12, 1, 3),
        item("create:andesite_alloy", 15, 2, 4), item("create:cogwheel", 10, 1, 2),
        item("create:shaft", 10, 2, 4), item("minecraft:iron_nugget", 10, 2, 6),
        item("create:zinc_nugget", 10, 2, 6), item("create:belt_connector", 4, 1, 2))],
}


def state_index(palette, facing):
    want = {"facing": facing, "type": "single", "waterlogged": "false"}
    for i, entry in enumerate(palette):
        props = {k: str(v) for k, v in entry.get("Properties", {}).items()}
        if str(entry["Name"]) == "minecraft:chest" and props == want:
            return i
    palette.append(n.Compound({"Name": n.String("minecraft:chest"),
                               "Properties": n.Compound({k: n.String(v) for k, v in want.items()})}))
    return len(palette) - 1


def place_into(data, placements):
    """Put the loot chests into one template's NBT, in place. True when anything changed.

    scripts/expedition_templates.py calls this too, so a rebuilt template already holds its chests.
    """
    palette, blocks = data["palette"], data["blocks"]
    changed = False
    for pos, facing, table in placements:
        index = state_index(palette, facing)
        nbt = n.Compound({"id": n.String("minecraft:chest"), "LootTable": n.String("coppermine:chests/" + table)})
        current = next((b for b in blocks if [int(v) for v in b["pos"]] == list(pos)), None)
        if current is not None:
            name = str(palette[int(current["state"])]["Name"])
            if name == "minecraft:chest" and current.get("nbt") == nbt and int(current["state"]) == index:
                continue
            assert name in ("minecraft:air", "minecraft:cave_air", "minecraft:chest"), (template, pos, name)
            current["state"], current["nbt"] = n.Int(index), nbt
        else:
            blocks.append(n.Compound({"pos": n.List[n.Int](list(pos)), "state": n.Int(index), "nbt": nbt}))
        changed = True
    return changed


def place(template, placements):
    data = n.load(ROOT / "structure" / (template + ".nbt"))
    changed = place_into(data, placements)
    if changed:
        data.save()
    return changed


if __name__ == "__main__":
    for name, table in TABLES.items():
        out = ROOT / "loot_table/chests" / (name + ".json")
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps({"type": "minecraft:chest", "pools": table}, indent=2) + "\n", encoding="utf-8")
    for template, placements in PLACEMENTS.items():
        print(template, "updated" if place(template, placements) else "unchanged")
