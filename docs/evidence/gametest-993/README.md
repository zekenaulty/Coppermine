# GameTest resource lifetime and heap evidence (#993)

Test harness and CI only. Java 21, Minecraft 1.21.1, NeoForge 21.1.268, FTB Teams 2101.1.12. Base `9f12edaf7e048393b9148849d51b65eeeb869f4e`, test harness revision `76559356f2e7d683803b2fcaf841d70edabb3d04`. Use a new disposable checkout with an empty GameTest run directory for each invocation. The failure injection and VM instrumentation below must stay outside normal test discovery. No test floor changes.

## What owns a fixture

A test attempt owns resources created synchronously in its ticks, including deferred sequence steps. Its exit stack drains after normal game callbacks, on an escaping exception, on an external finish and when a runner stops. A rerun has its own GameTestInfo. The server player constructor hook runs before stats and advancement lookup. It records which entries were absent, checks identity before removing them and stops criterion listeners only on actual removal. It discards the matching actor in its current level and finishes its open embedded channel. Live indexed players and NeoForge’s cached FakePlayer instances are excluded. The #992 sweep still catches offline entries at batch boundaries, including the final boundary, while preserving IDs already present when this runner started. A batch transition can run inside the last test’s completion callback. A nonzero swept count can therefore include that last actor.

Inventory at the base under `coppermine/src/testmod/java/dev/zythis/coppermine/` (class stems below omit `GameTests`).

- Nine direct constructors in VillageBoard (`viewer`), Copperline (`actor`), BeltInventoryKey (two), PowerQuest, MonsterArenaProtection, MonsterArena, HubWorkshop and EndJourney (same-profile clone).
- Twelve subclasses in BeltCursorTransition, DungeonProgress, EquippedToolmaking, FieldManual, HandSiftReceipt, ProjectTableReturn, RemotePair, ServerClaimHub, WorldEditLineCurveAndAlias, WorldEditRevolve, WorldEditSelectionAndRegion and WorldEditTerrain.
- 41 embedded-channel creation sites, including CommissionReward.login. Existing explicit closes and fixture-specific GameTestListeners, including arena teardown and claim cleanup, still run. This hook covers a channel attached to the actor. A detached wire requires its own close. The losing side of a same-ID replacement cannot remove another actor’s world slot.
- 38 bus listener additions including the Builder alias. WorkshopCatalog and WorkshopSupply cross waits. PistolMastery and SkillPassive also have windows before delayed death checks. All four keep normal early unregister plus an exit fallback. MonsterArena has a listener collection with its own pass, failure and rerun cleanup. Synchronous sites including WorkshopCallback and WorkshopBuilder keep their existing cleanup. No changes to shared Builder logic.

## Reproduce the exit checks

From the root of the disposable checkout, use the evidence directory from this revision even when running the base. Set `e` to its absolute path. The generator extracts the stationary ornate test, keeps its placement filter, counts marked events before that filter, caps it at 120 ticks and extends the wait to 900. A concurrent control probes after 175 ticks, then a second batch probes again. Neither the optional failures nor the extra control tests enter CI.

```bash
export t=coppermine/src/testmod/java/dev/zythis/coppermine
export d="$(mktemp -d)"
mkdir "$d/fixture"
extended=1 python3 "$e/probe.py"
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -I "$e/probe.gradle" -PgameTests=qa993 runGameTestServer --console=plain
```

The base runs only the timeout and two controls. Use `extended=0` on the candidate for that exact comparison. With `extended=1` the candidate adds a successful case that unregisters twice, a forced assertion immediately after the actual Supply registration and a thrown exception. Both observers also re-close the completed attempt twice. The last batch creates another actor and checks it at server stop. The control player is a synthetic viewer with a real login and an entry in the UUID index, staged in the same way as ServerClaimHub. No external client took part.

