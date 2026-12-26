"""Bounded Survival reachability for reviewed production routes (not a quantity simulation).

Each rule is one route. Its inputs are conjunctive. Multiple routes for an output
are alternatives. Only explicitly closed nodes can be proved unavailable.
"""
from __future__ import annotations

import argparse
from dataclasses import dataclass
import json
import subprocess

from audit_progression import check_replacement, git, inputs, mastery_facts, plan_facts

DATA = "coppermine/src/main/resources/data/"
JAVA = "coppermine/src/main/java/dev/zythis/coppermine/"
PROFILES = ("normal", "easy", "expert", "extreme")


@dataclass(frozen=True)
class Route:
    output: str
    needs: tuple[str, ...]
    source: str


def check(target, profile, supplies, closed, routes):
    """Compute two least fixed points and return the relevant proof or blocking graph.

    The second pass admits every unreviewed source, including unexpanded tags.
    Even this optimistic pass cannot seed a closed cycle with no outside route.
    """
    routes = tuple(routes)
    nodes = {target} | {r.output for r in routes} | {item for r in routes for item in r.needs}
    if any(not r.needs or not r.source for r in routes):
        raise ValueError("Each route needs prerequisites and a source. Declare starting supplies separately.")

    def expand(seeds):
        proof = dict(seeds)
        while True:
            before = len(proof)
            for route in routes:
                if route.output not in proof and all(item in proof for item in route.needs):
                    proof[route.output] = route
            if len(proof) == before:
                return proof

    known = expand({item: Route(item, (), source) for item, source in supplies.items()})
    possible = expand(known | {item: Route(item, (), "unverified outside supply")
                               for item in nodes - set(closed) - known.keys()})

    def status(item):
        return "reachable" if item in known else "unknown" if item in possible else "blocked"

    # Record each prerequisite once. Cite one positive witness, or every
    # alternative with its unsatisfied inputs, including edges back into a cycle.
    graph = {}
    pending = [target]
    while pending:
        item = pending.pop()
        if item in graph:
            continue
        options = [known[item]] if item in known else [r for r in routes if r.output == item]
        if item not in closed and item not in known:
            options.append(Route(item, (), "unverified outside supply"))
        graph[item] = {"status": status(item), "routes": []}
        for route in options:
            deps = [dep for dep in route.needs if item in known or dep not in known]
            graph[item]["routes"].append({"source": route.source, "needs": deps})
            pending.extend(deps)
    return {"profile": profile, "target": target, "status": status(target), "chain": graph}


def craft_routes(recipe, path, facts, exists):
    """Use a separate intermediate for each ingredient with alternatives."""
    kind = recipe["type"]
    needs = []
    if kind == "coppermine:integration":
        needs.append("coppermine:project_table")
        needs.extend("proof:" + fact for fact in plan_facts(recipe, facts, exists, path))
    elif kind in ("minecraft:crafting_shaped", "minecraft:crafting_shapeless"):
        needs.append("minecraft:crafting_table")
    else:
        raise ValueError(f"{path}: unmodeled recipe {kind}")
    shape = recipe.get("assembly", recipe)
    if ("neoforge:conditions" in recipe or not ("pattern" in shape or "ingredients" in shape)
            or (kind != "coppermine:integration" and ("assembly" in recipe or "requires" in recipe))):
        raise ValueError(f"{path}: review recipe shape and conditions")
    for i, entry in enumerate(inputs(recipe)):
        options = entry["ingredient"].split(" OR ")
        if any(option.startswith("{") for option in options):
            raise ValueError(f"{path}: review ingredient options")
        if len(options) == 1:
            needs.append(options[0])
        else:
            choice = f"{path}#ingredient{i}"
            for option in options:
                yield Route(choice, (option,), path)
            needs.append(choice)
    yield Route(shape["result"]["id"], tuple(needs), path)


