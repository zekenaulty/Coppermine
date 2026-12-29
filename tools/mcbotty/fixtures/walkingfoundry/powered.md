# One sheet on a powered deck · #613

[Manual pilot](press.md) · [Measured run](proof/observed.json) · [Focused check](proof/PoweredBend.java)

The server moved 30 blocks and one glow frame east across a chunk boundary. Relative to the mast, the workpiece went south to the press, east around the corner and south to the red outlet. At +10 the sheet passed the old receiver. At +12 it waited for the chosen receiver. At +16 the frame was empty and the sheet was still ashore.

## How it moves

In a new disposable world use the [bent drawing and four frames](press.md#choose-the-path-before-loading). The automated check raises everything 158 blocks, placing the gold corner at (9, 100, 7). The tiles select the path. The test seeds this build and uses one embedded Survival player. It clears the generated starter kit only before placing the input.

Place a Create Creative Motor facing east at (8, 100, 5). Lay east-facing gantry shafts from x=9 through x=25 at the same height and z. Leave redstone off. Set the motor to −64 RPM. Use the following player commands for the raised course.

```text
/walk719 gantry 9 100 7
/walk719 drive
/walk719 status
/walk719 stop
```

The gantry binding uses receipt version 3. Manual advance and the inert deck controls cannot move it. Use `drive` after a hold or restart. A restart discards the running state and any fraction of a step. Versions 1 and 2 retain their controls.

[GantryDrive](GantryDrive.java) follows the loaded rail from the motor through the pickup to the next cell. Create owns the RPM, direction and network. One block of accumulated `getPinionMovementSpeed()` from the current shaft permits one existing [press action](PressRun.java) or one deck translation. Before each action the pilot checks authority, route, frame identities, stacks and clearance. The QA adapter moves the selected blocks. It adds no native carriage, stress charge, fuel price or production registration. The empty rail has zero stress. No riders or cutting.

## Repeat the check

Use an isolated checkout with a prepared Java 21 and Gradle cache, the locked mods and Python 3. From the repository root run

```sh
python3 tools/mcbotty/fixtures/walkingfoundry/proof/run.py > .local/bend.json
```

The [runner](proof/run.py) compiles the project with test sources and builds a separate pilot jar with `--proof`. Each process runs just `poweredBend613` in a new `runs/qa-server-bend613-*` directory. It uses the headless NeoForge GameTest server. The shared test catalog, normal GameTest world and regular pilot jar exclude this test. Each run retains its private log and stopped files. Compare the counts and ordering across runs. New frame UUIDs, chunk counts and identity digests can differ.

## What to inspect

In each trace read the GameTest tick, receipt, carrier coordinates, then the actual feed, carrier, straight and bent frame stacks. The press and delivery counts come from the receipt phase. Check them against the stacks. [The stopped reader](verify_press.py) separately checks the swept cells, four anchored identities, player data, entity regions including drops, and block entity contents. The runner checks all 17 shafts and compares the deck and identity digests across restarts.

| Stage | Deck | Receipt | Physical result |
| --- | ---: | --- | --- |
| bend | +4 | +4 pressed | Sheet aboard at (16, 101, 9) with the drive still engaged at test end |
| lag | +4 | +3 pressed | Hold on the mismatched route |
| wait | +12 | +12 pressed | Emerald in the chosen tray, one sheet aboard |
| land | +12 | +12 delivered | Full and swapped receivers held. Original tray received one sheet |
| split | +12 | +12 delivered | Earlier frame image still has the sheet aboard. Hold |
| stale | +12 | +12 pressed | Later frame image already has the sheet ashore. Hold |
| away | +16 | +16 delivered | Empty deck, one sheet in the chosen tray |
| retry | +16 | +16 delivered | Replay refused with the same counts |

**Interrupted saves.** The pilot writes an additional Minecraft SavedData file at +3 and immediately after handoff. Only that part of the save goes to the separate file. After shutdown the runner pairs different revisions of real files in new disposable copies. Each inconsistent copy gets its own JVM. The successful route continues only from the coherent parent. No live file replacement, forced process kill, reconciliation by clock or automatic repair. This checks specific interrupted write orders. It cannot establish crash atomicity or detect a consistent rollback of every file.

**Power control.** The first two actions took 16 ticks at −64 RPM. With the motor removed, the ingot stayed on the deck at +1 for 12 ticks. Reconnecting and explicitly starting at −128 RPM took 20 ticks for five actions through +4. The drive shut off on the full receiver and again when the two empty receiver identities traded places after starting. Only the original arrangement accepted the sheet. This is a server observation. Client appearance and native contraption physics remain untested.

## Build record

The eight boots ran on [f189fc4d](https://github.com/zekenaulty/Coppermine/commit/f189fc4d098e52f42dec466e3f207a129376f4d9) over `81c166bc`, Java 21, Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. The proof jar SHA-256 was `3c6bb43b5d1c6689ab2b602db99fee614cd1f85628eefbc84f25104233fea080`. Each process reported one required test passed and all dimensions saved. The subsequent trace check replayed all 33 live readings on the coherent path and verified exactly 20 transitions. The independent reader found one sheet and zero ingots in each of the eight stopped images. All boots logged a failed Yggdrasil public key lookup. The embedded player needs no external login.

In the first setup the pilot refused to bind while the test player held the starter kit. An earlier receipt copy used a path without a parent and the asynchronous save failed after the GameTest reported success. Those attempts are excluded. The runner checks shutdown and reads the actual files before accepting a result.
