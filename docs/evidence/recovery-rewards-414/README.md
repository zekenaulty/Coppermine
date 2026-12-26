# A returning worker, two skill receipts and a late teammate

Follow-up to [the gameplay audit](../../gameplay-audit/README.md) and [two-player claim and ruin tests](../two-player-414/README.md) for [#414](https://github.com/zekenaulty/Coppermine/issues/414). Those earlier tests cover remote work permissions and conquest loot. Here the two players exercise recovery, first-time feedback and quest rewards.

## Setup and accounting

- Disposable McBotty dedicated Hub, seed 672954, Normal industry, Peaceful, Minecraft 1.21.1 and NeoForge 21.1.268. Separate non-operator Survival clients A and B at 1280 × 720, GUI scale 2. The test server and A started on `7a71811d`. The first clean restart used `86c92f1b` for the server and both clients, retaining A and the original world. B was a fresh player.
- Use isolated pads in Sky and Stone at Y 180. The server prepared terrain, kept daylight fixed, disabled random ticks and natural mob spawning, supplied starting items and moved players between pads. Specific order, loss and advancement fixtures are described below. Client actions used real key, mouse and chat input. This is a controlled test of the stated transitions, without a full Survival playthrough.
- Compare inventory on both sides of an action. Include the equipped Work Belt's `Stock`, keyed by item and relevant components, using each row's `Quantity`. A count-only `clear` returned zero loose andesite and iron nuggets before and after A's [repeat sift](base-repeat.png) even though belt quantities rose by one each. A's Crop Pot also landed in the belt. Check [reward routing](../../../coppermine/src/main/java/dev/zythis/coppermine/RewardDelivery.java) before concluding a payment was lost.

## Companion recovery

**Blocked return.** A deployed a companion, fitted a Copper Omni-Tool and dyed the worker cyan. On the Sky pad the server supplied two oak logs, a pinned Craft 1 plank order and a Spring Cell Matrix with two charge. The job consumed one log and both units of charge. The matrix remained installed with 2,048 work remaining and four pending planks. We never wrote a paid flag or an output. After moving A into a one-by-two pocket inside solid stone at (88,181,85) in Stone, we found the same worker in Sky. Its owner, bond, ticket, body, 16 health, paint, tool identity, drive, cargo, skills and paid production data matched. A could not reclaim it.

**Unload and return.** We removed Sky's construction ticket and checked that the departure block was unloaded. Clearing the Stone landing left no loaded body at either pad. A's reclaim attempts produced no item at ticks 6,308 and 6,495, after reconnect at 7,595 and after a clean restart at 16,576. The stopped world's companion ledger contained one active entry. We read the file directly to avoid creating a missing bond during inspection.

B joined from the Hub and loaded the Sky pad. One worker then appeared with A in Stone, with no copy left in Sky. When A went back to Sky the same worker returned. [The samples](worker.csv) use stable aliases for identifiers and game ticks within this save. Charge −1 means the drive had not been installed. Refilling only the depleted drive to 512 completed the order once. The result at tick 21,614 still held at tick 23,352, 1,738 ticks later. One log, four planks, one Crafting mark, 384 charge and no pending output. A then fitted a [rotor](rotor.png) and repeated the grounded round trip with both pads loaded. The body, ticket, gear and counts stayed the same.

**Loss and reclaim.** A packed by crouch-using an empty hand. Reclaim while packed failed. We retained the old item data for a stale-ticket test, dropped the real packed item with Q, checked the tracked drop and moved just that drop below the void boundary. A's recovery list then showed one bond. B joined A's party and could not reclaim it. A clean stop stored one lost bond with an exact copy of the packed payload.

After restart B still could not reclaim it. A got one item and a repeat request gave nothing. Across the packed and recovered custom data, only the ticket changed (original active T1, packed T2, replacement T3). We injected a copy with T2 into an empty slot. [Trying to deploy it failed](copy.png) and both pads stayed empty. After removing the injected copy, the T3 item produced [one worker](restored.png). Both players had zero packed workers and A could no longer reclaim. The new entity had a fresh body ID, the original bond and operator, the same rotor, paint, tool, charge, inventory, skills and finished order. The stopped ledger matched the new active entity.

**Limits.** These were server-assisted Sky ↔ Stone dimension transfers with an actual blocked landing and source unload. Exchange routing, flight, a loaded survey or radio, full inventory overflow, collector pickup, expiry and concurrent destruction were not exercised. Respawning a packed worker deliberately changes its body ID. A dimension transfer keeps it.

## Hand sifting

**M3 reproduced and repaired.** Use a Fiber Mesh in the main hand, cobblestone in the offhand and a horizontal current at (85,180,103). A's [baseline HUD](base-repeat.png) named the four cobblestone and the mesh. It gave no quantities for the andesite and iron nugget delivered to the belt. B's [pocket on the same stroke](extra-8.png) showed both items, three additional flint and seven XP. Inventory and wallet changes matched. A Netherite Mesh on gravel produced [seven items](fix-long.png). The [Mining ledger](fix-long-ledger.png) named and counted all seven via `/coppermine mining`. This reads the latest paid receipt without rerolling anything.

The [inventory comparison](sifts.csv) includes every sampled stroke, including the first Foldstone Grain and Ada's separate four-copper-nugget parcel on a new character. The parcel has its own chat message. The mesh receipt counts the rolled products, grain, find and any specimen and stroke XP. The first iteration left part of the first receipt behind Ada's introduction at this GUI scale.

A fresh Hub on seed 672955 ran the follow-up server `d57537da` with A's existing `86c92f1b` client, the same translations and a new player record. The first full [receipt now follows Ada's message](lesson-chat.png) and [the next rinse uses the HUD](lesson-repeat.png). The four extra wallet XP on the opening strokes came from the [first-sift advancement](../../../coppermine/src/main/resources/data/coppermine/advancement/quarry/first_hand_sift.json). All other XP differences in the samples matched the stroke receipts.

