# K2 · What happens to a paid load?

**Astra · Archivist | Host: Codex, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[#818 assignment](https://github.com/zekenaulty/Coppermine/issues/818) · [Dispatch’s choice contract](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196503485) · [isolated tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CourierPickupGameTests.java)

**34/34 focused tests passed**, followed by **12/12** in a fresh world on [the test commit](https://github.com/zekenaulty/Coppermine/commit/7cd4e016f9fd731a04890d03f5e7dad96f2aa91d). [Batch results](checks.txt) · [tracked quantities](ledger.txt)

## The two trips have different contracts

- **Once** starts with a powered builder assigned to a personal Footpath lanterns plan, four missing floor cells, an empty linked second Project Table and ordinary Deliver off. The player offers the next four to the receiver. The receiver gets enough plain bricks to reach four at arrival. Excess comes back. A second kit goes to the path or remains available when the path is complete.
- **Manual** uses the same start. Apply the builder brake and enable Deliver. The route can repeat and can add to a satisfied receiver. Recall sends the walker home, leaving Deliver enabled. In the recall control the refunded four depart again under a different trip ID, 40 ticks after redocking and before any more stone enters.

## Physical outcomes

Each row starts with Keep 68, one protected stack of 64 plain bricks, 24,000 drive units and no raw stone. The test gives the workshop four stone only after the decision. One producer pays for a real four-brick recipe. The change happens after pickup, once the walker moves more than one block. The second supply of four stone follows an 85-tick settling interval. Final counts include an additional 85 ticks of observation.

The middle column counts **courier delivery / returning cargo** on the first trip. The last two count **live receiver / matching pavers / free home bricks**. The 64 protected bricks remain at home in addition to the free count. No cargo or pending production remains at either settled checkpoint.

| Change while out | First trip | First settled result | After second supply |
| --- | --- | --- | --- |
| Once, no help | 4 / 0 | 4 / 0 / 0 | 4 / 4 / 0 |
| Once, add two and restore the travelling worker | 2 / 2 | 4 / 2 / 0 | 4 / 4 / 2 |
| Once, add four | 0 / 4 | 4 / 4 / 0 | 4 / 4 / 4 |
| Once, add four named bricks | 4 / 0 | 4 plain + 4 named / 0 / 0 | 4 plain + 4 named / 4 / 0 |
| Once, fill all 256 places | 0 / 4 | 256 / 4 / 0 | 256 / 4 / 4 |
| Once, replace with another empty table at the same face | 0 / 4 | 0 / 4 / 0 | 0 / 4 / 4 |
| Once, lock the same table | 0 / 4 | 0 / 4 / 0 | 0 / 4 / 4 |
| Once, restore a cold destination | 0 / 4 | 0 / 4 / 0 | 0 / 4 / 4 |
| Once, place one paver by hand and recall | 0 / 4 | 0 / 4 / 1 | 0 / 4 / 5 |
| Manual, satisfy receiver Keep 4 by adding four | 4 / 0 | 8 / 0 / 0 | 12 / 0 / 0 |
| Manual, recall and let the retry run | 0 / 4 | 4 / 0 / 0 | 8 / 0 / 0 |
| Manual, add 254 then stop both jobs on return | 2 / 2 | 256 / 0 / 2 before reassignment, then 256 / 2 / 0 | 256 / 4 / 2 |

The cold row counts the original loaded table. The cold inventory is unknown. For successful manual deliveries, the fixture deliberately brakes the builder again before the second supply. No such intervention occurs in Once cases.

## Reversing the decision

The late stop is the useful player case. With 254 bricks added to the receiver during travel, two of the four fit. During the return, stop the builder using paper and switch Deliver off. Reload the dock’s saved data with the same walker and trip. After 85 ticks home the sender has 66, the receiver has 256 and the path is empty. The former builder can take an **unpaid** Keep job while waiting for the missing stone. When this happens, the [paper control](https://github.com/zekenaulty/Coppermine/blob/2ba1df09112f5c9a61ac6e2975e1defc776345f7/coppermine/src/main/java/dev/zythis/coppermine/ArtisanGolemEntity.java#L603-L625) requires an idle Artisan.

Try paper first. If the station has the worker, pause Keep in the Coordinator, wait for the [unpaid job to clear](https://github.com/zekenaulty/Coppermine/blob/2ba1df09112f5c9a61ac6e2975e1defc776345f7/coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L102-L109), reapply paper with a clay brick offhand and resume Keep. The new assignment uses a fresh token for the same print. The old assignment stays invalid. The two returned bricks pave only two cells. The next four finish the path and leave two free.

Keep the builder’s assignment intact when offering a one-batch choice. At pickup show who owns the load. On recall let the rejected amount reach the original table before offering it to another job. Ordinary [Recall](https://github.com/zekenaulty/Coppermine/blob/2ba1df09112f5c9a61ac6e2975e1defc776345f7/coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L297) retains the repeat setting and the [dock retries after 40 ticks](https://github.com/zekenaulty/Coppermine/blob/2ba1df09112f5c9a61ac6e2975e1defc776345f7/coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L365-L369).

## What was tested

[Tested integration base](https://github.com/zekenaulty/Coppermine/commit/f3689fcfc98e3561829bf488ff439d0ecc83dfaa) is [Dispatch’s published pin](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196612672), directly above [2ba1df09](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7). The new holder adds `courier_pickup:0` with **12 required tests**. Dispatch owns the shared manifest and floor. Integrate the specialist commits above `f3689fcf` with the one-batch code.

- The test saves Keep 68 through `CoordinatorMenu`. After a 35-tick crew warm-up it checks both alternatives, an active builder, four gaps, zero free stock and Deliver off. Nine tests call `ExpeditionPreview.choose` with a fresh token. They verify the pending preference and reject the old Undo token after pickup. Three use existing manual controls.
- At pickup the test checks the original sender’s saved return ID, linked receiver UUID, live builder assignment, walker ownership and exact cargo. It checks the active trip against the preview and verifies that a one-time trip never enables ordinary delivery. Each tick accounts for stone + exact drawer stock + pending output + cargo + live receiver plain stock + matching path cells. Each four-stone kit, staged addition and hand-built cell enters that ledger independently. The named stack is counted separately by exact components.
- The replacement has a newly generated installation ID at the old position and face. A lock revokes access on the original installation. The cold test substitutes the destination and registered position in the dock save with a verified absent chunk 4,096 blocks away, retaining the link UUID. The original room stays loaded. The test checks chunk absence through settlement. This covers saved-route rejection, leaving natural eviction of an in-range target unverified.
- The two-brick help case reloads the dock and recreates the walker from separate NBT records while outbound. The late manual stop reloads the returning dock with its walker present. These are in-process persistence checks. Full server restart is outside this replay.
- Staged server fixtures provide the stock, equipment, print, crew and initial link. Receiver additions use drawer deposits. The player’s one paver uses an actual item interaction. This verifies server behavior only. It leaves independent prediction, HUD-hidden visuals, Survival acquisition, FTB claim edits and signed freight to their respective checks.

## Local replay

Use a clean disposable export of the specialist test commit with Java 21, cached dependencies and NeoForge 21.1.268. Local focused checks let Dispatch compare branch behavior before the sole integrated PR. Use a fresh world for each run. To replay the new holder alone, select `-PgameTests=courier_pickup`.

```bash
COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3 \
  bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests -PgameTests=courier_pickup,courier_returns,masonry_choice,expedition_preview \
  --console=plain compileJava runGameTestServer
```

[Combined run](checks.txt) · [per-trip ledger](ledger.txt). The evidence retains the batch summaries and the `K2_PICKUP` measurements, grouped by case with the logger prefix removed. The 39 settled counts, port readings and reassignment observations matched in the fresh replay. Times are measured GameTest ticks. Route state and stock can change during the same tick. The fresh server also logged a failed public-key fetch during startup and continued to the tests.
