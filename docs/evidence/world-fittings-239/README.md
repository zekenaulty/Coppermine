# Operating a nozzle and intake in Survival

[Issue #239](https://github.com/zekenaulty/Coppermine/issues/239) · [Setup guide](../../conduits.md#sending-a-packet-into-the-world) · [Native Create controls](../create-ports-239/README.md)

McBotty ran Coppermine 0.41.0, [source b76f4b49](https://github.com/zekenaulty/Coppermine/commit/b76f4b4972b5b170721aafa9a433e492aa502c80), on a fresh flat dedicated server. The installer used a 1280 × 720 client at GUI scale 2. SHA-256 of the game JAR was `741ed637d2e02d12f5b7bf7315e6acce2d342cefce3c935a6f294903cd055bd3`. [CI on this revision](https://github.com/zekenaulty/Coppermine/actions/runs/51887108248) passed all 1,701 required tests.

## Reproduce the controls

1. On a solid floor, place conduits six blocks apart, each with one vanilla barrel to its south and air to its north. Use the Items tab and turn **To block** on for each south arm. Leave all channels white. Place four copper ingots named **Morning Freight 239** in the first barrel and keep a fifth one as a sample in the second hotbar slot.
2. Aim the Omni Tool at the first north face with a plain Dropper in the off hand. Click [Fit out](dropper-fit.png), copy the hotbar sample and select **Exact**. Read the source while [paused](dropper-paused.png) and again after switching Never to Always. Click **Eject**. Check the [nozzle](dropper-active.png), source and [loose packet](dropper-world.png).
3. At the second site, use a plain Hopper in the off hand and click [Fit in](hopper-fit.png). Repeat the [Exact and signal steps](hopper-paused.png), then click **Collect**. Check the [intake](hopper-active.png), [remaining stack](hopper-world.png) and receiver.

RCON placed the blocks and stock, positioned the player and supplied each part. The Survival client installed and configured both fittings. For the intake check, RCON moved the observed four-unit entity from the outlet cell to the intake cell and added one unnamed copper ingot. That isolates filtering from transport. The [water and washing fan tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitWorldGameTests.java) exercise physical travel separately.

## Account for each ingot

| Observation | Source | Outlet | Intake | Receiver | Unnamed control at intake | Sample in hotbar |
|---|---:|---:|---:|---:|---:|---:|
| Before fitting | 4 | 0 | 0 | 0 | 0 | 1 |
| Nozzle at Never | 4 | 0 | 0 | 0 | 0 | 1 |
| Always, Eject off | 4 | 0 | 0 | 0 | 0 | 1 |
| Eject on | 0 | 4 | 0 | 0 | 0 | 1 |
| Intake at Never | 0 | 0 | 4 | 0 | 1 | 1 |
| Always, Collect off | 0 | 0 | 4 | 0 | 1 | 1 |
| Collect on | 0 | 0 | 0 | 4 | 1 | 1 |

Read both barrels, loose stacks in each cell and across the fixture, and the player's inventory after each step. Check the custom name on the sample, in transit and at the receiver. Both parts left the off hand exactly once. No server command modified a port, filter or fitting.

[Observation record](observations.json) gives the McBotty frame actions and game ticks. The raw counts combine named ingots and the plain control. The four name flags follow the same order as the counts. The command used to count the player's copper was `clear Conductor minecraft:copper_ingot 0`, which leaves the sample in place. Direct block and entity reads checked its name and the other stacks.

The port map in these frames still calls the armed directions **To block** and **From block** below the diagram. The main controls already say **Eject** and **Collect**. A follow-up in this PR labels the summary and face tooltip with the fitting type and armed state. These frames establish the original control sequence only. Server tick lag makes this run unsuitable for throughput measurements.
