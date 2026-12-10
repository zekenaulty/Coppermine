# Remote furnace test

On December 6, 2026, Mycraft 0.2.0 kept a furnace running in one remote chunk using FTB Chunks. A second, claimed-only furnace made no progress in the same interval. Releasing the first furnace’s FTB ticket also stopped its progress.

## Test conditions

- Local dedicated server, Minecraft 1.21.1, NeoForge 21.1.268 and FTB Chunks 2101.1.24. The server listened on loopback. Its simulation distance was six chunks and its view distance was eight.
- One client, Dev, remained online at approximately `(2.5, 100, -2.5)` in the Overworld. Both test furnaces were over 22,000 blocks away. The test never moved the player.
- Two previously unclaimed chunks in the Overworld. Dev’s team claimed both. For setup, each furnace site briefly used its own FTB ticket. The control ticket was removed before testing began. The loaded site was at block `(16008, 302, 16008)`, chunk `[1000, 1000]`. The control was at `(18008, 302, 16008)`, chunk `[1125, 1000]`.
- Both blocks were confirmed to be air before placement. Each new furnace received 32 cobblestone and four coal through inventory slots. Both reported a 200-tick recipe. The server ran at ordinary speed without a vanilla force-load ticket. FTB’s server configuration used its default loading mode and an allowance of 25 per team during this test.

## Observations

| Condition | Observation |
| --- | --- |
| Remote worksite with FTB ticket | `ftbchunks info` reported Dev as owner with force-loading on. Across world ticks 3579–4237, the furnace produced three stone, leaving 29 cobblestone. Both the live block inventory and the saved region data showed the output. |
| Remote control with claim only | After the control’s setup ticket was released, `execute unless loaded` succeeded. Before and after the worksite interval, the control’s saved inventory had 32 cobblestone, three unburned coal and zero stone. Its cooking counter remained 15 and its burn counter remained 1586. Reading saved region data avoided loading it just to inspect it. |
| Worksite after ticket release | FTB reported force-loading off and the server reported the position unloaded. Across another 281 world ticks, the saved furnace remained at three stone, with cooking counter 85 and burn counter 916. It still had input and fuel available. |
| Cleanup | Both test inventories were emptied and both test blocks restored to air. Both tickets were released, both claims removed, and the world saved. Both positions were unloaded and the saved furnace block entities were absent. The team’s stored claim list was empty. Terrain generated to run the test remains in the dedicated development world. |

The test used `execute as Dev in minecraft:overworld positioned <x> <y> <z> run ftbchunks claim|load|unload|unclaim`, running one action at a time. FTB’s [1.21.1 command documentation](https://docs.feed-the-beast.com/mod-docs/1.21.1/mods/suite/Chunks/commands/) describes these actions. An earlier fixture populated the furnace by writing block data directly. It did not complete a batch during observation and was cleared. Only the second run, with a confirmed recipe duration, supplies the results above. After Dev disconnected, the server confirmed zero players, saved all dimensions and exited normally with Gradle exit code 0.

This covers one online team and one ticking furnace. It does not establish offline loading, multiplayer contention, networked factory performance, restart persistence of active tickets, or a safe shipping allowance. The client map and quest book have separate acceptance checks.
