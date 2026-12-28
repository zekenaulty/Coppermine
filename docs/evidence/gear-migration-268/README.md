[Four times as fast · current quest card](https://github.com/zekenaulty/Coppermine/blob/46df8a8606c3e5c7108e9a12a9a67f34666d97c2/docs/evidence/gear-268/01-quest.png) · [Original lesson check](https://github.com/zekenaulty/Coppermine/issues/268#issuecomment-8088421415)

# Who keeps the 2× gearbox plan on upgrade?

The maker kept the plan after giving away the only case. The player carrying it could see the missing lesson, retained the case and could not fabricate another. The two players left the upgraded server and rejoined in reverse order. The same two grids gave the same results.

| Player | Historical Survival action | First upgraded login, before opening a table | After relog |
| --- | --- | --- | --- |
| Maker268 | [Crafted once](02-old-craft.png) and dropped it | Tick 9139 · gear lesson, knowledge 262144, zero cases. [Result](04-maker.png) | Lesson at 12493 · [2× preview at 12558](07-maker-relog.png) |
| Peer268 | [Picked up that case](03-old-pickup.png), zero crafts | Tick 9858 · no gear lesson, knowledge 0, one case. [Locked after click](05-holder-refused.png) | No lesson at 12113 · [still locked at 12182](06-holder-relog.png) |

The maker left the new preview untouched. Neither player earned the new fabrication receipt. Both tables still contained all five inputs after clean shutdown. There was exactly one finished gearbox across the two players and tables, with the recipient.

## How to repeat the comparison

Use two isolated builds and fresh McBotty directories with the same two offline names on both sides. Use an existing approved QA EULA record. Keep played directories and shared installations out of the fixture. Both stages used Java 21, Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10.

| Stage | Coppermine source | Verified mod locks | Runtime jar SHA-256 in this trial |
| --- | --- | ---: | --- |
| OLD | [Parent of #422](https://github.com/zekenaulty/Coppermine/blob/756db6d320505577d4d27b12c1c7b548334a239a/coppermine/src/main/resources/data/coppermine/recipe/compound_gearbox.json) · `756db6d320505577d4d27b12c1c7b548334a239a` | 17 | `787820eb760adc8cde7e08ca758da34f1214e5837c940344145dad93ab7ce829` |
| NEW | [Integration plan](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox.json) · `35b107b0ba1f54a0dd5f387faf5c318379f0a9b0` | 22 | `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` |

1. Build each jar offline from its clean source with its own lock. OLD predates the QA launcher options. **After** building OLD, use [NEW’s launcher settings](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/build.gradle) only in its disposable launch checkout. These provide independent game and build directories, username and heap selection. Use the [McBotty launcher](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/tools/mcbotty/coppermine_client.py) with the corresponding root and jar digest. Restore the launcher file after shutdown.
2. Start a new flat loopback world with seed 268. Use Survival, Normal industry and Peaceful mob difficulty. Place a crafting table at `4 -60 3` and one empty Project Table per player at `0 -60 3` and `8 -60 3`. Supply the maker two shafts, a large cogwheel, an andesite casing and a cogwheel in empty hotbar slots. Use the ordinary [crafting screen](01-old-recipe.png), take one result, drop it and let the other player pick it up. Give each player one fresh set of the five inputs. No case, statistic, recipe, lesson or receipt was granted by command.
3. Disconnect both players, stop and verify shutdown. Read the two crafting statistics and inventories. Copy only the stopped QA world to an empty disposable server directory. Compare each relative file name and SHA-256 before launching. All 63 files matched, including the two player records. A final reread found the original unchanged. The original manifest SHA-256 was `4c268973d7dfbc39cc3275d9c312828572e446c264e37082f6d51f1c82fdefba` over compact, sorted JSON mapping relative paths to lowercase file digests.
4. Upgrade the copy, join maker first, sample each player's progress before touching the tables and check again together. Fill both tables in a cross with shafts above and below the casing, large cog left and small cog right. Hover over both results. Click only the locked slot. Check both stored grids, disconnect both, rejoin recipient first, sample before reopening and compare. Stop cleanly and inspect player data, statistics, advancements and both saved block entities with [the world reader](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/tools/mcbotty/world_files.py) and JSON.

## Interpreting the evidence

- [Live server observations](live.csv) use count-only inventory queries and advancement predicates. [Menu observations](menus.csv) record each occupied grid slot as one item. A preview is potential output. [Stopped records](stopped.csv) keep actual crafts, drops, pickups, inventory and table counts separate. `NA` marks the two advancements absent in OLD. Missing knowledge reads as zero.
- [Frame index and hashes](frames.csv) bracket each original McBotty capture with client game ticks. Table and login ticks in the other ledgers are server query times. The pictures follow the checks.
- The [login handler](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/Copperline.java#L531) calls [creditEarlierMakers](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/GearTrain.java#L105-L113) using the player's crafted statistic. [Mastery](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/IntegrationPlan.java#L39-L59) writes bit 18 and [baseline](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/PlanUnlocks.java#L31-L35) clears pending notices. Check the lesson and result directly. A prior maker can keep the plan without a new unlock popup.

**First-login diagnostic.** Immediately before Maker268 joined, ServerRecipeBook logged `Tried to load unrecognized recipe: coppermine:compound_gearbox removed now.` twice at ERROR level. OLD had that retired ID once in each of the maker's `recipeBook.recipes` and `recipeBook.toBeDisplayed` lists. It appeared in neither list for the recipient. Both lists were clear of that ID in both upgraded records. No such errors appeared on the recipient's first join or either relog. Preserve this distinction when reading upgrade logs. A repeated error or missing lesson warrants investigation.

This trial covers one genuine 2× craft and a never-crafted holder on these pins. Higher tiers, other profiles, missing statistics, teaching quality and owner impressions remain outside this check.
