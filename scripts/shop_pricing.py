"""Audit new supply-shelf prices against actual recipes, using exact rational XP.

Run ``python scripts/shop_pricing.py`` to check, or append ``table`` for the
auditable recipe table. Historical offers are anchors, never repriced here.
"""

import argparse
import hashlib
import json
import zipfile
from collections import Counter
from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "coppermine/src/main/resources/data"
CATALOG = RES / "coppermine/copperline/shop.json"
POLICY = RES / "coppermine/copperline/shop_pricing.json"


class Invalid(ValueError):
    pass


def need(condition, reason):
    if not condition:
        raise Invalid(reason)


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def xp(value):
    value = Fraction(value)
    if value.denominator == 1:
        return str(value.numerator)
    if value.denominator == 2:
        return f"{value.numerator // 2}.5"
    return str(value)


@dataclass(frozen=True)
class RecipeCost:
    recipe: str
    item: str
    ingredients: Counter
    gross: Fraction
    returned: Counter
    credit: Fraction
    output_count: int

    @property
    def unit(self):
        return (self.gross - self.credit) / self.output_count


class Pricing:
    def __init__(self, shop=None, policy=None, resources=RES):
        self.shop = load(CATALOG) if shop is None else shop
        self.policy = load(POLICY) if policy is None else policy
        self.resources = resources
        self.offers = {o["id"]: o for o in self.shop["offers"]}
        need(len(self.offers) == len(self.shop["offers"]), "Duplicate shop offer ID")
        self.anchors = {}
        for offer_id in self.policy["anchors"]:
            offer = self.offers[offer_id]
            need(offer["item"] not in self.anchors, f"Duplicate price anchor for {offer['item']}")
            self.anchors[offer["item"]] = Fraction(offer["cost"], offer["count"])
        self.rules = dict(self.policy.get("derived_components", {}))
        for rule in self.policy["offers"]:
            item = self.offers[rule["offer"]]["item"]
            need(item not in self.rules and item not in self.anchors, f"Duplicate recipe price for {item}")
            need(rule["recipes"], f"No pricing recipe for {item}")
            self.rules[item] = rule
        self.returned = self.policy.get("returned_containers", {})
        self.documents = {}
        self.units = {}
        self.costs = {}

    def recipe(self, recipe_id):
        if recipe_id in self.documents:
            return self.documents[recipe_id]
        namespace, path = recipe_id.split(":", 1)
        local = self.resources / namespace / "recipe" / (path + ".json")
        if local.is_file():
            document = load(local)
        else:
            external = self.policy.get("external_recipes", {}).get(recipe_id)
            need(external is not None, f"Missing actual pricing recipe: {recipe_id}")
            need(load(ROOT / "pack.lock.json")["minecraft"] == external["minecraft_version"],
                 f"Reverify external recipe {recipe_id} for the new Minecraft version")
            payload = (ROOT / external["fixture"]).read_bytes()
            need(hashlib.sha256(payload).hexdigest() == external["sha256"],
                 f"External recipe evidence changed: {recipe_id}")
            document = json.loads(payload)
            # A source-only checkout can use the pinned vanilla evidence. If the
            # native runtime exists, verify that evidence against its actual jar.
            # The native GameTest also checks the live recipe and real remainders.
            for jar in sorted(ROOT.glob("build/*/moddev/artifacts/*minecraft-resources.jar")):
                with zipfile.ZipFile(jar) as archive:
                    actual = json.loads(archive.read(f"data/{namespace}/recipe/{path}.json"))
                need(actual == document, f"Cached Minecraft recipe differs from pricing evidence: {recipe_id}")
        self.documents[recipe_id] = document
        return document

    @staticmethod
    def result(document):
        body = document.get("assembly", document)
        result = body.get("result")
        need(isinstance(result, dict) and "id" in result, "Pricing needs an exact item recipe output")
        count = result.get("count", 1)
        need(type(count) is int and count > 0, "Pricing needs a positive integer output count")
        return result["id"], count

    @staticmethod
    def ingredients(document):
        kind = document["type"]
        if kind == "coppermine:integration":
            body = document["assembly"]
            kind = "minecraft:crafting_shaped"
        else:
            body = document
        if kind == "minecraft:crafting_shapeless":
            ingredients = body["ingredients"]
        elif kind == "minecraft:crafting_shaped":
            ingredients = [body["key"][symbol] for row in body["pattern"] for symbol in row if symbol != " "]
        else:
            raise Invalid(f"No exact pricing rule for recipe type {kind}")
        need(ingredients, "A priced recipe needs ingredients")
        counted = Counter()
        for ingredient in ingredients:
            # Unpriced tags, alternatives, fluids and reagents must never gain an
            # implicit value. Add explicit, verified evidence before using them.
            need(isinstance(ingredient, dict) and set(ingredient) == {"item"},
                 f"No exact item valuation for ingredient {ingredient!r}")
            counted[ingredient["item"]] += 1
        return counted

    def unit(self, item, trail=()):
        if item in self.anchors:
            return self.anchors[item]
        if item in self.units:
            return self.units[item]
        need(item not in trail, f"Circular recipe pricing: {' -> '.join((*trail, item))}")
        need(item in self.rules, f"No existing shop anchor or justified recipe value for {item}")
        alternatives = []
        for recipe_id in self.rules[item]["recipes"]:
            document = self.recipe(recipe_id)
            result, count = self.result(document)
            need(result == item, f"{recipe_id} produces {result}, not priced item {item}")
            ingredients = self.ingredients(document)
            gross = sum((self.unit(part, (*trail, item)) * quantity for part, quantity in ingredients.items()), Fraction())
            returned = Counter()
            for part, quantity in ingredients.items():
                if part in self.returned:
                    returned[self.returned[part]] += quantity
            credit = sum((self.unit(part, (*trail, item)) * quantity for part, quantity in returned.items()), Fraction())
            cost = RecipeCost(recipe_id, item, ingredients, gross, returned, credit, count)
            need(cost.unit > 0, f"Recipe {recipe_id} has a nonpositive net XP cost")
            self.costs[recipe_id] = cost
            alternatives.append(cost.unit)
        need(len(set(alternatives)) == 1,
             f"Recipe alternatives disagree for {item}: {list(map(xp, alternatives))}")
        self.units[item] = alternatives[0]
        return alternatives[0]

    def check_recipe_inventory(self):
        """Adding a competing recipe for a priced item requires an explicit audit."""
        actual = {item: set() for item in self.rules}
        for path in self.resources.glob("*/recipe/**/*.json"):
            document = load(path)
            body = document.get("assembly", document)
            results = [body.get("result"), *body.get("results", [])]
            for result in results:
                item = result.get("id", result.get("item")) if isinstance(result, dict) else result
                if item in actual:
                    rel = path.relative_to(self.resources)
                    actual[item].add(rel.parts[0] + ":" + "/".join(rel.parts[2:])[:-5])
        for recipe_id in self.policy.get("external_recipes", {}):
            item, _ = self.result(self.recipe(recipe_id))
            if item in actual:
                actual[item].add(recipe_id)
        for item, rule in self.rules.items():
            expected = set(rule["recipes"])
            need(len(expected) == len(rule["recipes"]), f"Duplicate pricing recipe for {item}")
            need(actual[item] == expected,
                 f"Recipe coverage changed for {item}: found {sorted(actual[item])}; audited {sorted(expected)}")

    def audit(self):
        self.check_recipe_inventory()
        for rule in self.policy["offers"]:
            offer = self.offers[rule["offer"]]
            unit = self.unit(offer["item"])
            actual = Fraction(offer["cost"], offer["count"])
            need(actual == unit,
                 f"{offer['id']}: shop is {xp(actual)} XP/item; actual recipes require {xp(unit)} XP/item")
            need((offer["count"], offer["cost"]) == (unit.denominator, unit.numerator),
                 f"{offer['id']}: use the minimal exact parcel {unit.denominator} for {unit.numerator} XP")
        return self

    def table(self):
        names = {o["item"]: o["name"] for o in self.shop["offers"]}
        names["minecraft:bucket"] = "Bucket"
        yield "| Offer / actual recipe | Ingredient XP sum | Returned bucket credit | Recipe output | Shop parcel | Gate |"
        yield "|---|---|---:|---:|---|---|"
        for rule in self.policy["offers"]:
            offer = self.offers[rule["offer"]]
            for recipe_id in rule["recipes"]:
                cost = self.costs[recipe_id]
                terms = [f"{quantity} × {names.get(item, item)} ({xp(self.unit(item))})"
                         for item, quantity in cost.ingredients.items()]
                namespace, path = recipe_id.split(":", 1)
                source = f"../coppermine/src/main/resources/data/{namespace}/recipe/{path}.json"
                yield (f"| {offer['name']} · [{path}]({source}) | {' + '.join(terms)} = **{xp(cost.gross)}** | "
                       f"{xp(cost.credit)} | {cost.output_count} | **{offer['count']} for {offer['cost']} XP** | "
                       f"{offer['requirement']} |")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", nargs="?", choices=("check", "table"), default="check")
    args = parser.parse_args()
    pricing = Pricing().audit()
    if args.command == "table":
        print("\n".join(pricing.table()))
    else:
        print(f"Exact recipe parity: {len(pricing.policy['offers'])} offers, "
              f"{len(pricing.costs)} recipes including returned-container valuation.")


if __name__ == "__main__":
    try:
        main()
    except (Invalid, KeyError, OSError, ValueError) as error:
        raise SystemExit(str(error)) from error
