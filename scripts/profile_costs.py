"""Reprice representative industrial chains from the actual recipes. Python 3.11+, offline."""
from __future__ import annotations

import argparse
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass, field
from hashlib import sha256
import json
from math import ceil
from pathlib import Path
from zipfile import ZipFile

from audit_progression import inputs, outputs

ROOT = Path(__file__).resolve().parents[1]
SOURCES = Path(__file__).with_name("fixtures") / "industrial_sources.json"
REPORT = ROOT / "docs/audits/industrial-costs.md"
PROFILES = ("easy", "normal", "expert", "extreme")
# These are order sizes, not assumed recipe yields.
ORDERS = {
    "create:mechanical_crafter": 21, "mill_gear_stage": 8, "compact_water_mill": 1, "industrial_compact_water_mill": 1,
    "create:mechanical_pump": 1, "create:steam_engine": 1,
    "integrated_kiln": 1, "solar_heat_receiver": 1, "solar_thermal_panel": 3,
    "master_solar_panel": 1, "master_solar_hearth": 1, "copperline_conduit": 8,
    "paired_roll_crusher": 1, "quarry_refinery": 1,
    "refinery_works": 1, "advanced_refinery": 1,
}
RAW = set("minecraft:" + s for s in """
    oak_log cobblestone cobbled_deepslate andesite iron_ingot copper_ingot redstone
    clay_ball sand water_bucket lava_bucket quartz diamond lapis_lazuli glowstone_dust gold_ingot
    amethyst_shard ender_pearl
""".split()) | {"create:zinc_ingot", "create:precision_mechanism"}
# Fix choices across modes. The alternative cannot quietly disappear or become a free input.
CHOICES = {
    "#minecraft:oak_logs": "minecraft:oak_log", "#minecraft:planks": "minecraft:oak_planks",
    "#minecraft:wooden_slabs": "minecraft:oak_slab", "#minecraft:stone_crafting_materials": "minecraft:cobblestone",
    "#minecraft:smelts_to_glass": "minecraft:sand", "#c:barrels/wooden": "minecraft:barrel",
    "#c:ingots/copper": "minecraft:copper_ingot", "#c:ingots/zinc": "create:zinc_ingot",
    "#c:ingots/iron": "minecraft:iron_ingot", "#c:nuggets/iron": "minecraft:iron_nugget",
    "#c:storage_blocks/iron": "minecraft:iron_block", "#c:stripped_logs": "minecraft:stripped_oak_log",
    "#c:plates/iron": "create:iron_sheet", "#c:plates/copper": "create:copper_sheet",
    "#c:storage_blocks/copper": "minecraft:copper_block", "#c:plates/gold": "create:golden_sheet",
    "#c:ingots/gold": "minecraft:gold_ingot", "#c:stones": "minecraft:stone", "#c:ingots/brass": "create:brass_ingot",
    "#c:gems/quartz": "minecraft:quartz", "#c:dusts/redstone": "minecraft:redstone",
    "coppermine:stone_crucible OR minecraft:furnace": "minecraft:furnace",
    "minecraft:smooth_stone OR minecraft:bricks": "minecraft:smooth_stone",
    "minecraft:hopper OR create:chute": "create:chute",
}
# Only these native routes are used in the worked example. The --refresh command
# extracts a compact table of quantities, not a copy of the game's recipe files.
NATIVE = {
    "minecraft": """
        barrel bricks brick chest crafting_table furnace glass hopper iron_bars iron_block
        iron_nugget oak_planks oak_slab smooth_stone stone copper_block lapis_block quartz_block redstone_block glowstone
    """,
    "create": """
        crafting/kinetics/chute crafting/kinetics/cogwheel crafting/kinetics/depot
        crafting/kinetics/encased_fan crafting/kinetics/fluid_pipe crafting/kinetics/gearbox
        crafting/kinetics/fluid_tank crafting/kinetics/large_cogwheel crafting/kinetics/mechanical_drill
        crafting/kinetics/millstone crafting/kinetics/propeller crafting/kinetics/shaft
        crafting/kinetics/water_wheel item_application/andesite_casing_from_log
        mechanical_crafting/crushing_wheel mixing/andesite_alloy pressing/iron_ingot pressing/copper_ingot
        crafting/kinetics/rotation_speed_controller crafting/kinetics/mechanical_pump
        crafting/kinetics/steam_engine crafting/kinetics/mechanical_crafter
        mixing/brass_ingot pressing/brass_ingot pressing/gold_ingot
        crafting/materials/electron_tube crafting/materials/rose_quartz sandpaper_polishing/rose_quartz
        item_application/brass_casing_from_log crafting/kinetics/mechanical_saw
        crafting/kinetics/mechanical_press crafting/kinetics/mechanical_mixer crafting/kinetics/whisk
        crafting/materials/andesite_alloy
    """,
}


