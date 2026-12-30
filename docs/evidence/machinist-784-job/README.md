# Milling House job and Proving Ground · #784

**The starter job has no linked showcase drawing on `a24a4f520cbf5f30526d557dd630aa750b84b1db`.** Stop at step 1 of the [owner's test](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8205203741). The noticeboard resolves `mill_house` to a Java plan. The linked Schematic Table edits a named structure. There is no template ID connecting the two on this revision.

## Observed in a fresh disposable GameTest world

[Server results](observations.txt) · [All 70 showcase entries](showcase.tsv) · [Probe](MillingJobProbe.java.txt) · [Isolated Gradle setup](measure.gradle.txt)

- A simulated Survival player at `coppermine:village_noticeboard` accepted tier 1 **Milling house** under Public works. The item was one `coppermine:construction_blueprint` named “Commission · Milling house”. Its owner and copy matched the ledger's `BoardJob.Job=mill_house` ticket. Only `Copy` and `Owner` were on the item's custom data.
- Anchoring that sheet facing south gave `ActiveProject.Plan=MILL_HOUSE` and `ActiveProject.Blueprint.Job=mill_house` with the same serial. No personal plot. All 72 guide cells matched the public works plan, including 26 clearance cells. The 4×5×4 envelope (X,Y,Z) has 16 floor samples, 12 posts, 16 roof slabs, one crank and one millstone. The probe measured guide samples only.
- In `coppermine:proving_ground`, all 70 catalog entries resolved in the computed layout. Neither the current nor legacy schematic dictionary held `mill_house`. No structure path ended in that name. The table parses `mill_house` as `coppermine:mill_house`. The bare command argument defaults to `minecraft:mill_house`. Both gave “No showcase plot holds …”, as did `coppermine:village/jobs/mill_house` and `coppermine:village/v1/mill_house`.
- Positive lookup control `ore_mill` → `coppermine:village/v1/ore_mill` (9×12×9) reached the later stand-in-world check. This was a different contract. The village pool entry `coppermine:village/jobs/sand_mill` (13×9×9) was also distinct. No live override was present before or after.

The one focused diagnostic passed on Java 21.0.13.1, NeoForge 21.1.268 and Minecraft 1.21.1. The clean compile and the diagnostic build matched on all 2,756 baseline class files. Only two probe classes were added in the test output. This was headless server evidence. The test stopped before any cosmetic edit, diff, export or Go live. There is no edited-job preview, debit, build, inspection, payout, water upgrade, reload, generation or revert result. No player or UI result is claimed. This evidence covers only the assigned baseline.

## Why the paths diverge

1. [VillageBoard](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L373-L400) dispatches the job to public works. [VillageBlueprint](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L27-L28) supplies the crank and millstone in the shared [workshop layers](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L78-L86). [Blueprints](../../../coppermine/src/main/java/dev/zythis/coppermine/Blueprints.java#L258-L283) passes the job key as `Design`. [ConstructionPlan](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionPlan.java#L81-L105) resolves the enum before consulting either dictionary. An alias in a dictionary alone would leave the starter on its original cells.
2. [ProvingGroundSite](../../../coppermine/src/main/java/dev/zythis/coppermine/ProvingGroundSite.java#L169-L211) builds the catalog from pools, dictionary templates and structure resources. Its [plot frame](../../../coppermine/src/main/java/dev/zythis/coppermine/ProvingGroundSite.java#L360-L386) takes the template ID. [ProvingGroundCommands](../../../coppermine/src/main/java/dev/zythis/coppermine/ProvingGroundCommands.java#L254-L264) checks the same plot index used by [SurveyContent](../../../coppermine/src/main/java/dev/zythis/coppermine/SurveyContent.java#L480-L492). A custom name on a framed box can create a structure. [Publishing](../../../coppermine/src/main/java/dev/zythis/coppermine/ProvingGroundTemplates.java#L446-L464) writes generated NBT in that save and evicts a structure cache entry. No board job is rebound. The [sand mill generator](../../../scripts/village_jobs.py#L243-L267) targets village generation through the jobs pool.
3. [SchematicShelf](../../../coppermine/src/main/java/dev/zythis/coppermine/SchematicShelf.java#L90-L138) keeps private surveys as palette and cells. Learned prints use the preset key. Both issue personal copies. [Blueprints](../../../coppermine/src/main/java/dev/zythis/coppermine/Blueprints.java#L149-L179) separates those from pending board commissions. Neither route changes the board's plan.

## What a pack change would require

A one-off redesign on this baseline needs a versioned change to the public works plan and a rebuilt pack. For an editable round trip, expose that exact design as a linked plot and explicitly resolve a validated edit for **new** sheets. Pin the revision through recovery and reload. Keep prior sheets, paperless projects, existing lots and upgrades intact.

Use the same cells and material rules for [preview](../../../coppermine/src/main/java/dev/zythis/coppermine/client/BlueprintGuide.java#L48-L57), guide, [builder payment](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L261-L296) and [inspection and completion](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageCommissions.java#L601-L644). A roof sample alone cannot enforce a new price. [The roof rule](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L193-L208) accepts planks, slabs or stairs. Preserve the [water drive](../../../coppermine/src/main/java/dev/zythis/coppermine/WaterMillPlan.java#L29-L39) and the ability to earn [mill processing credit](../../../coppermine/src/main/resources/data/coppermine/advancement/assay/mill_batch.json) on existing machinery without a commission. No advancement condition changed.

Resume the test only when the actual job resolves to an editable plot. Check one uniquely priced cosmetic cell through a new Survival job, the water upgrade and reload, then revert and compare a fresh job. Keep world generation and personal copies separate.

## Replay in a disposable checkout

Use this evidence revision with the project's private Java 21 build prerequisites and populated offline caches. Use a new isolated worktree and Gradle home. The commands below run one diagnostic locally because the assignment excludes a PR and hosted CI. The probe and init file are inert text until copied into ignored scratch space. They add no production code, mixins, persistent test registrations or build changes.

```bash
set -euo pipefail
base=a24a4f520cbf5f30526d557dd630aa750b84b1db
e=docs/evidence/machinist-784-job
git diff --exit-code "$base" -- . ":(exclude)$e/**"
test ! -e runs/coppermine-gametest
test ! -e .local/probe
mkdir -p .local/probe/src/dev/zythis/coppermine
cp "$e/MillingJobProbe.java.txt" .local/probe/src/dev/zythis/coppermine/MillingJobProbe.java
cp "$e/measure.gradle.txt" .local/probe/measure.gradle
gradle_args=(--offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain)
bash gradlew "${gradle_args[@]}" compileJava
find build/copper-tests/classes/java/main -name '*.class' -print0 | sort -z | xargs -0 sha256sum > .local/before.sha256
bash gradlew "${gradle_args[@]}" -I .local/probe/measure.gradle -PgameTests=mill_job_784 runGameTestServer > .local/measurement.log 2>&1
sha256sum --check --quiet .local/before.sha256
grep -E 'JOB784 |All [0-9]+ required tests passed|BUILD SUCCESSFUL' .local/measurement.log
```

The probe uses the existing board test fixture, a simulated player and one adult farmer. It compares the anchored sheet's cells against the commission by offset, symbol and full sample state. It computes the normal showcase layout from the loaded structure manager and pools. It temporarily indexes those real entries in the empty Proving Ground state for synchronous command lookup, then clears the temporary list in `finally`. This avoids the ticketed showcase build. No travel, plot placement, table clicks, client rendering or human play are inferred. The control must resolve the template and reach the location check. Merely returning zero would not distinguish the two outcomes.
