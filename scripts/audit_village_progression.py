"""Read a committed Copperline revision and export additive-progression audit evidence.

No Minecraft, save reads, dependencies, network, or generated gameplay-file writes.
Run: python scripts/audit_village_progression.py --ref HEAD --out docs/audits/village-progression-2026-12-12
Counts describe authored cards, not the separately generated supply-shelf cards.
"""
from __future__ import annotations

import argparse
from collections import Counter
import csv
import hashlib
import json
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
JAVA = "coppermine/src/main/java/dev/zythis/coppermine/"
DATA = "coppermine/src/main/resources/data/"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default="HEAD")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()

    def git(*argv):
        return subprocess.check_output(["git", *argv], cwd=ROOT, text=True, encoding="utf-8")

    revision = git("rev-parse", args.ref + "^{commit}").strip()
    paths = git("ls-tree", "-r", "--name-only", revision).splitlines()
    hashes = {}

    def read(path):
        raw = subprocess.check_output(["git", "show", f"{revision}:{path}"], cwd=ROOT)
        hashes[path] = hashlib.sha256(raw).hexdigest()
        return raw.decode("utf-8-sig")

    def load(path):
        return json.loads(read(path))

    def array(source, name):
        match = re.search(r"\b" + re.escape(name) + r"\s*=\s*\{([^}]+)\}", source)
        if not match:
            raise ValueError(f"No auditable {name} array; inspect changed source before reuse")
        return [int(v.strip()) for v in match[1].split(",")]

    reward_catalog = load("coppermine/schema/rewards.json")
    builder = read(JAVA + "BuilderSkill.java")
    milestones = {k: int(v) for k, v in re.findall(r'Map.entry\("([^"]+)",\s*(\d+)\)', builder)}
    rows = []
    chapter_summaries = []
    advancements = {}
    for path in sorted(p for p in paths if p.startswith("coppermine/content/chapters/") and p.endswith(".json")):
        chapter = load(path)
        chapter_rows = []
        for quest in chapter["quests"]:
            facts = sorted({t["value"] for t in quest["tasks"] if t["type"] == "advancement"})
            for fact in facts:
                if fact not in advancements:
                    namespace, key = fact.split(":", 1)
                    adv = load(DATA + namespace + "/advancement/" + key + ".json")
                    marks = milestones.get(key, 0) if namespace == "coppermine" else 0
                    xp = adv.get("rewards", {}).get("experience", 0)
                    advancements[fact] = {
                        "advancement_xp": xp, "building_milestone_marks": marks,
                        "building_event_xp_if_first_observed_grant": (16 if marks >= 18 else 10) if marks and not xp else 0,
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

    skills = {}
    for name in ("MiningSkill", "HarvestSkill", "BuilderSkill"):
        source = read(JAVA + name + ".java")
        skills[name] = {"rank_thresholds": array(source, "START"), "find_odds_denominators": array(source, "ODDS")}
    skills["GolemSkills"] = {"level_thresholds": array(read(JAVA + "GolemSkills.java"), "THRESHOLDS")}
    skills["OmniTool"] = {"level_thresholds": array(read(JAVA + "OmniTool.java"), "LEVELS")}
    read(JAVA + "CopperlineConfig.java")
    exploration = read(JAVA + "ExplorationSkill.java")
    skills["ExplorationSkill"] = {"charted_chunk_thresholds": array(exploration, "THRESHOLDS")}
    fitter = read(JAVA + "LineFitter.java")
    trade_matches = re.findall(r'tiers.get\((\d)\).add\(exchange\((.+?),\s*(\d+),\s*(.+?),\s*(\d+),\s*(\d+),\s*(\d+)\)\)', fitter)
    if not trade_matches:
        raise ValueError("Line Fitter trade source changed; inspect before reusing extraction")
    trades = [{"level": int(level), "input_source_expression": inp, "input_count": int(cost),
               "output_source_expression": out, "output_count": int(count), "uses": int(uses),
               "villager_xp_parameter": int(xp)} for level, inp, cost, out, count, uses, xp in trade_matches]
    shop = load(DATA + "coppermine/copperline/shop.json")
    compiler = read("scripts/quests.py")
    schema = load("coppermine/schema/chapter.schema.json")
    for path in ("ExplorationSettlements.java", "ExplorationSites.java", "SurveyStructure.java", "HubContent.java",
                 "AbstractMechanicalGolemEntity.java", "GardenerGolemEntity.java", "ArtisanGolemEntity.java"):
        read(JAVA + path)
    load(DATA + "coppermine/data_maps/item/omni_treatment.json")
    injection_paths = [p for p in paths if p.startswith(DATA + "minecraft/worldgen/template_pool/village/")]
    models = [p.removeprefix("coppermine/src/main/resources/assets/coppermine/models/item/").removesuffix(".json")
              for p in paths if p.startswith("coppermine/src/main/resources/assets/coppermine/models/item/") and p.endswith(".json")]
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
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / "source-inventory.json").write_text(json.dumps(snapshot, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    fields = ["quest", "title", "source", "requires", "evidence_types", "named_item_rewards", "direct_advancement_rewards", "dependents", "journal"]
    with (args.out / "quests.csv").open("w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        for row in rows:
            writer.writerow({k: json.dumps(row[k], ensure_ascii=False, separators=(",", ":")) if isinstance(row[k], (list, dict)) else row[k] for k in fields})
    print(json.dumps({"revision": revision, "totals": snapshot["totals"], "chapters": chapter_summaries}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
