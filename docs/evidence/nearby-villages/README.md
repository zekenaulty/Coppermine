# Nearby villages: validation receipts

This record covers [issue #24](https://github.com/zekenaulty/Coppermine/issues/24).
The native client sessions confirmed inhabited Sky, Ocean, Stone and Wilds
villages within 192 horizontal blocks of the team's home anchor. The three
survey villages survived a full client-process restart with their original
preservation baselines intact. The Wilds home was selected beside a normal
vanilla village, then survived return travel and an integrated-server save and
reload. The final automated suite reported **532 required GameTests passed**,
after one framework rerun of the existing three-worker station-order test.
The ordinary jar built successfully and excludes the testmod's 147 source-class
families and their inner classes. The first-session receipt and the later
restart/Wilds receipt have different code and lifecycle scopes.

## Source and session boundaries

| Receipt | Source context | What it establishes |
| --- | --- | --- |
| First native client session | Feature work built on base `4cb8ebdc5793f51470e0006e8037b089971b0783`, before rebasing onto `4993c759e71679842e2ead07daf8b9fd91fd8f26` | Three real Hub home arrivals, inhabited native villages, bounded distance, repeated travel and within-session preservation |
| Integrated GameTest run | Rebased worktree; the later Wilds work and final publication verification were still in progress | All 532 required tests passed, with the existing station test rerun disclosed below |
| Second native client process | Revised integrated code after the rebase, including Wilds support | The three original survey-village baselines verified after restarting the client process; a new Wilds home was selected and its village verified on a return visit |
| Wilds integrated-server reload | Save and quit to title, then reopen the same world in the second client process | The same Wilds home, native village, original residents and marker contents verified after reloading the world |
| Fresh standalone Sky smoke | A separate Sky Island save created through the native world-creation UI in the second client process | Automatic nearby-village readiness from the shared spawn before any inspection teleport |
| Final suite and ordinary jar | Main base `4993c759e71679842e2ead07daf8b9fd91fd8f26` plus the exact feature files in [tested-sources.sha256](tested-sources.sha256) | All 532 required tests passed after one disclosed framework rerun; production classes present and test-only classes excluded from the ordinary jar |

These base revisions identify integration context, not a claim that the
uncommitted first-session feature work already existed in either base commit.
The final feature source is pinned by
[tested-sources.sha256](tested-sources.sha256), containing eleven changed or new
Java files against the `4993c75` main base. All eleven hashes matched the files
after the final run. The manifest SHA-256 is
`a14a1d12a05e25e2cc9bc88b1656cfccef57266f658ae9b0b5462fb85464970b`.
This source pin excludes the evidence text itself.

The client used a disposable Copperline Hub save named **Copperline Nearby
Village Review**, seed **672941**, and the development player's real FTB owner
identity `380df991-f603-344c-a090-369bad2a924a`. All three first-entry anchors were
`4096, 64, 0`, independently recorded in their respective dimensions.

## First-session native results

| Home dimension | Village floor address | Horizontal distance | Native pieces | Loaded / entity-ready / referenced chunks | Residents | Actual POIs |
| --- | --- | ---: | ---: | --- | --- | --- |
| Sky, `mycraft:home_sky` | `4096, 63, 160` | 160.000 blocks | 14 | 64/64 for each check | 3 adults, 0 children | 1 bell, 4 beds, 2 vises |
| Ocean, `mycraft:home_ocean` | `3983, 66, 113` | 159.806 blocks | 13 | 64/64 for each check | 3 adults, 0 children | 1 bell, 4 beds, 2 vises |
| Stone, `mycraft:home_stone` | `4096, 63, 160` | 160.000 blocks | 14 | 110/110 for each check | 3 adults, 0 children | 1 bell, 4 beds, 2 vises |

Every status receipt reported `READY`, `generated=true`, one owner record in
that dimension and a real native structure start. The survey discovery lookup
recognized each placed site, and the village compass lookup returned its
address. Those are observed lookup results; this log does not establish a
manual held-compass interaction or an unaided route from the home to the village.

![The generated Sky village seen from its central path during the first assisted client inspection](sky-village.png)

This unedited client capture shows the Sky settlement after command-assisted
inspection travel. The logged observations, rather than the image alone,
establish its resident, POI, distance and preservation results.

## Return visits and preserved changes

The review travelled through the normal `HubContent.goHome` path using
`/nearby_review home sky`, `ocean` and `stone`. These were helper commands, not
physical gate clicks. `/nearby_review visit` then teleported to an already
loaded safe standing surface near each village for inspection. The observer
did not force chunks or explicitly set discovery facts; ordinary native travel
listeners could observe the teleports.

An explicit `/nearby_review mark` supplied one gold floor block and a barrel
containing exactly **17 quartz** at each site. These fixtures were not earned
through Survival. The first observer recorded 32 fixed block samples, the
original adult UUIDs, the entry/village addresses and native structure/POI
counts. Its private snapshot schema was adult-only; no children were present
in these three baselines.

| Home | Gold floor marker | Barrel position | Snapshot and return-visit SHA-256 |
| --- | --- | --- | --- |
| Sky | `4084, 63, 148` | `4084, 64, 148` | `dd03b97fd4be9e4e01be543c6aa754eec2e69c67017c21436ccb762d05151cb5` |
| Ocean | `3985, 66, 101` | `3985, 67, 101` | `0ff873c2e844f43f9969dad36ebb215de61acbee948efe45957e2e8ce034dac3` |
| Stone | `4096, 63, 148` | `4096, 64, 148` | `d79a95d17fbf030d27351bf67d1ae714f83ded78a9d4e856aabad94610826ee8` |

All three return visits logged `VERIFY PASS` with their original hashes. The
addresses, sampled blocks, adult identities and native POIs matched; each gold
marker and its exact quartz payload remained. These are bounded preservation
observations, not a complete hash of every terrain block or a breeding test.

The first session then saved players and worlds and logged **All dimensions are
saved**. The following section records the distinct later process-restart
checks; the first session's return visits alone did not establish them.

The filtered [first-session.log](first-session.log) retains the server's
`NEARBY_REVIEW` lines, first ready-coordinate messages and final save receipts
verbatim. Duplicate render-thread copies and unrelated engine diagnostics were
omitted. The full source log was `nearby-client-first.log`, SHA-256
`5df792bc0d047b60dcfb9d09832c2874f468dc3652e35626c5872178e44a6195`.

## Full client restart: original three homes

After restarting the client process with the revised integrated code, the
player reopened the same save. Stone verified at `03:45:49`, Sky at `03:45:59`
and Ocean at `03:46:10`. Each receipt retained the original address, SHA-256,
adult UUIDs, fixed samples, native POIs/references and exact supplied marker
contents listed above.

The updated observer explicitly reports **legacy adult-only baseline; children
not covered**. It compares the old stored baseline without migrating it. These
receipts do not claim that the earlier adult-only snapshots tracked children.

The [restart-and-wilds.log](restart-and-wilds.log) retains these observations
along with the later Wilds checks. The completed source is
`nearby-client-final.log`, SHA-256
`23bd775f00b64c6366b79b42550d51224e3c5f5e3a5d66ce8c1062091743b11f`.

## Wilds: native village and new home

At `03:46:35`, the normal home request reported `requestAccepted=true` and
`arrived=false` while the player remained in the Ocean dimension. The player
received progress messages while the request examined native village candidates
and a fresh home clearing. At `03:47:32`, the home-ready notice reported a native
village 128 blocks away, followed by ordinary travel into the Wilds. This was
approximately **57 seconds for this seed and host**, not a general performance
guarantee.

| Observation | Native result |
| --- | --- |
| Registered home / original anchor | `8725, 70, 281` in `mycraft:wilds` |
| Actual village meeting bell | `8725, 79, 153` |
| Horizontal distance | 128.000 blocks |
| Result | `READY`, `generated=false`, one owner record |
| Structure | Vanilla village, 150 native pieces |
| Loaded / entity-ready / referenced chunks | 144/144 for each check |
| Residents | 11 adults, 0 children |
| Actual POIs | 2 bells, 10 beds, 0 Fitter's Vises |
| Compass result | `8725, 79, 153` |
| Survey-site arrival | `false`, expected for this vanilla village |

Here, `generated=false` means the guarantee adopted a normally generated
vanilla village instead of adding a Copperline survey village. It does not mean
that every candidate chunk had already been explored before the request. Zero
Fitter's Vises and a false Copperline survey-arrival result are appropriate for
this native village.

The explicit marker command supplied a gold floor block at `8715, 75, 141` and
a barrel at `8715, 76, 141` holding 17 quartz. Its newer snapshot tracked all
11 original resident UUIDs and 32 fixed samples, with SHA-256
`e6febb28a3961404191289b0b69a5f88b7c10c3c2e6e72d2268293400d4b545d`.

The player returned through Sky and requested the existing Wilds home again.
That later home call reported `arrived=true` immediately, with the original
home address unchanged. Village inspection and `VERIFY PASS` at `03:51:40`
retained the exact snapshot and marker contents.

The integrated server stopped at `03:51:59` and logged all dimensions saved at
`03:52:00`. The same world then reopened in the **same client process**; the new
integrated server started at `03:52:23` and the player logged in at `03:52:25`.
The status at `03:52:33` retained the 128-block distance, 11 adults and 144/144
references. `VERIFY PASS` at `03:52:36` matched the original Wilds hash,
resident identities, fixed samples, POIs, gold block and 17 quartz. This is an
integrated-server save/reload check, distinct from the full client-process
restart used for the three survey homes.

For this inspection, the operator also set time to `1000` and disabled
`doDaylightCycle`. Travel and marker interventions remained the explicit helper
operations described above. No earned Survival route, hostile-night endurance,
breeding result or additional real-player team transition is inferred from
these observations.

## Fresh standalone Sky entry

A separate Sky Island save was created through the native world-creation UI
with seed **672941**, Survival mode, Normal difficulty and commands enabled.
It used the same exact review LevelName, with a distinct save-folder suffix;
its world data was independent of the preceding Hub save.

The player logged in at `(0.5, 64, 0.5)` at `03:54:19`. Automatic arrival
processing announced the check at `03:54:20` and a ready village at `03:54:23`.
The status at `03:54:38`, before any inspection teleport, recorded:

- Original shared-spawn anchor `0, 64, 0`; village floor `0, 63, 160`;
  horizontal distance **160.000 blocks**.
- `READY`, `generated=true`, one owner record and a native survey start with
  14 pieces.
- **64/64** chunks loaded, entity-ready and referenced; **3 adults, 0 children,
  1 bell, 4 beds and 2 vises**.
- A true survey-arrival lookup and the exact village compass bearing.

The helper teleported the player for inspection at `03:54:41`; the next status
at `03:54:45` retained the same results. All dimensions were saved at
`03:54:57`. No marker, preservation snapshot or standalone reload was performed
in this smoke check. It establishes the distinct standalone shared-spawn entry
path, not a second persistence trial or an earned Survival journey.

The filtered [standalone-sky.log](standalone-sky.log) comes from the same complete
`nearby-client-final.log` and source hash recorded above. Standalone Ocean and
Stone were not separately created in this native session; their corresponding
home dimensions are covered by the earlier observations.

## Final automated result and ordinary jar

The final `nearby-gametest-final.log` reports:

```text
[03:56:39] [Server thread/INFO] [minecraft/GameTestRunner]: Starting re-run of tests: stationordersplitssheetcogandfinalassemblyacrossthreeworkers
[03:56:39] [Server thread/INFO] [minecraft/GameTestServer]: ========= 532 GAME TESTS COMPLETE IN 1.056 min ======================
[03:56:39] [Server thread/INFO] [minecraft/GameTestServer]: All 532 required tests passed :)
BUILD SUCCESSFUL in 1m 40s
```

The framework reran the existing
`stationordersplitssheetcogandfinalassemblyacrossthreeworkers` test before the
passing result. The final run is not recorded as a flawless first-attempt run.
Full final log SHA-256:
`d7337bae3e0632f747623d4f6ec5ceef9975a87429cf6ae33742b5d0e5ce7d8f`.

The four `NearbyVillageGameTests` cover immutable anchors and ready records,
independent owner/dimension ledgers, retries and saved placement intent, corrupt
saved addresses, horizontal distance and unchanged survey settings. The native
placement fixture checks obstruction/container preservation, residents and
POIs, starts/references, real Survey Compass use, existing-village reuse and
refusal to replay a village over changed blocks. Its generated residents and
test materials are fixture-supplied. Arbitrary owner IDs in these tests are
ledger tests, not a substitute for real multiplayer membership events.

The ordinary `-Pdemo` jar build completed in **20 seconds**. Inspection found all
six nearby-village production classes. All **147 testmod source-class families**
and their inner classes were absent, including `NearbyVillagePlayReview`, and
no `test_room.nbt` was included.

| Ordinary jar | Value |
| --- | --- |
| File | `mycraft-copperline-0.36.1.jar` |
| Size | 2,590,626 bytes |
| SHA-256 | `f988d57839bad9b8ac5255caede47abc31fd4d9082aafcd2eb6ae98f06f470ab` |
| Build-log SHA-256 | `0d4d785618516c34438109e36f6968df8288c1cb559840de5f7ac14f16e42214` |

The filtered [final-validation.log](final-validation.log) records the exact
final test/build results, source-log hashes and packaging inspection. The
earlier integration checkpoint also passed 532 required tests in 1.072 minutes
(build 1 minute 52 seconds), with the same existing station-test framework
rerun. Its full log SHA-256 was
`d64827e3c053558578141f9687cbd9bfa66bd9e834d497bf7a1e25ab6a338088`.

The native client receipts establish the specific travel and preservation
observations above. They do not establish a complete earned Survival journey,
hostile-night village survival or an additional real player's team transition.
Normal gameplay and deliberate player changes can alter a village after the
initial guarantee; the feature does not restore it on later entry.
