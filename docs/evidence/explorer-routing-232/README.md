# Who gets the next delivery? · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

**The farther barrel and tank each got the first turn after Round robin resumed.** A real delivery during preview advanced both turns. Switching to Nearest first, making two more deliveries and restarting the server preserved the saved positions. This matches the [local controls](https://github.com/zekenaulty/Coppermine/blob/0cd48ceed3020093eaaf22189cf72c91d373ba8e/docs/evidence/local-routing-232/README.md) for equal priority.

## Where the stock went

Two players opened the same Project Table at (40, −59, 40). Its east branch had 27 conduits and four receivers. From the [first page](initial/item/first.png) both chose Follow at the far end of the branch. From there they selected the [source barrel](initial/item/source.png) and [source tank](initial/fluid/source.png) on opposite arms of one conduit at (39, −59, 36). The near and far receivers sat at x = 44 and 48. The barrels were at z = 37, the individual Create tanks at z = 35. Each delivery moved 64 iron ingots and 500 mB of water.

| Server tick | Action | Near iron | Far iron | Near mB | Far mB | Both source cursors |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 4317 | Changed fields, cancelled | 0 | 0 | 0 | 0 | 0 |
| 4404 | Two unsent proposals | 0 | 0 | 0 | 0 | 0 |
| 4409 | Round robin during preview | 64 | 0 | 500 | 0 | 1 |
| 4468 | Only items changed to Nearest first | 64 | 0 | 500 | 0 | 1 |
| 4733 | Both sources on Nearest first | 64 | 0 | 500 | 0 | 1 |
| 4738 | First delivery | 128 | 0 | 1,000 | 0 | 1 |
| 4743 | Second delivery, then shutdown | 192 | 0 | 1,500 | 0 | 1 |
| 5419 | Same save after restart | 192 | 0 | 1,500 | 0 | 1 |
| 5967 | Both sources back on Round robin | 192 | 0 | 1,500 | 0 | 1 |
| 5972 | Far | 192 | 64 | 1,500 | 500 | 2 |
| 5977 | Near | 256 | 64 | 2,000 | 500 | 3 |
| 5982 | Far, then shutdown | 256 | 128 | 2,000 | 1,000 | 4 |

The [18 readings](trial.json) include stocks in source, near, far order and the corresponding saved ports. Live readings use flushed saves with the server clock frozen. Both stopped readings follow clean shutdowns. Three loads of one, two and three deliveries went into empty sources. Both ended empty. The receivers held all 384 iron and 3,000 mB of water. Each measured delivery advanced five server ticks. The unused brown insertion channel and +7 priority on the source barrel stayed intact. The timings describe this stepped fixture only.

## What the players saw

| Rule | First proposal | Saved | Reopened | After restart | Saved | Reopened |
| --- | --- | --- | --- | --- | --- | --- |
| Items, GUI 2 | [Nearest first](initial/item/proposal.png) | [Receipt](initial/item/receipt.png) | [Nearest first](initial/item/saved.png) | [Round robin](restart/item/proposal.png) | [Receipt](restart/item/receipt.png) | [Round robin](restart/item/saved.png) |
| Fluids, GUI 3 | [Nearest first](initial/fluid/proposal.png) | [Receipt](initial/fluid/receipt.png) | [Nearest first](initial/fluid/saved.png) | [Round robin](restart/fluid/proposal.png) | [Receipt](restart/fluid/receipt.png) | [Round robin](restart/fluid/saved.png) |

The first item edit cleared the other player’s unsent draft with [View changed](initial/fluid/invalidate.png). That player [opened a fresh proposal](initial/fluid/renewed.png) before applying. The [Apply log](applies.json) contains one handled click per source in each phase. Client frame times accompany the images in matching JSON files. The table above uses server time.

A separate first attempt ended after Cancel, before any Apply or material load. A server stall coincided with Edit disappearing. McBotty now waits for that control before opening the editor. The full trial started in a new world after startup generation settled.

## Opposite a world nozzle

A separate fresh flat world used a saved fitting with the GUI 3 player as owner on unclaimed land. Place one conduit at (41, −59, 40) east of the table, with its west item insertion on brown. Leave air to its north, with a north nozzle set to Never, and place an empty barrel to its south. Enable south item extraction on white at speed 7 and insertion on brown at priority +7. The [starting record](nozzle/before.json) shows the exact fixture fields. Use the current player’s UUID for the owner.

From the table choose Explore → S → Edit. The owner saw To, From and Priority, with no Routing button. Under From, one [proposed change](nozzle/proposal.png) from white to orange produced [Channel saved](nozzle/receipt.png). The [reopened editor](nozzle/saved.png) showed orange. The [second save](nozzle/after.json) differed only in the tick and the south extraction channel. The barrel stayed empty. This tests an existing paused fitting. Installation, payment and world ejection were outside the trial. Forged and stale Routing requests against this restriction were checked in server tests.

## Reproduce

Use the [McBotty guide](../../../tools/mcbotty/README.md) and a **new**, marked, dedicated loopback server. Reserve both clients, the whole server and RCON. The [scenario](../../../tools/mcbotty/scenarios/explorer_routing.py) builds into air, teleports the players, freezes and steps the server for measurements, flushes saves and stops the server twice.

- Run the [game build](https://github.com/zekenaulty/Coppermine/commit/56bf04a036880424aba75bbec92a0b4ca87deae2) with artifact SHA-256 `7404fc0934a071f345cc97e7930cdaee7492fa037a2801a48f91e165112dba7b` on server and both clients. These runs used Java 21, NeoForge 21.1.268, a 2,500 MiB server and 3,584 MiB per client.
- Flat seed 232, Peaceful, Normal industry, view and simulation distance 3, spawn radius 0, daylight cycling off at noon, no operators. Wait for background world generation to settle. Use two English Survival clients in the Overworld, empty hands and slot 8, no ingots or buckets, menus closed. Both windows were 960×720 with render distance 4 and a 10 FPS cap. Use GUI 2 for the writer and 3 for the peer.
- Run once, confirm a clean server exit, restart that same save with the same settings and rejoin both clients. Run the command again with `--resume`. Inspect each receipt, the saved modes and both server exits. Stop on ambiguity. Never repeat an interrupted phase, Apply or stock load. The separate version check uses an older client before joining the matching pair.

```sh
python3 -B tools/mcbotty/scenarios/explorer_routing.py \
  --server-dir runs/qa-server-routing232b --writer runs/qa-client-pria \
  --peer runs/qa-client-prib --evidence .local/routing-trial
```

`python3 -B tools/mcbotty/explorer_routing_test.py` checks the archived trial and deliberately changed readings. It does not play the game. The [edit](../../../coppermine/src/testmod/java/dev/zythis/coppermine/StationExplorerEditGameTests.java) and [clipboard](../../../coppermine/src/testmod/java/dev/zythis/coppermine/StationClipboardGameTests.java) server tests also exercise invalid requests, stale views, claim checks, competing commits and equal rules sharing service. The focused run with `-PgameTests=explorer,conduit_schedule,conduit_world,roundrobin` passed all 78 required tests.

## Compatibility

The [previous build](https://github.com/zekenaulty/Coppermine/commit/94c320d7b0f39ec8e4be569d0469525e383f9ca4) with artifact SHA-256 `1a60d5e9f7bd7a2d120ae8ac4f95935d7054cc21fce6072dc57db782dc20d7f6` was [refused before play](versions.png). The [two warnings and server count](versions.log.txt) show scene 5 → 6 and channel 3 → 4, then zero players. This checks old client to new server only. The [frame metadata](versions.json) has no in-world tick.
