# The click before the save · #396

**One held Use confirmed the pilot without a fresh decision.** A second prompt tied to the attempt stopped that. One explicit click on the current prompt produced one preview. The installed barrel never moved.

[Scenario and setup](../../../tools/mcbotty/fixtures/foldlatch/) · [Dormant latch](../../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLatch.java) · [Server samples](revised.csv) · [Pilot samples](pilot.csv)

## What the players saw

Two McBotty clients in fresh Survival worlds on separate runs of the same disposable loopback setup. Normal pack, vanilla Peaceful, flat seed 396. Each started with playtest gear and the guide. No quest steps were needed. The console supplied a vanilla barrel, a wall and a lit two-wide passage. The owner faced the barrel's north face with empty hands. Use starts the request. Sneak-use cancels. The guest could walk either way during the test.

1. **Wait.** The owner saw [Waiting for the workshop to stop](stopping.webp). The other player's use left the owner’s request untouched. Signalling stopped work alone kept that message. Signalling unload advanced to [Waiting for the save](saving.webp). The owner [cancelled](cancelled.webp). A late receipt had no effect, including during the second save.
2. **Someone comes back.** After confirmation became available the guest walked [inside](inside.webp) to z 45.27. The [visitor message](visitor.webp) replaced the prompt. The owner tried again while occupied. The guest walked [out](outside.webp) to z 36.30. Replaying the visitor trial's receipt after exit did nothing.
3. **Time and authority.** The 800-tick budget ran out with work outstanding. The first [timeout](timeout.webp) sample was 802 ticks after the request. On a new attempt revoking the simulated claim after the save [kept the door placed](denied.webp).
4. **A held key.** Repeated uses took the server count from 7 to 25, spanning the acknowledgment. Attempt 6 kept its original start and reached confirmation with zero previews. The owner released Use and cancelled.
5. **One decision.** During attempt 7 a click on attempt 6's old link left confirmation pending. The [current link](current-link.webp) alone produced the [one preview](used-link.webp). Clicking it again and repeating the final acknowledgment left one preview, two expired links and no pending request. The [action bar cleared](preview.webp). Chat history retains old links. A live design should clearly dismiss or label old prompts.

## Compare the pilot

In the first fixture, Use while waiting called the confirmation method. The key was down before the receipt. At tick 8051 the request was ready. At 8056 there was already one preview and another request. In the revised fixture Use can only begin or check a wait. A separate owner-only chat action is created after a matching receipt. The revised host registered 27 owner uses across seven attempts and one guest use. The CSVs include all sampled states. Repeated rows are polling observations. Times are server ticks and include bridge delays.

| Clean stop | Level time | Scene chunk LastUpdate | Placed at 40, −60, 40 | Carried across two player files | Loose items in chunk |
|---|---:|---:|---:|---:|---:|
| Pilot | 11162 | 8350 | 1 empty | 0 | 0 |
| Revised | 6290 | 3368 | 1 empty | 0 | 0 |

The chunk's earlier LastUpdate is distinct from level time. We disconnected, flushed and stopped each server, checked the region, entity and player files and repeated the checks after process exit.

## Limits and revision

The [release sources](https://github.com/zekenaulty/Coppermine/commit/e8e05715ac84ea3a2176a90321f16ab2d50f13e0) built to SHA-256 `4445d056f5175789a068e5dcb2c3cdeda4dce92173678eefeb6d1616a5f59172`. The staged revised probe was `35c27845c8298aa4ea94004ca92e6411eb601fed9084a82838cef4fae0a4e209`. The guard changes after the trial produced identical contents across all 30 archive entries. We ran the scenario methods in stages and inspected chat layout before the last request. The additional fresh-path and startup checks in the launcher were not part of this run.

Real inputs, player positions, server clock, same loaded block entity and final files. The room, permissions, unload, stop and save receipts were **fixture inputs**. No workshop moved. These observations establish no real save barrier, recovery after interruption, transferable installation identity or safe item issuance.

## Repeat with the input held after readiness

[Second revised run](repeat.csv) · Fresh world with server view distance 4 and simulation distance 3. Both clients reported isolated input. The guest timed out joining, reconnected and briefly reported a world before the bridge could read its clock. We added a clock wait, confirmed the exact two clients and zero uses and resumed at the guest's join check. From the scene setup through shutdown the scenario ran continuously.

The guest reached z 44.40 and walked back to z 36.85. The tighter held-key control first observed confirmation at tick 12359 with 10 uses. At tick 12400 the key was still held, uses reached 20 and the start tick remained 12323. Zero previews. The next attempt rejected the old link, accepted the current one exactly once and rejected its replay. Final count across seven attempts was 24 uses, one preview, four late receipts and two expired links. After the server exited, both player files contained zero barrels, the original position held one empty barrel and the chunk had no drops. Level time 13225, chunk LastUpdate 10861. The test used the same release and identical contents in all 30 probe entries.
