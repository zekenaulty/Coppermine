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
