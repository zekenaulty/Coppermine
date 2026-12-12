"""Generate tin, bronze, the Iron Mesh and modular tooling data: recipes, tags, loot, models and part stats.

Run from anywhere: python scripts/metallurgy_tooling.py [--check]
The tin pile/wash/kiln chain itself comes from assay_piles.py, like every other assay metal.
"""
import argparse
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "demo/src/main/resources"
DATA, ASSETS = RES / "data", RES / "assets/mycraft"
KINDS = ("pickaxe", "axe", "hoe")

# Head stats per metal. Attack is the bonus over the fist, as on vanilla tools of the same tier.
HEADS = {
    "iron":   dict(color="#d8d8d8", durability=250, speed=6.0, enchantability=14, repair="minecraft:iron_ingot",
                   ingot="minecraft:iron_ingot", sheet="create:iron_sheet", trait="keen",
                   attack=dict(pickaxe=3.0, axe=8.0, hoe=0.0)),
    "bronze": dict(color="#c8873e", durability=400, speed=5.5, enchantability=16, repair="mycraft:bronze_ingot",
                   ingot="mycraft:bronze_ingot", sheet="mycraft:bronze_sheet", trait="enduring",
                   attack=dict(pickaxe=2.5, axe=7.5, hoe=0.0)),
}
HANDLES = {"wooden_tool_handle": dict(material="wood", color="#8f6a3a", durability_multiplier=1.0)}
BINDINGS = {
    "copper_binding": dict(material="copper", color="#e07a4a", durability_multiplier=1.1, sheet="create:copper_sheet"),
    "bronze_binding": dict(material="bronze", color="#c8873e", durability_multiplier=1.25, sheet="mycraft:bronze_sheet"),
}


def item(i, count=None):
    return {"id": i, **({"count": count} if count else {})}


def ing(i):
    return {"tag": i[1:]} if i.startswith("#") else {"item": i}


def shaped(pattern, key, result, count=1, category="misc"):
    return {"type": "minecraft:crafting_shaped", "category": category, "pattern": pattern,
            "key": {k: ing(v) for k, v in key.items()}, "result": item(result, count if count > 1 else None)}


def shapeless(ins, result, count=1):
    return {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [ing(i) for i in ins],
            "result": item(result, count if count > 1 else None)}


def cooking(kind, i, result, ticks, xp):
    return {"type": "minecraft:" + kind, "category": "misc", "ingredient": ing(i), "result": item(result),
            "cookingtime": ticks, "experience": xp}


def step(kind, transitional, held=None):
    ins = [{"item": transitional}] + ([ing(held)] if held else [])
    return {"type": "create:" + kind, "ingredients": ins, "results": [item(transitional)]}


def head_assembly(metal, kind):
    """Each tool's head starts with a different step, so a belt line knows which head a sheet is becoming."""
    h, t = HEADS[metal], "mycraft:unfinished_tool_head"
    seq = {
        "pickaxe": [step("deploying", t, h["ingot"]), step("deploying", t, h["ingot"]), step("pressing", t)],
        "axe": [step("pressing", t), step("deploying", t, h["ingot"]), step("deploying", t, h["ingot"])],
        "hoe": [step("cutting", t), step("deploying", t, h["ingot"]), step("pressing", t)],
    }[kind]
    return {"type": "create:sequenced_assembly", "ingredient": ing(h["sheet"]), "loops": 1,
            "results": [item(f"mycraft:{metal}_{kind}_head")], "sequence": seq,
            "transitional_item": item(t)}


def tag(values):
    return {"replace": False, "values": values}


