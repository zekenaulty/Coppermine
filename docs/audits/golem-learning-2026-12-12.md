# Golem practice and the tools they use

Implementation review against `4f52bac6aaa4cbddd823b8a57274d4a3a60bab33`, 12 December 2026. This document describes the refinement branch; it is not a claim that the installed playtest build already contains these changes.

## What the baseline already did

The baseline already gives an equipped Omni-Tool woodcutting experience when an Artisan strips a log, and tilling or shearing experience when a Gardener successfully harvests with the relevant function. Those awards do not give a player skill XP. Tool identity, experience and upgrades are item components.

The workers themselves had no learned skills. An Artisan also applied the equipped tool's woodcutting speed bonus to every job, including unrelated crafting and mixing. Its main batches granted tool XP as soon as their inputs were paid, before the timed work or delivery. These are separate issues: adding worker experience should not silently preserve that unrelated bonus or reward repeated attempts against blocked output.

Sources: [OmniTool](../../demo/src/main/java/dev/mycraft/copperline/OmniTool.java), [ArtisanGolemEntity](../../demo/src/main/java/dev/mycraft/copperline/ArtisanGolemEntity.java), [GardenerGolemEntity](../../demo/src/main/java/dev/mycraft/copperline/GardenerGolemEntity.java).

## Implemented behavior

Every mechanical golem now owns independent practice in the discipline it actually applies. [GolemSkills](../../demo/src/main/java/dev/mycraft/copperline/GolemSkills.java) defines the common progression model; [AbstractMechanicalGolemEntity](../../demo/src/main/java/dev/mycraft/copperline/AbstractMechanicalGolemEntity.java) owns it, persists it and exposes it to the screens and goggles.

| Work actually completed | Worker's discipline | Credit at default rate |
| --- | --- | --- |
| Ordinary or mechanical crafting recipe | Crafting | One per recipe run, including successful recursive subcrafts |
| Mixing recipe | Mixing | One per recipe run |
| Pressing or compacting recipe | Pressing | One per recipe run |
| Mechanical saw cutting recipe | Cutting | One per recipe run |
| Item application, deploying | Assembly | One per recipe run |
| Sequenced Assembly | Assembly | One per completed sequence step, including an Artisan's whole-sequence batch |
| Stripping a log | Woodcutting | One per log |
| Harvesting a Tree Pot | Woodcutting | One per harvest |
| Harvesting a Crop Pot, planting, suitable soil installation, successful watering, bone meal or composting | Gardening | One per action |
| Repairing a worn Omni-Tool with real repair material | Toolmaking | One per successful repair transaction |
| An Artisan's own lava-producing recipe | Smelting | One per recipe run |

Moving items, scanning pots, waiting for ingredients, sending a request to another machine, redstone pause and stalled power do not award practice. A refinery kiln doing requested work is the machine doing that work; its requesting golem does not receive smelting credit just for asking.

An output stack is not an XP multiplier. Sixteen logs crafted into sixty-four planks are sixteen recipe runs. Four logs recursively crafted into planks and then two chests teach six Crafting XP: four intermediate runs plus two final runs. Batching saves time according to the existing batch settings, but does not turn a 64-item output into 64 independent crafts.

### Successful work has a concrete completion boundary

Process and Artisan golems earn their main batch's practice only after the outputs are accepted. The batch records its discipline and number of actual runs when it starts. Selecting a different target or mode for the next order cannot relabel work already underway. Repeated ticks against a full drawer cannot award the same batch again.

An Assembly Golem earns practice when an actual sequence step advances the intermediate workpiece. That step is already completed work, even if the final output later waits for drawer space. Waiting to deposit that finished output earns nothing additional.

Recursive preparation earns practice only after its timed, atomic input/output transformation succeeds. The Gardener earns harvest practice only after all drops can be delivered and the pot is actually harvested. A ripe pot with full output storage grants neither worker XP nor tool XP.

