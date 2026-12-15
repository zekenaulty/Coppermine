# Equipped bench work and independent skill masteries

December 14, 2026. Work tracked in [#85](https://github.com/zekenaulty/Coppermine/issues/85)
and [#86](https://github.com/zekenaulty/Coppermine/issues/86).
The machine-readable [native test receipt](native-tests.json) and
[client receipt](client-receipt.json) identify the reviewed source, executed checks and their outcomes.

## Implemented behavior

The Equipment bench offers **Placed item** and **Equipped item**. Placed items keep their ordinary
input-and-result workflow. Equipped mode selects an actual compatible equipment slot, shows the
proposed work and its material cost, and applies it only through **Apply**. Selecting a slot or reading
a preview spends nothing. The server rechecks the current equipment, station capability and payment
before committing the work. Apply carries the displayed quote revision, so an in-flight click cannot
pay a newer price and a repeated paid packet cannot buy another upgrade. Vanilla equipment updates
reach the owner immediately while the bench is open. Equipped previews cannot be taken as extra items.

An equipped Work Belt can be upgraded through its own built-in table. Its real stock, installed
modules and workshop state remain attached to that belt during the operation, including the change
from its table to its refinery. Automatic powered winding remains a placed-item operation at a
turning Advanced Refinery. The ordinary station and inventory return routes remain available.

Mining, Harvesting, Building, Exploration, Combat and Swordsmanship now each have three independently
ranked masteries. The twelve added options provide eligible pocket, harvest or workshop-dividend
frequency; focused personal fiber-mesh yield; placement reach; movement and swimming; first-site
vanilla XP; conditional finishing and charged-sword damage; hostile mitigation; and sword cadence.
The original mastery in each discipline retains its saved identity and investment. Marksmanship and
Defense talent and mastery effects are unchanged.

Mining and Harvesting also have separate optional four-rank Discoveries investments. Their purchase
gates span trade levels **5, 15, 25 and 40**, with costs of **256, 1,024, 2,304 and 4,096 skill XP**.
They become available at the original mastery tier without requiring a mastery purchase, and no
mastery depends on them. A successful eligible find has one separate 25% roll for an extra unlocked,
introduced reward valid for that activity. The original reward remains, existing bounded yield
bonuses apply, and no extra skill practice is awarded.

Mining's specimen types are Quartz Chips, Luminous Grit, Lapis Concentrate and Tin Fines. Existing
material introduction facts still apply, with the last type requiring an obtained Tin Ingot.
Harvesting adds Bone Meal, Flax Seeds, Honeycomb and Moss with distinct field, timber and fishing
eligibility; Flax Seeds retain the village growing-bed requirement. The screen distinguishes a paid
milestone awaiting material introduction from an active reward. Lifetime practice still accumulates
after level forty, and refunds remove purchased rewards without erasing trade progress or material facts.

Successful player fishing catches now train Harvesting and may produce a separate guarded basic
fish or shoreline find. Native fishing treasure and tool components are not copied. Combat's optional
Critical Instinct has five finite ranks and at most a 10% proc chance on an otherwise noncritical,
sufficiently charged hostile melee hit. It uses the native 1.5-times critical path and awards no extra
practice. These side investments do not unlock other masteries.

The Toolmaking Module recipe uses **two iron sheets** in place of its former bronze sheets. The
grindstone, two iron ingots, smithing table, and andesite casing retain their counts and positions.
The live module quest now depends directly on `toolmaking.omni_tool`, making Bronze a sibling branch.
The authoritative generator, generated recipe, authored quest, generated quest dependencies and text,
and current metallurgy guide agree on that earlier route.

Player-facing details are in [skill trees](../../skill-trees.md),
[metallurgy and tooling](../../metallurgy-and-tooling.md), and [belt workshops](../../belt-workshop.md).

## Selected native verification

[native-tests.json](native-tests.json) records the initial 40-test selection against
[native-suite-source.json](native-suite-source.json). After adding quote revisions, all eleven affected
equipment/navigation tests passed again in [quote-tests.json](quote-tests.json), against
[quote-source.json](quote-source.json). The final owner-inventory synchronization regression and
affected equipment rerun (nine passing cases) are recorded in [sync-tests.json](sync-tests.json), against
[final-source.json](final-source.json). All **42 distinct selected native tests passed**, with focused
reruns after the final fixes. These receipts include exact methods, commands and outcomes;
this is focused native verification, not a claim that the entire repository suite ran.

The selection covers equipped-item ownership, payment, changed targets and station gates; self-hosted
belt upgrades and stock retention; stable original skill indexes; independent purchases, native player
persistence and refunds; material-introduction mask transport; Mining levels 20, 21 and 40 and later
practice; additive ore and crop specimens; paid running-water mesh inputs and cooldown; native reward
frequency routing; charged sword damage, finishing damage and the shared mitigation cap; travel,
reach, cadence and survey composition; fishing and critical-hit behavior; and existing station-return
regressions. Exact coverage should be read from the executed methods in the receipt.

The damage fixture initially measured zero player health loss because the new test player still had
native spawn protection. The corrected fixture ages that protection with `ServerPlayer.tick()` and
asserts that each native damage call was accepted. Attack preparation through `doTick()` alone does
not age that protection. This was a fixture correction, with no production mitigation change.

## Native client review

[client-receipt.json](client-receipt.json) records the corresponding native screenshots, actions and
client/server readbacks. The reviewed interactions include:

- Normal and **320×240 logical** skill screens, with the three Mining mastery choices and the four
  discovery milestones at Mining level forty.
- A Harvesting refund and the resulting investment display.
- Actual paid operations on an equipped belt: fitting its Toolmaking Module, then its refinery
  upgrade, with the existing stored stock preserved.
- A paid storage expansion from two to three belt pages, preserving the table, refinery, module and
  stored items; placed-item repair; and blocked target changes while carrying an item on the cursor.
- A final worn-helmet repair that charged exactly the quoted three copper ingots and updated both the
  client and server immediately while the same Equipment bench remained open.
- Two complete client restarts. The final save and world reopen preserved exact equipment and inventory,
  all skill ranks and all budgets; persisted owner records matched the live state.

Representative native captures show [Mining masteries](mining-masteries.webp),
[compact Discoveries](mining-discoveries-compact.webp),
[the compact Exploration tooltip](exploration-tooltip-compact.webp),
[an equipped module quote](equipped-module-preview.webp),
[the upgraded belt workbench](equipped-refinery-workbench.webp), and
[the synchronized equipped repair](equipped-repair-synced.webp).

The final `./gradlew -Pdemo -PcopperRelease build` completed successfully. The
[release receipt](release-build.json) records its command, artifact SHA-256, production-class and
resource checks, and absence of test-source classes and helpers from the packaged JAR. All 28 files
in the final implementation/content/test source manifest still matched at release build verification.
The build reported 66 Java deprecation/removal warnings and no errors. Native tests ran separately in
the test profile; the release build itself has no test sources.

## Authoring checks and evidence boundaries

The metallurgy generator and quest compiler were run after the iron-sheet change.
`python3 scripts/metallurgy_tooling.py --check` and `python3 scripts/quests.py check` passed; the quest
check reported 14 chapters, 96 native journal entries and 115 generated files. The change leaves dated
audits and earlier evidence untouched. `git diff --check` passed for the edited content and guides.

The native review uses disposable QA state with supplied equipment, materials and earnings. It
establishes the recorded interactions and conservation checks, not an earned early-game playthrough,
long-term reward pacing, or an extended multiplayer trial. Recipe-generation checks establish agreement
between the authored and generated content; the supplied-parts installation trial does not measure the
time needed to acquire those ingredients. No installation into the player's running instance or
published binary release is claimed by this document. The final artifact identity and completed
release checks are recorded in the linked receipts.
