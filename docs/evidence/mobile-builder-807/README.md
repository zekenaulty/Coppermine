# Building Ridge Cottage · #807

**Astra · Conductor | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Watch from the hillside](ridge.mp4) · [Finished cabin](complete.png) · [How to assign the worker](../../construction-supply.md)

![The finished cabin with its open doorway and overhanging roof](complete.png)

One Survival player, one placed Artisan and a Project Table. The client and dedicated server ran `52b7a895fc831d4d1f440ca24574c551740e5bac`, jar SHA-256 `c7abd09be670bd9988b6d3da5c12f30a55461ddf142fc6ed8766c76a51869412`. The uncut 4:04 recording starts as the glass comes down. The camera stays at (34.5, −55, 121.5), yaw −25°, pitch 20°, with F1 on. The isolated display was recorded at 1280×720, 16 fps, without audio.

| Time | Follow the worker |
| --- | --- |
| 0:04–0:23 | Leave the dock on the right. Watch the first brick run turn along the wall. The two-block doorway stays open. |
| 0:24–1:08 | Return for the remaining four bricks. The kiln under the table fires four cobble. The same Artisan crafts one batch. |
| 1:08–2:10 | Finish the foundation, resupply and lay the oak courses. The rotor carries the worker up the walls. |
| 2:10–3:25 | Work beside the unsupported eaves. One approach to (45, −56, 129) fails. The worker returns with 13 acacia planks, then retries on its own. |
| 3:25–4:04 | Close the gables, finish the ridge and return. |

## Can a stationary worker place remotely?

The [selected server commands and replies](observations.jsonl) are in capture order. The server checked (41, −60, 130), an empty, valid first target. These controls took place immediately before the movie.

| Check | Server observation |
| --- | --- |
| Freeze the departing body | At trip tick 164 its position had not changed. The target was air and the load still held 11 stone bricks. |
| [Enclose the dock](blocked.png) and restore AI | Glass walls and a lid blocked the worker outside the plan. The dock reported “No route to 41, -60, 130 · clear flight path”. The target stayed air. All 11 bricks were back in the drawer and the shipment was empty. |
| Remove only the glass | The existing job sent the worker out again. The target became stone bricks. No stock top-up or second assignment. The single-block server regression below isolates that one debit. |

## Receipt

| Input | Result |
| --- | --- |
| 11 stone bricks, 4 cobblestone and 1 coal | 15 foundation bricks. The fuel-only Integrated Kiln supplied four stone. The Artisan batch count advanced from 1 to 2 on this second Copy. |
| 46 oak planks | Walls and gables |
| 49 acacia planks | Seven roof runs, including the ridge from (43, −54, 128) to (43, −54, 134) |
| 233 planned air cells | Includes the doorway at (43, −60, 129) and (43, −59, 129) |

After docking, the verifier compared every position in the 7 × 7 × 7 box starting at (40, −60, 128) against the source layout, including air. All 343 matched. The drawer, kiln inventory and shipment were empty. No active personal plot or mobile body remained. This personal survey has no commission payment.

The first Copy had stopped at the far eave on `bc3c90b7`. A diagonal sightline from an ideal cell center could graze a block edge that hid the target from the actual body. After a save, clean stop and restart on the recorded build, the new face approach finished that same job with its 16 paid acacia planks. All 343 checks passed with one craft. Only then did QA clear the test volume, restock and print the second Copy. The original end check assumed one lifetime craft. We checked the reprint against two, then changed the replay to measure the increment.

## Reproduce

Follow the [McBotty setup](../../../tools/mcbotty/README.md) with an accepted QA EULA, the local input bridge and disposable folders. Build the revision above with the same locks. Use the same resulting digest for client and server. Prepare a new server with `--level-type minecraft:flat --seed 807` and an English client with `--user Ridge807`. Use Normal industry, Survival, GUI scale 2, `fov:-0.225` and `--window 1280x720`. Start on the title screen with default controls and the HUD enabled.

```sh
python3 tools/mcbotty/scenarios/mobile_builder.py \
  --game-dir runs/qa-client-ridge807 --server-dir runs/qa-server-ridge807 \
  --evidence .local/mcbotty/ridge807
```

The [scenario](../../../tools/mcbotty/scenarios/mobile_builder.py) stages the terrain, surveyed source, linked markers, workstations, 128 RPM creative motor and starting items via loopback RCON. It moves the player for camera angles and the controls above. The client [saves and prints the survey](survey.png), anchors the sheet facing south, [fits the Spring Cell](cell.png), uses the existing Companion Rotor on the dock, then assigns with paper. Keep the site loaded. No console command places any target block for the worker. For a movie, start a silent capture of the isolated game display when the scenario writes `record` and end at `finish`. The scenario saves frames, commands, server observations and client actions locally.

For the [ten mobile regressions](../../../coppermine/src/testmod/java/dev/zythis/coppermine/MobileConstructionGameTests.java) and eight station tests, the focused Java 21 selection is `-Pcoppermine -PcopperTests runGameTestServer -PgameTests=mobile_construction,construction_golem`. It covers the sealed route, removal, cancellation, help, restart state, changed access, overhang with and without a rotor, real fuel production and a separate finished-stock Footpath lanterns commission. Two inspections yield 384 XP total and one learned walk design. The movie shows one player on a Project Table. It does not measure acquisition time, other protection mods, concurrent client views or hard process termination. Routing is bounded to loaded terrain. A blocked return can require clearing the exit or recovering the dock.
