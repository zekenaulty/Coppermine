"""Reproduce a pinned Copperline source inventory and analytical rate workbook.

Reads a git revision, not the live datapack. No dependencies, Minecraft, or network.
Usage: python scripts/audit_progression.py [--ref REV] [--out DIR] [--prefix NAME]
Rates are conditional model results at 20 TPS, not measured client throughput.
"""
from __future__ import annotations
import argparse
import csv
import json
import os
import math
from functools import lru_cache
import re
import subprocess
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASELINE = "4f52bac6aaa4cbddd823b8a57274d4a3a60bab33"
PREFIX = "progression-2026-12-12"
MESH_ORDER = ("fiber", "iron", "copper", "brass", "gold", "diamond")
REPO = "https://github.com/zekenaulty/Coppermine/blob/"
# Reviewed lesson names. Runtime enum keys and advancement paths are read at --ref.
# Unknown keys need review, even if a future Java version accepts them.
LESSONS = {
    "kiln", "press", "return_freight", "geared_line", "heavy_line", "fan_wash",
    "fan_blast", "quarry_mill", "quarry_rolls", "solar_array", "golemwork",
    "survey", "crusher_grit", "quarry_fines", "gear_train",
}


def mastery_facts(java, namespace, source, exists):
    """Accept the literal and Class.CONSTANT forms used in IntegrationPlan.Mastery."""
    def code(name):
        return re.sub(r"/\*.*?\*/|//[^\n]*", "", source(java + name + ".java"), flags=re.S)

    declaration = re.search(r"\benum\s+Mastery\b[^{]*\{([^;]+);", code("IntegrationPlan"))
    if not declaration or not declaration[1].rstrip().endswith(")"):
        raise ValueError("Cannot read IntegrationPlan.Mastery at this revision")
    facts = {}
    for item in re.split(r"\)\s*,", declaration[1].strip().removesuffix(")")):
        entry = re.fullmatch(
            r'\s*\w+\s*\(\s*"([a-z0-9_]+)"\s*,\s*("[a-z0-9_/]+"|\w+\.\w+)\s*,\s*'
            r'(?:0x[0-9a-fA-F]+|\d+(?:\s*<<\s*\d+)?)\s*', item)
        if not entry:
            raise ValueError(f"Cannot resolve Mastery declaration: {item.strip()}")
        key, value = entry.groups()
        if key not in LESSONS or key in facts:
            raise ValueError(f"Unknown or duplicate IntegrationPlan.Mastery key: {key}")
        if value.startswith('"'):
            path = value[1:-1]
        else:
            owner, field = value.split(".")
            constants = re.findall(r"\bstatic\s+final\s+String\s+([^;]+);", code(owner))
            paths = [m[1] for group in constants for part in group.split(",")
                     if (m := re.fullmatch(rf'\s*{field}\s*=\s*"([a-z0-9_/]+)"\s*', part))]
            if len(paths) != 1:
                raise ValueError(f"Cannot resolve {value} for mastery {key}")
            path = paths[0]
        fact = namespace + ":" + path
        if not exists(fact):
            raise ValueError(f"Missing advancement for mastery {key}: {fact}")
        facts[key] = fact
    return facts


def plan_facts(recipe, facts, exists, source):
    keys = recipe.get("requires")
    if not isinstance(keys, list) or not 1 <= len(keys) <= len(facts):
        raise ValueError(f"{source}: invalid integration requirements {keys!r}")
    for key in keys:
        if not isinstance(key, str) or key not in facts:
            raise ValueError(f"{source}: unknown integration requirement {key!r}")
    if not exists(recipe.get("receipt")):
        raise ValueError(f"{source}: missing integration receipt {recipe.get('receipt')!r}")
    return [facts[key] for key in keys]


def check_replacement(base, change, path, namespace="coppermine"):
    """Mirror IndustrialRecipePack's source-side checks for shipped recipe files."""
    if base is None:
        if change["type"] != "create:milling":
            raise ValueError(f"{path}: no base recipe to replace")
        return
    kind = base["type"]
    if (kind not in ("minecraft:crafting_shaped", "minecraft:crafting_shapeless", namespace + ":integration")
            or kind != change["type"] or base.get("receipt") != change.get("receipt")):
        raise ValueError(f"{path}: invalid profile type or receipt")

    def product(recipe):
        assembly = recipe["assembly"] if kind == namespace + ":integration" else recipe
        return {"count": 1, **assembly["result"]}

    if product(base) != product(change):
        raise ValueError(f"{path}: changed profile product")


