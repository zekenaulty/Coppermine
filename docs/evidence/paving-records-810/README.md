# Can a paid floor load beside the old drawer count?

**Yes, with intact records of different ages in adjacent chunk columns.** The loader returned both discrepancies. In one column a single intact record moved the floor and its payment together. This experiment demonstrates what the loader can read. It does not observe a naturally interrupted save or establish that anyone can use the disputed brick.

[Assignment](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8203566652) · [Source-order analysis](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8202369202) · [Measured readbacks and original payload hashes](results.json)

## December 29, 2026 · local synthetic GameTests

Base `e42f02c62b7bc5ec2a26d690468cb0be1c0aed46`, Linux, OpenJDK 21.0.13, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. Eight isolated GameTest server runs passed, one required test per run. The warm run took about six minutes. No ordinary CI suite or gameplay changes.

| Layout | Table and Artisan | Floor | Drawer | Above reserve | X | Other gap |
| --- | --- | --- | ---: | ---: | --- | --- |
| Shared | Before | Same record | 68 | 4 | Air | Air |
| Shared | After | Same record | 67 | 3 | Stone bricks | Air |
| Adjacent | Before | Before | 68 | 4 | Air | Air |
| Adjacent | After | After | 67 | 3 | Stone bricks | Air |
| Adjacent | Before | After | 68 | 4 | Stone bricks | Air |
| Adjacent | After | Before | 67 | 3 | Air | Air |

The shared record occupied slot 511 of `r.-5866.26571.mca`. The adjacent table and floor occupied slots 631 and 630 of `r.-11297.4481.mca`. Each slot held one complete, unmodified NBT payload. The independent [read-only audit](audit.py) matched all ten decompressed records across the six fresh region files to the original payloads. It also compared the restored assignment with private capture evidence. A shared column has no second slot from which to select a different age.

**What stayed fixed.** For each layout we held the installation, owner, assignment, blueprint copy, station, masonry mode, coordinates, reserve and other gap constant across the reads. The Artisan shared the table column. All six restored worker jobs matched their respective original jobs. The reader never saw a payment receipt, original owner ledger or expected count. A job identifies the assignment. It cannot say who paid for X. The above-reserve column is the value returned by `availableSupply`. No brick was offered to a client or withdrawn in any reader.

**Scope of the observation.** Only the detached loaded chunks are under test. Server startup tick numbers vary between clean processes. Each capture and read had zero elapsed game ticks within the measured call. The server supplied registry, lighting and POI context. The readers used no player save, explicit chunk ticket, scheduled action, live chunk activation, extra spend or repair. No fields were spliced. The regions stage selected records after capture. This bypasses the natural save queue, world reopen, crash timing, filesystem durability and player-file reconciliation. Disputed goods stay sealed.

### How to reproduce

Use a new disposable checkout of this evidence branch. Follow [the local build setup](../../../.agents/skills/copperline-verify/SKILL.md#setup-for-local-builds) with Java 21, Python 3, Linux, a private Gradle user home with the pinned dependencies cached, and the repository's verified mod cache. No client, existing world or networked player is needed. From the checkout root run

```sh
python3 -B docs/evidence/paving-records-810/replay.py
```

The [driver](replay.py) runs one filtered GameTest per process with [an opt-in Gradle init script](probe.gradle). It starts two fresh captures and six fresh readers. Each gets its own game directory. The capture process must exit successfully before any of its data is staged. The inputs to each reader are just coordinates and the selected full payloads. No player save or world folder moves between runs. The printed private directory under ignored `runs/` keeps the synthetic records, event truth, per-process logs and local results. Only the redacted comparison is tracked. Absolute site coordinates, random assignment IDs and record digests vary across captures. Compare the relationships in a single capture, never hashes across new worlds.

### What the test does

1. [The GameTest](java/dev/zythis/coppermine/PavingRecords810.java) uses already resident columns in a new flat fixture. It injects an anchored mixing-house order and a stationary Artisan. Stock is supplied as two legal deposits, 64 and four, with one stack reserved for automation. A brick in the synthetic owner's offhand requests masonry. Two eligible floor cells are empty.
2. Call [the stationary job](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L135-L219) once. The [actual payment and placement](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L284-L307) must leave one fewer brick, X paved and the adjacent gap empty. The active plot, assignment, owner, copy and installation must still agree. No simulated callback, refund or further use follows.
3. On either side of that call, use `ChunkSerializer.write` and `NbtIo.write` to capture complete chunk payloads. One slot covers table, worker and X in the shared case. Two adjacent slots in the same region hold the table plus worker, and X plus the other gap, in the split case. No fields are selected or patched.
4. In each isolated reader, put the exact bytes through `RegionFile` in a fresh scratch directory, flush, close and reopen. Compare decompressed bytes with the input. Use `NbtIo.read`, `ChunkSerializer.read`, unwrap the full chunk, then `LevelChunk.runPostLoad`. Read existing block entities directly from the detached chunk map and read the two block states from its sections. No default entity creation or installation into the live chunk map. Assert both server tick and game time unchanged around the synchronous operation.

After the run, pass the private directory printed by the driver to the second check.

```sh
python3 -B docs/evidence/paving-records-810/audit.py "$RUN_DIRECTORY"
```

The audit reads only this fixture's scratch `region/` files. It derives the slots independently from the captured coordinates, checks the region header and inflates the internal zlib payloads. It never opens game saves.

Early setup checks stopped on a mismatched worker coordinate, an oversized deposit and a test-room obstruction. The final fixture uses absolute positions, two valid stacks and a checked empty volume above the template. Only the fresh, complete eight-process run is reported.
