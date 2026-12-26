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