def workshop(ref, profile):
    """Current recipes plus reviewed vanilla and Create steps for default Survival."""
    paths = set(git("ls-tree", "-r", "--name-only", ref).splitlines())

    def read(path):
        return git("show", f"{ref}:{path}")

    def exists(key):
        return isinstance(key, str) and DATA + key.replace(":", "/advancement/", 1) + ".json" in paths

    facts = mastery_facts(JAVA, "coppermine", read, exists)
    supplies = {"minecraft:" + key: "Default Survival, replenishable starting stock" for key in
                ("crafting_table", "furnace", "cobblestone", "coal", "copper_ingot", "oak_planks",
                 "sand", "wheat", "iron_ingot", "andesite", "stripped_oak_log", "water")}
    supplies.update({"flowing_water": "accessible current", "create:zinc_ingot": "mined and smelted zinc",
                     "site": "loaded, clear and authorized site with room to deliver"})
    bench = "minecraft:crafting_table"

    def vanilla(result, *items, recipe_id=None):
        return Route("minecraft:" + result, (bench, *("minecraft:" + i for i in items)), "minecraft:" + (recipe_id or result))

    def smelt(result, item):
        return Route("minecraft:" + result, ("minecraft:" + item, "minecraft:furnace", "minecraft:coal"),
                     "Minecraft 1.21.1 furnace " + result)

    routes = [
        vanilla("stick", "oak_planks"), vanilla("oak_slab", "oak_planks"),
        vanilla("barrel", "oak_planks", "oak_slab"), vanilla("chest", "oak_planks"),
        vanilla("hopper", "chest", "iron_ingot"), vanilla("bucket", "iron_ingot"),
        vanilla("iron_block", "iron_ingot"), vanilla("iron_ingot", "iron_block", recipe_id="iron_ingot_from_iron_block"),
        vanilla("iron_nugget", "iron_ingot"), vanilla("iron_ingot", "iron_nugget", recipe_id="iron_ingot_from_nuggets"),
        vanilla("copper_block", "copper_ingot"), vanilla("stone_bricks", "stone"),
        smelt("stone", "cobblestone"), smelt("smooth_stone", "stone"),
        smelt("glass", "sand"), smelt("brick", "clay_ball"),
        Route("#minecraft:planks", ("minecraft:oak_planks",), "Minecraft 1.21.1 tags/item/planks.json"),
        Route("#c:plates/iron", ("create:iron_sheet",), "Create 6.0.10 data/c/tags/item/plates/iron.json"),
        Route("create:andesite_casing", ("minecraft:stripped_oak_log", "create:andesite_alloy"),
              "create:item_application/andesite_casing_from_log"),
        Route("create:basin", (bench, "create:andesite_alloy"), "create:crafting/kinetics/basin"),
        Route("drive", ("create:water_wheel", "create:shaft", "flowing_water", "site"), "powered shaft"),
        Route("press", ("drive", "create:mechanical_press"), "working Create press"),
        Route("inspector", ("minecraft:copper_ingot",), "Copperline.inspector"),
        Route("inspector", ("usable:omni_tool",), "Copperline.inspector"),
        Route("armed", ("site", "minecraft:furnace", "minecraft:hopper", "minecraft:chest",
                        "inspector", "minecraft:cobblestone"), "Copperline.armKiln"),
        Route("proof:coppermine:field/kiln", ("armed", "minecraft:coal"), "Copperline.tickKiln"),
    ]
    def recipe(name):
        path = DATA + "coppermine/recipe/" + name + ".json"
        override = DATA + f"coppermine/industrial_profiles/{profile}/coppermine/{name}.json"
        if profile != "normal" and override in paths:
            check_replacement(json.loads(read(path)), json.loads(read(override)), override)
            path = override
        raw = json.loads(read(path))
        if "neoforge:conditions" in raw:
            raise ValueError(f"{path}: review recipe conditions")
        return raw, path

    for name in ("project_table", "integration/integrated_kiln", "fiber_mesh", "fiber_mesh_from_straw",
                 "industry/thermal_regulator", "industry/pressure_frame", "industry/regulator_bank",
                 "industry/frame_bank", "iron_mesh", "copper_mesh", "clay_ball_from_dust",
                 "glowstone_dust_from_luminous_grit", "integration/kiln_liner", "casting_bench",
                 "solar_thermal_panel", "solar_heat_receiver", "insulated_thermal_cell", "glowstone_core",
                 "solar_hearth"):
        routes.extend(craft_routes(*recipe(name), facts, exists))

    source = "scripts/fixtures/industrial_sources.json"
    native = json.loads(read(source))
    create = next(m for m in json.loads(read("coppermine/mods.lock.json"))["mods"] if m["id"] == "create")
    if (native["lock"]["sha256"] != create["sha256"]
            or native["lock"]["minecraft"] != json.loads(read("pack.lock.json"))["minecraft"]):
        raise ValueError("Reverify native pressing evidence against the current lock")
    for name in ("crafting/materials/andesite_alloy", "crafting/kinetics/shaft", "crafting/kinetics/water_wheel",
                 "crafting/kinetics/depot", "crafting/kinetics/mechanical_press", "pressing/iron_ingot",
                 "pressing/copper_ingot"):
        key = "create:" + name
        entry = native[key]
        if (entry["kind"] not in ("pressing", "crafting_shaped", "crafting_shapeless")
                or len(entry["make"]) != 1 or not entry["need"]):
            raise ValueError(f"Review {key}")
        tools = ("press", "create:depot") if entry["kind"] == "pressing" else (bench,)
        routes.append(Route(next(iter(entry["make"])), (*tools, *entry["need"]), source + "#" + key))
    for mesh in ("fiber", "copper"):
        sift, path = recipe(f"sifting/{mesh}_mesh_from_sand")
        if sift["type"] != "coppermine:refinery_sifting":
            raise ValueError(f"{path}: review hand sifting")
        for result in sift["results"]:
            if result.get("chance_percent", 100) == 100:
                routes.append(Route(result["item"], (sift["mesh"], sift["input"], "flowing_water"), path))
    seal, path = recipe("industry/ceramic_seal")
    if (seal["type"] != "create:compacting" or "heat_requirement" in seal or len(seal["results"]) != 1
            or seal["results"][0].get("chance", 1) != 1 or not seal["ingredients"]):
        raise ValueError(f"{path}: review ceramic seal requirements")
    parts = tuple(part["item"] for part in seal["ingredients"])
    routes.append(Route(seal["results"][0]["id"], ("press", "create:basin", *parts), path))
    return supplies, routes


