# Checking progression before a release

Use these checks when changing a lesson, recipe, trade, provider or quest compiler input. [#626](https://github.com/zekenaulty/Coppermine/issues/626) follows the [capability audit](../capabilities/systems.md#research-tools-and-known-failures). The observations below use [7a71811d](https://github.com/zekenaulty/Coppermine/tree/7a71811d) with Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. Recheck the model when a source form or dependency changes.

## Run the checks

Use one Bash session at the repository root with Python 3.11 or newer and a local Git history. Use the updated scripts with the **same full commit** for each report. The Git readers exclude uncommitted changes. The quest compiler and Gradle comparison below use the working tree.

```sh
set -eu
rev=$(git rev-parse HEAD)
out=$(mktemp -d)
python3 scripts/audit_progression.py --ref "$rev" --out "$out/plans"
python3 scripts/audit_village_progression.py --ref "$rev" --out "$out/trades"
python3 scripts/audit_production.py --ref "$rev" > "$out/routes.json"
python3 scripts/audit_integrations.py --ref "$rev"
python3 scripts/audit_quest_graph.py --ref "$rev" > "$out/book.json"
python3 -m unittest discover -s scripts -p 'audit_*_test.py' -v
python3 scripts/quests.py check
```

Keep the workbook and trade exports in fresh directories. A rerun against existing report names must refuse to overwrite them. Preserve the original [rate assumptions](progression-2026-12-12.md) and [trade evidence](village-progression-2026-12-12.md). With those commits available locally, verify all eight historical files.

```sh
python3 scripts/audit_progression.py --ref 4f52bac6 --out "$out/old-plans"
python3 scripts/audit_village_progression.py --ref 03f3bab30b0f --out "$out/old-trades"
for suffix in inventory.json plans.csv quests.csv rates.csv recipes.csv shop.csv; do
    file="progression-2026-12-12-$suffix"
    cmp "$out/old-plans/$file" "docs/audits/$file"
done
for file in quests.csv source-inventory.json; do
    cmp "$out/old-trades/$file" "docs/audits/village-progression-2026-12-12/$file"
done
```

These comparisons passed. The old workbook uses four meshes and the original rates. The old trade report uses literal arrays. The current inventory covers base recipes and selected profile overrides. Its rates are conditional estimates at 20 TPS. Never use this report alone as evidence of live throughput.

## Read the reports

**Plans.** The old script stopped at `KeyError: 'gear_train'`. [The repair](../../scripts/audit_progression.py) follows [IntegrationPlan.Mastery](../../coppermine/src/main/java/dev/zythis/coppermine/IntegrationPlan.java) to literal advancement paths and Java string constants, checks advancement and fabrication receipt files and compares profile replacements with their checked-in base type, receipt and product. Unknown requirements, unsupported declarations and mismatches fail. The report cannot see the server's actual pack order or validate a replacement against an external mod JAR.

| Source | Chapters | Authored quests | Base recipes | Integration plans | Plans requiring gear_train |
|---|---:|---:|---:|---:|---:|
| 4f52bac6 | 9 | 108 | 202 | 30 | 0 |
| fc7c0a37 | 14 | 176 | 405 | 55 | 14 |
| 7a71811d | 14 | 179 | 412 | 59 | 14 |

All 14 Compound Gearbox plan IDs stayed the same between the last two revisions. [GearTrain.LESSON](../../coppermine/src/main/java/dev/zythis/coppermine/GearTrain.java) is `coppermine:hydraulics/gear_train`. A gear train ingredient alone establishes no lesson. The four new plans are the electric kiln heater and Concentrated, Master and Radiant fuel generators. The transit node uses shaped crafting. The [cross-check](../../scripts/audit_progression_test.py) compares every effective requirement list with the quest compiler. At `7a71811d` all four profiles had 59 plans. Easy omits the crusher grit and quarry fines trials on Refinery Works, leaving 13 distinct requirements versus 15 elsewhere.

**Quest evidence.** See [#281](https://github.com/zekenaulty/Coppermine/issues/281) and [#434](https://github.com/zekenaulty/Coppermine/issues/434). Distinguish a player's saved fabrication knowledge, the team's completed task and the recipient of a shared reward. A prior maker or a fabrication receipt can restore knowledge. Receipt migration excludes the two machine trials. A checkmark, an item in team inventory and a witnessed four-stone kiln delivery answer different questions. Check completion before claim readiness, then require a matching successful server receipt to name a collector. Keep [legacy team claims](../../.agents/learning/records/ftb-quest-progress-and-claim-witnesses.json) anonymous.

**Trades.** The original village report stopped at “No auditable START array”. [The reader](../../scripts/audit_village_progression.py) now follows [TradeRanks](../../coppermine/src/main/java/dev/zythis/coppermine/TradeRanks.java), rank calculations, odds accessors and player rolls. Mining, Harvest and Builder share 40 ranks from 0 to 624,500 marks. Manual base denominators stop changing at rank 10. Mining goes from 16 to 5, Harvest and Builder from 14 to 4. The Project Table subtracts three with a floor of two. A base denominator of five means one chance in five before talents and dry streaks. The report found 55 Builder milestones worth 1,068 marks and seven Line Fitter trade definitions. Login backfill and an observed new grant have different XP rules. Merchant XP is separate. Named rewards in the export are base values. Check the [profile table](../quest-rewards.md) before judging a payment.

## Check whether a player can start production

[The route checker](../../scripts/audit_production.py) follows the existing Integrated Kiln and the [first Foundry bedplate](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8098339881). Select one profile with `--profile expert` or omit it for all four. Each route needs every listed input. Alternate producers and ingredient choices supply separate routes. Follow the output's `chain` from target to cited sources. An unproved target exits nonzero.

1. Start with replenishable Default Survival stock and capabilities in `workshop`. Assume access to a clear, loaded site, ordinary crafting and smelting, wood and wheat, fuel, water and a flowing current, gathered stone materials and sand, and mined and smelted iron, copper and zinc. No team gifts, shop orders, quest rewards or prior proof. Vanilla conversions and selected Create operations are reviewed inputs. Recheck the [Create fixture](../../scripts/fixtures/industrial_sources.json), basin, casing, tags and native conversions on upgrades.
2. Add products until no route with all inputs available adds anything. This gives a finite witness for each **reachable** target. Repeat allowing every unresolved source outside the listed closed set. A result possible only in this optimistic pass is **unknown**. Unexpanded tags, native recipes and external supplies stay open. A target still impossible is **blocked within the stated challenge**. A cycle by itself gives no verdict.
3. The kiln proof assumes a valid furnace, downward hopper, single chest, permission, copper inspection, four smelts and four untouched deliveries. It is independent of simply owning the machine. The Foundry check now reads the [controller](../../coppermine/src/main/resources/data/coppermine/recipe/integration/industrial_foundry.json), [supports](../../coppermine/src/main/resources/data/coppermine/recipe/foundry_support.json) and [mold](../../coppermine/src/main/resources/data/coppermine/recipe/bed_mold.json) from the selected revision. The route includes the personal kiln proof, a driven press, cold basin, meshes, Project Table, liners, fresh Casting Bench, hearth and quench. The receiver can use a furnace. The Advanced Refinery enters only at [installation](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8092375225).
4. [Negative controls](../../scripts/audit_production_test.py) add the bedplate itself or an Advanced Refinery to each controller, support, liner or mold recipe in turn. Every altered route should block. Removing metered heat still permits dry commissioning. The checker assumes working station actions and replenishable stock. Verify actual fabrication, metering, consumption and recovery in game.

**Reversible recipes.** The native `minecraft:iron_block` and `minecraft:iron_ingot_from_iron_block` pair connects nine ingots and one block. Either supplied batch works. Neither produces first iron in a closed fixture. [The existing anvil test](../../coppermine/src/testmod/java/dev/zythis/coppermine/WorkshopPlanningGameTests.java#L148-L167) checks an underfunded order starting with a block and three nuggets. It does not trace the owner's nine-ingot case. The [#587 wishlist](https://github.com/zekenaulty/Coppermine/issues/587#issuecomment-8086678969) proposes a runtime check with constant demand, powered equipment and delivery space. Record committed conversions, in-flight material and deliveries until a deadline and through an idle interval. Flag repeated inverse operations without progress even if iron totals match. Check packing, unpacking and a downstream order separately. This audit made no new live observation of oscillation.

## Check incremental compilation

Use Java 21 with the matching Gradle wrapper distribution, plugin cache and client resources prepared by a Coppermine test build. [The comparison](../../scripts/audit_quest_generation.py) invokes the cached Gradle binary offline. It copies only the needed project inputs into temporary directories. It requires an unchanged warm build to skip, removes one file, then compares that task with a build without task history or generated files. Gradle clean alone can leave tracked outputs in place.

```sh
python3 scripts/audit_quest_generation.py expert rewards lessons mesh
```

| Single removal | Original warmed task at 7a71811d | Clean result and repaired warmed task |
|---|---|---|
| Expert kiln override | Skipped, stale Expert text | Falls back to Normal and rewrites Expert instructions |
| Reward table | Skipped, missing file | Restores table |
| Lesson fixture | Skipped, missing file | Restores fixture |
| Iron Mesh recipe | Skipped, invalid inputs | Both reject the missing file |

All three successful pairs matched across 208 files. The [task declarations](../../gradle/guidance.gradle) track recipe inputs, pricing evidence, Builder milestones, English names and both formerly undeclared outputs. Keep `quests.py check` as an independent comparison. Verify a new compiler read by changing only that file in an isolated copy.

Four additional single-file controls in disposable copies also exposed incorrect skips before the repair. Changing BuilderSkill’s kiln milestone from 16 to 17 or replacing English “Fiber Mesh” references with “Audit Fiber Mesh” each changed all four profile language files. Warm and clean results matched on 208 files after the repair. Changing the bucket pricing evidence version to 1.21.0 or removing the pinned 1.21.1 bucket fixture each produced the same rejection in both builds. A combined `compileJava processResources` build also ran artifact preparation ahead of the quest task. All perturbations stayed outside the checkout.

## Check integration wiring

[The integration audit](../../scripts/audit_integrations.py) matched the loader's mixin lists, the literal Gradle test injection and Java files. Common/client counts were 48/4 in main, 0/3 in sorting and 4/0 in GameTests. All four registered Jade providers had English config keys. The check supports the current singleton registrations. Open Jade's config in a development client after a provider change. These static checks cannot prove runtime mixin application or screen rendering.