@dataclass(frozen=True)
class Step:
    kind: str
    need: dict[str, int]
    make: dict[str, int]
    ticks: int = 0


def step(recipe: dict) -> Step:
    kind = recipe["type"].split(":")[1]
    need = Counter()
    for entry in inputs(recipe):
        key = entry["ingredient"]
        need[CHOICES.get(key, key)] += entry["count"]
    if kind == "refinery_sifting":
        # HandSifting.HANDFUL. A mechanised Quarry has different feed economics.
        need[recipe["input"]] = 4
    make = Counter()
    for result in outputs(recipe):
        if result["chance"] == 1:
            make[result["item"]] += result["count"]
    if not need or not make or min(*make.values(), *need.values()) <= 0:
        raise ValueError(f"Missing positive, guaranteed inputs or outputs in {recipe}")
    return Step(kind, dict(need), dict(make), recipe.get("cookingtime", recipe.get("processing_time", 0)))


def lock(root: Path):
    mods = json.loads((root / "coppermine/mods.lock.json").read_text())["mods"]
    create = next(m for m in mods if m["id"] == "create")
    return {"minecraft": json.loads((root / "pack.lock.json").read_text())["minecraft"],
            "create": create["version"], "sha256": create["sha256"]}


def refresh(root: Path, minecraft: Path, create: Path):
    info = lock(root)
    if sha256(create.read_bytes()).hexdigest() != info["sha256"]:
        raise ValueError("Create jar does not match coppermine/mods.lock.json")
    facts = {}
    with ZipFile(minecraft) as jar:
        if json.loads(jar.read("version.json"))["id"] != info["minecraft"]:
            raise ValueError("Incorrect Minecraft version")
    for namespace, path in (("minecraft", minecraft), ("create", create)):
        with ZipFile(path) as jar:
            for name in NATIVE[namespace].split():
                recipe = json.loads(jar.read(f"data/{namespace}/recipe/{name}.json"))
                facts[f"{namespace}:{name}"] = asdict(step(recipe))
            # A second installed native route would be unaffected by the chosen overlay.
            replaced = {key for mode in PROFILES for key, _ in overrides(root / "coppermine/src/main/resources/data", mode)
                        if key.startswith(namespace + ":")}
            protected = {item for key in replaced for item in facts[key]["make"]}
            prefix = "data/" + namespace + "/recipe/"
            for key in jar.namelist():
                if not key.startswith(prefix) or not key.endswith(".json"):
                    continue
                if namespace + ":" + key[len(prefix):-5] in replaced:
                    continue
                if any(entry["item"] in protected for entry in outputs(json.loads(jar.read(key)))):
                    raise ValueError("Review native alternative " + key)
    lines = [f'  "{name}": {json.dumps(value, sort_keys=True)}' for name, value in sorted(facts.items())]
    SOURCES.write_text('{\n  "lock": ' + json.dumps(info) + ',\n' + ',\n'.join(lines) + '\n}\n', encoding="utf-8")


def authored(data: Path):
    for path in sorted(data.glob("*/recipe/**/*.json")):
        namespace, _, name = path.relative_to(data).with_suffix("").as_posix().split("/", 2)
        yield f"{namespace}:{name}", json.loads(path.read_text(encoding="utf-8"))


# A profile may add a recipe of these types under a new ID instead of replacing one (IndustrialRecipePack.ADDITIONS):
# Expert and Extreme's pre-wheel Millstone grit (#432). An addition opens a route rather than repricing a part.
ADDITIONS = {"create:milling"}


def overrides(data: Path, mode: str):
    folder = data / "coppermine/industrial_profiles" / mode
    for path in sorted(folder.rglob("*.json")):
        namespace, name = path.relative_to(folder).with_suffix("").as_posix().split("/", 1)
        recipe = json.loads(path.read_text(encoding="utf-8"))
        if recipe["type"] in ADDITIONS:
            continue
        yield f"{namespace}:{name}", recipe