```mermaid
flowchart TD
    A["Powered work"] --> B{"Operation succeeds?"}
    B -->|No| C["Wait without XP"]
    B -->|Yes| D["Commit completed work"]
    D --> E["Worker's matching skill"]
    D --> F{"Tool actually used?"}
    F -->|Yes| G["Same tool's matching function"]
    E --> H["Persist and show progress"]
    G --> H
```

### What levels change

Workers start at level zero in each discipline. The thresholds are 30, 90, 220, 480, 960, 1,800, 3,200, 5,400, 8,800 and 14,000 cumulative XP for levels one through ten. These match the existing Omni-Tool curve so the two systems are legible together, but the records are independent.

Each worker level gives 4% additional work speed in that discipline, capped at 40% by default. Increasing XP costs make later increments take substantially more practice. A trained press does not get better at crafting merely by pressing many sheets. Practice does not generate RPM, remove stress requirements, satisfy a mixer's minimum speed or unlock quest knowledge for its owner.

The server settings in [CopperlineConfig](../../demo/src/main/java/dev/mycraft/copperline/CopperlineConfig.java) are:

- `golems.skillXpRate`: default `1.0`, range `0–100`. Fractional awards accumulate deterministically and survive saving.
- `golems.skillSpeedPerLevel`: default `0.04`, range `0–0.25`.
- `golems.skillMaxBonus`: default `0.4`, range `0–1.0`.

The corresponding work-speed factor is `1 + min(level × skillSpeedPerLevel, skillMaxBonus)`. The existing tool bonus is a separate factor and applies only when the job uses that tool function. For example, at default settings a level-one woodworker using a woodcutting-level-ten Omni-Tool has `1.04 × 1.50 = 1.56` times the base stripping work speed. That same tool gives no woodcutting bonus to an unrelated mixing or crafting order. The existing Keen trait can add to the tool factor; it is not a new worker bonus.

Tick rounding, batch size, material supply, output capacity and crop growth still constrain observed throughput. A Gardening level speeds the golem's work; it does not shorten the biological growth timer of a pot. Exact time-to-level therefore depends on actual available work, not just attached RPM.

## Omni-Tools and equipment identity

The Artisan's main batch reserves durability as each run is paid, then grants the matching tool XP after the batch is delivered. This preserves the existing rule that a nearly worn-out tool cannot commit an unlimited batch. The exact tool UUID and pending use count are saved with the batch. The tool slot is locked while work is committed, including server-side insertion/extraction and menu transfers. When the output is delivered, the same logical tool receives the experience once and the slot becomes available again.

There is no copy substituted for a lost or worn tool. Repairs keep the item's identity and components. A tool's pending experience survives a save or packed relocation with the golem. Older in-flight Artisan batches without the new pending-learning fields receive no retrospective award; the old implementation already credited their tool at payment.

The Gardener continues to develop Tilling when it uses an equipped hoe-capable Omni-Tool and Shearing when it uses an equipped shears-capable Omni-Tool. Its own Tree Pot harvest practice is Woodcutting; the tool's specific action is Shearing. These names describe different things and deliberately remain separate.

Press, Mixer and Assembly golems have no equipment slots in the current implementation. They now develop their own applied disciplines, but do not invent or level a tool they do not possess. Adding equipment to those bodies would be a separate capability requiring a defined tool action and a corresponding use/wear contract.

The shared tool-use helper now refuses to train or wear an Omni-Tool for an unsupported function or a nonpositive use amount. Golem activity never grants Mining, Harvest or Building skill XP to a player.

## Persistence and interface contract

`GolemSkills` lives in normal block-entity saves, update packets and the existing packed `CARGO` component. A trained worker with otherwise empty inventory is still packed as a trained worker, not a factory-default block. Relocation intentionally continues to create a new workstation lease UUID, while preserving learned skills. A pre-change save without skills loads with zero experience; old batch counts are not guessed into new levels.

