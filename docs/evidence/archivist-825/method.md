# Replay the paid departure

Run only in an empty disposable QA export. [PaidDeparture825.java.txt](PaidDeparture825.java.txt) follows [Deep’s dedicated restart fixture](../deep-818/CustodyRestart818.java.txt). The Gradle init script adds the driver to the temporary copperTests build only. No GameTest suite, client, shared installation or played save is involved. The point of running locally is to fork one clean shutdown into independent server processes before the first resumed level tick.

Use Linux, JDK 21, a populated offline Gradle cache, the matching [offline dependency cache](../../handoff/engineering.md), a private directory with room for five worlds and an unused loopback port 28251. Set `ACCEPTED_EULA` to an existing accepted disposable QA eula.txt and `QA_CACHE` to the disposable mod cache directory named `coppermine`. From the evidence checkout run

```bash
set -euo pipefail
umask 077
export ACCEPTED_EULA
D="$PWD/docs/evidence/archivist-825"
Q=$(mktemp -d)
git archive 5cbced9c33c7b1edd8f4f269467157dc17c08fb7 -- . ':!docs' ':!art' ':!qa' ':!packs' ':!assets' ':!tools' ':!.agents' | tar -x -C "$Q"
mkdir -p "$Q/.local/mod-cache"
cp -a "${QA_CACHE:?}" "$Q/.local/mod-cache/coppermine"
cd "$Q"
bash "$D/replay.sh"
python3 "$D/readback.py" .local/k3 > observed.txt
```

The script checks the completion marker, PASS, dimension saves and Gradle success. A failure can halt the server cleanly too. Inspect `.local/k3/{seed,early,late,locked,approach}.log` for the first divergence. Use another fresh directory on retry. Never start a branch from its predecessor’s settled world.

## What the driver does

- Stages a flat Peaceful street at spawn, high above terrain. Home is (4,244,3). The empty receiver is nine blocks south of home and accepts on its north face. The powered west builder and east producer face inward, each with a 256 RPM creative motor. The south dock has a 24,000 DU cell and ordinary Deliver stays off. Builder unbraked throughout. The personal WALK sheet, fences and lanterns, tools, module, reserve and Keep order are staged. The four gaps are X 11, 10, 9, 8 at Y 244 and Z 9 in mask order. These offsets keep the entire installation in one chunk. This is an equivalent street, separate from the uncoached trial.
- Uses an embedded ServerPlayer in the level, outside PlayerList. Sends the real Coordinator menu edit at 64 protected, then deposits eight stone together through the drawer helper. Reads the server Trip snapshot through a fresh menu at each observation. The presence of a nonzero Choice button token is represented by 1. The random token itself cannot be compared between menus.
- Ends the first process at the first server Post with the four in the courier. Saves the embedded player’s normal tag privately and removes that player from the level. The world saves through ordinary shutdown. An independent text witness carries the wall timestamp, game tick, worker IDs, order ID, trip, body, owner, both endpoint identities and charge. Nothing restores inventory or the route from that witness.
- Starts each branch from a separate copy of the same closed world. Reads the resident workshop in ServerTickEvent.Pre before reattaching the owner. Requires unchanged witness, phase, cargo, reserve, empty receiver and four holes. Then compares immediate rejoin with rejoin after 240 level ticks absent. Applies a temporary LockCode to the original receiver’s current tag in two variants. In `locked` this happens after the cold reading. In `approach` it happens at Pre once the owned walker is within 0.8 blocks of the north approach, just before the outbound step. Verifies denied worker access without changing the installation. Removes the lock from a fresh live tag after redocking and verifies access again. The fixture never inserts cargo at the receiver, commands a return or repeats the grant.
- Records changes at Post and samples moving cargo every 20 server ticks. Every observed Post checks stock conservation, the reserve floor, matching cargo, actual receiver stock, each paver, local loose stone and bricks, worker identity while the body is visible, one trip ID only, ordinary Deliver off and no outstanding grant after pickup. The paid producer output and the Coordinator pending column describe the same units. Count them once. Returned is cumulative and already back in stock. The balance after supply is stone + home + producer pending + cargo + receiver + placed = 72. It must settle with two deposited crafts, no paid work or cargo and four pavers, then hold for 100 more ticks.

## Read the evidence

[readback.py](readback.py) checks the common witness, unchanged physical counts and charge across rejoin, both final distributions, distinct turn messages and exact Trip payload comparisons after token normalization. An early or late navigation attempt can shift ticks and charge. Compare local observations instead of diffing timestamps.

- `t` is the process server tick. `g` is saved world game time. Pre at t1 precedes any new level work. Pre at t241 follows 240 resumed level ticks. `ms` is monotonic elapsed time since the first server tick hook in that JVM. `cutMs` is wall time since logout including shutdown, copies and any previous runs in this serial replay. It measures neither simulated progress nor individual boot cost.
- `owner` is distance in blocks to the bottom center of home, or absent from the level. `body` is the walking projection’s trip ticks and block position. A dash means no resolved body at this observation. Ownership resides at the dock. `du` is the cell charge.
- After the phase, the slash columns are stone / home / floor / free / producer pending / order pending / cargo / receiver / cumulative returns / four paver bits. `pref` is an unused preference, `once` the active one-time delivery. A new offer is possible after redocking. It takes a new choice to activate it.
- `site` means block ticking / entity ticking range / entity section loaded / explicitly forced. Reads require a resident chunk via getChunkNow. Vanilla ServerLevel.saveDebugReport records visible holders. The trace includes only the home row from chunks.csv at selected boundaries. Fields are x, z, level, in_memory, status, full_status, accessible_ready, ticking_ready, entity_ticking_ready, ticket, spawning, block_entity_count, ticking_ticket, ticking_level, block_ticks, fluid_ticks. The debug ticket is the reported ticket for that holder, never a complete census of all tickets. Keep the full local debug reports and worlds private.
- Separate the fixture’s physical audit from player-visible state. It can read the locked table for accounting. It never opens a menu for an absent owner. The recorded Trip data are server menu snapshots, without rendering, network delay or a human response. A future observation after a tick can already show new work.

## Log caveats

The dedicated offline server logged failed online key and version checks. Each debug dump also generated an `example_crash.txt`. On this build the dump can log `Negative index in crash report handler` and `Preparing crash report`. I checked the actual example (`Level dump`, `java.lang.Exception: dummy`, from ServerLevel.saveDebugReport) and the installed method’s use of ReportType.TEST. Verify that each such message corresponds to the requested dump and that the process then passes, saves all dimensions and exits successfully. Investigate any other crash or missing completion. The comparison at `2c16744f` ran without debug dumps.
