# Two barrels compete for copper · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

**One priority edit reversed delivery.** The selected receiver started below its competitor. Raising it above the competitor sent the next stack to the selected barrel. When that barrel filled, the other received the following stack. This checks order and fallback. The source rate and channels stayed fixed.

## What moved

The [control](https://github.com/zekenaulty/Coppermine/commit/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3) used one fixture command between batches. The [station build](https://github.com/zekenaulty/Coppermine/commit/fbe79ae798fe693d4ce6140955e4a1bffe053d4e) used a real Apply. Both ran on separate new worlds. Each pulse introduced 64 copper into an empty source slot. The table and players held no copper or iron, and no loose ingots were found at the readings. Both filters show a copper sample that is not inventory.

| Event | Control ticks | Station ticks | Selected copper | Other copper |
| --- | --- | --- | ---: | ---: |
| Priority −1, competitor 0 | 2256–2268 | 3680–3692 | 0 | 64 |
| Priority +1, competitor 0 | 2440–2451 | 4228–4249 | 64 | 64 |
| Preferred barrel full | 2453–2469 | 4250–4271 | 64 | 128 |

Both receivers accepted yellow on a copper allowlist at the same distance. The north source had round robin off. The selected barrel at (40, −59, 37) connected to the pipe's south arm through its north face. On the second page **Rule 2/3** selected **Items rule 4**, targeting the top. Its blue extraction channel, speed, filter and neighbouring rules stayed unchanged. The second barrel was directly above the pipe. Before the last pulse, 26 cobblestone filled the remaining 26 slots in the selected barrel.

[Control readings](control.json) · [Station readings](trial.json). Intervals run from just before loading stock through completion of the server reads. No estimate of client latency, tick rate or maximum throughput follows from these intervals.

## Two editors

A channel draft reset on switching to Priority. Cancelling a priority change left the saved rule at −1. At 4174–4175 the source still held five iron, the other buyer held 64 copper and both proposals remained unsaved.

| Player | Proposed | After the writer pressed Apply | Reopened Priority |
| --- | --- | --- | --- |
| Writer, GUI 2 | [−1 → +1](writer-proposal.png) | [Priority saved](writer-receipt.png) | [+1](writer-saved.png) |
| Peer, GUI 3 | [−1 → −2](peer-proposal.png) | [View changed](peer-receipt.png) | [+1](peer-saved.png) |

One handled Apply on the writer. The peer lost the draft during refresh before a second submission. Server tests cover an actual competing commit in each order. Live [−99](minimum.png) and [+99](maximum.png) previews stopped at their limits. Both were cancelled. Item and fluid commits at the two limits were exercised in GameTests.

## Losing the right to edit

- On the same pair after delivery, the peer left the station, created a party and confirmed public Block Interact and private Block Edit. Claiming the single shared chunk (2, 2) at ticks 5481–5489 dropped the writer’s [unsent +2](uncommitted.png). [Rule and Supply remained](revoked.png). The first ownership query used the command source's location and stopped the check. Reading at the peer and the barrel confirmed the owner and no forced load. No claim or click repeated. The peer released the chunk and left the party. A new draft showed [the saved +1](restored.png). This exercises the combined policy for an outsider. It does not isolate the station, pipe or buyer.
- With a fresh [zero proposal](hidden-preview.png), a fixture command set the hidden conduit at (48, −59, 40) to `ClosedSides:32`, read it back and removed the tag. The initial and final block records matched within tick 6391. The client [discarded the draft](hidden-stale.png). These commands reload block data. This cannot distinguish the revision change on reload from the closure itself. The server test separately uses the native side controls.
- Both drafts disappeared before Apply. [Server tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/StationExplorerEditGameTests.java) send the old requests to exercise the last server check as well.

The same rule [showed +1 after restart](reloaded.png). Stock was unchanged at both stops. [Additional readings](checks.json) separate server ticks from client frame intervals. [Stopped saves](stopped.json) show one copy of the fields common to the control, the first shutdown and the second shutdown. All three terminal areas fit in one chunk. The comparison covers the barrels and their slots, terminal ports and extra rule, station exit and inventory, and each player's copper and iron. It covers normal shutdown only.

## Reproduce

1. Use [McBotty](../../../tools/mcbotty/README.md) and a new disposable loopback server per build. Flat seed 232, Peaceful, Normal industry, view and simulation distance 3, spawn radius 0, noon and daylight cycle off. No operators. Two English Survival clients, 960×720, GUI 2 and 3, render distance 4, empty slot 8 and offhand, no other players or RCON readers. These trials used software rendering with a 15 FPS cap. The server used 2,500 MiB and each client 3,584 MiB.
2. For the control start the old game with `--control` on the **scenario** below. For the direct edit use matching new builds and omit that flag. The command builds the fixture, introduces the three pulses, fills only empty slots, checks stock and settings and leaves the assembly intact. Inspect each player's frames. Stop on an unconfirmed action. Never retry a submission or a load of stock. The original control ran in stages before the continuous scenario was assembled, then passed the same ledger checks.

```sh
python3 -B tools/mcbotty/scenarios/explorer_priority.py \
  --server-dir runs/qa-server-priview --writer runs/qa-client-pria \
  --peer runs/qa-client-prib --evidence .local/priority-trial
```

3. The version, claim, route, limit and restart checks above are separate from that replay. For version checking, connect the old GUI 3 client to the new server once before admitting either player. [NeoForge rejected it](versions.png) with zero players online. Its log named exactly `coppermine:station_channel` (client 2, server 3) and `coppermine:station_scene` (4, 5). Capture that screen with zero settle ticks since there is no world clock. Both matching clients joined. For the two limit previews start from +1, click + 98 times and cancel, then click − 100 times and cancel. Verify each outward button disables. After disconnecting and stopping the server, use [world_files.py](../../../tools/mcbotty/world_files.py) to read Overworld chunk (2, 2) and both player inventories. Restart and reopen the same rule before the final stop.
4. Run `python3 -B tools/mcbotty/explorer_priority_test.py` against both recordings. The focused server run `runGameTestServer -PgameTests=explorer` passed 39 required cases. It includes the eight registered versions, 768 rules at eight bytes each with both filter summaries, bounds, identity, claims, two editors, clipboard races and save/load.

| Build | Revision | Play jar SHA-256 |
| --- | --- | --- |
| Control | `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3` | `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` |
| Station edit | `fbe79ae798fe693d4ce6140955e4a1bffe053d4e` | `175d4ddf291398c70d7ee29e5fd3fc57eeafd68b7c3184232b9ad4a6d263e9da` |
