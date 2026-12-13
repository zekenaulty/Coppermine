# Spacious island starts: validation

Windward Terrace (Sky Island) and Tidebreak Cove (Ocean World) retain the shared starter stations while supplying separate, empty areas for the first machines, utility builds, crops and trees. Stoneworld's Emberspring Hollow remains compact.

## Build under review

- Branch: `lumina/island-homesteads`.
- Final integration base: `235a42bc4f13b7cf5331d547f49bb7ca12993bb9`, including the merged Stoneworld, mobile-golem, clockwork-Hub and Underworks/Exchange work.
- Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Java 21.
- Both client worlds were created fresh through the normal World Type selector with seed `8121264`, normal difficulty, Survival mode and no bonus chest.
- Commands were enabled for inspection camera positioning. No command-built terrain, supplied machines, quest completion or resource rewards are used in these screenshots.
- Client captures were made over the preceding `ffcfb48` integration base. The island builder, shared starter builder and island-generation paths are unchanged by the subsequent Hub and Underworks/Exchange merges; the final full suite checks the combined version.

## Real client captures

### Windward Terrace

![Windward Terrace: western stone workyards and eastern grass above layered rock keels](windward-terrace.png)

### Tidebreak Cove

![Tidebreak Cove: coastal headland, southern terrace, western landing and eastern grass](tidebreak-cove.png)

The overview images use a spectator camera. They show the generated starts before any machines or extra crops are built.

### Survival checks

![Survival arrival on dry land after swimming up the cove landing](landing-survival.png)

In the Ocean world, the player was positioned in the western cove at `(-20.5, 63.5, 9.5)`, switched to Survival, then swam/jumped east with normal movement controls. The player climbed the outer stair, crossed the waterlogged top-slab landing and walked to dry ground near `(-7, 64, 9)` without placing or breaking a block. The capture shows the end of that continuous movement.

![A naturally harvested Sky oak advances the player's Harvest skill](timber-progress.png)

In the Sky world, the player opened the supplied barrel, took its stone axe and chopped a log from the original oak in Survival. `/copperline harvest` reported **two earned Harvest marks**. This is a check of the opening manual-harvest interaction, not a complete progression playthrough. The starting inventory and repeated replanting are also covered automatically.

## Automated coverage

`IslandStartGameTests` runs three paired Sky/Ocean cases:

1. Distinct expanded dry footprints, safe arrival, shared-station access, collision-aware routes, empty reserved plots, six solid workyard layers, ten blocks of headroom, plantable farm/tree ground, starter stock, no loose logs or pots, and wheat light of at least 9 without daylight. Ocean sand and dry work areas are checked after an actual surrounding-water refill and 100 further ticks.
2. Three vanilla oak-growth cycles in each original grove and each future grove. Decorations stay in place. Future-grove cleanup preserves the original tree's logs and leaves.
3. Four real large water wheels and the full six-stage doubling gear train built on each actual power plot. The stressometer must read 256 RPM with the expected network capacity, and shared station routes must remain usable afterward.

Remote fixtures own bounded chunk tickets, wait for both entity loading and block ticking, and release only owned tickets on completion or failure. The existing Stoneworld growth fixture now occupies its own distant test area, separated from preceding batches' chunk load/unload activity; its readiness, light, water and growth assertions remain unchanged.

The merged Hub exhibit test now follows the same readiness rule before constructing its working machinery. Its mixer, water-wheel, solar and lesson assertions remain intact, together with the new upstream assay/storage/kiln checks and their 900-tick timeout. An earlier failed run left one gallery's scheduled mill tick 502 ticks overdue and its mill, mixer and receiver uninitialized; the correction belongs to the test's remote chunk setup, not to production machinery or power settings.

The merged Hub's home-arrival checks also cover the Ocean landing: dry and waterlogged top slabs/stairs are accepted; submerged bottom slabs, waterlogged open trapdoors without centered footing, water at feet/head, blocked headroom and the existing hazardous floor types remain rejected. This changes the dry-surface check, not home selection or End-return behavior.

The complete integrated GameTest result and quest-compiler checks are recorded in [validation.txt](validation.txt).

## Scope and limits

These changes generate new starts and newly founded Hub homes. They do not rebuild existing homes or player structures. The automated hydraulic rigs use fixture-supplied components to prove available building capacity; they do not prove a full earned machine progression.

End access was audited separately. [Issue #15](https://github.com/zekenaulty/Coppermine/issues/15) records the Wilds/stronghold route, material guidance, ordinary portal activation and safe home-return work. This change does not add an End portal or claim to have completed the End journey.