def recipes(root: Path, mode: str) -> dict[str, Step]:
    data = root / "coppermine/src/main/resources/data"
    sources = json.loads(SOURCES.read_text(encoding="utf-8"))
    if sources.pop("lock") != lock(root):
        raise ValueError("Native dependencies changed. Refresh and review the selected routes.")
    routes = {key: Step(**fact) for key, fact in sources.items()}
    routes["coppermine:strip/minecraft/stripped_oak_log"] = Step("strip", {"minecraft:oak_log": 1}, {"minecraft:stripped_oak_log": 1})
    base = dict(authored(data))
    variants = dict(overrides(data, mode))
    for key, recipe in variants.items():
        original = step(base[key]) if key in base else routes[key]
        changed = step(recipe)
        if (original.kind, original.make) != (changed.kind, changed.make):
            raise ValueError(f"Changed type or yield in {key} ({mode})")
        routes[key] = changed
    for key, recipe in base.items():
        if key in variants:
            continue
        if (key.startswith(("coppermine:industry/", "coppermine:integration/compound_gearbox"))
                or key == "coppermine:sifting/fiber_mesh_from_sand"
                or any(item["item"] in SUPPLY_CHAIN for item in outputs(recipe))):
            routes[key] = step(recipe)
    # A separate, unpriced local path to a profile product can defeat the chosen mode.
    protected = {item for key, op in routes.items() if key in variants or key.startswith("coppermine:industry/")
                 for item in op.make}
    for key, recipe in base.items():
        if key not in variants and not key.startswith(("coppermine:industry/", "coppermine:integration/compound_gearbox")):
            if any(item["item"] in protected for item in outputs(recipe)):
                raise ValueError(f"Review alternative producer {key} in {mode}")
    check_recycling({**base, **variants}, protected)
    return routes


def check_recycling(recipes, protected):
    # Check even off-route authored conversions, including rare outputs. A loop
    # touching an industrial part needs a human review of every yield and cost.
    consumers = defaultdict(set)
    for recipe in recipes.values():
        products = {o["item"] for o in outputs(recipe)}
        for ingredient in inputs(recipe):
            for option in ingredient["ingredient"].split(" OR "):
                consumers[CHOICES.get(option, option)].update(products)
    for item in protected:
        visited = set()
        pending = [item]
        while pending:
            node = pending.pop()
            if item in consumers[node]:
                raise ValueError(f"Review recycling path from {item} through {node}")
            visited.add(node)
            pending.extend(consumers[node] - visited)


SUPPLY_CHAIN = {"coppermine:" + key for key in set(ORDERS) | {
    "tool_drive_bearing", "cobble_crucible", "deepslate_crucible_core", "project_table", "five_stage_gear_train",
    "remote_cog", "remote_conduit", "concentrated_solar_panel", "radiant_solar_panel",
    "solar_hearth", "concentrated_solar_hearth", "radiant_solar_hearth", "glowstone_core", "insulated_thermal_cell",
    "six_stage_gear_train", "advanced_compact_water_mill", "hydraulic_washing_chamber", "thermal_exchanger",
} if ":" not in key}


def producers(routes: dict[str, Step]):
    by_item = {}
    for key, op in routes.items():
        if key == "create:crafting/materials/andesite_alloy":
            continue  # Reserved for the equipment bootstrap check.
        if key.startswith("coppermine:integration/compound_gearbox") and key.endswith(("_from_stage", "_from_train")):
            continue
        if key == "coppermine:industry/ceramic_seal_bulk":
            continue  # Same cost per seal as industry/ceramic_seal. Six entries win the press's recipe choice (#399).
        for item in op.make:
            if item in by_item or item in RAW:
                raise ValueError(f"Review alternative or recycling recipe {key} for {item}")
            by_item[item] = op
    return by_item


@dataclass
class Order:
    materials: Counter = field(default_factory=Counter)
    stock: Counter = field(default_factory=Counter)
    runs: Counter = field(default_factory=Counter)
    batches: Counter = field(default_factory=Counter)
    ticks: Counter = field(default_factory=Counter)
    depth: int = 0


def expand(book: dict[str, Step], item: str, count: int) -> Order:
    """Exact batch payment, including leftovers shared between branches and co-products."""
    order = Order()

    def consume(part, qty):
        if part in RAW:
            order.materials[part] += qty
            return
        recipe = book[part]
        missing = qty - order.stock[part]
        if missing > 0:
            n = (missing + recipe.make[part] - 1) // recipe.make[part]
            for source, amount in recipe.need.items():
                consume(source, amount * n)
            for product, amount in recipe.make.items():
                order.stock[product] += amount * n
            order.runs[recipe.kind] += n
            order.batches[part] += n
            worker, ticks = lane(recipe)
            order.ticks[worker] += n * ticks
        order.stock[part] -= qty

    def depth(target, seen):
        if target in RAW:
            return 0
        if target in seen:
            raise ValueError("Cyclic supply " + " -> ".join((*seen, target)))
        if target not in book:
            raise ValueError("Unknown supply " + " -> ".join((*seen, target)))
        return 1 + max(depth(x, (*seen, target)) for x in book[target].need)

    order.depth = depth(item, ())
    consume(item, count)
    return order


