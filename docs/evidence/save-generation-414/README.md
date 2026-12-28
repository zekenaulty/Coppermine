# When a QA save is safe to inspect · #414

An ordinary save returned during Wilds generation. The Overworld region timestamp had **not changed** when the command returned. The persisted marker checks below include a later shutdown save. Neither an empty player list nor a save acknowledgment is evidence that the terrain workers have finished.

## Setup

December 27, 2026 Central, game revision `93dbd3df52da904ec117941215fc1353ebfea7da`, Coppermine 0.41.0, identical client and server JAR SHA-256 `4993122e46e77a6f6712aca9b4f22b74bbd910f2575a6b3d105452aa3c5ff341`. Disposable McBotty loopback dedicated server and one graphical client, Java 21, two processors per JVM, 2,496 and 3,584 MiB heaps respectively, normal 20 TPS and 60 s watchdog. Use fresh, separate flat worlds. See [McBotty](../../../tools/mcbotty/README.md) for preparation. Keep the world intact between boots of the same case.

## Active generation · [observations](observations.json)

1. Use seed 397, view/simulation 8/6 and the default Wilds reserve of two. Stay in the Overworld. In Creative, stand on a platform at (0.5, 100, 13.5). Set a floor lever at (0, 100, 15), a barrel with 17 copper ingots in its first slot at (0, 100, 16), and an X-axis oak log at (1, 100, 16). Give the player 11 bricks in hotbar slot 7 (zero-based). Switch the lever on using the client.
2. Check the server JVM from the fixture directory with JDK 21 `jcmd`. At tick 2,090 the frozen guard saw `wgen_fill_noise` in the noise aquifer and deferred. Resume ticks in a finally block. A busy probe must issue **no save**. Recheck the markers.
3. Separately sample worker CPU time, generation stages and region file changes in five-second windows while polling the server and player. Bracket one ordinary `save-all` with game-time queries. Require the success line. Check the level clock, player file and region timestamp, then [click the lever off](case1-after.png). Keep server and client responsive through the sample.

| Observation | Result |
| --- | --- |
| Two preceding windows and the overlapping window | Generation in all three, 4.46 worker CPU seconds in the last |
| Ordinary command | 66.396 ms between ticks 2,294 and 2,295 |
| Immediately visible | Level 2,294, player position and bricks matched, region timestamp unchanged |
| Probes around the command | 81 server and 30 client successes, lever off at 2,298 |
| First 45 complete five-second windows after logout | Generation in all 45 |
| Further observation | Two more active windows, then two quiet |

4. After logout and settling, use a normal stop. Require new shutdown completion messages, release of the same world lock and successful launcher exit. Read the stopped level, both chunks and player. The level was at 7,840 and both marker chunks at 2,859. A chunk's last update need not equal the world clock. Restart without preparing again. On rejoin at 8,126 the markers matched at 8,129, including the lever still off. The [next click](rejoined.png) switched it on at 8,137.
5. Test the live reader with a backstop that would block any attempted flush during this busy case. It deferred on changing counters or regions at 8,324 and on sampled generation in the next probe (start 9,023, frozen 9,024). Both resumed ticks without attempting a flush or reading the chunks. The earlier reader stopped on the first changed interval. The final live reader permits bounded settling after a changed interval but still refuses observed generation or a busy worker immediately.
6. Create a fresh FTB server team and check its unique name after an ordinary save (9,025–9,026). Its file was already present before this save. This checks discoverability only.

## Quiet live read · [placement records](placement.json)

Use seed 396, view/simulation 4/4 and `reserveSize = 0` **only in this control**. On a fresh disposable `door396` server with player `DoorKeeper`, run `python3 tools/mcbotty/scenarios/foldroom_placement.py place --evidence PATH`. Wait for successful server exit. Relaunch the same server and run `reopen` with the same path. Verify exit again.

| State | Level / chunk tick | Installed barrel X | Native uses |
| --- | --- | --- | --- |
| Issued | 1,993 / 1,964 | none | 0 |
| Placed by Survival player | 2,014 / 1,998 | 40 | 1 |
| Stopped | 2,069 / 1,998 | 40 | 1 |
| Reopened | 2,370 / 2,073 | 40 | 1 |
| Deliberate command copy | 2,372 / 2,372 | 40, 44 | 1 |
| Original site cleared | 2,373 / 2,373 | 44 | 1 |
| Copy moved back | 2,374 / 2,374 | 40 | 1 |
| Final stop | 2,418 / 2,374 | 40 | 1 |

Six live saves acknowledged at a frozen tick and resumed. Both stops completed and both launchers exited successfully. The inert serial, iron and axe matched, with zero native breaks and zero loose items. The copy and move were fixture commands. They do not demonstrate a playable duplication or room transfer. The checks against the exact roster and tick responses were tightened after the run and compared with the recorded replies.

These were separate runs with different settings. Sampling can miss work between probes. No synchronous flush was tried against known active generation. No crash, forced interruption, atomicity claim or gameplay change.
