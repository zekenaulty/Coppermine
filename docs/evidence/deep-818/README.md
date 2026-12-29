# K2 · Who owns the last four? (#818)

**The preference is reversible until withdrawal.** A waiting instruction leaves the drawer open to another consumer. After withdrawal the four belong to cargo, even on recall. Only an actual return makes them spendable again. Normal Deliver stayed off throughout the one-shot trials.

These are staged server checks by Astra · Deep. They use a Keep 68 order, protected 64 plain stone bricks, a powered Artisan with a personal Footpath lanterns plan and four open pavers, and a separate courier with a charged cell linked to a placed Project Table. Supplies come from the fixture. No raw stone or paid craft output is introduced. Production pending stays zero. A matching sample includes components. Keep counts the item type, so 64 plain plus four named satisfies Keep while providing zero free plain.

## Revisions and result

- K1 base [2ba1df09](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7). Six controls passed with the old manual controls at [92bc45c6](https://github.com/zekenaulty/Coppermine/commit/92bc45c697afc3f9117cb3557a5ea4f6e52c3a11).
- First K2 [f3689fcf](https://github.com/zekenaulty/Coppermine/commit/f3689fcfc98e3561829bf488ff439d0ecc83dfaa). Nine passed, one injected stale path failed on both runs. The separate four-lane restart passed.
- Dispatch’s [d51d1e25](https://github.com/zekenaulty/Coppermine/commit/d51d1e25fd67915cd0f53ccee1f5afa0758474e2) with [these fixture sources](https://github.com/zekenaulty/Coppermine/commit/95e12f45a17803f4bda7f1feb5812c80243fb1b6). **28/28 required tests passed**, including 12 in `batch_custody:0`, four in `trip_choice`, six in `crew_accounting`, three in `expedition_preview` and three in `masonry_choice`. The two-process restart also passed. Ordinary testmod compilation excludes the opt-in driver. The lead owns integration, floors (+12 here), CI and landing.

## Withdrawal boundary

[BatchCustodyGameTests.java](../../../coppermine/src/testmod/java/dev/zythis/coppermine/BatchCustodyGameTests.java) reads Trip from a placed Coordinator menu and submits the token with the server menu edit. It runs a competing operation synchronously, without extra Java threads. For an immediate click, the first two fit simulations validate the menu and reconstruct the offer. The third is the final receiver fit in `sendOnce`. The receiver calls the real drawer implementation, injects one action after a successful simulation and returns its earlier result. Recheck this ordinal if the call chain changes. Placement and departure vetoes use narrowly filtered NeoForge listeners removed in `finally`.

[Custody observations](custody.csv) contain the 46 numeric snapshots from the focused run. Each `ready` starts another case. `free = max(0, plain − floor)`. Keep `need = max(0, 68 − plain − other − pending)`. Cargo is no longer home stock. `path` counts matching cells among the original four gaps.

| Staged order | Result |
| --- | --- |
| Another request takes four while the preference waits | The other inventory keeps four. An empty builder turn collects nothing. A fresh four funds the trip exactly once. A third four paves while the recalled four are still in cargo. |
| Another request takes one before the funded builder turn | Three pave, no partial dispatch. The refill finishes the fourth cell, leaving three free at home. |
| Builder spends four within fit, or a request replaces them with four named bricks | No second payment. Named stock stays put even though the total is 68. |
| Raise reserve to 128, pause the order, undo before the funded turn, fill receiver with four or 256 external bricks | The courier takes nothing. Undo permits the four to pave. The raised floor leaves no free plain until it is lowered. |
| Veto one placement | The provisional brick leaves only three free. A simultaneous request for four fails. Undo of the placement restores one and the courier can then take four. |
| Veto departure at body creation | Already paid 64 home + 4 cargo. Even one more plain cannot leave. The failed spawn refunds four, available for paving. |
| Helper fills one gap with an external paver during fit | First K2 paid despite the changed comparison (64 home, 4 cargo). The revised pin keeps 68 home, 4 free, 0 cargo, 1 cell placed. |

The changed-gap case is now a required test. It models a callback that changes the world without changing either drawer. A second ordinary network click was never shown to interrupt a server method. Neither injected failure showed loss or duplication.

## Disk restart

[Restart ledger](restart.csv) has 50 snapshots from two fresh dedicated JVMs. Per-lane conservation is `plain + other + cargo + port + path = 64 + supplied`. The driver checks it every sampled server tick. It also attempts a further withdrawal where free plain is zero. Synthetic owners use embedded connections and are restored from their own saved player tags. The server saves the actual world and mobile entities. The phase file carries identities and trip states only. The driver compares worker, order, linked installation, phase, trip and mobile identity across the restart.

At tick 95 the first process saved two unpaid instructions, four outbound and four returning. The second process saw those states at tick 1. Times below are observations in that second process.

| Lane | After restart | Final ledger at tick 195 |
| --- | --- | --- |
| 0 · waiting | Undo on a fresh menu, then add four. Last cell at tick 35. | 64 plain, 4 placed |
| 1 · outbound | Four arrive at tick 22. Dock at 60. Supply another four and the path finishes at 95. | 64 plain, 4 delivered, 4 placed |
| 2 · recalled before save | Four first become free again at tick 18. Last cell at 55. | 64 plain, 4 placed |
| 3 · named supply | Keep need stays zero. The unfunded preference remains reversible with zero free plain. | 64 plain, 4 named, 0 delivered, 0 placed |

Every lane retained the protected 64, with zero cargo and no repeat after 100 more ticks. This covers orderly shutdown in a loaded spawn chunk with the owners restored. Crash recovery, offline recipients, network latency, HUD and unassisted Survival are outside this fixture.

## Replay

Use a disposable private checkout of the fixture revision above, Java 21 and the approved offline caches. The local filters isolate transaction ordering and catch regressions before the lead’s single integrated CI run. Run one Gradle process at a time.

```bash
export COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3
bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=batch_custody,crew_accounting,expedition_preview,masonry_choice,trip_choice --console=plain
```

For the historical failures only, use a different disposable checkout at the indicated revision. Insert the indicated method before the test holder’s final brace and run only `-PgameTests=batch_custody`. Do not insert these into the current suite.

- [K1 receiver probe](receiver-full.java.txt) on `92bc45c6`. A second deposit takes the port from 252 to 256 during a simulated fit. A fresh simulation refuses even one, but ordinary Deliver takes four. It permits partial delivery and returns. K2 instead starts with an empty receiver and rechecks current space and demand.
- [First K2 path probe](changed-path.java.txt) on [c2a26c65](https://github.com/zekenaulty/Coppermine/commit/c2a26c65505439ff4d6beea04cbc0ab4c8b32c0a). The receiver and sender revisions remain unchanged when the helper fills a gap. See the [decision to recheck live pavers](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196806097).

For the dedicated restart choose an unused loopback port, a fresh run directory and an operator-accepted EULA file at `$ACCEPTED_EULA`. Keep the world between these two launches. The opt-in [driver](CustodyRestart818.java.txt) requires the exact world name and marker. Check the PASS and final marker because the driver also halts on failure.

```bash
umask 077
D=docs/evidence/deep-818
Q=.local/deep
set -eu
R=runs/coppermine-qa-server
mkdir -p runs "$Q/extra"
mkdir "$R"
cp "$ACCEPTED_EULA" "$R/eula.txt"
cat > "$R/server.properties" <<'PROPS'
server-ip=127.0.0.1
server-port=28181
online-mode=false
enable-rcon=false
enable-query=false
level-name=k2-custody-818
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
level-seed=818
view-distance=4
simulation-distance=4
max-players=1
difficulty=peaceful
PROPS
printf 'start\n' > "$R/custody818.phase"
cp "$D"/CustodyRestart818.java.txt "$Q"/extra/CustodyRestart818.java
cat > "$Q"/crew.gradle <<'GRADLE'
allprojects { p ->
    p.afterEvaluate {
        if (p == p.rootProject && p.hasProperty('copperTests')) {
            p.sourceSets.main.java.srcDir(p.file('.local/deep/extra'))
        }
    }
}
GRADLE

export COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3
for phase in save resume; do
  log="$Q/$phase.log"
  bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests -I .local/deep/crew.gradle runServer --console=plain \
    > "$log" 2>&1
  grep -E 'K2DISK|All dimensions are saved|BUILD SUCCESSFUL' "$log"
  grep -q 'All dimensions are saved' "$log"
  if [ "$phase" = save ]; then
    grep -q 'K2DISK stopping with two paid trips' "$log"
  else
    grep -q 'K2DISK PASS' "$log"
    grep -qx 'done' "$R/custody818.phase"
  fi
done
```
