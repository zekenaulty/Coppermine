# One ordinary paving save on #810

**Yes.** In one fresh GameTest world the game wrote the paid floor while the table's last completed record still held 68 stone bricks. A direct region read caught both values together. The two post-placement write callbacks were **2.037246 s apart**. The next table write recorded 67 and a clean shutdown preserved it. The second gap stayed air.

This measures a window in one instrumented run. No interruption, restart, second spend, withdrawal from the disputed stock or recovery was attempted. The fixture held the goods throughout. The measurement gives no crash survival probability, power-loss guarantee or incidence rate in play.

[Assignment](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8204978097) ·
[save ordering](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8202369202) ·
[earlier staged loader controls](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8203964150)

## One accepted action

Base `a24a4f520cbf5f30526d557dd630aa750b84b1db`, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, OpenJDK 21.0.13.1. GameTestServer world options use seed 0. The test position varies. Both columns were already resident in the overworld, in `r.-14755.13483.mca`.

| Watch | Block position | Chunk | Offset slot |
| --- | --- | --- | --- |
| X, paving | −7554552, −36, 6903732 | −472160, 431483 | 864 |
| T, table | −7554535, −35, 6903741 | −472159, 431483 | 865 |

The test set up an incomplete mixing house, synthetic owner, Project Table and stationary Artisan immediately south of T. The setup injected 64 + 4 stone bricks through the test deposit helper and reserved one stack. The owner was outside the server player list. The test invoked the real [stationary placement](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java) once on the server thread. It checked the bound masonry order, 68 → 67 physical, 4 → 3 available, X air → stone bricks and a second air cell at X west. Assignment and resulting stock and cells were checked again before finishing. This isolates the action from autonomous scheduling and player progression.

## What completed

Times are seconds from fixture construction on the monotonic clock in [trace.json](trace.json). The gate uses milliseconds relative to a separate wall clock sampled at startup. A gate is logged on change. “Selected” is a successful return from `ChunkMap.saveChunkIfNeeded`. “Write” is the normal return hook after the terrain stream closes in `RegionFileStorage.write`. A selection alone cannot establish a completed write.

| Seconds | Observation |
| ---: | --- |
| 9.949451 | X written. At 9.954674 X and the neighboring gap were air. No table yet. |
| 11.984084 | Stocked T. Its previous deadline had passed. T selected at 11.990750, written at 11.992939. |
| 11.998217 | Direct baseline read of 68 + air. |
| 11.999462–12.015123 | Tick 44183, stationary placement accepted. Both holders then accessible, ready, full and dirty. Both cooling down. |
| 19.946219 | X eligible at wall ms 19947. T's deadline was 21985. X selected at 19.948141. |
| 19.949282 | X write completed. At 19.950586 the direct read returned **68 + paved**. T had no intervening write. |
| 21.984044 | T eligible at wall ms 21985. T selected at 21.985541. |
| 21.986528 | T write completed. At 21.987493 the direct read returned **67 + paved**. |
| 26.017169 | Final running read still 67 + paved. Test finished at tick 94375. |
| 26.722226 | Another X write during teardown, before both flushing calls. |
| 26.858570, 26.875044 | Normal `saveAllChunks(true)` entries on shutdown. At 26.886649 the stopped-server read returned **67 + paved**. |

There were 15 non-flushing passes and no full flush during the action or observation. The table had already caught up incrementally before shutdown. [Log excerpts](shutdown.txt) show one required test passed and all dimensions saved. Fresh startup also reported absent server.properties and a failed public-key fetch. There were no reported save failures.

## Measurement limits

- [SaveChoice810](java/dev/zythis/coppermine/testmixin/SaveChoice810.java) reads existing holder state and cooldowns. [WriteReturn810](java/dev/zythis/coppermine/testmixin/WriteReturn810.java) timestamps normal returns for the two overworld terrain slots only. Neither requests work, changes deadlines, changes return values or waits for the other thread.
- On a changed completion counter [the test](java/dev/zythis/coppermine/OrdinarySave810.java) samples the same live region. [The reader](java/dev/zythis/coppermine/PavingDisk810.java) opens it read-only, reads T, X, X, T, checks matching compressed payloads, validates chunk positions and decodes the drawer and exact section palette entries. A counter change across the read discards that sample. No rejected samples here. No region assembly, game cache read or save calls by the probe.
- Callbacks, allocations, tick checks, logging and reads perturb timing. Reads took 0.877–5.054 ms including decoding, 1.255 ms for the mixed sample. The private scratch filesystem was Linux tmpfs. These observations concern file-visible records. The callback separation is neither continuous sampling nor a measured interval of guaranteed persistence.
- The setup deliberately staggered the fixture actions. It stocked T two seconds after seeing the initial air record and acted upon seeing the stocked baseline. Fallbacks at 14 s and 30 s were unused. It left both columns alone for 14 s after payment with a 46 s overall observation limit. The game chose the save times, eligibility and completion order. No sleep, forced save, unload request, extra ticket or process interruption.
- [Preflight](preflight.json) records an earlier empty-site harness check. A mistaken 1100-tick cutoff ended it after 0.659 s, before any stock, assignment or placement. GameTestServer runs tasks without waiting for 20 TPS. The paid trial used another fresh world, removed that early tick exit and raised the framework timeout to 2,000,000 ticks. The wall-clock limits and game clocks stayed unchanged. There was only one paid attempt.

## Reproduce

Check the captured chronology offline from the repository root with Python 3.11 or newer.

```sh
python3 -B docs/evidence/paving-save-810/check.py
```

To make an independent observation use a new disposable worktree at this evidence revision, Java 21, a private Gradle home and the project's already populated offline dependency caches. Follow the repository's disposable QA procedure. With TMPDIR set to a private scratch directory the measured run used these options.

```sh
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
python3 -B docs/evidence/paving-save-810/replay.py
```

[replay.py](replay.py) creates unique scratch under ignored `runs/`. [probe.gradle](probe.gradle) opts the evidence sources and two hooks into this GameTest build only. The runner prints its path and leaves the private log, pre-stop trace, final trace and disposable world there. No existing save is an input. A passing launch verifies the action and normal stop. Inspect the new trace separately. Timing, coordinates, callback order and whether a mixed sample occurs can vary. Missing baselines or ambiguous ordering are inconclusive.
