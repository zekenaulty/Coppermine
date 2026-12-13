# Emberspring Hollow — opening experience and validation

Validated on December 12, 2026 with Minecraft 1.21.1, NeoForge 21.1.268 and OpenJDK 21.0.13.1. The Stoneworld branch was rebased onto `adb3561`, including the clockwork-equipment merge, before the final runtime and automated checks.

## The arrival

![The field, oak grove and masonry workbench from the arrival court](hollow-overview.png)

The shared station locations remain familiar, but the Stone Block start is an irregular hollow with a lower workshop roof, a tall oak pocket and short paths between useful places. Its unfurnished carved shape has 322 floor columns, compared with the old square interior's 529: about 39% less floor area. The corresponding air volumes are 1,829 and 5,290 blocks before furnishings. These are geometry calculations, not measurements of unobstructed walking space.

The floor is predominantly rock. Soil is concentrated in the existing manual wheat field and a 33-column orchard bed. Stoneworld's barrel has no loose logs and eight bone meal; the stone shelter supplies no salvageable log posts. The first timber therefore comes from the living oak. Spare saplings, hand tools, food, torches, a bucket and the existing Springs keep the start recoverable.

## The spring

![A short contained cascade behind the cane channel](spring-cascade.png)

The water emerges from a calcite seam and drops behind a low stone bank. The fresh client world showed it flowing into its basin with the surrounding paths dry. Permanent lanterns illuminate the field and grove independently of the oak, so harvesting the tree does not remove its regrowth light.

## Early guidance and hands-on progress

![The immediately available timber quest](timber-quest.png)

The timber quest is available without first finishing the wheat harvest. Its 32-log target and rewards are unchanged. The shortened text explains felling, replanting, growth space and the later clay-pot step. It distinguishes the player's Harvest skill from the Omni-Tool's Woodcutting development.

![A natural oak log harvested with the starter axe earns two Harvest marks](manual-harvest.png)

In the first disposable survival world, the starter barrel was opened normally and its axe was used to chop a natural oak log. The player collected the log and `/copperline harvest` reported two marks. No items or quest completions were granted for this check. Commands were enabled for camera positioning. The final overview, spring and quest captures were taken in a second freshly generated Stone Block world after rebasing onto the equipment merge. These are unedited client captures, without a shader pack.

## Automated verification

`bash gradlew -Pdemo -PcopperTests runGameTestServer --console=plain` completed successfully: **456 GameTests, all required tests passed**. The final result is excerpted in [validation.txt](validation.txt).

The Stoneworld checks cover:

- A safe spawn, a smaller irregular footprint, varied roof heights and a mostly rocky floor.
- Limited fertile soil and the expected starter supplies, with no loose logs, pots or advanced workstations.
- Collision-aware approaches and line of sight to the shared stations, including the stair onto the generator lip.
- Block light of at least nine across the wheat field and at the replanting point after the oak is removed.
- A real flowing cascade that reaches its basin and stays within its intended above-floor bounds.
- Three successive vanilla oak-sapling growth cycles while leaving the surrounding stone and lamps intact.

The existing Sky starter generator/fire checks also passed. The remote Stoneworld fluid fixture owns bounded chunk tickets and waits for both chunk ticking and entity-data readiness before testing fluid flow; tickets are released on success, failure or rerun.

`python3 scripts/quests.py check` passed, with nine chapters, 57 native journal entries and 49 generated files. All ten quest compiler unit tests passed. `git diff --check` passed.

## Applying the change

This affects newly generated Stone Block starts and newly founded Stone homes in Hub worlds. Existing homes are not rebuilt. The shared station offsets are preserved, and the Sky and Ocean starter structures and supplies retain their existing behavior.

For player-facing instructions, see [Choosing a start](../../world-starts.md#emberspring-hollow-the-stone-block-start).