def profile_summary(plans, overlays):
    """Apply validated integration overrides by resource location."""
    base = {plan["id"]: plan for plan in plans}
    result = {}
    for profile, changes in {"normal": {}, **overlays}.items():
        active = base | changes
        required = {key: plan["requires"] for key, plan in sorted(active.items())}
        result[profile] = {
            "integration_plans": len(active),
            "requirements": required,
            "plans_per_lesson": dict(sorted(Counter(k for keys in required.values() for k in set(keys)).items())),
            "overrides": {key: plan["source"] for key, plan in changes.items()},
        }
    return result


def git(*args: str) -> str:
    return subprocess.check_output(["git", *args], cwd=ROOT, encoding="utf-8-sig",
                                   env=dict(os.environ, GIT_NO_LAZY_FETCH="1", GIT_ALLOW_PROTOCOL=""))


def csv_file(path: Path, rows: list[dict], fields: list[str]) -> None:
    with path.open("x", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=fields)
        w.writeheader()
        for row in rows:
            w.writerow({k: json.dumps(row.get(k), ensure_ascii=False, separators=(",", ":"))
                        if isinstance(row.get(k), (dict, list)) else row.get(k, "") for k in fields})


def ingredient_key(obj) -> str:
    if isinstance(obj, str): return obj
    if isinstance(obj, list): return " OR ".join(ingredient_key(x) for x in obj)
    if "item" in obj: return obj["item"]
    if "tag" in obj: return "#" + obj["tag"]
    if "fluid" in obj: return obj["fluid"] + f" {obj.get('amount', '?')}mB"
    return json.dumps(obj, sort_keys=True, ensure_ascii=False)


def inputs(recipe: dict) -> list[dict]:
    shape = recipe.get("assembly", recipe)
    if "pattern" in shape:
        counts = Counter("".join(shape["pattern"]).replace(" ", ""))
        return [{"ingredient": ingredient_key(shape["key"][key]), "count": n} for key, n in sorted(counts.items())]
    if "ingredients" in shape:
        counts = Counter(ingredient_key(x) for x in shape["ingredients"])
        return [{"ingredient": key, "count": n} for key, n in sorted(counts.items())]
    if "ingredient" in shape: return [{"ingredient": ingredient_key(shape["ingredient"]), "count": 1}]
    if "input" in shape: return [{"ingredient": ingredient_key(shape["input"]), "count": 1}]
    return []


def outputs(recipe: dict) -> list[dict]:
    shape = recipe.get("assembly", recipe)
    raw = shape.get("results", [shape["result"]] if "result" in shape else [])
    result = []
    for item in raw:
        if isinstance(item, str): item = {"id": item}
        chance = item.get("chance", item.get("chance_percent", 100) / 100)
        count = item.get("count", 1)
        result.append({"item": item.get("id", item.get("item", item.get("fluid", "?"))),
                       "count": count, "chance": chance, "expected_count": count * chance})
    return result


def success_cdf(n: int, target: int, chance: float) -> float:
    """P(at least target independent successes in n trials), stable for this workbook."""
    if n < target: return 0.0
    failed = sum(math.exp(math.lgamma(n + 1) - math.lgamma(k + 1) - math.lgamma(n - k + 1)
                          + k * math.log(chance) + (n - k) * math.log1p(-chance))
                 for k in range(target))
    return min(1.0, max(0.0, 1 - failed))


def stopping_summary(requirements: list[tuple[int, float]]) -> dict:
    # Independent recipe result rolls make the joint completion CDF their product.
    mean = 0.0
    qs = {}
    for n in range(10000):
        cdf = math.prod(success_cdf(n, count, chance) for count, chance in requirements)
        mean += 1 - cdf
        for q in (.05, .5, .95):
            if str(q) not in qs and cdf >= q: qs[str(q)] = n
        if cdf >= 1 - 1e-12 and n > max(x[0] for x in requirements): break
    return {"requirements": requirements, "expected_inputs": mean,
            "p05_inputs": qs["0.05"], "median_inputs": qs["0.5"], "p95_inputs": qs["0.95"],
            "interpretation": "Central 90% stopping-input interval, not guaranteed bounds; no finite worst case."}


