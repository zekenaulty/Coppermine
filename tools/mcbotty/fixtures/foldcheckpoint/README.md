# Can a sealed installation survive two fresh starts? · #396

[Observed runs and limits](../../../../docs/evidence/foldstone-checkpoint-396/) · [Placement evidence](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8114308281)

This is a standalone QA experiment. It starts no Minecraft server, registers no dimension and issues no real tickets. It never opens a game save. Use a disposable checkout, Java 21, Python 3, the locked dependencies and a local filesystem supporting exclusive file locks, same-directory atomic replacement and directory flushes.

```sh
mkdir -p .local
sh gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava writeGameTestServerLegacyClasspath
python3 tools/mcbotty/fixtures/foldcheckpoint/run.py
```

The launcher creates its own private directory under `.local`. It compiles [ColdDoor](ColdDoor.java) against the test build outside the production and test source sets. Child JVMs deliberately exit with code 75 at five specified barriers. Run through the launcher only. It checks the exit codes and outcomes, compares the files and removes its temporary directory. To retain the observations, redirect standard output to a new file outside the temporary directory.

## Scope of the experiment

- One synthetic save, one paid owner, a second offline owner with an unspent blank, one door and fixed stock. The carrier inventory consists of two player records, one dropped-item count and one site. This finite list is the entire simulated world.
- Only provisioning creates an installation. The event and stamped block use the consumed portable serial, generation 1. The access request uses the new binding, generation 2. The request and replay files are stale inputs for authorization attempts. Neither can create evidence.
- Each child opens a new test store with no observations. The external host controls a stable lock and an independent custody directory. The launcher can deliberately replace files while the writer is stopped. No other process can bypass the lock in the model.
- Once a writer consumes a seal it is the sole observer until close. The world is immutable during this interval. The controlled edit retires the seal before changing anything. Closing compares every expected record again. A source that can silently edit and restore the world between reads violates these assumptions.
- The two boots use different JVMs for every case. They share neither an in-memory store nor an installation index. For each boot, an exterior and a visit both attempt to sponsor the same room. Only the real registry and loading planner determine eligibility. No simulated machine consumes stock.
- Exit is a separate minimal model. The first boot has no safe landing. The second has a verified fallback. The check retains a pending return until it can record one completion. A second attempt cannot complete it again. This does not test actual movement, landing selection or interrupted player saves.

Keep the live entrance closed. Repeating this experiment does not certify a filesystem, provide a complete carrier index or grant permission to roll back a save.