KILN = "coppermine:integrated_kiln"
BED = "proposal:bedplate"
PROPOSAL = "https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8086738966"


def foundry():
    """Conductor's proposed steps only. No installed recipe or new gate."""
    bench = "minecraft:crafting_table"
    return [
        Route("controller", ("coppermine:project_table", "proof:coppermine:field/kiln",
              "coppermine:pressure_frame", "coppermine:thermal_regulator", "create:shaft",
              "coppermine:casting_bench", "coppermine:kiln_liner", "create:basin"), PROPOSAL),
        Route("supports", (bench, "minecraft:iron_block", "create:shaft"), PROPOSAL),
        Route("bed mold", (bench, "minecraft:brick", "minecraft:sand", "create:iron_sheet"), PROPOSAL),
        Route("formed", ("controller", "supports", "minecraft:stone_bricks", "coppermine:solar_hearth",
                         "create:shaft", "site"), PROPOSAL),
        Route("commissioned", ("formed", "drive", "kindled"), PROPOSAL),
        Route("kindled", ("coppermine:solar_hearth", "site"), "base Solar Hearth, proposed fresh reading"),
        Route("mold fitted", ("formed", "bed mold"), PROPOSAL),
        Route("metered melt", ("commissioned", "kindled", "minecraft:iron_block", "mold fitted"),
              PROPOSAL + " (64 fresh heat deliveries assumed)"),
        Route(BED, ("metered melt", "drive", "minecraft:bucket",
                    "minecraft:water", "site"), PROPOSAL),
    ]


# Only these steps have no outside route in the proposed challenge. Native
# recipes, partial tags, alternative tool sources and all other supplies stay open.
CLOSED = {KILN, "coppermine:project_table", "proof:coppermine:field/kiln", "armed", "inspector",
          "coppermine:kiln_liner", "coppermine:casting_bench", "coppermine:solar_hearth",
          "controller", "supports", "bed mold", "formed", "commissioned", "kindled",
          "mold fitted", "metered melt", BED}


def evaluate(ref, profile):
    supplies, routes = workshop(ref, profile)
    return [check(KILN, profile, supplies, CLOSED, routes),
            check(BED, profile, supplies, CLOSED, routes + foundry())]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default="HEAD")
    parser.add_argument("--profile", choices=PROFILES, action="append")
    args = parser.parse_args()
    ref = git("rev-parse", "--verify", "--end-of-options", args.ref + "^{commit}").strip()
    results = [row for profile in args.profile or PROFILES for row in evaluate(ref, profile)]
    print(json.dumps({"revision": ref, "closed_in_challenge": sorted(CLOSED),
                      "scope": "Replenishable stock. Proposed operations assumed. No quantity or timing proof.",
                      "checks": results}, indent=2))
    if any(row["status"] != "reachable" for row in results):
        raise SystemExit("Unproved production route. Inspect the profile and prerequisite chain above.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Production audit failed: {error}")
