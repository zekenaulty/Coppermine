"""Read a committed Copperline revision and export additive-progression audit evidence.

No Minecraft, save reads, dependencies, network, or generated gameplay-file writes.
Run python3 scripts/audit_village_progression.py --ref HEAD --out .local/village-audit
Choose a fresh output directory. Existing reports are preserved.
Counts describe authored cards, not the separately generated supply-shelf cards.
"""
from __future__ import annotations

import argparse
from collections import Counter
import csv
from functools import cache
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
GIT_ENV = dict(os.environ, GIT_NO_LAZY_FETCH="1", GIT_ALLOW_PROTOCOL="")


def compact_java(source):
    """Keep resource IDs and remove comments, prose and whitespace before checking known source forms."""
    def token(match):
        if match[0].startswith('"'):
            return match[0] if re.fullmatch(r'"[a-z0-9_./-]*"', match[0]) else '""'
        return ""

    return re.sub(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/|\s+',
                  token, source, flags=re.S)


def one(pattern, source, description):
    matches = re.findall(pattern, source)
    if len(matches) != 1:
        raise ValueError(f"Expected exactly one supported {description}, found {len(matches)}")
    return matches[0]


def array(source, field):
    expr = one(rf"staticfinal(?:int|long)\[\]{field}=([^;]+);", source, field)
    if not re.fullmatch(r"\{(?:0|[1-9][0-9]*)(?:,(?:0|[1-9][0-9]*))*,?\}", expr):
        raise ValueError(f"Unsupported {field} array expression {expr}")
    values = list(map(int, expr[1:-1].rstrip(",").split(",")))
    if field == "ODDS":
        if min(values) < 1:
            raise ValueError("ODDS denominators must be positive")
    elif values[0] != 0 or any(a >= b for a, b in zip(values, values[1:])):
        raise ValueError(f"{field} must start at zero and increase strictly")
    return values


def check_player_rolls(name, source, denominator, java):
    # Mining has two player rolls (breaking and panning). Exclude the separate golem overloads.
    rolls = [roll for roll in re.findall(r"booleanfind=([^;]+);", source)
             if not roll.startswith("dry>=maxDry||PassiveSkillEffects.find(rand,")]
    if len(rolls) != (2 if name == "MiningSkill" else 1):
        raise ValueError(f"Unexpected {name} player find sites")
    for roll in rolls:
        if roll == f"dry>=maxDry||rand.nextInt({denominator})==0":
            continue
        passive = re.fullmatch(r"dry>=maxDry\|\|PassiveSkillEffects\.find\(p,[^,]+,rand," +
                               re.escape(denominator) + r"(,[^,]+)?\)", roll)
        if not passive:
            raise ValueError(f"Unsupported {name} player find formula")
        effects = java("PassiveSkillEffects")
        # Older revisions rolled in the player method before sharing the random roll with golems.
        bonus = "value(player,node)" + ("+value(player,mastery)" if passive[1] else "")
        check = "returnbonus>0?random.nextDouble()<Math.min(1,1.0/odds+bonus):random.nextInt(odds)==0;"
        if f"doublebonus={bonus};{check}" not in effects and not (
                f"returnfind(random,odds,{bonus});" in effects and
                f"staticbooleanfind(RandomSourcerandom,intodds,doublebonus){{{check}}}" in effects):
            raise ValueError("Unsupported PassiveSkillEffects.find formula")