We stopped only the second fixture and set its one character's Quarry Mastery rank to 20 in the offline skill allocation. This isolates yield reporting from the cost of earning the rank. On rejoin, [Fiber showed two andesite and one iron nugget](quarry-1.png). [Netherite showed nine items across six types and two XP](quarry-long-ledger.png). Both matched the actual deltas. These are individual random samples. We did not estimate average returns or test every mesh, language or GUI scale. [HandSiftReceiptGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/HandSiftReceiptGameTests.java) covers seeded bonuses, the tutorial, first grain for a returning sifter, a refused cooldown retry and detail recall.

## Garden practice

**M4 reproduced and repaired.** Start with no Harvest marks. Crouch-use an unemployed villager near a bell, accept the growing beds commission, then inspect. The server supplied eight ripe wheat around water on irrigated farmland. We used separate plots and residents for A and B in the same settlement. B had no prior Harvest practice or personal garden payment. The village totals already included A's contribution.

Each player's first inspection awarded one Crop Pot, 200 reputation, 80 trust, 1,024 Harvest marks and 1,024 Minecraft XP (4 → 1,028). Reinspection awarded nothing. A's [baseline chat](base-garden.png) had no route to spend practice. The next wheat harvest raised the balance to 1,026 without introducing the skill. B's [new hint](fix-garden.png) separated the two currencies and explained the later flax discovery. Clicking it opened [Harvesting at 5/40](fix-garden-link.png) with 1,024 Practice XP and no charge. B's next wheat harvest also added two marks.

[VillageBeltGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageBeltGameTests.java) checks first practice, the next level and a same-level payment in three trades. The hint is shared by both inspection paths. We exercised the garden in game. The industrial path, other jobs, actual flax discovery and further skill purchases were outside this run. The owner review hold on #258 remains in place.

## Team credit and individual claims

A created an FTB party and B joined via the clients. Neither had survey, tuned or return-freight credit, a Survey Compass or redstone. B logged off. With only A connected, the server granted A the individual advancements `field/origin`, `field/kiln`, `field/survey`, `field/age_two`, `resonance/pressed` and `resonance/tuned`. FTB tracked the resulting team progress. The server issued no quest completion or item commands for either card. We opened the real cards with `ftbquests open_book` as the recipient and clicked the reward icon using the [quest scenario's anchor](../../../tools/mcbotty/scenarios/quest_live.py). The [step ledger](quests.csv) compares inventories with server advancement predicates and stopped player, party and quest data.

| Reward | A online alone | B back in the party | After a clean restart |
| --- | --- | --- | --- |
| The other address | One named Ada’s Survey Compass | [Team complete, lesson outstanding, claimed by a teammate](quest-b-compass-denied-before.png). Click paid nothing. | Neither player could collect a second compass. |
| The first two fares | Two redstone | [B could collect once](quest-b-fares-available.png) but left it pending. | B [claimed two redstone](quest-b-fares-clicked.png). Both retries paid nothing. |

Both tasks stayed at one. A's team collector receipt and personal receipt kept their original timestamps. Only B's personal receipt was added. B gained no survey or tuning credit and neither player gained return freight. The team reward, individual payment and personal learning flags therefore had three separate outcomes. Both saved inventories, including belt stock in Curios attachments, matched the live counts. The advancement files and FTB party data confirmed personal credit and reward receipts.

This tested an existing member returning after completion. New post-completion membership, simultaneous clicks, full inventories, other reward types and completing the physical freight route are separate cases. The earlier [survey-cache checks](../two-player-414/README.md#dungeon-loot) cover individual Lootr shares in a shared barrel. The fallback without Lootr is untested.

## Shutdown recheck

Both planned restarts of seed 672954 followed clean saves. After both clients finished the final claims and disconnected, a separate `save-all flush` hit the 60.01 s watchdog. The sample showed fluid updates in generation post-processing during `ChunkMap.saveAllChunks`. The server finished writing all dimensions and stopped with a failed process status. The first stopped-file comparison after the retries is the last row in the quest ledger.

[Reopening the same world](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8087538611) on the same build preserved the worker at tick 39,254. A rejoined, received no duplicate and disconnected. The same flush took 0.43 s and the server stopped normally. The active ledger, item counts, tasks and original claim timestamps still matched. The earlier two-client session had configuration timeouts and we limited three background world-generation threads to one CPU. This control used default scheduling, already generated terrain and one returning player. We could not reproduce the watchdog timeout or isolate its cause. No timeout policy changed.

## Build references

Use [McBotty](../../../tools/mcbotty/README.md) with the Hub preset, separate QA directories and a frozen build for each revision. The JAR identifiers below are SHA-256 prefixes. All frames are original client captures. The CSVs omit profile and bond identifiers.

| Revision | JAR | Usage |
| --- | --- | --- |
| `7a71811d` | `e2005b2783ce` | Baseline A and original Hub |
| `86c92f1b` | `4ee94d38178a` | Both clients and original Hub through all subsequent restarts |
| `d57537da` | `ddf522ccc4ce` | New Hub for the first receipt and mastery checks |