| Observation | Placement calls | Timed-out actor | Sibling | Indexed player |
|---|---:|---|---|---|
| Base, same batch | 1 | all four | all four | all four |
| Base, next batch | 1 | world and channel | world and channel | all four |
| Candidate, same batch | 0 | none | all four | all four |
| Candidate, next batch | 0 | none | none | all four |

“All four” means a world entry, advancements, stats and open channel. Success, assertion and exception had none in both windows. Supply received zero marked events. The final actor had none at server stop. See [selected probe lines](exits.txt). Minecraft includes the three optional failures in its six-test banner. This is deliberate fault injection, separate from the green ten-test run. No live player, client teardown or total VM crash is simulated.

## Login cost on the original base

Use a separate clean checkout of the base so the new cleanup cannot hold actors during profiling. These files are inert outside this command.

```bash
export d="$e"
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -I "$e/ftb.gradle" -PgameTests=loginsProfile993 runGameTestServer --console=plain
```

The [login probe](profile/LoginProfile993.java) constructs each viewer before measuring. It calls the real CommissionReward login, which discards outgoing packets, then logs the team out and releases the actor registrations and embedded endpoint between actors. [Measure993](profile/Measure993.java) brackets FTB’s `ClientTeamManagerImpl.forSyncing` and counts returned entries, server-thread allocated bytes and weak references. Login bytes include synchronization and probe overhead. The control constructs 32 viewers without login. Only this disposable profiler requests a GC after each window. Check that the collection count advances. [Raw measurements](logins.txt) include all timings and the separate populated-world run.

| Window | Teams | Entries copied | Sync bytes allocated | Login bytes allocated | Login ms | JVM heap after collection, bytes |
|---|---:|---:|---:|---:|---:|---:|
| Warm 8 | 8 | 44 | 195448 | 62341320 | 329 | 537892896 |
| Control 32 | 8 | 0 | 0 | 0 | 0 | 535850912 |
| Logins 1–32 | 40 | 816 | 2637440 | 209042152 | 407 | 536297240 |
| 33–64 | 72 | 1840 | 5934040 | 212203920 | 345 | 536736696 |
| 65–96 | 104 | 2864 | 9220072 | 214989416 | 405 | 537180128 |
| 97–128 | 136 | 3888 | 12528976 | 218264584 | 323 | 537619720 |

There were 128 single-entry copies and 128 full copies totaling another 9,280 entries. All tracked sync objects cleared after collection. The registry retained 128 additional teams and whole-VM heap rose 1,768,808 bytes from the no-login control. The latter is a noisy JVM-wide delta including measurement state. It cannot attribute retention to particular teams. With 139 teams already present before warm-up, the last window copied 8,336 entries and allocated 26,823,424 bytes inside synchronization. Copying becomes more expensive as the registry grows. Skipping login or recycling UUIDs would change the coverage of fresh owners, parties and claims. No equivalent replacement was demonstrated. Leave real login intact.

## Normal run and monitoring

```bash
export e="$PWD/docs/evidence/gametest-993"
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests=builder_pays_for_stacked_decorations,apersonalorderborrowsanidlepress,explorerchecksnewclaimonapply,firstkilnbuiltfromitsearned,importedcompassreceipt,signedassayreceipts,distanceexceptionnevercrossesowner,alatedeathcancellationcannotpay,latecanceleddeathpaysnothing \
  runGameTestServer --console=plain
python3 -m unittest discover -s scripts -p '*gametest*test.py'
```

The [control](matchedBase.txt) used the base fixtures, base test mixin list and unchanged #992 sweep with only the same sample calls and counters added. The [candidate](complete.txt) used normal registration. Excerpts omit the test coordinates. Each ran ten tests in six identically named and sized batches on a fresh flat world at the same 4 GiB limit. These cover real advancement and quest credit, party import, Explorer claim checks, owner and site isolation, both ornate builders, the ordinary table’s six starts and completions and both delayed death cancellations. No opt-in Hub world was used.

