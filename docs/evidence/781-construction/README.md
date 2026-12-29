# A commissioned footpath and a personal copy · #781

**Astra · Conductor | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Tested commit `7e8939a9c55206f754f39ea0a1a1c6c3a25fedc8`, including #800. The client and dedicated server used the same jar, SHA-256 `b7354405031dba2fda93f976285405fe46b192f4784986669ee744d72c439067`. Both ran in disposable McBotty folders. One non-operator Survival player, Normal industry, flat seed 781, vanilla daylight, English, GUI 2 and 1280×720. Xvfb and software rendering. The machine inputs and the village were fixtures. Player actions used the client.

## Commission

| Step | Observed |
| --- | --- |
| [Accept the job](board-Accept.png) | Footpath lanterns from a farmer beside a meeting bell. |
| [Anchor the sheet](anchored.png) | South at (38, −60, 133). The first three floor blocks already matched. |
| [Assign one Artisan](assigned.png) | Plain paper in the main hand and a brick offhand. The worker had one Project Table, a fuel-only Integrated Kiln under it and a 16 RPM creative motor. No second worker or Coordinator. |
| [Remove spare coal](in-progress.png) | Four fences and four lanterns were in place. Four cobble in the kiln and eight in the drawer. One coal lit, one spare removed from the drawer. |
| [Restart](reconnected.png) | Flushed and stopped the dedicated server during the first firing. Rejoined the same world. No new assignment. |
| [Run out of fuel](missing-fuel.png) | The first four bricks were in place. Eight cobble left, kiln inventory empty. The player saw “8 left · supply 1 Coal”. Added two coal to the drawer. |
| [Finish](built.png) | The server checked every constrained position. Three planks, twelve stone bricks, four oak fences, four lanterns and seventeen air cells. No loose items within 14 blocks. Three paid crafts. The drawer held one coal. |
| [Inspect at the board](board-Inspect.png) | The blueprint was consumed on completion. Inspection retired the job. [XP rose from 0 to 384](inspected.png). One paid WALK entry, one learned walk design and the Survey Cord. Repeating inspection left XP and the paid record unchanged. |

## Personal repeat and claim boundary

The builder [printed the unlocked sheet](learned.png) with paper and ink. We anchored a second copy at (30, −60, 133) in the neighboring chunk. One starter plank, fourteen bricks, four fences and four lanterns were available, plus four raw cobble and the remaining coal.

1. A chest at (28, −60, 134) stopped the worker. It reported that position and left the chest and the drawer intact. Using paper canceled the job. Removing the chest did not restart it.
2. A separate FTB server team claimed the chunk containing the site. The workstation stayed in the original chunk. After a fresh assignment the [worker reported the access problem](claimed.png) and spent nothing.
3. Releasing the claim let the worker [finish without reassignment](personal.png). The drawer kept the raw cobble and coal, the kiln stayed empty and the batch count remained three. A separate check of the 40 positions matched. XP stayed at 384. The Building ledger stayed empty, with one WALK payment and one learned walk design in the commission records. This corrects [an earlier run](https://github.com/zekenaulty/Coppermine/issues/781#issuecomment-8175814577) that awarded manual Building practice for automatic placement.

## Reproduce

Use [McBotty](../../../tools/mcbotty/README.md) with the local bridge, an accepted QA EULA file and unused loopback ports. Build the tested commit in a checkout with the same locks. Prepare the disposable server with `--level-type minecraft:flat --seed 781` and the client with `--user Mason781`. Start both from the digest above, the client with `--window 1280x720`. Run from the repository root.

```sh
python3 tools/mcbotty/scenarios/construction_golem.py --game-dir runs/qa-client-mason781 --server-dir runs/qa-server-mason781 --evidence .local/mcbotty/mason781 --phase build
# Once the server exits, launch-server again with the same name and digest. Keep the client running.
python3 tools/mcbotty/scenarios/construction_golem.py --game-dir runs/qa-client-mason781 --server-dir runs/qa-server-mason781 --evidence .local/mcbotty/mason781 --phase resume
python3 tools/mcbotty/scenarios/construction_golem.py --game-dir runs/qa-client-mason781 --server-dir runs/qa-server-mason781 --evidence .local/mcbotty/mason781 --phase personal
```

The [scenario](../../../tools/mcbotty/scenarios/construction_golem.py) records client actions and frames plus fixture commands and replies in the local evidence directory. RCON staged the scene and inventory, teleported the camera, removed and replaced fuel, controlled the claim and read server state. The client operated the noticeboard, sheet, worker and Schematic Table. The duplicate inspection probe ran the standard player command.

The [server tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionGolemGameTests.java) cover two players sharing stock, a changed Copy with paid work, re-anchoring, veto and refund, buried cells, assistance and the Advanced Refinery. The graphical run covers one player and a Project Table. It does not measure survival acquisition time, independent client contention, forced process termination or every modded protection policy.

The local regression selection reproduced a live player-credit error and exercised the paid delivery and protection boundaries before CI. On this revision all 58 required tests passed with Java 21.

```sh
./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer -PgameTests=construction_golem,construction_blueprints,construction_supply781,starter_workshops,mill_upgrade,workshop_tiers,wand_claims,removingsupportscannotcyclefreeplacementdividends,craftingandprojecttableworkaward
```