def trade_skill(name, java):
    """Follow the literal and shared rank implementations, including the player roll sites."""
    source = java(name)
    shared = one(r"staticfinalint\[\]START=([^;]+);", source, name + ".START") == "TradeRanks.START"
    ranks = java("TradeRanks") if shared else source
    thresholds = array(ranks, "START")
    odds = array(source, "ODDS")
    cap = len(thresholds)
    if shared:
        cap = int(one(r"staticfinalintMANUAL_MASTERY=([1-9][0-9]*);", ranks, "TradeRanks.MANUAL_MASTERY"))
        if "staticintmanual(intrank){returnMath.min(MANUAL_MASTERY,rank);}" not in ranks:
            raise ValueError("Unsupported TradeRanks.manual cap formula")
    if cap > len(thresholds) or cap != len(odds):
        raise ValueError(f"{name} has {len(thresholds)} ranks, manual cap {cap}, {len(odds)} ODDS entries")

    rank = one(r"staticintrank\(longn\)\{([^{}]*)\}", source, name + ".rank(long)")
    if shared and rank in ("returnSkillTrees.miningRank(n);", "returnSkillTrees.tradeRank(n);"):
        trees = java("SkillTrees")
        if "miningRank" in rank and "staticintminingRank(longearned){returntradeRank(earned);}" not in trees:
            raise ValueError("Unsupported SkillTrees.miningRank formula")
        if ("staticinttradeRank(longearned){intrank=1;while(rank<TradeRanks.START.length"
                "&&earned>=TradeRanks.START[rank])rank++;returnrank;}") not in trees:
            raise ValueError("Unsupported SkillTrees.tradeRank formula")
    elif rank != "intr=1;while(r<START.length&&n>=START[r])r++;returnr;":
        raise ValueError(f"Unsupported {name}.rank formula")

    result = {"rank_thresholds": thresholds, "find_odds_denominators": odds}
    if shared:
        by_rank = [odds[min(rank, cap) - 1] for rank in range(1, len(thresholds) + 1)]
        result.update(rank_threshold_source="TradeRanks.START", manual_rank_cap=cap,
                      find_odds_denominators_by_rank=by_rank)
    indexed_odds = "ODDS[TradeRanks.manual({})-1]" if shared else "ODDS[{}-1]"
    denominator = indexed_odds.format("r")
    # These accessors were added later. When present they must agree with the actual rolls.
    helper = {"MiningSkill": "pocketOdds", "HarvestSkill": "findOdds", "BuilderSkill": "benchOdds"}[name]
    lookup = indexed_odds.format("rank(marks)")
    if name == "BuilderSkill":
        if f"intodds=projectTable?Math.max(2,{denominator}-3):{denominator};" not in source:
            raise ValueError("Unsupported BuilderSkill Project Table odds formula")
        if shared:
            result["project_table_odds_denominators_by_rank"] = [max(2, v - 3) for v in by_rank]
        lookup = f"Math.max(2,{lookup}-3)"
        denominator = "odds"
    if f"staticint{helper}(" in source and f"staticint{helper}(longmarks){{return{lookup};}}" not in source:
        raise ValueError(f"Unsupported {name}.{helper} formula")
    check_player_rolls(name, source, denominator, java)
    return result