Negative saved XP is clamped to zero; invalid fractional remainders are discarded; long totals saturate instead of wrapping. Only recognized discipline keys are loaded. The Gardener's fertilizer rotation cursor and tool-repair count are now saved as well, preventing those details from resetting on reload.

The UI-facing API on `AbstractMechanicalGolemEntity` is:

- `currentDiscipline()` for the current or most recent work, with a role-appropriate default.
- `skillExperience(discipline)`, `skillLevel(discipline)` and `skillSpeedBonus(discipline)` for precise readouts.
- `learningSummary()` for a short label, such as `Woodcutting Lv 1`.
- `learningDetails()` for all learned disciplines, cumulative XP, next threshold and matching speed benefit.
- `activeTool()` for equipment relevant to the worker's current role; no fabricated equipment for workers without slots.

`ArtisanGolemEntity.toolSlotLocked()` lets the UI explain why an in-use tool cannot be removed. The Gardener also exposes `fittedTool(OmniTool.Function.TILLING)` and `fittedTool(OmniTool.Function.SHEARING)` for its existing slots. The common UI uses the same practice summary/tooltip pattern for every golem screen. Goggles expose it independently of opening a menu.

## Validation

[GolemLearningGameTests](../../demo/src/testmod/java/dev/mycraft/copperline/GolemLearningGameTests.java) adds seven behavioral cases:

1. An Artisan and its actual Omni-Tool earn no XP while their output is blocked, retain pending training through save/load, keep the original discipline after a target change, then receive exactly one award after delivery. Player skill counters remain unchanged.
2. Recursive plank and chest crafting counts actual recipe runs without double-counting the order or output stack size.
3. A Press learns from a delivered sheet, and nothing while its ingredient is missing.
4. An Assembly Golem learns from a completed step and nothing while waiting for the next cog.
5. A Gardener and its tilling tool wait for a successful harvest with room for all drops.
6. Skills survive save/load and a packed item with otherwise empty cargo, while an old save does not invent experience.
7. Worker/tool bonuses remain action-specific and capped; oversized experience totals and malformed saved fractions are handled; a tool without an added function cannot train that function.

These supplement the existing Omni-Tool, Golem Tooling, Assembly, Artisan and Garden suites. **Validation on 2026-12-12: all 373 required native GameTests passed, including all seven learning cases.** The GameTest server completed in 37.54 seconds and Gradle reported `BUILD SUCCESSFUL` in 1 minute 15 seconds. The [main refinement report](copperline-refinement-2026-12-12.md) records the integrated build and validation receipt; the run output is `native-tests-final.log` in the session workspace.

The Artisan persistence case removes and reconnects its real shaft motor around save/load. Create clears a live kinetic entity's network state during loading, so an in-place NBT round trip without rebuilding its power connection would test a disconnected worker instead of completed delivery. The fixture also queues an unavailable stone recipe after changing mode, leaving the first batch's stripped logs available for exact output assertions. All blocked-output, item identity, lease, experience and player-counter checks remain in place.

## Follow-on opportunities

The next useful additions are visible practice milestones and role-specific working gestures, rather than larger automatic yield multipliers. A small level-up sound or short particle event can make a worker's growth noticeable without chat spam. A station overview could show each adjacent worker's current task, missing input and most-practiced discipline using the shared screen treatment.

Cross-worker tool repair can eventually be formalized as a workstation service, so a specialized repair-capable Artisan can maintain neighboring workers' actual equipped tools. That needs ownership, reservation and exactly-once transfer rules; exchanging a fresh tool for a trained one would violate the persistent-item design.

World-working golems can reuse the same practice and tool APIs when real mining, logging or farming actions exist. Their success boundary must be an actual permitted world change with retained drops, not a scanned block or a failed interaction. The present implementation intentionally leaves those nonexistent world actions uncredited.