def files():
    r = DATA / "mycraft/recipe"
    # ---- Tin: the loose fines, like the other assay metals (piles come from assay_piles.py) ----
    yield r / "smelting/tin_fines.json", cooking("smelting", "mycraft:tin_fines", "mycraft:tin_nugget", 200, 0.05)
    yield r / "smelting/washed_tin_grain.json", cooking("smelting", "mycraft:washed_tin_grain", "mycraft:tin_nugget", 200, 0.05)
    yield r / "splashing/tin_fines.json", {"type": "create:splashing", "ingredients": [ing("mycraft:tin_fines")],
                                           "results": [item("mycraft:washed_tin_grain", 2)]}
    # ---- Ingots, nuggets and blocks ----
    for metal in ("tin", "bronze"):
        ingot, nugget, block = f"mycraft:{metal}_ingot", f"mycraft:{metal}_nugget", f"mycraft:{metal}_block"
        yield r / f"{metal}_ingot_from_nuggets.json", shaped(["###", "###", "###"], {"#": nugget}, ingot)
        yield r / f"{metal}_nugget.json", shapeless([ingot], nugget, 9)
        yield r / f"{metal}_block.json", shaped(["###", "###", "###"], {"#": ingot}, block, category="building")
        yield r / f"{metal}_ingot_from_block.json", shapeless([block], ingot, 9)
    # ---- Bronze: three copper to one tin, mixed with heat ----
    yield r / "mixing/bronze_ingot.json", {
        "type": "create:mixing", "heat_requirement": "heated",
        "ingredients": [ing("#c:ingots/copper")] * 3 + [ing("#c:ingots/tin")],
        "results": [item("mycraft:bronze_ingot", 4)]}
    yield r / "pressing/bronze_sheet.json", {"type": "create:pressing", "ingredients": [ing("#c:ingots/bronze")],
                                             "results": [item("mycraft:bronze_sheet")]}
    # ---- The Iron Mesh: tin, and coal dust for later steel ----
    yield r / "iron_mesh.json", shaped([" I ", " M ", " I "], {"I": "#c:plates/iron", "M": "mycraft:fiber_mesh"},
                                       "mycraft:iron_mesh", category="equipment")
    yield r / "sifting/iron_mesh.json", {"type": "mycraft:refinery_sifting", "input": "minecraft:gravel",
                                         "mesh": "mycraft:iron_mesh",
                                         "results": [{"item": "mycraft:tin_fines"},
                                                     {"item": "mycraft:coal_dust", "chance_percent": 25}]}
    # ---- Tool parts: Create cutting and sequenced assembly ----
    yield r / "cutting/wooden_tool_handle.json", {"type": "create:cutting", "ingredients": [ing("#c:rods/wooden")],
                                                  "processing_time": 50, "results": [item("mycraft:wooden_tool_handle")]}
    for b, d in BINDINGS.items():
        yield r / f"cutting/{b}.json", {"type": "create:cutting", "ingredients": [ing(d["sheet"])],
                                        "processing_time": 100, "results": [item("mycraft:" + b, 2)]}
    for metal in HEADS:
        for kind in KINDS:
            yield r / f"sequenced_assembly/{metal}_{kind}_head.json", head_assembly(metal, kind)
    yield r / "toolmaking_module.json", shaped(
        ["BGB", "ISI", " C "],
        {"B": "#c:plates/bronze", "G": "minecraft:grindstone", "I": "#c:ingots/iron",
         "S": "minecraft:smithing_table", "C": "create:andesite_casing"}, "mycraft:toolmaking_module", category="equipment")
    # ---- Part stats: the mycraft:tool_part data map ----
    values = {}
    for metal, h in HEADS.items():
        for kind in KINDS:
            values[f"mycraft:{metal}_{kind}_head"] = {
                "slot": "head", "tool": kind, "material": metal, "color": h["color"], "durability": h["durability"],
                "speed": h["speed"], "attack": h["attack"][kind], "incorrect_for": "minecraft:incorrect_for_iron_tool",
                "enchantability": h["enchantability"], "repair": h["repair"], "trait": h["trait"]}
    for name, d in HANDLES.items():
        values["mycraft:" + name] = {"slot": "handle", "material": d["material"], "color": d["color"],
                                     "durability_multiplier": d["durability_multiplier"]}
    for name, d in BINDINGS.items():
        values["mycraft:" + name] = {"slot": "binding", "material": d["material"], "color": d["color"],
                                     "durability_multiplier": d["durability_multiplier"]}
    yield DATA / "mycraft/data_maps/item/tool_part.json", {"values": values}
    # ---- Tags ----
    c = DATA / "c/tags"
    for metal in ("tin", "bronze"):
        yield c / f"item/ingots/{metal}.json", tag([f"mycraft:{metal}_ingot"])
        yield c / f"item/nuggets/{metal}.json", tag([f"mycraft:{metal}_nugget"])
        yield c / f"item/storage_blocks/{metal}.json", tag([f"mycraft:{metal}_block"])
        yield c / f"block/storage_blocks/{metal}.json", tag([f"mycraft:{metal}_block"])
    yield c / "item/plates/bronze.json", tag(["mycraft:bronze_sheet"])
    for kind in KINDS:
        yield DATA / f"minecraft/tags/item/{kind}s.json", tag([f"mycraft:modular_{kind}"])
    yield DATA / "minecraft/tags/block/needs_stone_tool.json", tag(["mycraft:tin_block", "mycraft:bronze_block"])
    # ---- Blocks: loot, states, models ----
    for metal in ("tin", "bronze"):
        b = f"{metal}_block"
        yield DATA / f"mycraft/loot_table/blocks/{b}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
            "entries": [{"type": "minecraft:item", "name": "mycraft:" + b}]}]}
        yield ASSETS / f"blockstates/{b}.json", {"variants": {"": {"model": "mycraft:block/" + b}}}
        yield ASSETS / f"models/block/{b}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": "mycraft:block/" + b}}
        yield ASSETS / f"models/item/{b}.json", {"parent": "mycraft:block/" + b}
    # ---- Item models ----
    gen = lambda tex: {"parent": "minecraft:item/generated", "textures": {"layer0": tex}}
    for i in ("tin_ingot", "tin_nugget", "bronze_ingot", "bronze_nugget", "bronze_sheet", "tin_fines",
              "washed_tin_grain", "toolmaking_module", "unfinished_tool_head", "iron_mesh"):
        yield ASSETS / f"models/item/{i}.json", gen("mycraft:item/" + i)
    for metal in HEADS:
        for kind in KINDS:
            yield ASSETS / f"models/item/{metal}_{kind}_head.json", gen(f"mycraft:item/tool/{kind}_head")
    yield ASSETS / "models/item/wooden_tool_handle.json", gen("mycraft:item/tool/handle_part")
    for b in BINDINGS:
        yield ASSETS / f"models/item/{b}.json", gen("mycraft:item/tool/binding_part")
    for kind in KINDS:
        yield ASSETS / f"models/item/modular_{kind}.json", {"parent": "minecraft:item/handheld", "textures": {
            "layer0": "mycraft:item/tool/handle", "layer1": f"mycraft:item/tool/{kind}", "layer2": "mycraft:item/tool/binding"}}


def merge_pickaxe_tag(check):
    """The pickaxe tag already exists with other blocks: add ours without rewriting it."""
    path = DATA / "minecraft/tags/block/mineable/pickaxe.json"
    d = json.loads(path.read_text())
    missing = [b for b in ("mycraft:tin_block", "mycraft:bronze_block") if b not in d["values"]]
    if missing and not check:
        d["values"] += missing
        path.write_text(json.dumps(d, indent=2) + "\n")
    return [str(path.relative_to(RES))] if missing and check else []


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="report any missing or stale generated file")
    args = parser.parse_args()
    stale = merge_pickaxe_tag(args.check)
    for path, contents in files():
        encoded = (json.dumps(contents, indent=2) + "\n").encode()
        if args.check:
            if not path.is_file() or path.read_bytes().replace(b"\r\n", b"\n") != encoded:
                stale.append(str(path.relative_to(RES)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(encoded)
    if stale:
        raise SystemExit("Missing or stale generated files:\n" + "\n".join(stale))