def building_milestones(source, namespace):
    entries = one(r"MILESTONES=Map\.ofEntries\(([^;]+)\);", source, "BuilderSkill.MILESTONES")
    entry = r'Map\.entry\("([a-z0-9_./-]+)",([1-9][0-9]*)\)'
    pairs = re.findall(entry, entries)
    if not pairs or ",".join(f'Map.entry("{k}",{v})' for k, v in pairs) != entries or len(dict(pairs)) != len(pairs):
        raise ValueError("Unsupported or duplicate BuilderSkill.MILESTONES entry")
    checks = (
        "e.getProgressType()!=AdvancementProgressEvent.ProgressType.GRANT||!e.getAdvancementProgress().isDone()",
        f'if(!id.getNamespace().equals("{namespace}"))return;IntegerbonusMarks=MILESTONES.get(id.getPath());',
        "creditMilestone(p,id.getPath(),bonusMarks,e.getAdvancement().value().rewards().experience()==0,true);",
        "creditMilestone(p,entry.getKey(),entry.getValue(),false,false);",
        "if(recorded.getBoolean(key))return;recorded.putBoolean(key,true);",
    )
    if not all(check in source for check in checks):
        raise ValueError("Unsupported BuilderSkill milestone grant or login backfill")
    threshold, high, low = map(int, one(
        r"intxp=payXp\?\(bonusMarks>=([0-9]+)\?([0-9]+):([0-9]+)\):0;[^{}]*"
        r"(?:\{[^{}]*\})?if\(xp>0\)p\.giveExperiencePoints\(xp\);", source, "BuilderSkill milestone XP formula"))

    def event_xp(marks, advancement_xp):
        return (high if marks >= threshold else low) if marks and not advancement_xp else 0

    return {k: int(v) for k, v in pairs}, event_xp


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default="HEAD")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()

    def git(*argv):
        return subprocess.check_output(["git", *argv], cwd=ROOT, text=True, encoding="utf-8", env=GIT_ENV)

    for filename in ("source-inventory.json", "quests.csv"):
        if (args.out / filename).exists():
            parser.error(f"Report already exists at {args.out / filename}. Choose a fresh --out.")
    revision = git("rev-parse", "--verify", "--end-of-options", args.ref + "^{commit}").strip()
    paths = git("ls-tree", "-rz", "--name-only", revision).split("\0")
    layouts = [(module, package, mod_id) for module, package, mod_id in (
        ("coppermine", "dev/zythis/coppermine", "coppermine"),
        ("demo", "dev/mycraft/copperline", "mycraft"),
    ) if f"{module}/schema/rewards.json" in paths]
    if len(layouts) != 1:
        raise ValueError(f"Unknown or ambiguous project layout at {revision}")
    module, package, mod_id = layouts[0]
    resources = f"{module}/src/main/resources/"
    data = resources + "data/"
    item_models = resources + f"assets/{mod_id}/models/item/"
    hashes = {}

    def read(path):
        if path not in paths:
            raise ValueError(f"Missing {path} at {revision}")
        raw = subprocess.check_output(["git", "show", f"{revision}:{path}"], cwd=ROOT, env=GIT_ENV)
        hashes[path] = hashlib.sha256(raw).hexdigest()
        return raw.decode("utf-8-sig")

    def load(path):
        return json.loads(read(path))

    @cache
    def java(name):
        return compact_java(read(f"{module}/src/main/java/{package}/{name}.java"))

    skills = {name: trade_skill(name, java) for name in ("MiningSkill", "HarvestSkill", "BuilderSkill")}
    reward_catalog = load(f"{module}/schema/rewards.json")
    milestones, event_xp = building_milestones(java("BuilderSkill"), mod_id)
    rows = []
    chapter_summaries = []
    advancements = {}
    for path in sorted(p for p in paths if p.startswith(f"{module}/content/chapters/") and p.endswith(".json")):
        chapter = load(path)
        chapter_rows = []
        for quest in chapter["quests"]:
            facts = sorted({t["value"] for t in quest["tasks"] if t["type"] == "advancement"})
            for fact in facts:
                if fact not in advancements:
                    namespace, key = fact.split(":", 1)
                    adv = load(data + namespace + "/advancement/" + key + ".json")
                    marks = milestones.get(key, 0) if namespace == mod_id else 0
                    xp = adv.get("rewards", {}).get("experience", 0)
                    advancements[fact] = {
                        "advancement_xp": xp, "building_milestone_marks": marks,
                        "building_event_xp_if_first_observed_grant": event_xp(marks, xp),
                    }
            tokens = quest.get("rewards", [])
            row = {
                "quest": chapter["id"] + "." + quest["id"], "title": quest["title"], "source": path,
                "tasks": quest["tasks"], "requires": quest.get("requires", []),
                "optional": quest.get("optional", False), "journal": quest.get("journal"),
                "text": quest["text"], "named_item_rewards": {t: reward_catalog[t] for t in tokens},
                "direct_advancement_rewards": {f: advancements[f] for f in facts},
                "has_named_item_reward": bool(tokens),
                "has_direct_advancement_xp": any(advancements[f]["advancement_xp"] for f in facts),
                "has_building_milestone": any(advancements[f]["building_milestone_marks"] for f in facts),
                "evidence_types": sorted({t["type"] for t in quest["tasks"]}),
            }
            rows.append(row)
            chapter_rows.append(row)
        chapter_summaries.append({
            "chapter": chapter["id"], "quests": len(chapter_rows),
            "item_reward_cards": sum(r["has_named_item_reward"] for r in chapter_rows),
            "direct_advancement_xp_cards": sum(r["has_direct_advancement_xp"] for r in chapter_rows),
            "building_milestone_cards": sum(r["has_building_milestone"] for r in chapter_rows),
            "journal_cards": sum(r["journal"] is not None for r in chapter_rows),
        })
    ids = {r["quest"] for r in rows}
    if len(ids) != len(rows):
        raise ValueError("Duplicate authored quest identity")
    for row in rows:
        if set(row["requires"]) - ids:
            raise ValueError(f"Unresolved quest dependency: {row['quest']}")
    dependents = Counter(dep for r in rows for dep in r["requires"])
    for row in rows:
        row["dependents"] = dependents[row["quest"]]

    skills["GolemSkills"] = {"level_thresholds": array(java("GolemSkills"), "THRESHOLDS")}
    skills["OmniTool"] = {"level_thresholds": array(java("OmniTool"), "LEVELS")}
    skills["ExplorationSkill"] = {"charted_chunk_thresholds": array(java("ExplorationSkill"), "THRESHOLDS")}
    fitter = read(f"{module}/src/main/java/{package}/LineFitter.java")
    trade_matches = re.findall(r'tiers.get\((\d)\).add\(exchange\((.+?),\s*(\d+),\s*(.+?),\s*(\d+),\s*(\d+),\s*(\d+)\)\)', fitter)
    if not trade_matches or len(trade_matches) != compact_java(fitter).count("tiers.get("):
        raise ValueError("Line Fitter trade source changed; inspect before reusing extraction")
    trades = [{"level": int(level), "input_source_expression": inp, "input_count": int(cost),
               "output_source_expression": out, "output_count": int(count), "uses": int(uses),
               "villager_xp_parameter": int(xp)} for level, inp, cost, out, count, uses, xp in trade_matches]
    shop = load(data + mod_id + "/copperline/shop.json")
    compiler = read("scripts/quests.py")
    schema = load(f"{module}/schema/chapter.schema.json")
    for path in ("CopperlineConfig.java", "ExplorationSettlements.java", "ExplorationSites.java", "SurveyStructure.java", "HubContent.java",
                 "AbstractMechanicalGolemEntity.java", "GardenerGolemEntity.java", "ArtisanGolemEntity.java"):
        read(f"{module}/src/main/java/{package}/{path}")
    load(data + mod_id + "/data_maps/item/omni_treatment.json")
    injection_paths = [p for p in paths if p.startswith(data + "minecraft/worldgen/template_pool/village/")]
    models = [p.removeprefix(item_models).removesuffix(".json")
              for p in paths if p.startswith(item_models) and p.endswith(".json")]
    snapshot = {
        "revision": revision, "evidence": "committed source only; no installed-client or survival verification",
        "chapters": chapter_summaries,
        "totals": {"authored_chapters": len(chapter_summaries), "authored_quests": len(rows),
                   "item_reward_cards": sum(r["has_named_item_reward"] for r in rows),
                   "named_item_rewards": len(reward_catalog), "shop_offers": len(shop["offers"]),
                   "task_types": dict(Counter(t["type"] for r in rows for t in r["tasks"])),
                   "unique_direct_advancements": len(advancements),
                   "unique_direct_advancements_with_xp": sum(a["advancement_xp"] > 0 for a in advancements.values()),
                   "all_building_milestones": len(milestones), "all_building_milestone_marks": sum(milestones.values()),
                   "authored_unique_building_milestones": sum(a["building_milestone_marks"] > 0 for a in advancements.values()),
                   "authored_unique_building_milestone_marks": sum(a["building_milestone_marks"] for a in advancements.values()),
                   "line_fitter_trade_definitions": len(trades)},
        "skills": skills, "quests": rows, "shop": shop, "line_fitter_trades": trades,
        "all_building_milestones": milestones,
        "compiler_observations": {
            "quest_reward_property_names": sorted(schema["$defs"]["quest"]["properties"]),
            "emits_item_rewards": 'r_id, "type": "item"' in compiler,
            "note": "Reward catalog definitions and compiler currently emit items; marks are separate Java events, not a generic quest reward API.",
        },
        "vanilla_village_pool_override_paths": injection_paths,
        "local_item_model_ids": models,
        "source_sha256": dict(sorted(hashes.items())),
        "limits": [
            "Distinct advancements are counted once in totals; multiple cards can share one native fact.",
            "Building event XP is conditional on first observed advancement completion, not retrospective login backfill.",
            "Item ownership and checkmarks do not prove production, construction or delivery.",
            "No inference of all Java XP effects from advancement JSON; action finds, exploration and trading are separate.",
            "Empty vanilla pool overrides identify no checked-in overrides; inspect Java hooks separately before concluding absence.",
            "Villager XP parameter levels up the merchant; it is not a player trade-rank reward.",
            "Item-model IDs are asset evidence, not a runtime registry verification.",
        ],
    }
    if any("manual_rank_cap" in skill for skill in skills.values()):
        snapshot["limits"].append("Named rewards are base authored values. For profile replacements see "
                                  "docs/quest-rewards.md at this revision and verify the selected bundle.")
        snapshot["limits"].append("Player find denominators describe base rolls at ranks 1 onward. "
                                  "Talents and guaranteed finds after dry streaks can change the outcome.")
    args.out.mkdir(parents=True, exist_ok=True)
    with (args.out / "source-inventory.json").open("x", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(snapshot, ensure_ascii=False, indent=2) + "\n")
    fields = ["quest", "title", "source", "requires", "evidence_types", "named_item_rewards", "direct_advancement_rewards", "dependents", "journal"]
    with (args.out / "quests.csv").open("x", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        for row in rows:
            writer.writerow({k: json.dumps(row[k], ensure_ascii=False, separators=(",", ":")) if isinstance(row[k], (list, dict)) else row[k] for k in fields})
    print(json.dumps({"revision": revision, "totals": snapshot["totals"], "chapters": chapter_summaries}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Village progression audit failed: {error}")
