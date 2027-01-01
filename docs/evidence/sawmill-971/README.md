# Sawmill engineering checks · #971

Directed work on disposable, ticking NeoForge 1.21.1 sites with Java 21. Keep separate from fresh Survival discovery. The [player guide](../../sawmill.md) covers actual use. These are [the owner’s decision](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8274255808), [commissioning](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8273249344), [recovery](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8273326073), [upgrade comparison](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8273179701) and [stationary Depot rule](https://github.com/zekenaulty/Coppermine/issues/965#issuecomment-8272466856).

## Counting the drawing

From the door, coordinates below are (right, height, depth) relative to the first floor corner. The reserved lot runs from −2 to 6 across and 0 to 8 deep. The tallest cell is at height 8. Keep the plaque on a solid post. Counts include water, exclude clearance, tools, a separate building order and outside workers, and use example finishes. A floor or structure already in place reduces the open bill.

| From the previous stage | Newly occupied cells or replacements | Total | What the player can stop doing |
|---|---|---:|---|
| I | 16 floor, 12 solid supports, 16 roof, saw, crank, Depot | 47 | Hand crafting four planks if yield matters. Still feed both cuts and turn. |
| II | Recover crank. Add 2 shafts, 2 cogs, wheel, source, 8 cobble, **3 barrels** and 4 conduits | 67 | Cranking, retrieving stripped stock for a second cut, unloading the Depot |
| III | 1 conduit, Project Table, 18 dark oak planks, 12 dark oak stairs, 2 spruce planks, 4 spruce stairs, 6 stripped spruce logs, 4 glass, 2 lights, 2 stone bricks, 2 grates | 121 | Carrying boards to a Builder. A tap and table on II already do that. |
| IV | 5 conduits, crew table, Tree Pot, Gardener, Advanced Compact mill, 12 stripped spruce logs, 4 spruce planks, 18 dark oak planks, 2 glass | 166 | Repeated felling, replanting, moving surplus logs. Still bring the first planting and clear storage. |
| V | Artisan, second Advanced Compact mill, 2 spruce planks, 5 dark oak planks, light, glass | 177 | Repeated independent crafting. Choose the order and supply its ingredients. |

Direct II and above need no crank. One craft of eight conduits leaves four at II, three at III. A second craft at IV leaves six. Three barrels alone need 18 planks and six slabs. The extra split barrel accounts for six of those planks and two slabs. A Project Table takes a barrel, Crafting Table, copper ingot and two planks. Ceiling, trim, storage and drive options still use the installed plan’s alternatives. An already owned compatible drive or stock container can stay.

## Physical controls before registration

These measurements used the Sawmill-only drawing on #979, full cobble posts and direct fixture settings. No registration or hall bonus. Compare [the blocked direct loop](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8273153070) and [the earlier canopy allocation](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8273394598). No repeat of those studies.

* At right 1, height 1, place street barrel, conduit, upward saw, Depot, conduit and rear barrel in depth order 0–5. Feed raw at 1/s. Lift stripped stock from the Depot through (1,2,3) into the high barrel (1,3,3) on a separate channel. Extract from that barrel to (1,2,2) over the saw on another channel. The rear outlet takes the finished product only. At III put a tap at (1,1,6) into the table at (2,1,6). Keep one per product. At IV connect surplus crew logs via (0,1,5), (0,1,4), the outlet crossing and the overhead route to the top of the street barrel. All six channels use exact samples.
* Load ten untreated logs and three sticks after 90 ticks. For oak remove the shaft at +242, observe 0 RPM, replace at +460. For spruce block the rear barrel with 1,728 stone until +1,300, then free one slot. Reload container, Depot and conduit data at +381. Both gave 60 before restock at +3,410. At +4,825 oak held 120 locally. At +4,831 spruce had 119 in the drawer and one behind, retaining 1,664 stone. No loose wood or work left inside. Reapplying saved data to a lone spinning saw detached its kinetic drive, so that experiment cannot stand for a world restart.
* With one correct cobble floor anchor, a learned personal Meeting Canopy, paper and ink, station a separate Artisan at (3,1,6) facing the supply table, 16 RPM compact drive at (4,1,6), owner beside it, no mobility equipment. Assign with paper. Supply 24 cobble first, 12 oak fences, 21 spruce slabs and four lanterns. Four oak logs became 24 boards. The table got 23, the build spent 20, leaving three and one in reserve. III finished in 814 ticks from feed. A manually linked II with the same reserve and table took 819. Five ticks do not establish a speed advantage. With eight logs before the rest of the bill, 47 arrived, 24 paid for flexible paving and 20 for beams. All 24 loose cobble survived. No change to allocation. Hand crafting five logs covers just the 20 beams, with no machine bill. A prebuilt floor avoids the paving debit.
* IV with no initial logs, planted wet oak and the same building bill finished at +4,041 with 20 in place, nine in the drawer and one held at that instant. Supply continued. A surplus delivery by itself cannot demonstrate paid placement.

## Prototype harvest and speed controls

Staged dirt and oak sapling taken from a stocked starter barrel, 1,000 mB water. Separate dry spruce with supplied sapling. No meal. First two harvests at +1,801 and +3,601 wet or +3,601 and +7,201 dry. In the shutoff run the IV oak crew accumulated four logs first, then seven including one retained. At shutoff the building drawer held 47 boards and the rear barrel seven. Six more were already waiting to ship. After the third harvest, 53 in drawer, one rear, seven logs in crew drawer and 12 untouched in an adjacent barrel. Dry spruce settled at 47 boards and one rear. Water stayed at 1,000 mB on the wet pot. Yields vary. Old trays can feed stock without increasing harvests. In a separate accelerated full-drawer case five fresh logs went to the adjacent barrel. None reached the saw.

All seven listed saplings and the mangrove propagule planted and rolled matching logs in an accelerated pot check. Bone meal and any tools are separate inputs. Four supplied birch wood made 16 birch planks at the crew table while a harvest was still passing through the saw. When both orders want oak, they can compete.

| Blade drive and RPM | Saw SU | Artisan RPM and SU | First plank in building drawer | 59 delivered + one held | 40 crafted in parallel |
|---|---:|---|---:|---:|---:|
| Standard wheel 8 | 32 | 64 · 1,536 | 166 | 1,426 | 105 |
| Advanced Compact 64 | 256 | 64 · 1,536 | 74 | 614 | 105 |
| Advanced Compact 256 | 1,024 | Industrial 256 · 6,144 | 50 | 410 | 27 |

Ticks from loading ten oak logs **each** into street and crew storage on the same V drawing. Both lines in use. The saw uses 4 SU/RPM and receives one log per second. The Gardener’s separate 64 RPM drive used 256 SU. Replacing the wheel in its socket adds no cells. Throttling just the outlet to 1/s at 64 RPM took 1,423 ticks instead of 614. Increasing RPM cannot remove the input limit, the wait for a tree or a blocked receiver. A 256 RPM Artisan exceeds the Advanced Compact’s 4,096 SU capacity. These comparisons support using the existing choices, with no progression change.

## Supply comparison

The loaded Easy, Normal, Expert and Extreme recipes were checked on #980 in separate fresh profile worlds. Each conduit craft uses two Andesite Alloy, one Shaft, redstone and one Fluid Pipe. Add two Copper Sheets on Easy, four on Normal, two plus Pressure Frame and Ceramic Seal on Expert, two plus Reinforced Frame Bank and Thermal Regulator on Extreme. II needs the first batch and IV the second. A fresh III needs only one batch. Check JEI for intermediate parts. A player link on II uses one spare plus a table.

The saw needs three Iron Sheets, an iron ingot and Andesite Casing. The Tree Pot takes six terracotta and two dirt. Budget **another** Tree Pot for the Gardener as well as a Crop Pot, two shafts, cog and Andesite Casing. Keep a separate dirt for planting. The Artisan takes a Barrel Drawer, Stone Crucible and Assembly, Mixer and Press Golems. These are assembled inputs, separate from the illustrated shell.

Modeled raw units / recipe operations for separate orders from empty stock. A single Advanced Compact mill in each rear socket dominates the bill. Using the existing shared socket option can avoid buying another when the drive has headroom. A 4× craft at the crew table alone cannot beat 6× recovery of raw timber. V earns its place with parallel work and the speed bonus. Upgrading solely for bulk boards merits comparing a manual link on II first.

| Single order | Easy | Normal | Expert | Extreme |
|---|---:|---:|---:|---:|
| Mechanical Saw | 7 / 8 | 7 / 8 | 7 / 8 | 7 / 8 |
| Eight conduits | 11 / 12 | 13 / 14 | 18 / 18 | 40 / 44 |
| Project Table | 5 / 8 | 5 / 8 | 5 / 8 | 5 / 8 |
| Advanced Compact Water Mill | 108 / 256 | 115 / 266 | 124 / 281 | 130 / 291 |
| Optional Industrial Compact Water Mill | 450 / 1068 | 473 / 1101 | 503 / 1151 | 533 / 1201 |

Using [profile_costs.py](../../../scripts/profile_costs.py) run `expand(producers(recipes(ROOT, mode)), item, 1)` for each row independently. Read `materials.total()` and `runs.total()`. One conduit order pays for the whole batch. Do not add rows as a combined bill. This model excludes player time, travel, fuel and existing plant.

## Commissioned line on the #980 base

The following are separate instrumented local runs after wiring the actual plan. For a replay use the setup above, wait for a running drive, paste the pending connections individually, then select the indicated job in Service. Tick numbers are observed samples. Starting phase and harvest rolls vary. These 22 temporary cases share the registered tests’ setup and ran outside the permanent suite.

* **II and III.** Repeat the ten plus ten loads and interruptions above. Oak reached 120 locally at +4,836. Spruce reached 119 in the building drawer at +4,848, one rear plank and 1,664 stone intact. For the canopy with cobble first, a linked II and the paid III both reached the same 20 placed, three in drawer and one retained in 818 ticks. With planks first III placed 44 including 24 floor, left three in drawer, one rear and 24 cobble at +2,663. III buys a supported connection, Service controls and frontage. **No speed gain over the equipped II.**
* **IV paid use.** Begin with an empty board drawer, the same non-wood order materials and no raw wood. Plant wet oak and select Tree Pot → Building boards. The 16 RPM Builder waited for timber, placed 17 by +2,720 and waited for crop two. At +4,170 the build had spent 20, 15 remained in the drawer and one in the rear barrel. More stock could still arrive. The Builder’s finite bill does not stop the saw.
* **IV shutoff.** Wet oak crew drawer at the first and second harvests held five and seven logs respectively, the second including the retained one. Switch to street feed at +4,462. Exactly six of the seven rear planks then pending joined the 53 in the drawer. Third crop at +5,401. At +5,485 there were still 59 delivered, one rear, seven logs held, one sapling and one stick in crew storage, no apple, 12 neighbor logs untouched. Dry spruce switched at +8,069 and settled with 53 delivered, one rear, six logs held, one sapling and 12 untouched at +10,970. No meal. Under accelerated full-drawer pressure, six logs went instead to nearby storage. Without that storage, six waited in the tray. After making room they drained as stock, five to the saw and one retained, with no fresh harvest credit.
* **V.** During actual oak cutting four Birch Wood became 16 Birch Planks in 29 ticks at 64 RPM or eight ticks at 256 RPM with both workers docked. With the front shaft removed, a separate Artisan looking for a substitute fetched zero from street, high or rear storage over 480 ticks. One raw or returning piece could enter the stopped blade. This does not confer a general storage lock. The Precision Funnel supplier guard does not identify these barrels. Keep independent inputs apart and check shared drawer reserves.

| Front RPM | Rear Artisan RPM | First plank received | 59 delivered + one rear | 40 crafted | Ticks with occupied Depot |
|---:|---:|---:|---:|---:|---:|
| 8 | 64 | 169 | 1,429 | 53 | 210 |
| 64 | 64 | 73 | 613 | 53 | 30 |
| 64 with outlet limited to 1/s | 64 | 94 | 1,434 | 53 | 1,161 |
| 256 | 256 | 50 | 410 | 14 | 347 |

Same ten plus ten paid oak logs, socket footprint and stress as the prototype. The registered hall improves the crew time. It does not change the saw yield. The slow outlet alone erased the 64 RPM advantage. The ordinary wheel needs no expensive front upgrade for a single pot.

## Disposable Survival client

Directed, staged tests on Java 21 with the integrated client and a fresh flat save. A private fixture placed the actual oriented plans and recorded their owner. For the placement and payment checks see the GameTests below. Two adjacent III entrances faced north with ground anchors (4,−61,−7) and (13,−61,−7). The fixture positioned the player, called the normal building entry points, pressed the visible controls, injected stock or faults and read the world. These checks do not establish unaided discovery.

[Street view](work.png) · [halfway at 750×500](half.png) · [resume at the covered return](resume.png) · [filed](file.png) · [find a product](job.png) · [bill](preview.png) · [affected connections](preview2.png) · [full receiver at 1280×780](jam.png)

1. Open Service, reissue the plan and paste feed then lift. At 2/5 there is no restore action. With this one valid plan, stand between the lots and try the other outlet at (14,−60,−11). Near, reach and unobstructed hit all passed. The other conduit’s serialized settings were identical before and after.
2. Remove the plan and plaque. At the original saw, in reach with a ray hit and the Omni-Tool, choose **Fit plaque · free**. Reissue from Service. Exactly one current plan returned with a different serial, same building and the same two ready connections. The next target was the overhead return.
3. At the second lot, use the plaque to paste each connection. Check 1/5 through 5/5, then zero carried plans for this site while the first site’s plan remains. In Jobs select Logs → Planks. Confirmation stayed disabled until both preview pages were opened. Confirm. Fill all 27 rear slots with cobble and feed ten oak logs. Service named the rear barrel and showed six planks on the Depot. Save with eight logs at the street and one stripped log in the blade, the first site still at 2/5. Quit the client completely.
4. Reopen that private world. Both sites resumed at 8 RPM, with the same job, blocked stock, partial setup and issued plan. Clear the cobble. The second lot delivered **60 oak planks** from the original ten logs, clearing all intermediate stock. Paste the three remaining connections at the first lot. The first two were skipped and no plans remained. Choose Building boards, review all pages including the floor warning, then confirm.
5. Change the street and rear extraction channels to black. The plaque stayed accessible at 3/5, with prior training. [Review the street face](fix.png) and confirm its repair. At 4/5 only the rear outlet still differed. [Review Restore](restore.png) and explicitly confirm. Feed two spruce logs for 11 available and one reserved. With Service observing, feed another spruce log and refresh. [17 available, one rear, delivery observed](recent.png). A separate registered test ships after individual face repair **before** also testing restore.
6. At a separate V, use the ten individual pastes and choose the fifteenth job, Tree Pot → Building boards. Remove the drive shaft. [The controls identify its location and direction](stop.png) and keep the ten learned targets. Replace it, add one oak log at the street and see five available, one rear. This checks recovery and hand supply. Live planting was measured separately on the server.

[Two neighboring lots](front.png) · [next benefit](upgrade.png) · [IV incremental bill, style](style.png) · [remaining materials](bill2.png). The III → IV comparison has 45 additions, no swap and no obstruction. The 140 retained cells include clear space. The shared bill abbreviates the long Advanced Compact Water Mill name at compact size. The placement count above excludes air.

### Compact bill and repair controls

Directed client follow-up at `4d9637b5f552`, 750×500. Reopen the commissioned III above and preview IV without starting it. On the first page of the Style bill, hover over the fourth row. [The tooltip](driveiv.png) reads “1 × Advanced Compact Water Mill”. Open **How to** and page forward to [step 14](detailiv.png) for the full name, shaft and 64 RPM setting. The abbreviated row alone omits the word “Mill”.

Return to the same plaque and open **Service**. With all five conduits ready, [Connections](connections.png) lists five whole connections and disables **Paste connection** on the ready inlet. [Repair](repairs.png) lists nine faces and offers **Repair face…** on the south face at that same inlet. [Status](statusrestore.png) offers **Restore workshop defaults…** for the current job. See the [single-face](fix.png) and [whole-job](restore.png) previews from the fault checks above. No changes were applied in this follow-up. The status view showed 17 available in the drawer and “No delivery observed” on opening. That indicator cannot establish prior deliveries.

## Stock, reach and profile controls

In three independent V lots choose Logs → Planks. Remove the front shaft, then place four raw oak logs at the street, four stripped oak logs in the high barrel or four oak boards at the rear, respectively. Order Oak Planks in the first two cases, Sticks in the third. Give the crew no ingredients. At +480 the Artisan still needed one oak equivalent or two planks. All three fetch counters were zero. The first two barrels held three each and the stopped blade held the corresponding fourth piece. The rear case still held all four.

Put one matching raw or stripped log or two boards in an otherwise empty barrel at (−1,1,7). Within 140 ticks the Artisan had fetched one, one and two respectively and made four planks, four planks and four sticks. The other stores had not changed. Restore the shaft. The busy blade and the high barrel prevented a premature switch. Wait for the blade, buffer and Depot to clear. Both cutting runs now held 24 boards at the rear. Choose Building boards. Each sent 23 and kept one. The third sent three existing boards and kept one. No fresh cut in that case. The [26-cell reach](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemReach.java) excludes the saw barrels at this dock. [Supplier protection](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopSupplier.java) returned false at all three. Do not infer a lock on a barrel moved beside another worker.

A flat-grade V reach probe with the extra Builder position occupied tested standing collision, Survival reach and an outline ray from eye to block center. From (right 2, depth 3) the player can reach the Depot, lift, high barrel, outlet and rear barrel. From (2,7) both tables and the pot are within reach. Use (−2,7) for the Artisan and (1,8) for the Gardener. Leave these approaches clear. The test template alone lacks ground behind the shed. These are standing points on level terrain, not a pathfinding or mountain access claim.

Each profile ran 44 focused cases in a fresh disposable world including direct jobs, in-place upgrades, placement, stock controls and five temporary recipe and paid-order probes. Ticks from loading to a built canopy on that run follow. No speed ranking follows from a crop roll.

| Profile | Linked II | III | III with boards first | Wet IV from planting | IV remaining drawer boards |
|---|---:|---:|---:|---:|---:|
| Easy | 814 | 814 | 2,668 | 4,178 | 15 |
| Normal | 815 | 815 | 2,665 | 4,327 | 21 |
| Expert | 818 | 818 | 2,668 | 2,445 | 3 |
| Extreme | 820 | 820 | 2,665 | 4,043 | 9 |

Every linked II and III with stone first spent 20, leaving three in drawer and one in reserve. With boards first all spent 44, leaving the same boards plus 24 unused cobble. All IV builds spent 20 and left one rear board in addition to the drawer above. The shots and profile timings are directed samples, separate from the permanent cases below.

## Comparing the upgrades before purchase

On a separate staged II with no III parts installed, open [Upgrades → 3](benefit3.png) and [Plan and bill](bill3.png). **Add 54**, no swaps or obstructions. Keep 88 includes unchanged air and flowing water. Only 67 placements including the water source were supplied at II. Open **How to**. The first two pages compare [II plus the pair](prices.png) and [III with Service, the reserve and the floor warning](prices2.png). [Same comparison at 1280×780](priceswide.png). These are preview pages. The shared viewer labels the panel “Upkeep” even before starting. No purchase or project slot was needed.

In the separate Artisan comparison, supply 16 oak logs per drawer and request the same 16 crafts. The unchanged 32× Advanced Refinery with its Artisan at 256 RPM received 64 planks at +39, beating V at 64 RPM (+77). V at 256 RPM received 64 at +20. Each used exactly 16 logs, one batch. Water and lava stayed at 1,000 mB each on the refinery. This is the crew comparison. Running the front saw instead yields 96 planks from 16 logs by calculation. Its measured ten-log run appears above. A player with a fast existing Artisan and ample wood may have no reason to add V solely to craft boards.

## Focused replay

For this change the in-world transport order, receipt limits, load, staged construction and recovery needed checking before the shared CI window. Use an isolated disposable checkout, Java 21 and the project’s resolved dependencies. No private probe or QA client hook is required for the registered tests.

```sh
bash gradlew --offline -Pcoppermine -PcopperTests -PgameTests=sawmill_,workshop_drives,workshop_shafts,workshop_tiers,mill_upgrade,dual_casing,artisan_supply,workshop_storage,mixing_house,mixing_orders,directworkshopsaw,private_sawmill,workshop_connections,workshop_commission,conduit_observation,sawmillreturnsboth,coveredworkshop,starterworkshopsturn,omniinspectsoriginal compileJava runGameTestServer
(cd scripts && python3 -B -m unittest check_gametest_log_test)
```

The focused run passed 201 required cases. Python passed five log checks. Relative to #980 the explicit floor rises from 2,695 to 2,711. The new batches contain 8 orders, 4 exotics and 5 building tests. One of the five is the existing four-rotation saw case, moved from the second workshop tier batch to keep concurrent receipts within the existing observation limit. Net addition **16**. This local selection does not establish a hosted total.

- [Both jobs and all input groups](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillOrdersGameTests.java) exercise a fresh shipment, incorrect feed, mixed species, actual yields, another ten logs, restart and outlet pressure. The stopped blade case uses a reachable stripped oak substitute for an oak log.
- [Plans](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillPlanGameTests.java) check a full inventory, a plan moved before cancellation, new and changed routes only, a preserved priority of 17 and V without redundant setup. [Service](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillServiceGameTests.java) checks upgraded barrels, protected stock, a lock, unopened loot, receipt matching, repair and restore.
- [Building](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillBuildingGameTests.java) checks actual paid paving, beams and continued feed. [Forestry](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillForestryGameTests.java) distinguishes normal successive crops from a staged old tray. [Stock](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillStockGameTests.java) checks both workers, their speed and the unchanged competing plant.

The direct checks build through each earned tier, then make a second site, verify separate payment and reload both records. II and IV use the eligible Builder on the copy. III and V place by hand. A second isolated pass of 18 cases per profile included four extra direct copies with the roles reversed, eight orders, five building checks and the recipe probe. All four profiles passed. For the four complementary cases use [the direct fixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/DirectMillGameTests.java) in isolation, invert the even-tier Builder condition for the Sawmill only and run the same four direct Sawmill methods. Only eligible shell placements are assisted. The Builder paid one floor, stopped when empty, rejected the stale permission after recovery, resumed with paid floor stock and left the saw for the player. The fixture stages remaining hardware. These checks do not claim automatic machinery placement. The five private drawing tests cover I–V with independent registration on a rotated copy.

A first version of the comparison assertion also counted flowing water. The corrected test charges the source once and agrees with the physical install and the client’s incremental 54. Existing tests for a Precision Funnel fitting jig now use the Blast House. Separate free-standing saw and funnel routes still exercise the Artisan supplier. No changes to reach, allocation or supplier protection.

## Switching during delivery

A final 19-case local pass after clarifying the V upkeep text included two temporary interruption controls. On a commissioned III set to stripped logs, change the street extraction to a precision recipe ratio, oak and spruce logs only, one each at 64/s with full batch required. Supply one of each. When the barrel was empty the blade held one oak log and the pipe still owed one paid piece. A switch to Planks returned “Finish the partial conduit delivery to its original receiver first.” Both stripped logs reached the rear. The switch then succeeded and one fresh spruce log delivered six planks.

Separately fill all 27 output slots with stone. A stripped spruce log stopped on the Depot. The same switch returned “Finish or clear the item on the Depot.” Free one slot, take delivery, then switch, free another slot and feed one spruce log. Six spruce planks arrived. This complements the blade and high-barrel controls above. No changes to transport, stopping policy or shared lifecycle.

These checks cover the Sawmill family. Independent discovery from the quest book, JEI or a desired product, other workshops and a fresh uncoached Survival session remain separate. No claim about play away from a ticking site.
