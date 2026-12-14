"""Generate tin and the alloys (bronze, rose gold, steel), the Iron Mesh and Omni-Tool data: recipes, tags, loot,
models, material stats and treatments.

Run from anywhere: python scripts/metallurgy_tooling.py [--check]
The tin pile/wash/kiln chain itself comes from assay_piles.py, like every other assay metal.
Player-facing language is maintained in assets/mycraft/lang/en_us.json; this generator does not rewrite it.
"""
import argparse
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "demo/src/main/resources"
DATA, ASSETS = RES / "data", RES / "assets/mycraft"
# What each material does for an Omni-Tool: the mycraft:omni_material data map (see OmniMaterial.java).
# Per invested unit: durability, speed, enchantability (each further unit of one material adds a little less). A trait
# comes with four units. A core can become the tool's core: it sets the harvest tier, base stats and repair material.
# The copper core must match OmniMaterial.COPPER, the fallback when the data map is missing.
STONE, IRON, DIAMOND, NETHERITE = (f"minecraft:incorrect_for_{t}_tool" for t in ("stone", "iron", "diamond", "netherite"))
MATERIALS = {
    "minecraft:copper_ingot": dict(material="copper", color="#e07a4a", durability=12, speed=0.05, enchantability=1,
                                   core=dict(tier=0, incorrect_for=STONE, durability=180, speed=4.5, attack=2.5,
                                             enchantability=12, units=0, mining_level=0)),
    "mycraft:tin_ingot": dict(material="tin", color="#cfd8da", durability=10, enchantability=2),
    "mycraft:bronze_ingot": dict(material="bronze", color="#c8873e", durability=30, speed=0.05, trait="enduring",
                                 core=dict(tier=1, incorrect_for=IRON, durability=420, speed=5.5, attack=3.0,
                                           enchantability=15, units=4, mining_level=2)),
    "minecraft:iron_ingot": dict(material="iron", color="#d8d8d8", durability=15, speed=0.2, trait="keen",
                                 core=dict(tier=1, incorrect_for=IRON, durability=320, speed=6.5, attack=3.5,
                                           enchantability=13, units=4, mining_level=3)),
    "minecraft:gold_ingot": dict(material="gold", color="#fad64a", speed=0.4, enchantability=4),
    # Steel sits between iron and diamond: iron's harvest tier, much longer-lived, and a step up before diamond.
    "mycraft:steel_ingot": dict(material="steel", color="#8d99a6", durability=35, speed=0.15,
                                core=dict(tier=1, incorrect_for=IRON, durability=650, speed=7.0, attack=4.0,
                                          enchantability=11, units=4, mining_level=4)),
    "mycraft:rose_gold_ingot": dict(material="rose_gold", color="#e8a08a", durability=10, speed=0.35, enchantability=6,
                                    trait="attuned"),
    "create:zinc_ingot": dict(material="zinc", color="#b8c4bd", durability=6, speed=0.1, enchantability=2),
    "create:brass_ingot": dict(material="brass", color="#e5b748", durability=8, speed=0.3),
    "create:andesite_alloy": dict(material="andesite", color="#a3a89f", durability=8),
    "minecraft:quartz": dict(material="quartz", color="#ece6dd", speed=0.15, enchantability=1),
    "minecraft:amethyst_shard": dict(material="amethyst", color="#9a5cc6", enchantability=4),
    "minecraft:diamond": dict(material="diamond", color="#4ee2d6", durability=40, speed=0.2,
                              core=dict(tier=2, incorrect_for=DIAMOND, durability=1100, speed=8.0, attack=4.5,
                                        enchantability=10, units=3, mining_level=5)),
    "minecraft:netherite_ingot": dict(material="netherite", color="#4d4246", durability=60, speed=0.25,
                                      core=dict(tier=3, incorrect_for=NETHERITE, durability=1800, speed=9.0, attack=5.5,
                                                enchantability=15, units=1, mining_level=7)),
}
# Treatments worked into a tool in the Project Table's Equipment view: the mycraft:omni_treatment data map.
# Basic treatments need only the table; ToolmakingMenu gates Searing and precision fittings behind its module.
# Items for one level of the treatment; several items can give the same treatment.
TREATMENTS = {
    "minecraft:redstone": ("haste", 16),
    "minecraft:redstone_block": ("haste", 2),
    "create:powdered_obsidian": ("reinforced", 4),
    "create:polished_rose_quartz": ("honed", 2),
    "create:chute": ("gathering", 1),
    "minecraft:hopper": ("gathering", 1),
    "create:blaze_cake": ("searing", 1),
    "mycraft:impact_head": ("impact", 1),
    "mycraft:counterweight_grip": ("counterbalance", 1),
    "mycraft:tool_drive_bearing": ("geared_drive", 1),
    "mycraft:saw_arbor": ("saw_arbor", 1),
}
# Metals with an ingot, nugget and storage block, and the tool tier that mines the block.
METALS = {"tin": "stone", "bronze": "stone", "rose_gold": "iron", "steel": "iron"}
# Create already supplies copper, iron, gold and brass sheets. Preserve its recipes and the existing bronze art;
# fill the five absent forms with native pressing and the neutral iron-sheet sprite, tinted by MetallurgyClient.
SHEETS = ("bronze", "tin", "zinc", "rose_gold", "steel", "netherite")
# Files from the retired head/handle/binding tools: removed when the generator runs, reported by --check.
OBSOLETE = [
    "data/mycraft/data_maps/item/tool_part.json",
    "data/mycraft/recipe/cutting/wooden_tool_handle.json",
    "data/mycraft/recipe/cutting/copper_binding.json",
    "data/mycraft/recipe/cutting/bronze_binding.json",
    "data/minecraft/tags/item/hoes.json",
    "assets/mycraft/models/item/unfinished_tool_head.json",
    "assets/mycraft/models/item/wooden_tool_handle.json",
    "assets/mycraft/models/item/copper_binding.json",
    "assets/mycraft/models/item/bronze_binding.json",
    "assets/mycraft/textures/item/unfinished_tool_head.png",
] + [f"data/mycraft/recipe/sequenced_assembly/{m}_{k}_head.json" for m in ("iron", "bronze") for k in ("pickaxe", "axe", "hoe")] \
  + [f"assets/mycraft/models/item/{m}_{k}_head.json" for m in ("iron", "bronze") for k in ("pickaxe", "axe", "hoe")] \
  + [f"assets/mycraft/models/item/modular_{k}.json" for k in ("pickaxe", "axe", "hoe")] \
  + [f"assets/mycraft/textures/item/tool/{t}.png" for t in ("pickaxe", "axe", "hoe", "handle", "binding", "handle_part", "binding_part")]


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
    for metal in METALS:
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
    # ---- Rose gold: three gold to one copper, heated. Steel: iron and carbon, superheated (a blaze burner on blaze cake) ----
    yield r / "mixing/rose_gold_ingot.json", {
        "type": "create:mixing", "heat_requirement": "heated",
        "ingredients": [ing("#c:ingots/gold")] * 3 + [ing("#c:ingots/copper")],
        "results": [item("mycraft:rose_gold_ingot", 4)]}
    yield r / "mixing/steel_ingot.json", {
        "type": "create:mixing", "heat_requirement": "superheated",
        "ingredients": [ing("#c:ingots/iron"), ing("#mycraft:carbon_flux"), ing("#mycraft:carbon_flux")],
        "results": [item("mycraft:steel_ingot")]}
    for metal in SHEETS:
        yield r / f"pressing/{metal}_sheet.json", {"type": "create:pressing", "ingredients": [ing(f"#c:ingots/{metal}")],
                                                  "results": [item(f"mycraft:{metal}_sheet")]}
    # ---- The Iron Mesh: tin, and coal dust for later steel ----
    yield r / "iron_mesh.json", shaped([" I ", " M ", " I "], {"I": "#c:plates/iron", "M": "mycraft:fiber_mesh"},
                                       "mycraft:iron_mesh", category="equipment")
    yield r / "sifting/iron_mesh.json", {"type": "mycraft:refinery_sifting", "input": "minecraft:gravel",
                                         "mesh": "mycraft:iron_mesh",
                                         "results": [{"item": "mycraft:tin_fines"},
                                                     {"item": "mycraft:coal_dust", "chance_percent": 25}]}
    # ---- The Omni-Tool: a copper core on a stick; mended in any crafting grid with its core material ----
    yield r / "omni_tool.json", shaped(["CFC", " S ", " S "], {"C": "#c:ingots/copper", "F": "minecraft:flint",
                                       "S": "#c:rods/wooden"}, "mycraft:omni_tool",
                                       category="equipment")
    yield r / "omni_tool_repair.json", {"type": "mycraft:omni_tool_repair", "category": "equipment"}
    yield r / "toolmaking_module.json", shaped(
        ["BGB", "ISI", " C "],
        {"B": "#c:plates/bronze", "G": "minecraft:grindstone", "I": "#c:ingots/iron",
         "S": "minecraft:smithing_table", "C": "create:andesite_casing"}, "mycraft:toolmaking_module", category="equipment")
    # ---- What each material does: the mycraft:omni_material data map ----
    values = {}
    for i, d in MATERIALS.items():
        v = {"material": d["material"], "color": d["color"]}
        for k in ("durability", "speed", "enchantability", "trait"):
            if k in d:
                v[k] = d[k]
        if "core" in d:
            v["core"] = d["core"]
        values[i] = v
    yield DATA / "mycraft/data_maps/item/omni_material.json", {"values": values}
    yield DATA / "mycraft/data_maps/item/omni_treatment.json", {"values": {
        i: {"treatment": t, "count": n} for i, (t, n) in TREATMENTS.items()}}
    # ---- Tags ----
    c = DATA / "c/tags"
    for metal in METALS:
        yield c / f"item/ingots/{metal}.json", tag([f"mycraft:{metal}_ingot"])
        yield c / f"item/nuggets/{metal}.json", tag([f"mycraft:{metal}_nugget"])
        yield c / f"item/storage_blocks/{metal}.json", tag([f"mycraft:{metal}_block"])
        yield c / f"block/storage_blocks/{metal}.json", tag([f"mycraft:{metal}_block"])
    for metal in SHEETS:
        yield c / f"item/plates/{metal}.json", tag([f"mycraft:{metal}_sheet"])
    yield c / "item/plates.json", tag([f"#c:plates/{metal}" for metal in ("copper", "iron", "gold", "brass", *SHEETS)])
    # Mines as all three, so enchantments, skills and other mods treat it as each.
    for kind in ("pickaxes", "axes", "shovels"):
        yield DATA / f"minecraft/tags/item/{kind}.json", tag(["mycraft:omni_tool"])
    yield c / "item/tools/mining_tool.json", tag(["mycraft:omni_tool"])
    for tier in ("stone", "iron"):
        yield DATA / f"minecraft/tags/block/needs_{tier}_tool.json", tag([f"mycraft:{m}_block" for m, t in METALS.items() if t == tier])
    # ---- Blocks: loot, states, models ----
    for metal in METALS:
        b = f"{metal}_block"
        yield DATA / f"mycraft/loot_table/blocks/{b}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
            "entries": [{"type": "minecraft:item", "name": "mycraft:" + b}]}]}
        yield ASSETS / f"blockstates/{b}.json", {"variants": {"": {"model": "mycraft:block/" + b}}}
        yield ASSETS / f"models/block/{b}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": "mycraft:block/" + b}}
        yield ASSETS / f"models/item/{b}.json", {"parent": "mycraft:block/" + b}
    # ---- Item models ----
    gen = lambda tex: {"parent": "minecraft:item/generated", "textures": {"layer0": tex}}
    for i in [f"{m}_{k}" for m in METALS for k in ("ingot", "nugget")] + [
            "bronze_sheet", "tin_fines", "washed_tin_grain", "toolmaking_module", "iron_mesh"]:
        yield ASSETS / f"models/item/{i}.json", gen("mycraft:item/" + i)
    for metal in SHEETS:
        if metal != "bronze":
            yield ASSETS / f"models/item/{metal}_sheet.json", gen("create:item/iron_sheet")
    # Presentation parts of the same persistent item, never extra registry entries.
    # Keep the data generator in agreement with the authored sprite/model pipeline.
    import sys
    sys.path.insert(0, str(Path(__file__).resolve().parent / "art"))
    from omni_tool import models as omni_models
    yield from omni_models()


def merge_pickaxe_tag(check):
    """The pickaxe tag already exists with other blocks: add ours without rewriting it."""
    path = DATA / "minecraft/tags/block/mineable/pickaxe.json"
    d = json.loads(path.read_text())
    missing = [f"mycraft:{m}_block" for m in METALS if f"mycraft:{m}_block" not in d["values"]]
    if missing and not check:
        d["values"] += missing
        path.write_text(json.dumps(d, indent=2) + "\n")
    return [str(path.relative_to(RES))] if missing and check else []


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="report any missing or stale generated file")
    args = parser.parse_args()
    stale = merge_pickaxe_tag(args.check)
    for rel in OBSOLETE:
        old = RES / rel
        if old.exists():
            if args.check:
                stale.append(rel + " (obsolete)")
            else:
                old.unlink()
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
