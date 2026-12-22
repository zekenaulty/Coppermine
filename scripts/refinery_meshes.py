"""Author the reusable mesh ladder and its shared hand/refinery sifting recipes.

Run from anywhere: python scripts/refinery_meshes.py [--check]
The gravel recipe IDs remain stable for saved Quarry Refinery work. Hand sifting
spends four matching feed blocks for one roll; a powered line rolls once per
internal gravel charge. Textures and block screens live in art/refinery_meshes.py.
"""
import argparse
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources"
DATA = RES / "data/coppermine"
# Progression order is independent of the Java enum's persistent machine-bay order.
MESHES = ("fiber", "iron", "copper", "brass", "gold", "diamond", "netherite")
FEEDS = ("cobblestone", "sand", "gravel")


def drop(item, count=1, chance=100):
    return {"item": item, **({"count": count} if count != 1 else {}),
            **({"chance_percent": chance} if chance != 100 else {})}


def sift_results(feed, mesh):
    """Each new tier appends to the exact earlier-tier rolls for the same feed."""
    base = {
        "cobblestone": [drop("minecraft:andesite"), drop("minecraft:iron_nugget")],
        "sand": [drop("coppermine:quartz_chips", 2), drop("coppermine:clay_dust")],
        "gravel": [drop("coppermine:quartz_chips"), drop("minecraft:flint", chance=25)],
    }
    additions = {
        "iron": [drop("coppermine:tin_fines"), drop("coppermine:coal_dust", chance=25)],
        "copper": [drop("coppermine:luminous_grit", 2 if feed == "sand" else 1),
                   drop("coppermine:gold_fines", chance=30)],
        "brass": [drop("coppermine:lapis_concentrate"), drop("coppermine:lapis_concentrate", chance=20),
                  drop("minecraft:amethyst_shard", chance=25)],
        "gold": [drop("coppermine:gold_fines")],
        # The reactor line's uranium comes from Diamond gravel only (#148); sand and cobble rinses never roll it.
        "diamond": [drop("minecraft:amethyst_shard")]
                   + ([drop("coppermine:uranium_fleck", chance=2)] if feed == "gravel" else []),
        # Netherite keeps every Diamond roll and adds one rare find on gravel (#430). Nine flecks craft one
        # Ancient Debris, so the Overworld has a slow, automatable netherite line; sand and cobble add nothing.
        "netherite": [drop("coppermine:netherite_fleck", chance=1)] if feed == "gravel" else [],
    }
    results = list(base[feed])
    for tier in MESHES[1:MESHES.index(mesh) + 1]:
        results.extend(additions[tier])
    return results


def shaped(pattern, key, mesh):
    return {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": pattern,
            "key": {letter: {"tag": item[1:]} if item.startswith("#") else {"item": item}
                    for letter, item in key.items()}, "result": {"id": f"coppermine:{mesh}_mesh"}}


def unlock(recipe, component):
    recipe = "coppermine:" + recipe
    return {"parent": "minecraft:recipes/root", "criteria": {
        "has_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": recipe}},
        "has_component": {"trigger": "minecraft:inventory_changed", "conditions": {
            "items": [{"items": component}]}}},
        "requirements": [["has_component", "has_recipe"]], "rewards": {"recipes": [recipe]}}


def files():
    recipes = DATA / "recipe"
    for recipe_id, fiber in (("fiber_mesh", "minecraft:string"),
                            ("fiber_mesh_from_straw", "minecraft:wheat")):
        recipe = shaped(["SFS", "F F", "SFS"], {"S": "minecraft:stick", "F": fiber}, "fiber")
        recipe["group"] = "coppermine_fiber_mesh"
        yield recipes / f"{recipe_id}.json", recipe
        yield DATA / f"advancement/recipes/misc/{recipe_id}.json", unlock(recipe_id, fiber)
    upgrades = {
        "iron": ([" I ", " M ", " I "], {"I": "#c:plates/iron", "M": "coppermine:fiber_mesh"}),
        "copper": ([" C ", " M ", " C "], {"C": "create:copper_sheet", "M": "coppermine:iron_mesh"}),
        "brass": ([" B ", "QMQ", " B "], {"B": "create:brass_sheet", "M": "coppermine:copper_mesh",
                                           "Q": "minecraft:quartz"}),
        "gold": ([" G ", " M ", " G "], {"G": "create:golden_sheet", "M": "coppermine:brass_mesh"}),
        "diamond": ([" D ", "DMD", " D "], {"D": "minecraft:diamond", "M": "coppermine:gold_mesh"}),
        "netherite": ([" N ", " M ", " N "], {"N": "#c:plates/netherite", "M": "coppermine:diamond_mesh"}),
    }
    for mesh, (pattern, key) in upgrades.items():
        recipe_id = f"{mesh}_mesh"
        yield recipes / f"{recipe_id}.json", shaped(pattern, key, mesh)
        yield DATA / f"advancement/recipes/misc/{recipe_id}.json", unlock(recipe_id, key["M"])
    debris = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["FFF", "FFF", "FFF"],
              "key": {"F": {"item": "coppermine:netherite_fleck"}}, "result": {"id": "minecraft:ancient_debris"}}
    yield recipes / "ancient_debris_from_flecks.json", debris
    yield (DATA / "advancement/recipes/misc/ancient_debris_from_flecks.json",
           unlock("ancient_debris_from_flecks", "coppermine:netherite_fleck"))
    for feed in FEEDS:
        for mesh in MESHES:
            # Existing machine charges store this ID and a definition signature.
            suffix = "" if feed == "gravel" else f"_from_{feed}"
            yield recipes / f"sifting/{mesh}_mesh{suffix}.json", {
                "type": "coppermine:refinery_sifting", "input": f"minecraft:{feed}",
                "mesh": f"coppermine:{mesh}_mesh", "results": sift_results(feed, mesh)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="report missing or stale mesh data")
    args = parser.parse_args()
    stale = []
    for path, data in files():
        encoded = (json.dumps(data, indent=2) + "\n").encode()
        if args.check:
            if not path.is_file() or path.read_bytes().replace(b"\r\n", b"\n") != encoded:
                stale.append(str(path.relative_to(RES)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(encoded)
    if stale:
        raise SystemExit("Missing or stale mesh data:\n" + "\n".join(stale))


if __name__ == "__main__":
    main()
