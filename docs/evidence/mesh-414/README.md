# Mesh progression and portable refineries in Survival

[#414 assignment](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8089180211) · [#430 client gaps](https://github.com/zekenaulty/Coppermine/issues/430#issuecomment-8057905981) · [previous Normal evidence](../netherite-mesh-430/README.md)

**21 of 21 mesh crafts passed** on fresh Easy, Expert and Extreme teams. Each upgrade consumed its previous mesh once. Each result arrived once and completed its item task. Every other unearned mesh task stayed at zero. The one misleading signal was the chapter banner after the first craft.

## Reading the evidence

The pictures pair full client frames left to right, then top to bottom. Each JSON file records quest IDs, saved task values, server inventory counts, menu slots and the live JEI recipe identifiers and outputs. The pictures supply the visible ingredient layout, drop percentages and text. Open them at full size to read the cards.

| Check | Easy | Expert | Extreme |
|---|---|---|---|
| Live profile, first banner, Iron and earned Diamond | [Frames](easy/profile.webp) | [Frames](expert/profile.webp) | [Frames](extreme/profile.webp) |
| Cards in order and final scroll | [Cards](easy/cards.webp) | [Cards](expert/cards.webp) | [Cards](extreme/cards.webp) |
| Fiber through Brass, JEI and grid | [Pairs](easy/recipes.webp) | [Pairs](expert/recipes.webp) | [Pairs](extreme/recipes.webp) |
| Gold through Netherite, tooltip and earned card | [Pairs](easy/upgrades.webp) | [Pairs](expert/upgrades.webp) | [Pairs](extreme/upgrades.webp) |
| Nether, furnace and ingots | [Route](easy/mine.webp) | [Route](expert/mine.webp) | [Route](extreme/mine.webp) |
| Ada, pressing recipe and depot | [Sheets](easy/press.webp) | [Sheets](expert/press.webp) | [Sheets](extreme/press.webp) |
| Both sifting pages, nine flecks to debris, scrap | [Flecks](easy/flecks.webp) | [Flecks](expert/flecks.webp) | [Flecks](extreme/flecks.webp) |
| Measurements and supplied items | [JSON](easy/observations.json) | [JSON](expert/observations.json) | [JSON](extreme/observations.json) |

## How to repeat

Tested [f3f73faa](https://github.com/zekenaulty/Coppermine/commit/f3f73faacff0060ee95b8f188552e03bda74648b) on December 26, 2026. Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, FTB Quests 2101.1.39 and JEI 19.76.1.484. Release JAR SHA-256 `94a5586f98e27a88390a6ac74aeabc317335d96fe95e726068409c43f7463759`. The evidence commits add no runtime changes.

1. Use [McBotty](../../../tools/mcbotty/README.md) with its screen and JEI controls, a private 1280 × 720 client at GUI scale 2 and one disposable flat dedicated world per test, seed 430. Start each difficulty run on Normal without players. Queue `coppermine difficulty set <mode>`, save, stop and restart. Check the active mode without a pending change and the matching FTB quest bundle in the server log.
2. Join in Survival, alone. Clear starter items and Curios. Use peaceful combat difficulty, daylight, a crafting table and a furnace. Supply a Solar Heat Receiver as a JEI control, then remove it. R showed copper ingot and stone on Easy, Pressure Frame on Expert and Frame Bank on Extreme. The client stayed open between servers.
3. Open each card by its quest ID as the player. Use the item task for Fiber, since another card uses the same icon. Compare the pending card with the grid, take the output by ordinary client clicks, save and read the team’s task progress and completion times. Reopen the earned card and press R on the acquired mesh before spending it. No quest progress commands. The [original scenario](../../../tools/mcbotty/scenarios/netherite_mesh.py) separately checks display by granting completion.
4. Read the seven digits in Fiber, Iron, Copper, Brass, Gold, Diamond, Netherite order. The save went from `0000000` to `1111111` one digit at a time in all three runs. In 17 of 17 direct probes, the next card stayed closed while its prerequisite was incomplete. Easy’s Iron early probe was omitted. Iron opened at 0/1 after Fiber in all three. Expert timed out during the first save. After reconnecting the same team still held exactly one Fiber Mesh, and the run continued without granting or recreating it.
5. Supply four sticks and four string for Fiber. Spend the last mesh in the center of each later grid. Iron, Copper, Brass and Gold each took two matching sheets above and below. Brass also took two quartz at the sides. Diamond took four diamonds in the edge cells. The wheat alternative for Fiber appeared in JEI. Only string was used.
6. In the Nether, stage one Ancient Debris block at a time in an enclosed test space. Mine each with a supplied diamond pickaxe. Collect eight blocks and check eight wear. Smelt them in the furnace with one coal. Craft eight scrap and eight supplied gold ingots into two Netherite Ingots. Use the **top** of a depot under a mechanical press driven by a test motor at 64 RPM. Retrieve two sheets. Combine them above and below the Diamond Mesh. Check for zero sheets, zero Diamond Mesh and one Netherite Mesh. No mesh, scrap, Netherite Ingot or Netherite Sheet was granted in this sequence.
7. Follow R from the sheet in the displayed recipe to Ada and the Create pressing page. Easy showed a replacement after first acquisition. Expert and Extreme said factory only. This checked displayed policy. No shop purchase was attempted.
8. After the final mesh, supply nine flecks. R on a fleck showed Hand Sifting and Refinery Sifting. Both displayed 13 outputs, including 2% uranium and 1% netherite. The former uses four gravel per handful. The latter takes one cobblestone and processes gravel internally. U on the fleck and R on debris showed the same nine-to-one recipe. Craft all nine and check one debris and zero flecks. R on scrap opened blasting. The ordinary furnace conversion was exercised in step 6.

## Why the chapter toast is separate

[The earlier Expert observation](../player-controls-401/README.md#L52-L56) reproduced in **all three** runs. The Quarry Works and Fiber completed at the same saved millisecond. The six later mesh tasks were zero. The next card showed 0/1. All 35 quests in the chapter are optional in each of the four bundles. The Fiber card has no reward. Expert and Extreme each showed one mesh, no other inventory item and an empty claim record at that point. Easy had four torches in inventory by the Iron grid and an empty claim record at shutdown. Crafting can independently pay [Builder dividends](../../../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java). No extra mesh or downstream quest credit appeared.

The cards use acquisition tasks. The independent grid and inventory checks establish crafting. The banner alone does not establish a bypass. Keep any change to chapter completion semantics separate from this verification.

## Portable seventh bay

On a **separate fresh Normal world**, the Work Belt and Companion Golem both selected Netherite on Gravel crush. All 14 fitted meshes, both spare meshes and the same two portable refineries survived a dedicated server save, stop, start and rejoin.

| Host | Before stop | After restart | Named mesh in slot 6 | Duplicate |
|---|---|---|---|---|
| Work Belt | [Plant](portable/belt-initial.png) | [Plant](portable/belt-reload.png) | `belt-414` × 1 | `belt-spare` × 1 remained in hotbar 0 |
| Companion | [Plant](portable/companion-initial.png) | [Plant](portable/companion-reload.png) | `companion-414` × 1 | `companion-spare` × 1 remained in hotbar 1 |

[Server and menu readings](portable/observations.json) include the client feedback and the count of loose Netherite Meshes in the player's inventory. The companion’s test begins with the belt’s spare still present. The payment samples use `clear` with a limit of zero to count without removing items. A failed `execute if items ... *` means the selected slot was empty. The short digests compare the same belt ID, companion bond, entity and operator across reads without publishing raw identifiers.

1. Clear starter equipment. Put a fresh Work Belt in the offhand. Open it to issue its ID. At a Project Table with the Toolmaking module, crouch-use a Foldstone Fitting, an Advanced Refinery and the seven supplied meshes. Use the same sequence of meshes after fitting a separate Advanced Refinery to a player-placed companion. Interact with the golem directly. Both hosts used Survival inputs, with no writes to their mesh storage.
2. For each host, check the selected input slot empties on each successful fitting. Add a distinct name to the final mesh before fitting. Supply a differently named duplicate and try again. The belt's loose count went 0 → 1 → 0 on fitting and 1 → 1 on refusal. The companion's went 1 → 2 → 1 and 2 → 2. Each stored mesh count was one.
3. Open Refine on the belt or Refinery on the companion. Inspect the Plant menu. Physical slots 0–6 are Fiber, Copper, Brass, Iron, Gold, Diamond and Netherite. This differs from quest order. Hover the Nth caption. Both showed “Active screen: highest fitted tier with a recipe” with all seven slots filled.
4. Save and stop the dedicated server. Restart the same world, rejoin, compare stored items before opening the menus, then check both menus again. Verify both spares are still refused on reuse. The four duplicate attempts across the two hosts left both fitted names intact. Before shutdown, on rejoin and after retesting, there were two loose spares in inventory and zero dropped Netherite Meshes within ten blocks of the test area.

## Limits

Normal progression uses [the existing comparison](https://github.com/zekenaulty/Coppermine/issues/430#issuecomment-8057696208). The three other profiles each used separate teams. Portable checks used Normal only. No natural ore search, portal construction, complete campaign, shop transaction, live probability estimate, production benchmark or art judgment was part of this run. The portable refineries were stationary. The tooltip confirms selection while the machines are idle. For prior decisions and wider coverage see [#442](https://github.com/zekenaulty/Coppermine/issues/442), [#443](https://github.com/zekenaulty/Coppermine/issues/443), [#451](https://github.com/zekenaulty/Coppermine/issues/451), [#458](https://github.com/zekenaulty/Coppermine/issues/458) and [#568](https://github.com/zekenaulty/Coppermine/pull/568).
