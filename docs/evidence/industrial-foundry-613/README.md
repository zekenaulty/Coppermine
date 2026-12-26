# First pour on a small water wheel

[Build guide](../../industrial-foundry.md) · [Daytime scope](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8098339881) · [Approved gates](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8092375225)

## Interrupted batch

McBotty with one Survival client and a disposable loopback dedicated server, flat seed 61, Normal, 960 × 720 at GUI scale 2. Both sides loaded the same release JAR from `cdb1812e8c85825867c6d1d45568f59034594481`, SHA-256 `ab5e2e65178c68031192bda7f9620afa0c0446b383cef15525ca825867b42084`. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Java 21. No refinery was placed until after collection. Setup supplied the blocks and starting stock. The operator used ordinary hand controls, including the Form and Pour buttons. Server commands inspected the job, interrupted services and performed clean saves.

The controller at (40, −59, 40) faced south. A shaft at Z 39 connected it to a small water wheel at Z 38. Water flowed under the wheel from X 39. The isolated base Solar Hearth sat under the controller. The wheel reported **8 RPM** and **64 of 256 SU**. The hearth reported **10,000 W** and **1,000 W net** while serving the machine. The test ran at normal speed during the pour. An earlier frozen-clock probe made the live Create speed read zero, so measurement used running ticks.

[Sampled server state](interrupted.csv) records the game tick immediately before each read. Consecutive fields can straddle a tick. The controller column counts its single workpiece, locked until IDLE. The reserve column also includes staged water before a pour. Paired reload checks compared the entire saved charge including the mold name. Each restart followed an explicit save with flush, a client disconnect, a normal stop and a fresh server process on the same world.

| Check | Observation |
| --- | --- |
| [Missing outlet](refused.png) | Form indicated the right support at (42, −59, 40). No operator, mold, iron or water was committed. |
| Restored support | The dry run completed a full 1,200 RPM-ticks. The operator fitted the mold named First Pour, supplied four plain iron blocks and used one water bucket. The empty bucket came back immediately. |
| Loss of service | A redstone block below the hearth held the charge at 17 deliveries. Removing the wheel held it at 22. Removing the west brick against the controller held it at 26. Each interruption preserved the whole charge across at least 40 running ticks. |
| First restart | At ticks 5,657 and 6,651 the same job had 26 deliveries, zero travel and 1,000 mB. Restoring the brick resumed it. |
| Second restart | Ticks 7,598 and 8,412 match at 64 deliveries, 2,400 RPM-ticks of travel and 750 mB. Repair finished the quench with zero water left, one cooled bedplate, one fitted mold and the first empty bucket. |
| [Full output](blocked.png) | Four more blocks and another 1,000 mB could be staged. Pour stayed disabled. With all 36 inventory slots occupied, the casting stayed in the controller. Clearing the temporary filler and using the right support twice with empty hands yielded exactly one bedplate. |
| Installation | [Two bare supports](no-refinery.png) refused that casting. Placing a south-facing Advanced Refinery two cells east of the left support allowed [one installation](seated.png). Only the left support held an item. Lifting it returned exactly one to the player. |
| [Recovery](returns.png) | Withdrawing the unused charge and lifting the mold left the controller empty. The player held one plate, the same named mold, four unused iron blocks, one water bucket and one empty bucket. |

## Fresh kiln lesson and two paid pours

Repeat on a fresh disposable world with the same settings. Both sides used `0fa6a8d4070d5d5c4a706181181ef79c49fdabd2`, SHA-256 `5aa8c37de1594641c40d4f9928d1ef4c3c69fd1c545b3026b599b2d6a37c799f`. The update separates tipping and quenching from melt progress and shortens the repair prompt. [Setup and service coordinates](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8099467451) also apply here, except the operator crafted and placed the controller. No Advanced Refinery or pre-existing castings anywhere in this fixture.

![Active assembly with one water wheel and no refinery](frame.png)

1. The server placed the nine recipe parts at the Project Table and the four cobblestone in the furnace. The original [locked grid](locked.png) became [craftable](unlocked.png) after the player crouch-used a copper ingot on the furnace, the furnace burned coal and all four stone passed through the hopper into a single chest. The personal kiln advancement changed from absent to earned. Shift-clicking the result cleared the grid, awarded the fabrication receipt and delivered one controller.
2. The player placed that controller over the hearth, opened the [three-layer guide](form.png) and formed the machine. Supplied consumables, a named mold and a real wheel driving the shaft were sufficient for both batches. No protected recipe, paid work or advancement was granted by command.
3. The [running-clock samples](timing.csv) bracket each changed reading with server game time. The first pour was in MELT with zero deliveries at ticks 5,235–5,237. The [ladle](turning.png) had started moving at 5,870–5,871. At tick 6,208 just 50 mB remained. The cooled plate appeared at 6,209–6,210. About **49 seconds** of game time at 20 TPS, excluding loading and the dry run. Sampling spans ticks and misses some states. At 8 RPM the model predicts 631–640 ticks to collect 64 fresh ten-tick deliveries, 300 ticks to turn twice and 40 ticks to quench. Only the melt accounts for the 288 kJ in those 64 Kindled deliveries. The connected hearth continues to consume heat during the other phases.
4. The [second batch](packing.csv) stopped at nine paid deliveries. Crouch-using a Create wrench returned one packed controller. Its cargo matched the saved charge before removal and after hand placement. The replacement started unformed, repeated the dry test without charging for it and continued the same job. Removing a brick again held the [quench at 800 mB](cooling.png). Repair finished it. The [final inventory](pair.png) held two plates, the same named mold and two empty buckets. The controller had no remaining stock.

### Limits

Normal was the live profile. The [route checker](../../../scripts/audit_production.py) found the recipe chain and terminal pour reachable on all four profiles with the Advanced Refinery excluded and no initial casting. It models replenishable stock and station actions. Gathering time, abrupt process death between saves, multi-player contention and shared continuous supply were outside these runs.

The [four-refinery baseline](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8087023575) measured 1,024 ingots per 20 ticks preloaded and 512 on shared feed. Those are ordinary refinery workloads. This hand-served casting consumes 36 ingots per plate and a bucketful of water. It adds no throughput multiplier. No conduit, gearing or refinery rates were changed.
