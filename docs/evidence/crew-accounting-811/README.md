# Four bricks at one Project Table

**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[K1 assignment](https://github.com/zekenaulty/Coppermine/issues/811) · [base](https://github.com/zekenaulty/Coppermine/commit/f37396946ae6c901315744702e04b8a7d7e2d61f) · [tested sources](https://github.com/zekenaulty/Coppermine/commit/a2c7074cd3934716558dbba3864088cd98ab0bb7) · [server extracts](observations.txt)

**A satisfied order can leave the path four bricks short.** With a protected stack of 64 plain bricks and four named bricks, The Production row reported 68 and “Stock satisfied”. The builder had zero usable bricks. Four more plain bricks in the grid did not change either count. A paid construction batch later appeared as four pending on that same satisfied row.

## What Dispatch can show

* Keep the existing **type** count and stock target. For the selected job show the matching drawer quantity, how many of those are protected and how many it can take now. For the example above, show “68 total · 4 named · 64 plain protected · 0 for paving”. Only count the actual protected stock against the configured floor. Matching a type by itself does not qualify a stack for placement.
* Show paid output separately. It cannot be withdrawn yet. The live worker and its lease describe **one batch**. The paused order below still showed four pending from the personal site craft. A row with four pending does not establish who paid or who gets the bricks.
* The lone builder had stone and power. The standing order needed a producer, while its only Artisan already held the build assignment. Both existing remedies worked. Pause that order to let the builder craft, or attach an idle powered partner. Ask for more stone only when inputs actually run out.

[ProductionSettings](../../../coppermine/src/main/java/dev/zythis/coppermine/ProductionSettings.java) counts drawer stock by type, using a live worker for pending and the lease as fallback. [WorkshopCoordinator](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java) reports those counts on each order. [ProjectTableEntity](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java) exposes exact physical and available supply. [ConstructionMaterials](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionMaterials.java) filters the spendable groups to unmodified stacks and checks outstanding orders. Lease snapshots carry item IDs and quantities. They cannot prove exact components when the worker is absent. These are existing accounting boundaries. I found no double payment in these trials.

## Two dedicated server launches

A freshly placed Project Table had a Coordinator, enough Storage Matrices for 2,048 plain bricks and one real Artisan on a 32 RPM test motor. Its standing order kept 2,048. Eight stone could pay for **two** recipes. A real automated withdrawal removed four bricks. At tick 43, the first paid tick, the server shut down normally with the motor still attached. On restart the harness read the existing block entities and compared the worker UUID, station UUID, order ID, version and recipe. No reattachment, command to restock or reconstruction from the log.

| Sample | Drawer | Pending | Stone left | Delivered batches |
| --- | ---: | ---: | ---: | ---: |
| Full | 2,048 | 0 | 8 | 0 |
| After withdrawal | 2,044 | 0 | 8 | 0 |
| Paid before shutdown | 2,044 | 4 | 4 | 0 |
| First sampled tick after restart | 2,044 | 4 | 4 | 0 |
| Delivery plus 100 loaded ticks | 2,048 | 0 | 4 | 1 |

After restart, the paid batch was present at tick 1 and delivered at tick 65. The drawer plus the four withdrawn bricks accounts for the original stock and one new batch. The other four stone stayed in the drawer. Between launches the marker stores the expected identities, with no item data. The server restores the paid job from its own save. This covers a clean shutdown with the station and worker together in a loaded spawn chunk. Abrupt termination, unloaded service and elapsed real time are outside this proof.

## Six GameTests

[CrewAccountingGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CrewAccountingGameTests.java) uses powered 256 RPM Artisans and the installed four-stone crafting recipe. Each path uses a separate staged personal Footpath lanterns plan, a server test player holding a clay brick offhand, eleven existing floor blocks and four empty cells. The checks count actual stone brick block states. No inspection or commission reward is implied.

| Case | Observed result |
| --- | --- |
| Stock reload | Power removed after payment, table and worker tags reloaded, power restored. Same order, 2,044 + 4 pending, then 2,048 once. This is separate from the process restart above. |
| Output reserve | Stock 64, floor 64, target 64. Satisfied, zero available, automated pull refused. Raising the target to 68 spent four stone. Only the four new bricks could leave. |
| Ingredient reserve | 64 protected stone could not pay. Adding four paid once and left all 64 protected stone and 68 bricks. |
| Lone Artisan | 64 protected bricks, target 68, four stone. No payment or placement after 65 ticks. Pausing the order let the builder craft once and place four, leaving 64. |
| Incompatible stock | Named bricks counted toward 68. Named stone could not pay the site craft. Adding plain stone yielded four pavers. All named stock, grid bricks and reserve survived. |
| Add a producer | Same start as the lone case. A second Artisan paid the standing order once. The builder paid zero batches, placed four and left 64. Production stayed enabled and asked for four more stone. |

## Replay

These are staged accounting and persistence tests for the specialist return. Local execution permits a controlled stop at payment and inspection across processes. The [extracts](observations.txt) retain the batch counts, selected server log messages and K1CREW lines without logger prefixes. The setup supplies machinery, stock, power and plan. It calls the production order and construction APIs directly. The offline QA server logged an external Yggdrasil key lookup failure at startup. No network player was needed. No fresh Survival progression, rendered UI, receiver, courier or forecast was tested here.

Use an isolated checkout of the tested sources with JDK 21, the prepared offline mod cache and empty disposable run directories. From the repository root, run this focused suite. Six new `crew_accounting:0`, eight `construction_golem:0` and four selected existing controls passed together. Shared registration and minima stay with Dispatch. The delta is **+6** only.

```bash
export COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3
bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests runGameTestServer --console=plain \
  -PgameTests=crew_accounting,construction_golem,unloadedpaidworker,simultaneousbatchedpayments,reservesfollowtheexactitem,stationnamespower
```

For the two launches use Bash in a fresh private worktree with an unused loopback port and an operator-accepted `eula.txt` at `$ACCEPTED_EULA`. [CrewRestart811.java.txt](CrewRestart811.java.txt) is inert outside this optional injection. Keep the same run directory for both launches. The harness only runs on the named dedicated world with its marker present. It stops the server after each phase. Use the marker and the logged PASS to verify success, since a clean shutdown alone does not prove payment.

```bash
umask 077
D=docs/evidence/crew-accounting-811
Q=.local/deep
set -eu
R=runs/coppermine-qa-server
mkdir -p runs .local/deep/extra
mkdir "$R"
cp "$ACCEPTED_EULA" "$R/eula.txt"
cat > "$R/server.properties" <<'PROPS'
server-ip=127.0.0.1
server-port=28111
online-mode=false
enable-rcon=false
enable-query=false
level-name=k1-crew-811
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
level-seed=811
view-distance=4
simulation-distance=4
max-players=1
difficulty=peaceful
PROPS
printf 'start\n' > "$R/crew811.phase"
cp "$D"/CrewRestart811.java.txt "$Q"/extra/CrewRestart811.java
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
for phase in stop resume; do
  bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests -I .local/deep/crew.gradle runServer --console=plain \
    > ".local/deep/$phase.log" 2>&1
  grep -E 'K1CREW|All dimensions are saved|BUILD SUCCESSFUL' ".local/deep/$phase.log"
  grep -q 'All dimensions are saved' ".local/deep/$phase.log"
  if [ "$phase" = stop ]; then
    grep -q 'K1CREW stopping' ".local/deep/$phase.log"
  else
    grep -q 'K1CREW PASS' ".local/deep/$phase.log"
    grep -qx 'done' runs/coppermine-qa-server/crew811.phase
  fi
done
```
