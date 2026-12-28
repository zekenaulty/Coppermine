# A returned gear stage can be visible in two save generations

[Issue #638](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8138002070) · [Earlier clean restart and driver](../conduit-recovery-638/README.md) · [Pinned game code](https://github.com/zekenaulty/Coppermine/commit/a0191ba12ec4419e7232e5850d8585dcb467da92)

The player paid one of two supplied plain stages, stopped with a return preview open, then recovered the installation once after restart. The server rejected a replay. **After a deliberate player-only save, the player file held two stages while the chunk reader still reported one fitted.** The ordinary stop and third startup retained exactly two stages.

## What each clock measures

The [test patch](storage.patch) observes the UUID-matched player file and asks Minecraft's own chunk storage worker for chunk (50, 20). The worker can include pending writes. Its LastUpdate identifies a simulation tick, with no guarantee about physical storage order. All three observations ran synchronously in the same return command. The extra PlayerList.saveAll call is injected. No server was killed or restored from a mixed state.

| Point | Game tick | Player file | Fitted in stored chunk | Chunk LastUpdate |
| --- | ---: | ---: | ---: | ---: |
| First clean stop after install | 1153¹ | 1 | 1 | 1156 |
| Before recovery | 1578 | 1 | 1 | 1176 |
| Committed and replay refused | 1578 | 1 | 1 | 1176 |
| Player-only save completed | 1578 | 2 | 1 | 1176 |
| Second clean stop | 1578¹ | 2 | 0 | 1580 |
| Third clean stop after repeat refusal | 2011¹ | 2 | 0 | 1591 |

¹ Receipt tick before stopping. The last world clock reached 2013 and no forced chunks remained. There is no reason to require the read-only check to dirty the chunk. The three boots used the same build and non-operator Survival actor. Both menu cursors had to be empty during each observation. The existing driver checked live stock, the fitted key and no nearby loose item after the final observation, then verified stopped files only after each server exited.

No playable duplicate was seen. This demonstrates a split storage view under a known write order. It cannot establish a disk ordering guarantee, crash frequency, natural autosave timing or restart safety after an interrupted write. The fixture injects the setup and invokes the server operation. No UI purchase, earned progression or general recovery mechanism was tested. Treat differing or unverified generations as unresolved. Never use their sum to grant or remove stock.

## Check the evidence

Run `python3 -B verify.py` here. The verifier consumes only [storage observations](storage-observed.txt) and the [sanitized three-boot summary](recovery.csv). It checks the specific observed split and clock ordering. It cannot authenticate the recordings or distinguish all plausible later stop times. Keep different timing results for separate interpretation.

For a fresh isolated replay follow the [existing instructions](../conduit-recovery-638/README.md) with these changes.

1. Use the pinned commit above for the export. Set `D` to the absolute path of the sibling `conduit-recovery-638` directory and `E` to this evidence directory. Save the paths before changing directory. Use a private display and unoccupied loopback ports. Never prepare over a prior fixture.
2. After copying `GearTrial.java` to the fresh export and **before building**, run `git apply --check "$E/storage.patch"` then `git apply "$E/storage.patch"` there. Keep this source in the QA export only. Keep the same jar, Normal configuration, name and flat seed 638144 across boots.
3. Run the original install, recover and check phases with separate server processes and ordinary saves. Do not use a synchronous world flush or retry a partial return. The patch creates `single-return` before the recovery attempt and writes a new `storage-observed.txt` only after all observations succeed. Stop and preserve any incomplete evidence.
4. After the final shutdown, from the export run

```sh
python3 -B "$D/verify-gear.py" gear-evidence > gear-evidence/recovery.csv
cp runs/qa-server-gear/storage-observed.txt gear-evidence/
python3 -B "$E/verify.py" gear-evidence
```

Keep raw player data, UI traces, connection settings and credentials private. Quit the client, check all three listeners and release the private display. Keep only the sanitized receipts and build identities before discarding the disposable export.

## Observed build

- Commit `a0191ba12ec4419e7232e5850d8585dcb467da92`, Java 21, Minecraft 1.21.1, NeoForge 21.1.268. Offline Gradle, four active processors, no build cache during jar assembly. Client 4 GiB, server 3 GiB. Three ordinary stops, no deployment.
- Patched GearTrial.java SHA-256 `f14a844286d9bd4d0abd3a78d342ce786e3bd77772eb9fd8264aa4b82a7db5b5`
- QA jar SHA-256 `65258d60b11679cf4fa8ffa369cf44a613a12f71d25494d1dfbe891deb18a9ed`
- Isolated bridge 1.1.8+drag1 SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`