RPM = 64
IMPACT = {"Press": 8, "Mixer": 4, "Artisan": 24}


def lane(recipe: Step):
    if recipe.kind == "smelting":
        return "Furnace", recipe.ticks
    if recipe.kind == "sandpaper_polishing":
        return "Polish", 0  # Manual setup only. No rate assumption.
    if recipe.kind == "refinery_sifting":
        return "Rinse", 40
    if recipe.kind in ("pressing", "compacting"):
        worker = "Press"
    elif recipe.kind in ("item_application", "strip", "cutting"):
        worker = "Artisan"
    elif recipe.kind in ("crafting_shaped", "crafting_shapeless", "mixing", "integration", "mechanical_crafting"):
        worker = "Mixer"
    else:
        raise ValueError(f"Review processing time for {recipe.kind}")
    work = max(2048, 32 * recipe.ticks)
    if recipe.kind == "mechanical_crafting":
        work = max(work, 256 * sum(recipe.need.values()))
    return worker, 1 + ceil(work / RPM)


def check_bootstrap(routes, book):
    # A mixer cannot be its own prerequisite. Hand-craft the first alloy and
    # require a working press before plate recipes, then a saw before bushings.
    starter = {**book, "create:andesite_alloy": routes["create:crafting/materials/andesite_alloy"]}
    enabled = {"crafting_shaped", "crafting_shapeless", "smelting", "strip", "item_application",
               "sandpaper_polishing", "refinery_sifting"}
    for machine, unlocks in (("mechanical_press", {"pressing", "compacting"}),
                             ("mechanical_mixer", {"mixing"}), ("mechanical_saw", {"cutting"}),
                             ("mechanical_crafter", {"mechanical_crafting"})):
        needed = set(expand(starter, "create:" + machine, 1).runs)
        if not needed <= enabled:
            raise ValueError(f"Missing processes for {machine}: {sorted(needed - enabled)}")
        enabled.update(unlocks)


def check_gears(routes, book):
    for stage in range(1, 7):
        item = "coppermine:compound_gearbox" + (f"_{stage}" if stage > 1 else "")
        direct = expand(book, item, 1)
        plan = item.replace("coppermine:", "coppermine:integration/")
        for suffix in ("_from_stage", "_from_train") if stage >= 5 else ("_from_stage",):
            recipe = routes[plan + suffix]
            if recipe.make != {item: 1}:
                raise ValueError(f"Review gearbox yield in {plan + suffix}")
            alternate = expand({**book, item: recipe}, item, 1)
            processes = ("pressing", "compacting", "cutting", "mixing")
            if (direct.materials != alternate.materials or direct.stock != alternate.stock
                    or any(direct.runs[k] != alternate.runs[k] for k in processes)):
                raise ValueError(f"Unequal stage payment in {plan + suffix}")


def check_growth(orders):
    # Review thresholds on complete installations. Never generate a price or edit a recipe here.
    limits = {"advanced_refinery": 3, "master_solar_panel": 4, "master_solar_hearth": 3,
              "industrial_compact_water_mill": 2}
    for name, factors in orders.items():
        for metric in ("materials", "runs"):
            values = [getattr(factors[m], metric).total() for m in PROFILES]
            if values != sorted(values):
                raise ValueError(f"Review declining {metric} for {name} {values}")
            if name in limits and values[-1] > limits[name] * values[1]:
                raise ValueError(f"Review compound {metric} growth for {name} {values}")


def audit(root: Path):
    orders = {name: {} for name in ORDERS}
    for mode in PROFILES:
        routes = recipes(root, mode)
        book = producers(routes)
        check_bootstrap(routes, book)
        check_gears(routes, book)
        for item in book:
            expand(book, item, 1)  # Includes changed routes outside the reported orders.
        for key, count in ORDERS.items():
            item = key if ":" in key else f"coppermine:{key}"
            orders[key][mode] = expand(book, item, count)
    check_growth(orders)
    return orders


