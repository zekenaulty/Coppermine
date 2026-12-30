# Two brass ingots to one Order Ledger in the Presswright’s house

**The sheets moved without hand carry. Use one lever.** An always-on pull took the first raw ingot before the press finished. The Artisan then said “Preparing Brass Sheet”, so a finished ledger alone would be weak evidence that the village press supplied it.

## Player setup

1. In the [Presswright’s house](../../village-workshop-houses.md#crushing-and-pressing), stand in the aisle facing the depot. On its **bed side**, place the Project Table in the first empty floor space and the Artisan Golem in the next, in that order. Face the wall from the aisle when placing them. Connect sufficient rotation to the [top of the Artisan](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemBlock.java#L90-L121). The house already powers the press.
2. Crouch-place a lever on top of the table. Turn it **on to pause**. In [Item sides](../../station-item-sides.md), choose the face showing the depot (Right here), set **Input** and enable **From block**. Leave the station’s default redstone pause intact.
3. Put one Precision Mechanism, one Book and one Electron Tube in the drawer. [Drag Order Ledger from JEI](../../advanced-refinery.md#artisan-golem) to the Artisan target. Check **Crafting** and **Craft 1**.
4. With the lever **on**, put **one** brass ingot on the depot. Wait until you see the brass sheet. Turn the lever **off** and let the table collect it. The Artisan should ask for one more brass sheet. Turn the lever **on again before loading the second ingot**. Repeat and leave it off to finish. Look in the drawer for one ledger.

The lever pauses the nearby Artisan too. The one-sheet wait was measured with power connected and the lever off. There is no need to catch a particular stroke. The player still loads and releases each ingot. For unattended loading the gap is the [direct pull](../../../coppermine/src/main/java/dev/zythis/coppermine/StationItemTransfer.java#L93-L115) accepting an unfinished input.

## Fit and evidence

Top view of the tested row, unrotated house, local floor positions. The [original layout](../../../scripts/village_house_press.py#L21-L42) stays intact.

| z | x=5 | x=6, y=2 | Added above at y=3 |
| --- | --- | --- | --- |
| 5 | aisle | original Depot under press | keep clear |
| 6 | aisle | Project Table facing west | Lever |
| 7 | aisle | Artisan linked to table | Test motor facing down |
| 8 | aisle | original bed | none |

[Direct control](direct.txt) stopped at the first obstruction. Ingot one entered the depot at tick 60 and reached the drawer as an ingot at 81. Zero sheets and zero ledgers. The second ingot stayed in the actor’s other hotbar slot. This passing control requires the obstruction.

[Lever run](lever.txt) started from scratch with two single ingots, the other three ingredients, zero downstream brass, zero sheets and zero ledgers. The [recipe](../../../coppermine/src/main/resources/data/coppermine/recipe/order_ledger.json) requires both sheets.

| GameTest tick | Observed |
| --- | --- |
| 60 → 186 → 226 | First ingot placed, sheet visible, pull released after 40 ticks |
| 241 → 341 | One sheet in drawer for 100 unpaused ticks. All three other items intact. Zero paid or finished ledgers. “Supply 1 × Brass Sheet to workshop stock” |
| 341 → 361 → 487 → 527 | Paused, second ingot placed, second sheet visible, released 40 ticks later |
| 529 | Depot empty, depot-facing transfer reported movement and one paid ledger pending. Both sheets and all three other ingredients spent in the same sampled tick as the transfer |
| 561 → 681 | One ledger in drawer, one batch, zero pending, zero crafts remaining. Unchanged for 120 further ticks. No nearby dropped items |

The second sheet was observed on the depot. Sampling did not resolve an intermediate drawer count of two before payment. Neither sheet passed through the actor’s inventory.

## Reproduce

[Assignment](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8206948297) on #836 `196745556e1b8bc4983dbc78ac030bf7dcb91bbf`. In a disposable checkout of this evidence branch with JDK 21, Python 3 and private populated offline Gradle and locked mod caches, run from the root.

```sh
python3 -B docs/evidence/press-ledger-810/replay.py direct
python3 -B docs/evidence/press-ledger-810/replay.py lever
```

[Runner](replay.py) and [opt-in build](probe.gradle) select one NeoForge GameTest per fresh directory under ignored `runs/`. Both local runs compiled and passed 1/1 on Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, OpenJDK 21.0.13.1. The recorded runs used four active JVM processors and tiered compilation level 1. Ticks may vary. Excerpts include fresh server.properties and public key lookup errors at startup. Both servers saved all dimensions and exited normally.

**Staged.** [The fixture](java/dev/zythis/coppermine/PressLedger810.java) used the [settlement placement helper](../../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageJobGameTests.java#L52-L69) with the SKY palette and no rotation. It supplied the equipment and materials, positioned a synthetic player in the aisle, staged a 64 RPM Creative Motor above the Artisan, seeded the three drawer items and set the target and count through server methods.

**Executed.** Reach and block ray checks, block placement and use, table menu button handlers, two depot inputs, the house’s own 8 RPM press, lever clicks, face transfers, actual Artisan crafting, payment and delivery. No handoff script moved an item between machines. No blind or human play, client UI, survival power routing, villager pathing or other orientations were tested.