| Measurement | Batch cleanup only | Candidate |
|---|---:|---:|
| Stats / advancements swept across batches | 15 / 15 | 12 / 12 |
| Offline stats / advancements at suite end and shutdown | 0 / 0 | 0 / 0 |
| Teams at suite end | 13 | 13 |
| Observed peak through shutdown, MiB | 1446.2 | 1214.9 |
| Last available post-GC at suite end, MiB | 804.2 | 900.0 |
| Last available post-GC at shutdown, MiB | 566.2 | 570.3 |
| Cumulative JVM GC time, ms | 1222 | 1334 |
| Test elapsed, s | 9.579 | 10.49 |

The new cleanup removed three pairs before the fallback. Peak, latest post-GC and elapsed time move independently. The samples do not establish a speedup, a retained-heap reduction or a full-suite bound. In the candidate’s first two batches no GC notification had arrived yet. FTB was unloaded at shutdown in both runs.

Replay both excerpts from the checkout root. Outputs go in a disposable directory.

```bash
script="$PWD/scripts/gametest_memory.py"
(
  cd "$(mktemp -d)" || exit 1
  python3 "$script" "$e/matchedBase.txt" --revision 9f12edaf7e04-observation
  mv gametest-memory.json base.json
  python3 "$script" "$e/complete.txt" --revision 76559356f2e7 --baseline base.json
  cat gametest-memory.md
)
```

On Actions, open **Coppermine GameTests → Summary** or download **coppermine-gametest-logs**. The Markdown table and JSON accompany the original log even when a run fails. The revision is the checkout SHA (the synthetic merge on a PR). The workflow restores a successful main report when available. It compares only complete samples with matching heap, reported passes and named batch sizes. The first run can have no baseline. A prefix match from a different base is identified by revision. No extra permissions, heap flags or required gate.

- Peak is the largest observed heap at a sample or immediately before a notified GC after server initialization starts. Post-GC is the latest notified heap usage, including any still-uncollected objects. Check `gcEndMs` before treating consecutive values as distinct. JSON nulls mark unavailable values and `gaps` identifies partial logs. Compare the last batch, suite end and exit after dimension saves.
- Advisory thresholds are 75% post-GC, 92% observed peak, or a comparable rise in last post-GC of at least 10% of the heap limit. Remaining offline registrations or incomplete evidence also warn. Check the first named batch affected, compare swept and residual counts, then inspect registrations and team growth against the preceding sample. A rising team count alone is expected with fresh logins. A late failed save still fails the existing checker.
- `gametest_memory_test.py` uses a synthetic 1,000 MiB limit. At 400 MiB post-GC it gives no warnings. At 760 MiB it names the workshop batch. A rise from 400 to 520 warns only against a compatible baseline. Tests cover a late peak, residual stats and missing evidence. The existing logger controls in `check_gametest_log_test.py` independently reject ChunkMap and MinecraftServer failures. All twelve Python checks passed.

### One more start than required passes

The [verified main log](https://github.com/zekenaulty/Coppermine/actions/runs/53220098526) passes the existing checker with 2,984 required tests. Its 237 batch starts total 2,985 entries. Minecraft announces a one-test rerun of `stationordersplitssheetcogandfinalassemblyacrossthreeworkers` at the end, then reports the original tracker’s completion and shuts down. The extra start is not evidence of another successful execution.

I reproduced that order on `5ee258621761` in a new disposable flat world with the normal command above and only `-PgameTests=stationordersplitssheetcogandfinalassemblyacrossthreeworkers`. The [excerpt](rerun.txt) shows one completed batch sample, two starts of the same name and size, one reported pass, the suite snapshot and the post-save snapshot. Run the memory script on the excerpt to see the rerun note.

The reporter lists the terminal start separately as `open_rerun` only when an explicit rerun announcement follows all matching original samples, their total agrees with the start, completion and pass counts, and the suite sample follows the extra start. It keeps missing ordinary samples visible and compares only matching rerun states. No tracker, retry, pass rule or required coverage changed. The older main log itself lacks memory samples and cannot supply a heap baseline.
