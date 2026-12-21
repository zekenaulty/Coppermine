"""Generate Copperline's bulk assay recipes, recipe-book unlocks and item model references."""
import argparse
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources"
DATA = RES / "data/coppermine"
INGOTS = {"iron": "minecraft:iron_ingot", "copper": "minecraft:copper_ingot",
          "zinc": "create:zinc_ingot", "gold": "minecraft:gold_ingot",
          "tin": "coppermine:tin_ingot"}


def washed_results(metal, *, pile):
    suffix = "_pile" if pile else ""
    results = [{"id": f"coppermine:washed_{metal}_grain{suffix}", "count": 2}]
    if metal == "zinc":
        # Native Create washes one crushed zinc into nine nuggets plus 25% powder.
        # One fine finishes as two nuggets; nine fines keep the same expected bonus
        # whether washed individually or as a pile. The metal payout stays intact.
        results.append({"id": "minecraft:gunpowder", "chance": .5 if pile else 1 / 18})
    return results


def unlock(recipe, ingredient):
    return {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_ingredient": {"trigger": "minecraft:inventory_changed",
                               "conditions": {"items": [{"items": ingredient}]}},
            "has_recipe": {"trigger": "minecraft:recipe_unlocked",
                           "conditions": {"recipe": recipe}},
        },
        "requirements": [["has_ingredient", "has_recipe"]],
        "rewards": {"recipes": [recipe]},
    }


def files():
    for metal, ingot in INGOTS.items():
        dry, washed = f"{metal}_fines", f"washed_{metal}_grain"
        for stage in (dry, washed):
            pile = stage + "_pile"
            loose_id, pile_id = "coppermine:" + stage, "coppermine:" + pile
            yield RES / f"assets/coppermine/models/item/{pile}.json", {
                "parent": "minecraft:item/generated", "textures": {"layer0": "coppermine:item/" + pile}}
            recipes = [
                ("packing", loose_id, {"type": "minecraft:crafting_shaped", "category": "misc",
                                      "pattern": ["###", "###", "###"], "key": {"#": {"item": loose_id}},
                                      "result": {"id": pile_id, "count": 1}}),
                ("unpacking", pile_id, {"type": "minecraft:crafting_shapeless", "category": "misc",
                                       "ingredients": [{"item": pile_id}],
                                       "result": {"id": loose_id, "count": 9}}),
            ]
            for kind, ticks in (("smelting", 200), ("blasting", 100)):
                recipes.append((kind, pile_id, {
                    "type": "minecraft:" + kind, "category": "misc",
                    "ingredient": {"item": pile_id}, "result": {"id": ingot},
                    "cookingtime": ticks, "experience": 0.45}))
            for kind, ingredient, recipe in recipes:
                path = f"{kind}/{pile}"
                yield DATA / f"recipe/{path}.json", recipe
                yield DATA / f"advancement/recipes/misc/{path}.json", unlock("coppermine:" + path, ingredient)
        yield DATA / f"recipe/splashing/{dry}_pile.json", {
            "type": "create:splashing", "ingredients": [{"item": f"coppermine:{dry}_pile"}],
            "results": washed_results(metal, pile=True)}
        if metal == "zinc":
            # Own both zinc forms so a bulk-regeneration pass cannot erase or
            # de-normalize its byproduct while the hand washing recipe survives.
            yield DATA / f"recipe/splashing/{dry}.json", {
                "type": "create:splashing", "ingredients": [{"item": f"coppermine:{dry}"}],
                "results": washed_results(metal, pile=False)}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="report any missing or stale generated file")
    args = parser.parse_args()
    stale = []
    for path, contents in files():
        encoded = (json.dumps(contents, indent=2) + "\n").encode()
        if args.check:
            if not path.is_file() or path.read_bytes().replace(b"\r\n", b"\n") != encoded:
                stale.append(str(path.relative_to(RES)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(encoded)
    if stale:
        raise SystemExit("Missing or stale generated assets:\n" + "\n".join(stale))
