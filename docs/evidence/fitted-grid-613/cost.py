"""Reprice the equipment and orders on 19961c92. See README for the offline command."""
import csv
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import profile_costs as costs


ROOT = Path(__file__).resolve().parents[3]
DATA = ROOT / "coppermine/src/main/resources/data/coppermine"
CRAFTER = "create:mechanical_crafter"
WHEEL = "create:crushing_wheel"
DRIVE = {"coppermine:industrial_compact_water_mill": 1, "create:shaft": 1}
WALL = {CRAFTER: 21, "create:cogwheel": 1, "minecraft:barrel": 1}
STATION = {"coppermine:advanced_refinery": 1, "coppermine:mechanical_crafting_module": 1}
CREW = {"coppermine:artisan_golem": 1, "coppermine:mixer_golem": 1}


def book(mode, create):
    routes = costs.producers(costs.recipes(ROOT, mode))
    overrides = DATA / "industrial_profiles" / mode
    for name in ("mechanical_crafting_module", "stone_crucible", "barrel_drawer",
                 "mechanical_assembly_golem", "integration/press_golem",
                 "integration/mixer_golem", "integration/artisan_golem"):
        override = overrides / "coppermine" / (name + ".json")
        path = override if override.is_file() else DATA / "recipe" / (name + ".json")
        step = costs.step(json.loads(path.read_text()))
        product, = step.make
        previous = routes.setdefault(product, step)
        assert previous == step
    for name in ("basin", "deployer", "mechanical_arm", "brass_hand"):
        path = f"crafting/kinetics/{name}.json"
        assert not (overrides / "create" / path).exists()
        routes["create:" + name] = costs.step(json.loads(create.read("data/create/recipe/" + path)))
    assert routes[WHEEL].need == {
        "create:andesite_alloy": 16, "minecraft:oak_planks": 4, "minecraft:stone": 1,
    }
    return routes


def equipment():
    yield "drive", DRIVE
    yield "wall", WALL
    yield "wall-fed", WALL | {"minecraft:hopper": 21}
    yield "crew", CREW
    for count in (25, 81):
        grid = STATION | {CRAFTER: count}
        yield f"grid-{count}", grid
        yield f"crew-{count}", grid | CREW
    for worker in ("mixer", "artisan"):
        yield worker + "-25", STATION | {CRAFTER: 25, f"coppermine:{worker}_golem": 1}


def bill(items):
    return " | ".join(f"{n} {item}" for item, n in sorted(items.items()))


def order(routes, items):
    # Buy a whole installation in one order so leftovers can be shared within it.
    bundle = costs.Step("crafting_shaped", items, {"order": 1})
    return costs.expand(routes | {"order": bundle}, "order", 1)


def print_costs():
    mods = json.loads((ROOT / "coppermine/mods.lock.json").read_text())["mods"]
    mod = next(m for m in mods if m["filename"] == "create-1.21.1-6.0.10.jar")
    jar = ROOT / ".local/mod-cache/coppermine" / mod["filename"]
    assert hashlib.sha256(jar.read_bytes()).hexdigest() == mod["sha256"]
    costs.CHOICES["#c:plates/brass"] = "create:brass_sheet"
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["profile", "case", "installed_cells", "crafter_triples", "spare_crafters",
                     "embedded_or_product_wheel_pairs", "modeled_units", "units_including_one_drive",
                     "bill", "modeled_inputs_without_extra_drive"])
    with ZipFile(jar) as create:
        for mode in ("normal", "easy", "expert", "extreme"):
            routes = book(mode, create)
            for name, items in equipment():
                setup = order(routes, items)
                full = order(routes, DRIVE | items)
                writer.writerow([mode, name, items.get(CRAFTER, 0), setup.batches[CRAFTER],
                                 setup.stock[CRAFTER], setup.batches[WHEEL], sum(setup.materials.values()),
                                 sum(full.materials.values()), bill(items), bill(setup.materials)])
            for pairs in (1, 4, 5, 8):
                items = {WHEEL: 2 * pairs}
                result = order(routes, items)
                assert result.batches[WHEEL] == pairs
                writer.writerow([mode, f"order-{pairs}", 0, 0, 0, pairs, sum(result.materials.values()),
                                 "", bill(items), bill(result.materials)])


if __name__ == "__main__":
    print_costs()
