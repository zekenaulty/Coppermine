# Where a returned gear stage is saved

[Transport #638](https://github.com/zekenaulty/Coppermine/issues/638) · [Station #641](https://github.com/zekenaulty/Coppermine/issues/641) · [Clean restart control](../conduit-recovery-638/README.md)

A successful exchange changes two objects on the server thread. Minecraft persists them separately. An interrupted save can leave two individually readable records whose stage counts disagree. The same issue arises between the block and a loose drop, and between the drop and its next owner. **Keep purchases disabled while the recovery guarantee is unresolved.** The older clean restart result still stands.

## Observed and injected conditions

The [probe](probe.patch) adds three GameTests to the existing hardware edit fixture at [23c9c461](https://github.com/zekenaulty/Coppermine/commit/23c9c4614b907cfcd031d2b30204ab92bf9d0ce6). No production edits. Java 21, Minecraft 1.21.1, NeoForge 21.1.268, synthetic Survival viewer with a mock connection, injected access, one supplied Mill Gear Stage, ordinary conduit east face, item color index 3, real menu and server operation. No client or progression claim. The cases are self-contained and do not depend on terrain, seed, coordinates or a previously generated world.

Each trial saves records to compressed NBT in memory, decodes them and compares their stage counts with the live fixture. The stale case reloads the same coherent block data before trying the old quote. In the mining case the player breaks the host through the Survival game mode. The fixture clears the drop's pickup delay and calls the normal player contact method. For each transition, the verifier then counts one record per domain from before or after the action. These combinations exist only in the arithmetic. No mixed state is loaded into the game. No process is killed and no existing save is opened.

| Transition | First domain | Second domain | Only first updated | Only second updated | Both updated |
| --- | --- | --- | ---: | ---: | ---: |
| Install | Player | Block | 0 | 2 | 1 |
| Recover | Player | Block | 2 | 0 | 1 |
| Mine | Block | Drops | 0 | 2 | 1 |
| Pick up | Player | Drops | 2 | 0 | 1 |

Both old records always yield one. Preview, stale confirmation after reload and refusal with a full inventory preserve one for **all** record combinations. The refused return also preserves the entire recorded inventory and block data. Every successful or refused commit rejects direct replay. All seven transitions conserve the live stage. [Exact totals](observed.txt) use masks 0 through 7. Select the newer player inventory with bit 0, the newer block with bit 1 and the newer loose-item records with bit 2. The unaffected third domain repeats the same totals. These are test combinations, not estimates of crash frequency or claims that every ordering was observed on disk.

## Why a success response cannot certify persistence

* [The single-stage exchange](https://github.com/zekenaulty/Coppermine/blob/23c9c4614b907cfcd031d2b30204ab92bf9d0ce6/coppermine/src/main/java/dev/zythis/coppermine/ConduitHardwareEdit.java#L283-L305) prepares both values, updates the inventory and hardware and calls `setChanged`. [The block entity](https://github.com/zekenaulty/Coppermine/blob/23c9c4614b907cfcd031d2b30204ab92bf9d0ce6/coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitEntity.java#L740-L750) writes the installed ledger with the block. [The hardware representation](https://github.com/zekenaulty/Coppermine/blob/23c9c4614b907cfcd031d2b30204ab92bf9d0ce6/coppermine/src/main/java/dev/zythis/coppermine/ConduitHardware.java#L83-L110) stores counts by arm, transport and color. It has no transaction identity to correlate with an ordinary stack.
* In the mapped Java 21 build, `MinecraftServer.saveEverything` calls `PlayerList.saveAll` at bytecode offset 9, then `saveAllChunks` at 16. Shutdown follows the same order at 61 and 224. The disconnect path through `PlayerList.remove` invokes the logout hook then player save. The departing player's save does not flush an adjacent conduit. A normal disconnect alone is no evidence of loss.
* `PlayerDataStorage.save` writes compressed data, requests replacement of the file and fires a save event. `Util.safeReplaceFile` discards the boolean returned by its helper. `ChunkMap.save` posts the chunk save event before submitting its asynchronous write. Chunk unloads can also save independently. Neither event confirms that both records are durable.
* Loose items follow the entity store. `EntityStorage.storeEntities` submits writes through `SimpleRegionStorage`, separately from the block's chunk data. [The call-site check](savecalls.py) locates 31 instructions in 12 mapped classes so a future version can flag changes. It checks local instructions and method names. Review the full methods before drawing conclusions on another build.

For troubleshooting, preserve a coherent backup of the affected world including player, chunk and entity records. Retain the build ID and last known transaction context. A plain gear stack has no evidence of where it came from. An apparently empty or doubled count cannot justify an automatic grant, deletion or second purchase. A stronger guarantee would need evidence linking both durable sides of a transaction and a tested recovery path for drops and subsequent owners. Verify this separately from menu replay protection.

## Reproduce

Run in an authorized disposable repository checkout with the indicated base available locally, Bash, Python 3, Git, tar and GNU tools. From the repository root, check the archived totals and the exact test source tree without running Java.

```bash
D=docs/evidence/conduit-boundaries-638
bash "$D/replay.sh" --check
```

For a real replay use JDK 21 in `JAVA_HOME`, a prepared isolated `GRADLE_USER_HOME` and the matching `.local/mod-cache`. Use a private scratch volume with adequate space. Each invocation prints a new unique directory under `TMPDIR`. The runner exports the pinned checkout there, copies the prepared mod cache and runs only the selected GameTests offline. It does not use an existing run directory. Each worker needs independent caches and scratch space.

```bash
bash "$D/replay.sh" --run
```

The runner verifies the changed path and the `coppermine/src` Git tree `b08bfeeddd56e77c6231f2f0b5436a1f1cf490b9` using a temporary index and object store. It checks the mapped jar produced by the build and verifies the seven receipts and all four batches. The observed jar SHA-256 was `7ef3b6cddc94ae4c6f279244b5377f8010fec7c5e2d78cbb69a47a67b77d984e`. Local jar packaging may vary. For a manual inspection use `javap -p -c -classpath "$jar" net.minecraft.server.MinecraftServer` with the printed directory's `trial/build/copper-tests/moddev/artifacts/neoforge-21.1.268.jar`.

The measured run passed 27 required tests, including the existing 24 hardware, exchange and claim tests. To exercise the verifier, point `RUN` to the printed directory from a completed `--run`.

```bash
python3 -B "$D/damage.py" "$RUN/test.log"
```

It must reject all 82 modified copies in memory, including a changed total at every mask, missing and repeated records, missing and repeated batches and damaged final verdicts. Keep logs and worlds private. The replay leaves the private working directory available for inspection.