def capacity(order):
    # 5×5 mechanical grid for crushing wheels. Only fitted if a large pattern needs it.
    impact = sum(cost for lane, cost in IMPACT.items() if order.ticks[lane])
    if order.runs["mechanical_crafting"]:
        impact += 58 + 25 * 2
    lane, duration = order.ticks.most_common(1)[0]
    doubled = max(ticks / 2 if name == lane else ticks for name, ticks in order.ticks.items())
    return impact * RPM, lane, 1200 / duration, 1200 / doubled


def tables(orders):
    def row(*values):
        return "| " + " | ".join(map(str, values)) + " |"

    lines = [
        "## Full orders",
        "",
        "Cells show **inputs / operations**. The last column divides Extreme by Normal for each measure.",
        "",
        row("Order", "Easy", "Normal", "Expert", "Extreme", "Ratio"),
        row("---", "---:", "---:", "---:", "---:", "---:"),
    ]
    for name, modes in orders.items():
        label = name.split(":")[-1].replace("_", " ").title()
        normal, extreme = modes["normal"], modes["extreme"]
        ratio = (f"{extreme.materials.total() / normal.materials.total():.2f}× / "
                 f"{extreme.runs.total() / normal.runs.total():.2f}×")
        lines.append(row(f"{ORDERS[name]} × {label}", *(f"{o.materials.total()} / {o.runs.total()}"
                                                         for o in modes.values()), ratio))

    lines += ["", "## Material lists", "", "Each row starts with empty intermediate storage.",
              "", row("Order", "Mode", "From stock"), row("---", "---", "---")]
    details = ["integrated_kiln", "solar_thermal_panel", "copperline_conduit", "create:mechanical_crafter",
               "quarry_refinery", "advanced_refinery", "master_solar_panel", "master_solar_hearth", "industrial_compact_water_mill"]
    for name in details:
        for mode, order in orders[name].items():
            text = ", ".join(f"{n} × {part.split(':')[1].replace('_', ' ')}"
                             for part, n in sorted(order.materials.items()))
            lines.append(row(name.split(":")[-1].replace("_", " "), mode.title(), text))
    lines += ["", "## Repeat production", "",
              "Orders per minute with one of each lane, then two of the busiest lane. The pressure column counts sheet presses and basin compactions together. Fire counts furnace items. Heat counts heated brass mixes. Depth counts the longest chain of recipes from stock.",
              "", row("Order", "Mode", "Depth", "Pressure", "Fire", "Heat", "Rinses", "SU", "Busiest", "One", "Two"),
              row("---", "---", "---:", "---:", "---:", "---:", "---:", "---:", "---", "---:", "---:")]
    for name in details:
        if name.startswith("create:"):
            continue  # Crafter setup includes manual polishing.
        for mode, order in orders[name].items():
            su, lane, rate, faster = capacity(order)
            digits = 5 if rate < 0.01 else 3
            lines.append(row(name.replace("_", " "), mode.title(), order.depth,
                             order.runs["pressing"] + order.runs["compacting"], order.runs["smelting"],
                             order.batches["create:brass_ingot"], order.runs["refinery_sifting"], su, lane,
                             f"{rate:.{digits}f}", f"{faster:.{digits}f}"))
    return "\n".join(lines) + "\n"


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--root", type=Path, default=ROOT, help="Source checkout containing coppermine/src/main/resources")
    cli.add_argument("--refresh", type=Path, nargs=2, metavar=("MINECRAFT_JAR", "CREATE_JAR"),
                     help="Rebuild the native quantity table from the pinned client and Create jars")
    mode = cli.add_mutually_exclusive_group()
    mode.add_argument("--write", action="store_true", help="Regenerate the Markdown tables")
    mode.add_argument("--check", action="store_true", help="Fail on stale tables")
    mode.add_argument("--json", action="store_true", help="Print the complete bill for every order")
    args = cli.parse_args()
    if args.refresh:
        refresh(args.root, *args.refresh)
    orders = audit(args.root)
    if args.json:
        print(json.dumps(orders, default=vars, indent=2))
        return
    report = tables(orders)
    if args.check or args.write:
        text = REPORT.read_text(encoding="utf-8")
        header, marker, old = text.partition("<!-- generated by scripts/profile_costs.py -->\n")
        if not marker:
            raise ValueError("Missing cost table marker")
        if args.write:
            REPORT.write_text(header + marker + report, encoding="utf-8")
        elif old != report:
            raise SystemExit("Cost tables changed. Review and run python scripts/profile_costs.py --write")
    else:
        print(report, end="")


if __name__ == "__main__":
    main()