def expected_results(recipe: dict) -> Counter:
    result = Counter()
    for out in outputs(recipe):
        result[out["item"]] += out["expected_count"]
    return result


def finished_results(raw: Counter, namespace: str) -> Counter:
    """Existing automatic packing/washing equivalents; exclude finishing latency."""
    packing = {
        f"{namespace}:quartz_chips": ("minecraft:quartz", 1/4),
        f"{namespace}:luminous_grit": ("minecraft:glowstone_dust", 1/4),
        f"{namespace}:lapis_concentrate": ("minecraft:lapis_lazuli", 1/4),
        f"{namespace}:clay_dust": ("minecraft:clay_ball", 1/4),
        **{f"{namespace}:{metal}_fines": (f"{owner}:{metal}_ingot", 2/9)
           for metal, owner in (("iron", "minecraft"), ("copper", "minecraft"),
                                    ("zinc", "create"), ("gold", "minecraft"), ("tin", namespace))},
    }
    result = Counter()
    for item, count in raw.items():
        name, scale = packing.get(item, (item, 1))
        result[name] += count * scale
    return result


def rate_model(recipes: list[dict], advanced_source: str, config_source: str,
               java: str, namespace: str, original: bool) -> tuple[list[dict], dict]:
    rates = []
    def add(machine, mode, rpm, output, rate, formula, source, notes=""):
        rates.append(dict(machine=machine, mode=mode, rpm=rpm, output=output,
                          expected_per_minute=round(rate, 8), formula=formula,
                          source=source if "/" in source else java+source, notes=notes))
    by_id = {row["id"]: row["raw"] for row in recipes}
    sifting = [row for row in recipes if row["type"] == namespace + ":refinery_sifting"]
    def tier(row):
        name = row["raw"]["mesh"].split(":", 1)[1].removesuffix("_mesh")
        return (MESH_ORDER.index(name) if name in MESH_ORDER else len(MESH_ORDER), name)
    gravel_meshes = sorted((r for r in sifting if r["raw"]["input"] == "minecraft:gravel"), key=tier)
    if original:
        gravel_meshes = []  # Fixed four-mesh model below.
    highest_active = "bestSiftingRecipe" in advanced_source
    pipelined = "class SourceLane" in advanced_source
    efficiency_match = re.search(r'\.defineInRange\("advancedRefinery\.sourceEfficiency"\s*,\s*([0-9.]+)', config_source)
    efficiency = float(efficiency_match[1]) if efficiency_match else 1.0
    gravel_base = expected_results(by_id["create:crushing/gravel"])
    cobble_time = by_id["create:milling/cobblestone"].get("processing_time", 250)
    sand_time = by_id[namespace + ":milling/sand"].get("processing_time", 250)
    gravel_time = by_id["create:crushing/gravel"].get("processing_time", 250)
    deep_time = by_id[namespace + ":crushing/cobbled_deepslate"].get("processing_time", 250)
    manual_profiles = any(r["raw"]["input"] == "minecraft:cobblestone" for r in sifting)
    if original:
        add("Hand sifting", "4 cobble per rinse", "manual", "andesite", 30, "1200 / 40", "HandSifting.java",
            "Cooldown bound; excludes mining and setup; also 30 iron nuggets/min.")
    elif manual_profiles:
        for row in sifting:
            recipe = row["raw"]
            for output, each in expected_results(recipe).items():
                add("Hand sifting", f'{recipe["mesh"]}; 4 {recipe["input"]} per rinse', "manual", output,
                    30*each, f"1200 / 40 * {each:.12g}", row["source"],
                    "One shared 40-tick cooldown; four matching feed blocks per roll. Excludes Mining bonuses, material gathering and setup.")
    else:
        add("Hand sifting", "4 cobble per rinse", "manual", "andesite", 30, "1200 / 40", "HandSifting.java", "Historical Fiber-only recipe; excludes Mining bonuses and setup; also 30 iron nuggets/min.")
    for rpm in (8, 16, 32, 64, 128, 256):
        for core, work in (("cobblestone", 2048), ("deepslate", 3072), ("netherrack", 1024), ("obsidian", 8192)):
            add("Cobble Crucible", core, rpm, core, 1200*rpm/work,
                f"1200 * RPM / {work}", "CobbleCrucibleEntity.java", "Fractional drill work retained; core durations in CrucibleCore.java.")
        mill_speed = max(1, min(512, math.floor(rpm / 16)))
        stage_ticks = 1 + math.ceil(max(cobble_time, sand_time) / mill_speed)
        finish_ticks = 1 + max(1, gravel_time // 20)
        basic = 1200 / max(stage_ticks, finish_ticks)
        add("Quarry Refinery", "Full line", rpm, "cobble charges", basic,
            "1200 / max(1 + ceil(250 / clamp(floor(RPM/16),1,512)), 13)", "QuarryRefineryEntity.java", "Two stages pipelined; one-item roll charge; no backpressure; supplied input.")
        add("Milling Column", "Any 250-time pipelined route", rpm, "completed charges", 1200/stage_ticks,
            "1200 / (1 + ceil(250 / clamp(floor(RPM/16),1,512)))", "MillingColumnEntity.java", "Steady throughput; initial pipeline latency excluded.")
        if original:
            # December 12 workbook (489d2072) predates recipe-derived rates.
            cobble = 1200 / math.ceil((2048 + 3*250*12.5) / rpm)
            deep = 1200 / math.ceil((3072 + 250*12.5) / rpm)
            cobble_formula, deep_formula = "1200 / ceil(11423/RPM)", "1200 / ceil(6197/RPM)"
            source_notes = "Serial summed work; work remainder reset at completion."
        elif pipelined:
            cobble = 1200 * efficiency / max(2048/rpm, stage_ticks, finish_ticks)
            deep = 1200 * efficiency / max(3072/rpm, 1 + max(1, deep_time // 20))
            cobble_formula = f"1200 * {efficiency} / max(2048/RPM, mill ticks, roll ticks)"
            deep_formula = f"1200 * {efficiency} / max(3072/RPM, roll ticks)"
            source_notes = "Primed steady pipeline, default configured source efficiency, bare drive; cold-start latency and backpressure excluded."
        else:
            cobble_work = 2048 + (cobble_time + sand_time + gravel_time)*12.5
            deep_work = 3072 + deep_time*12.5
            cobble = 1200 / math.ceil(cobble_work / rpm)
            deep = 1200 / math.ceil(deep_work / rpm)
            cobble_formula = f"1200 / ceil({cobble_work}/RPM)"
            deep_formula = f"1200 / ceil({deep_work}/RPM)"
            source_notes = "Historical serial summed work; work remainder reset at completion."
        add("Advanced Refinery", "Cobble lane", rpm, "cobble charges", cobble, cobble_formula, "AdvancedRefineryEntity.java", source_notes)
        add("Advanced Refinery", "Deepslate lane", rpm, "deepslate charges", deep, deep_formula, "AdvancedRefineryEntity.java", "" if original else source_notes)
        add("Advanced Refinery", "Deepslate lane", rpm, "redstone equivalents", deep*1.2/4, "deepslate charges * 1.2 / 4", "AdvancedRefineryEntity.java", "Packing needs groups of four grit.")
        if original:
            add("Advanced Refinery", "Any meshes", rpm, "each of iron/copper/zinc ingots", cobble*2/9,
                "cobble charges * 2 / 9", "AdvancedRefineryEntity.java",
                "Washing and heating kept supplied; batch delay and final residues excluded.")
            for output, each in (("quartz", .25/4), ("glowstone dust", .25/4), ("lapis", .25*1.2/4),
                                 ("tin ingots", .25*2/9), ("gold ingots", .25*.3*2/9), ("coal dust", .7+.25*.25),
                                 ("flint", .1+.25*.25), ("clay balls", .25+.05)):
                add("Advanced Refinery", "All four meshes", rpm, output, cobble*each,
                    f"cobble charges * {each:.12g}", "AdvancedRefineryEntity.java",
                    "Equal cyclic mesh duty; all enabled, no blocking, long-run expectation.")
        for row in gravel_meshes:
            payout = expected_results(row["raw"])
            for output, each in payout.items():
                add("Quarry Refinery", row["mesh"], rpm, output, basic*each,
                    f"gravel charges * {each:.12g}", row["source"], "The installed reusable mesh replaces the final mixed-metal roll.")
            for output, each in finished_results(gravel_base + payout, namespace).items():
                add("Advanced Refinery", f'Active {row["mesh"]}', rpm, output, cobble*each,
                    f"cobble charges * {each:.12g}", row["source"],
                    "Base crushing plus one complete mesh roll. Finished equivalents assume supplied washing/heat; batch delay and final residues excluded.")
        if gravel_meshes:
            if highest_active:
                all_mesh_yield = expected_results(gravel_meshes[-1]["raw"])
                mode = f'All {len(gravel_meshes)} meshes; active {gravel_meshes[-1]["mesh"]}'
                notes = "Highest usable fitted tier handles each charge; lower tiers do not dilute its cumulative yield."
            else:
                all_mesh_yield = Counter()
                for row in gravel_meshes:
                    for output, each in expected_results(row["raw"]).items():
                        all_mesh_yield[output] += each / len(gravel_meshes)
                mode = f"All {len(gravel_meshes)} meshes"
                notes = "Historical equal cyclic duty across occupied bays; derived from this revision's gravel mesh recipes."
            for output, each in finished_results(gravel_base + all_mesh_yield, namespace).items():
                add("Advanced Refinery", mode, rpm, output, cobble*each,
                    f"cobble charges * {each:.12g}", "AdvancedRefineryEntity.java",
                    notes + " Clear output and supplied finishing; long-run expected finished equivalents.")
        for core, drill, melt, yield_mb in (("cobblestone",2048,4096,125), ("deepslate",3072,6144,125),
                                          ("netherrack",1024,2048,125), ("obsidian",8192,8192,250)):
            for heat in (1,2,4,8):
                tick_interval = max(drill, melt/heat) / rpm
                add("Lava Well", f"{core}; heat multiplier {heat}", rpm, "buckets of lava", 1200/tick_interval*yield_mb/1000,
                    f"1200 * {yield_mb}/1000 / max({drill}/RPM,{melt}/(RPM*{heat}))", "LavaWellEntity.java", "Steady drill/melt pipeline; ignores discrete transfer and startup latency.")
    for size in (1,16,17,32,33,48,49,64):
        ticks = math.ceil((150*(1+(size-1)//16)+3)/4)
        add("Hydraulic Washing Chamber", f"batch of {size}", "any running", "input items", 1200*size/ticks,
            "1200*n / ceil((150*(1+floor((n-1)/16))+3)/4)", "HydraulicWashingChamberEntity.java", "Default fan time 150; one batch-exposure interval; excludes admission/collection/I/O; RPM does not shorten this chamber interval.")
    stopping = {
        "five_gold_fines_for_one_manual_washed_ingot": stopping_summary([(5,.3)]),
        "nine_gold_fines_for_two_automatic_washed_ingots": stopping_summary([(9,.3)]),
        "sixty_four_coal_dust_crushing": stopping_summary([(64,.7)]),
        "sixty_four_coal_dust_milling": stopping_summary([(64,.1875)]),
        "diamond_carbon_and_flint_from_crushed_gravel": stopping_summary([(64,.7),(8,.1)]),
        "notes": "The 30% gold stopping models apply to Copper, and to any cumulative tier retaining that chance without a guaranteed gold output. Gold/Diamond guarantee at least one fine per active charge in the six-tier ladder. Historical round-robin selection spreads charges across occupied bays; current highest-tier selection does not. Diamond-carbon estimates use base crushing only and exclude quartz, fuel, heat and crafting. Loaded datapack changes invalidate these baseline probabilities.",
    }
    if original:
        stopping["notes"] = ("Gold uses only copper-mesh charges. Diamond excludes quartz, pellet-smelting fuel, "
                             "heat and crafting. Mesh rotation multiplies the required total source charges. "
                             "Loaded datapack changes invalidate these baseline probabilities.")
    return rates, stopping


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default=BASELINE)
    parser.add_argument("--out", type=Path, default=ROOT/"docs/audits")
    parser.add_argument("--prefix", help="Output filename prefix; current refs default to their commit hash, preserving the dated historical audit")
    args = parser.parse_args()
    ref = git("rev-parse", "--verify", "--end-of-options", args.ref + "^{commit}").strip()
    tree = git("ls-tree", "-r", "--name-only", ref).splitlines()
    paths = set(tree)
    original = ref == BASELINE
    root, namespace, package = ("coppermine", "coppermine", "zythis/coppermine") if (
        "coppermine/src/main/java/dev/zythis/coppermine/IntegrationPlan.java" in paths
    ) else ("demo", "mycraft", "mycraft/copperline")
    java = f"{root}/src/main/java/dev/{package}/"
    data = f"{root}/src/main/resources/data/"
    profile_root = data + namespace + "/industrial_profiles/"

    @lru_cache(maxsize=24)
    def source(path):
        if path not in paths:
            raise ValueError(f"{ref}: missing audit source {path}")
        return git("show", f"{ref}:{path}")

    def advancement(key):
        if not isinstance(key, str) or ":" not in key:
            return False
        owner, path = key.split(":", 1)
        return f"{data}{owner}/advancement/{path}.json" in paths

    facts = mastery_facts(java, namespace, source, advancement)
    overlays = {}
    def read(path): return json.loads(source(path))
    def url(path): return REPO+ref+"/"+path
    chapters=[]; quests=[]; recipes=[]; plans=[]
    for path in tree:
        if path.startswith(root + "/content/chapters/") and path.endswith(".json"):
            chapter=read(path);chapters.append({k:v for k,v in chapter.items() if k!="quests"}|{"source":path})
            for q in chapter["quests"]:
                quests.append(dict(id=chapter["id"]+"."+q["id"], chapter=chapter["id"],title=q["title"],
                                   requires=q.get("requires",[]), tasks=q.get("tasks",[]),facts=q.get("facts",[]),
                                   rewards=q.get("rewards",[]), optional=q.get("optional",False),source=path,url=url(path),authored=q))
        if path.startswith(profile_root) and path.endswith(".json"):
            profile, ns, relative = path[len(profile_root):].split("/", 2)
            if profile == "normal":
                raise ValueError(f"Unexpected Normal overlay: {path}")
            recipe = read(path)
            base = f"{data}{ns}/recipe/{relative}"
            # External base recipes (e.g. Create's mechanical crafter) are
            # not in this tree. Never treat them as profile-only additions.
            if base in paths or ns == namespace or recipe["type"] == namespace + ":integration":
                check_replacement(read(base) if base in paths else None, recipe, path, namespace)
            changes = overlays.setdefault(profile, {})
            if recipe["type"] == namespace + ":integration":
                plan_facts(recipe, facts, advancement, path)
                plan = {"requires": recipe["requires"], "source": path}
                changes[ns + ":" + relative[:-5]] = plan
        elif path.startswith(data) and "/recipe/" in path and path.endswith(".json"):
            ns, rel=path[len(data):].split("/recipe/",1)
            recipe=read(path)
            row=dict(id=ns+":"+rel[:-5],type=recipe["type"],inputs=inputs(recipe),outputs=outputs(recipe),
                     processing_time=recipe.get("processing_time",recipe.get("cookingtime","")),
                     heat=recipe.get("heat_requirement",""),mesh=recipe.get("mesh",""),
                     requires=recipe.get("requires",[]),receipt=recipe.get("receipt",""),source=path,url=url(path),raw=recipe)
            recipes.append(row)
            if row["type"] == namespace + ":integration":
                plans.append({k:row[k] for k in ("id","inputs","outputs","requires","receipt","source","url")}
                             |{"facts":plan_facts(recipe, facts, advancement, path)})
    shop=read(data + namespace + "/copperline/shop.json")
    offers=[o|{"source":data + namespace + "/copperline/shop.json", "url":url(data + namespace + "/copperline/shop.json")} for o in shop["offers"]]
    # Authoring links are a distinct graph, not recipe unlocks.
    qids={q["id"] for q in quests}
    missing=[(q["id"],p) for q in quests for p in q["requires"] if p not in qids]
    if missing: raise ValueError(f"Missing quest references: {missing}")
    by_id={q["id"]:q for q in quests};active=set();visited=set()
    def visit(key):
        if key in active: raise ValueError(f"Quest cycle at {key}")
        if key in visited:return
        active.add(key)
        for dep in by_id[key]["requires"]:visit(dep)
        active.remove(key);visited.add(key)
    for key in by_id:visit(key)
    advanced_source = source(java + "AdvancedRefineryEntity.java")
    config_path = java + "CopperlineConfig.java"
    config_source = git("show", f"{ref}:{config_path}") if config_path in tree else ""
    rates,stopping=rate_model(recipes, advanced_source, config_source, java, namespace, original)
    inventory={"baseline_commit":ref,"source_url":REPO+ref,"date":git("show", "-s", "--format=%cs", ref).strip(),
               "scope":"Pack-authored source only. Native Create/Minecraft registry recipes are outside this count. Authored quests exclude generated Ada shop cards. All recipe yields and mesh-selection behavior are pinned to the selected revision.",
               "counts":{"chapters":len(chapters),"quests":len(quests),"recipes":len(recipes),"integration_plans":len(plans),"shop_offers":len(offers),"recipe_types":dict(sorted(Counter(r["type"] for r in recipes).items()))},
               "mastery_facts":facts,"chapters":chapters,"quests":quests,"recipes":recipes,"integration_plans":plans,"shop_offers":offers,
               "model_assumptions":["20 TPS, loaded chunks, stable power, no pauses, full fluid reserve, clear output and sustained inputs", "Create processing durations and result probabilities from baseline JSON; single-fan time assumed 150", "Rates are source-derived ideals or long-run expectations, not measured production", "Native recipes, server configs, external datapacks, first-use setup and I/O may change outcomes"],
               "rates":rates,"stopping_models":stopping}
    if original:
        inventory["scope"] = ("Pack-authored source only. Native Create/Minecraft registry recipes are outside this count. "
                              "Authored quests exclude generated Ada shop cards. Baseline graph precedes the narrow "
                              "quest visibility fix described in the accompanying audit.")
    else:
        if java + "IndustrialProfile.java" in paths:
            modes = re.search(r"enum IndustrialProfile\s*\{([^;]+);", source(java + "IndustrialProfile.java"))
            if not modes or set(re.findall(r"\b([A-Z]+)\s*\(", modes[1])) != {
                    mode.upper() for mode in ("normal", *overlays)}:
                raise ValueError("IndustrialProfile modes and recipe packs differ")
        inventory["integration_profiles"] = profile_summary(plans, overlays)
        inventory["scope"] += (" Counts and rates describe the base pack. Profile requirements include replacements. "
                               "A mastery fact identifies personal proof, not team completion or a reward collection.")
    prefix = args.prefix or (PREFIX if ref == BASELINE else "progression-" + ref[:12])
    if Path(prefix).name != prefix or not prefix:
        parser.error("Choose a plain filename prefix")
    if prefix == PREFIX and args.out.resolve() == ROOT / "docs/audits":
        parser.error("Preserve the original workbook. Use --out with a fresh directory.")
    for suffix in ("inventory.json", "quests.csv", "plans.csv", "recipes.csv", "shop.csv", "rates.csv"):
        target = args.out / f"{prefix}-{suffix}"
        if target.exists() or target.is_symlink():
            parser.error(f"Report already exists at {target}. Choose a fresh --out.")
    args.out.mkdir(parents=True,exist_ok=True)
    with (args.out / f"{prefix}-inventory.json").open("x", encoding="utf-8", newline="\n") as output:
        output.write(json.dumps(inventory, indent=2, ensure_ascii=False) + "\n")
    csv_file(args.out/f"{prefix}-quests.csv",quests,["id","chapter","title","requires","tasks","facts","rewards","optional","source","url"])
    csv_file(args.out/f"{prefix}-plans.csv",plans,["id","inputs","outputs","requires","facts","receipt","source","url"])
    csv_file(args.out/f"{prefix}-recipes.csv",recipes,["id","type","inputs","outputs","processing_time","heat","mesh","requires","receipt","source","url"])
    csv_file(args.out/f"{prefix}-shop.csv",offers,["id","shelf","name","item","count","cost","unlock","requirement","source","url"])
    csv_file(args.out/f"{prefix}-rates.csv",rates,["machine","mode","rpm","output","expected_per_minute","formula","source","notes"])
    print(json.dumps(inventory["counts"],indent=2))
    print(json.dumps(stopping,indent=2))

if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Progression audit failed: {error}")
