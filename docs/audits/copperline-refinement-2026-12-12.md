# Copperline: progression, stations and clockwork refinement

12 December 2026 · Lumina · Reviewed baseline [`4f52bac6`](https://github.com/zekenaulty/Coppermine/commit/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33)

## Outcome and scope

This pass combines a source-level progression audit with implemented improvements to the Project Table family, golem presentation and learning, and early solar controls. The owner is playtesting around the refinery-to-solar transition. The central finding is that Copperline already has a rich set of useful systems, but the book, machine controls and acquisition expectations do not consistently describe the same progression.

The implementation lives on `lumina/copperline-refinement-20261212`. It is a change set for review and subsequent playtesting, not evidence that the owner's currently running client has loaded it. The repository's package label remains `0.36.1`; the source revision identifies this work more precisely than that label.

The work covers all **108 authored quests**, **202 pack-owned recipe definitions**, **30 integration plans**, **40 shop offers**, and **14 custom container screens**. Native Minecraft/Create recipes outside the pack's overrides remain external dependencies. No player's save or installed instance was inspected or altered.

### Read the complete supporting reports

- [Progression, crafting, exact unlocks, rates, costs and six diagrams](progression-2026-12-12.md).
- [Station interface implementation, all 14 screens and extension contract](station-ui-2026-12-12.md).
- [Golem skill progression, real tool use, persistence and behavioral tests](golem-learning-2026-12-12.md).
- [Complete machine-readable inventory](progression-2026-12-12-inventory.json), with separate [quests](progression-2026-12-12-quests.csv), [integration plans](progression-2026-12-12-plans.csv), [recipes](progression-2026-12-12-recipes.csv), [shop](progression-2026-12-12-shop.csv) and [rate](progression-2026-12-12-rates.csv) exports.

The inventory exports deliberately describe the pinned baseline. The reports identify working-tree corrections separately, so historical evidence cannot silently change when the current quests change.

## 1. The next progression milestones

### Refinery acquisition

The Advanced Refinery's quest card depended on a late brass/lapis sample although its actual fabrication route does not require brass, lapis or solar heat. Its revised prerequisites follow Twin-source Refinery Works, Washing Chamber, Thermal Exchanger and Integrated Kiln. The final fabrication still checks the real fan lessons. All **347 published generated IDs** are retained.

```mermaid
flowchart TD
    lesson["Native milling and crushing lessons"] --> quarry["Quarry Refinery and paired rolls"]
    quarry --> works["Twin-source Refinery Works"]
    sources["Two crucibles and Deepslate Core"] --> works
    wash["Water-fan lesson"] --> chamber["Washing Chamber"]
    blast["Lava-fan and kiln lessons"] --> heat["Exchanger and Integrated Kiln"]
    works --> advanced["Advanced Refinery"]
    chamber --> advanced
    heat --> advanced
    table["Project Table"] --> advanced
```

The complete expanded ingredients and the distinction between earned knowledge, ordinary recipes and integration recipes are in the [progression report](progression-2026-12-12.md#1-what-actually-unlocks-what). A card appearing in the book is different from personal fabrication knowledge, an installed module, or an operational machine with enough power and output room.

### Source throughput needs an explicit design decision

At stable power, 20 TPS and clear outputs, the source code yields:

| Cobble charges per minute | 32 RPM | 128 RPM | 256 RPM |
| --- | ---: | ---: | ---: |
| Basic Quarry Refinery, continuously supplied | 9.52 | 36.36 | 70.59 |
| Advanced Refinery, internal cobble source | 3.36 | 13.33 | 26.67 |

The basic machine pipelines its stages. The advanced machine sums drilling, milling and crushing work into each source charge. This is a considerable rate cost for integration. The advanced workshop also adds multiple services and different output semantics, so the numbers are not a complete value comparison.

**Recommendation:** preserve the paid constituent machinery's useful throughput if compaction is intended as a reward for understanding and investment. If the reduced rate is deliberate, describe that trade explicitly before the player combines the machines. This pass leaves rates unchanged. A future scheduler change should model the internal bottleneck and conserve in-flight materials, rather than multiply outputs blindly.

### Meshes explain many apparently slow resources

A basic refinery's mesh replaces its ordinary metal-crushing payout. An Advanced Refinery keeps the base payout and adds one mesh payout. With four advanced meshes fitted, each gets one quarter of cobble charges. That is why fitting more weaves can slow a specific specialty even as variety increases.

At 256 RPM with all four meshes, the advanced workshop's long-run expectations include **5.93 iron, copper and zinc ingots per minute each**, **1.67 quartz**, **1.67 glowstone dust**, **2 lapis**, **1.48 tin ingots**, and **0.44 gold ingots** per minute. Its separate deepslate lane averages **14.4 redstone-equivalents per minute**. These calculations assume supplied washing/heat, no backlog and sufficient storage; they are not measured survival acquisition times.

For gold, nine fines produce the first automatic two-ingot pile batch. At a 30% gold-fine chance, that needs **30 Copper-weave charges on average**, with a central 90% range of **18–45**. Four-way duty makes that about 120 total cobble charges: **4.5 minutes at 256 RPM or 35.7 minutes at 32 RPM**, before final handling. Using Copper Mesh alone concentrates its specialty without removing advanced base metals.

The current guides and card now explain replacement versus addition and cyclic duty. A future per-mesh duty/readiness display would let the player understand these numbers while operating the machine.

## 2. Solar controls and first heat

Ordinary Solar Heat Receivers now have the same wrench-selected heat limit as Hearths: Seething, Kindled and Smouldering. The cap survives saving and actual survival pickup/placement, appears on the packed item, and defaults to the former Seething maximum for old saves. The network inspection reports the actual capped heat range and total receiver demand, including networks whose receivers have different limits.

This resolves a counterintuitive behavior: adding charged storage could allow higher heat, increasing consumption even when the player only needed Kindled. Three base cells hold 5.4 MJ. Ignoring standby loss, that is 600 seconds at Kindled or 225 seconds at Seething. Including the modeled 150 W combined standby loss, those figures are approximately **590 and 224 seconds**. Those are isolated no-sun reserve estimates, not a guarantee for a shared workshop.

```mermaid
flowchart TD
    goal["Choose required heat"] --> demand["3, 9 or 24 kW per receiver"]
    demand --> generation["Provide generation"]
    generation --> surplus{"Generation exceeds demand?"}
    surplus -->|Yes| charge["Charge reserve cells"]
    surplus -->|No| reserve["Use stored heat or lower output"]
    charge --> reserve
    reserve --> control["Limit heat and observe actual draw"]
```

Nine base panels in clear full sun provide exactly 9 kW, the demand of one Kindled receiver. They have no simultaneous charging surplus. Players need to see demand, current generation, stored energy and charge/discharge power as separate quantities. The [heat section](progression-2026-12-12.md#6-heat-solar-acquisition-and-the-next-unlocks) supplies expanded first-array and Hearth costs, weather assumptions, tier capacity and the alternative underground route.

## 3. A common station interface

The Project Table now separates **station capabilities**, **the current work area**, and **inventory actions**. A 66-pixel rail lists installed capabilities; Find, Sort and paging live together beside Supplies; the Item sides editor opens in its own contextual view. Tooling has a direct Workbench return through the native menu lifecycle. The refinery uses the same rail, and the large mechanical crafting grid uses the same control language in a horizontal row.

![Source-derived table and item-side layouts](station-ui-layout.png)

This image is a reconstruction from source coordinates, not a game capture. It omits the actual Minecraft font and item rendering. See the [interface report](station-ui-2026-12-12.md) for the exact coverage and remaining live checks.

`StationUi` provides frames, panels, physical slots, distinct ghost choices, buttons, selected/focused/disabled states, progress, bounded status text and learning readouts. `StationNavigation` describes the visible capability and routes its action through the existing server menu. All 14 custom container screens now use the shared frame; broader workflow changes concentrate on the Table/refinery family. Useful machine-specific diagrams and heat displays retain local drawing.

The original native table slot coordinates, slot IDs and recipe-transfer paths are preserved. JEI reserves the new rail through its extra-area API. The only new server navigation action validates the actual current menu, installed module, distance and empty carried stack, and returns real temporary inputs normally. A named, enchanted, upgraded, experienced, worn Omni-Tool survives that transition exactly; an unpaid repair preview does not become an item.

For future capabilities, add one synchronized capability/action and one navigation entry. Keep task controls in the work area, inventory controls beside their inventory, and advanced settings within their relevant view. Keep ghost choices visually distinct from physical stock. The [extension contract](station-ui-2026-12-12.md#adding-another-capability) documents these rules with the server/client responsibility split.

## 4. Distinct clockwork bodies

The tracked base, box torso, narrow articulated neck, binocular head and grippers remain. The shared model now adds eight-tooth brass gears, visible shafts, paired arm links, elbow gears, forearm piston rods, a chest gear, hip gear and rear drive/countershaft. Gear direction follows live signed rotation. Fittings give the roles different profiles as well as different paint:

- **Assembly:** an inspection loupe and raised tool rail.
- **Mixer:** a side vessel and rotating drive spindle.
- **Press:** a shoulder yoke and paired moving rams.
- **Artisan:** an asymmetric tool rack and work dial.
- **Gardener:** a water tank, pipe and seed hopper.

![Actual baked golem geometry, front and rear](clockwork-golems-geometry.png)

The image is generated from the real Minecraft-baked model cuboids, using diagnostic materials. It is not an in-game texture/lighting capture. The renderer reuses the existing texture atlas; material passes and role visibility are separated, and held items continue to use native item rendering. An equipped Gardener's relevant real tool is now shown. Full model construction lives in [ClockworkGolemModel](../../demo/src/main/java/dev/mycraft/copperline/client/ClockworkGolemModel.java); animation and rendering live in [BenchGolemRenderer](../../demo/src/main/java/dev/mycraft/copperline/client/BenchGolemRenderer.java).

## 5. Workers and tools learn independently

Every worker can retain practice in **Crafting, Mixing, Pressing, Cutting, Assembly, Woodcutting, Gardening, Toolmaking and Smelting**, according to the work it actually completes. The default benefit is 4% matching work speed per level, capped at 40% at level ten. Increasing XP thresholds provide diminishing returns; the server exposes the XP rate and speed limits as settings.

The worker's skill, the tool's function experience and the player's personal skills are different records. Automated work trains the first two only when applicable. A Press without an equipment slot develops Pressing; it does not invent an Omni-Tool to train. A Gardener using a shearing-capable tool trains that tool's Shearing function even when the worker's harvested-tree discipline is Woodcutting.

```mermaid
flowchart TD
    order["Accepted work and actual equipment"] --> commit["Commit paid operation"]
    commit --> done{"Work succeeds?"}
    done -->|No| wait["Wait without experience"]
    done -->|Yes| worker["Matching worker discipline"]
    done -->|Actual tool used| tool["Same tool's matching function"]
    worker --> saved["Persist progress and show it"]
    tool --> saved
```

Artisan main-batch wear is reserved when inputs are paid; experience arrives after successful output delivery. The exact tool UUID, pending uses and committed discipline persist through saving and packed relocation. The tool slot stays locked while the batch is committed. Selecting another job cannot change the discipline or award the same work twice. Recursive recipes count real runs, not output stack size. Idle scans, blocked output and missing ingredients do not farm XP, and no player receives skill XP from automation.

The screens and goggles show the matching discipline and level, with complete XP and bonus details on hover. Old workers load with zero learned practice, while old in-flight batches receive no guessed retrospective award. The [learning report](golem-learning-2026-12-12.md) details action boundaries, thresholds, state migration and the seven behavioral tests.

## 6. Useful expansion work, ordered by player value

1. **Show why the next operation cannot run.** Use a common readiness representation for learned plan, installed module, missing materials, power, heat, fluid and output room. Display the next actionable blocker with deeper detail on hover. The new UI vocabulary is ready to present it; a universal runtime readiness model is follow-on work.
2. **Resolve integration throughput deliberately.** Measure a sustained basic line and the advanced workshop at matched speed, input and output conditions. Include full-start backlogs and multiple workers. Choose whether compaction preserves capacity before changing rate constants.
3. **Expose specialty duty and reserve planning.** Show mesh share, expected output and heat draw alongside live buffers. Give the player a deliberate choice when prioritizing gold or glowstone, and distinguish predicted throughput from observed recent throughput.
4. **Connect the remaining teaching gaps.** The Gardener card should surface the kiln lesson and productive-pot cost. The first Crop Pot plus Tree Pot costs 39 clay balls and both are consumed in the Gardener, so the player still needs growing pots. Mechanical crafting needs a visible module-installation and grid-expansion lesson. Assembly's ordinary recipe and its later narrative card should describe the same intended freedom.
5. **Make workers' growth noticeable.** A restrained level-up cue, a shared workshop status view and serviceable equipment would give practice a visible payoff. Future world-working miners/loggers should reuse actual successful actions, tool identity and reservation rules.
6. **Give a mature factory a purpose.** Freight orders, material-quality contracts and workshop commissions can require mixed supply, regular delivery and reliable reserves. They should reward a new capability or destination; additional compression tiers alone provide less of an end goal.

The current persistent-tool design also calls for soulbinding and a stable base-material repair route. The inspected implementation repairs using the currently reforged core, and no complete soulbound recovery route was found. These remain explicit design gaps; this pass does not advertise them as finished or introduce a new recovery system without defining exactly-once ownership behavior.

## 7. Verification and remaining limits

The following were executed against the refinement working tree:

| Check | Observed result |
| --- | --- |
| `bash gradlew -Pdemo -PcopperTests compileJava` | Successful Java compilation against pinned Minecraft/Create/NeoForge |
| `bash gradlew -Pdemo -PcopperTests runGameTestServer` | **All 373 required tests passed**, 37.54 seconds of GameTests; successful Gradle run |
| `bash gradlew -Pdemo -PcopperRelease build` | **Successful ordinary build**, 20 seconds; no GameTest classes in its JAR |
| `python scripts/quests_test.py` | **10 passed** |
| `python scripts/quest_context_test.py` | **8 passed** |
| `python scripts/quests.py check` | **9 chapters, 57 journal entries, 49 generated files**; clean |
| Published quest-ID comparison | **All 347 IDs preserved** |
| `python scripts/station_layout.py` | **12 table states**, control/slot collisions and rail bounds at four viewport widths passed |
| Bundled Minecraft font metric check | **28 of 28 fixed English labels fit** their native pixel budgets; [hashed receipt](station-ui-font-metrics-2026-12-12.json) |
| Inventory regeneration and source checks | Deterministic exports; 56 pinned sources and mastery definitions checked |
| Minecraft model bake/export | All five role geometries exported and visually inspected |
| `git diff --check` | Clean |

The first native run exposed two test-fixture issues: an absent test network channel during real menu opening, and a saved kinetic worker reloaded without rebuilding its motor connection. The fixtures now use the existing embedded-channel pattern and a real stopped/reconnected shaft lifecycle. No behavior assertions were removed; all 373 tests pass in the final run.

The ordinary JAR is `build/copper-release/libs/mycraft-copperline-0.36.1.jar`, SHA-256 `790e474ff827e19540511184abc407a228014b812955291acd1fabddd8be7c05`. This is a local build receipt, not a new published release or proof of an installed player build.

Rate results are source-derived calculations with their assumptions recorded. Server tests use supplied fixtures. They do not prove a complete survival playthrough, subjective pacing, every third-party interaction, or every screen/GUI-scale combination. The next playtest should time the actual refinery and first heat milestones, compare available personal lessons with the book, exercise the new table rail with JEI, and watch a working golem gain and retain experience.

Native client visual verification was attempted in a separate temporary display. The installed Xorg dummy display and Mesa software renderer were available, but the environment rejected UNIX socket creation before the display could initialize. A minimal temporary socket check confirmed the restriction. No alternative transport was used to bypass it. Interactive Minecraft/JEI verification therefore remains a real playtest task; the two previews above remain diagnostic reconstructions.

The final bounded font check uses the actual Minecraft 1.21.1 bitmap advances: Workbench fits at 53 of 58 pixels, Supplies at 41 of 43, and the narrow Craft grid label at 51 of 52. It checks fixed English labels, not every dynamic tooltip, translation or resource-pack font.
