# One load for the landing

[Workshop guide](../../workshop-production.md#before-a-trip) · [Decision and handoffs](https://github.com/zekenaulty/Coppermine/issues/818)

## Final labels

[Foldsmith read two screens independently](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8197566952). Both predictions and both first clicks were right. The bright preview competed with the live choice. It was unclear whether **Deliver off** would block a trip or whether the player could queue it with zero free. The earlier replays below retain their original wording.

I repeated the assisted, loaded client check on [2c781fa8](https://github.com/zekenaulty/Coppermine/commit/2c781fa879dbb6ca1a9966197565dca8af58ec2f), jar SHA-256 `4f1ef82fbc609abfa5a8dc3c8779b172f9d9e4389a8b81d773a2e2c124d67287`. These are informed clicks. The independent reader saw the earlier screens only.

| What Trip says now | With the opposite preview showing |
| --- | --- |
| [Live · Path first](choice-a.png) | **Queue 4 once · then pave** works at zero free. |
| [Live · Port once](choice-b.png) | **Repeat off** stays visible. **Undo send** returns priority to the path. |
| [Paused](label-paused.png) → [resumed](label-resumed.png) | Pausing production clears the unpaid choice. Resuming leaves the path first. |

I queued a fresh trip and supplied four stone. The spring fell from 23,110 to 22,932 DU, the barrel went from empty to four, the lamp lit and all four gaps remained. A second supply paved all four with the barrel and charge unchanged. At each settled read the dock was empty and all 64 protected bricks were home.

## What the old controls cost

I knew the K1 implementation. I tried **If I send first** first. With no change to the workers I predicted paving. To send instead, I braked the assigned builder with its lever and enabled Deliver on the courier before supplying four stone. I predicted a repeat if I did nothing on the second batch.

The [first load lit the lamp](k1-lamp.png). The earliest barrel query still showed empty, so I used the settled read after **two** loads for the count. The barrel held eight plain bricks. All four holes remained. Home had 64, the courier was empty, and the spring went from 23,644 to 23,288. Reversing the policy took two more changes, disabling Deliver and releasing the lever. The preview changed neither worker.

This was staged Survival in a private McBotty client using [K1](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7), published 0.41.0 jar SHA-256 `342b678047a0891c7cfb120e0cdd349390c6b9510a527293598d840a396e2533`. [Steward](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196464473) tried switching the forecast to paving before resupply. [Examiner](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196694914) expected a stall from Pause. The builder still crafted and paved. Examiner sealed the first impression at an unstaffed table. The staffed attempts were informed.

## How to replay

Use the [K1 street](../expedition-811/README.md#client-demonstration) and the same four gaps. Replace the receiver with an empty upward-facing barrel at (185, 87, −9) and link its west face. Point a comparator east out of it at a redstone lamp. The lamp shows that something arrived. Inspect the barrel for the count. The near path is personal. The path in back belongs to the earlier inspection.

Start with an active Keep 68, the four-stone recipe, 64 protected plain bricks, no stone and no paid work. Use a powered producing Artisan, a separate powered builder assigned with paper and a clay brick offhand, brake released, and a third worker with a charged spring. Give the courier one plain Stone Bricks sample, Deliver **off**. Keep all three workers, the path and the receiver loaded. Stay within building range. Check both destinations after each four stone and let the courier dock before counting.

I used setup commands for geometry, power, hardware, link identities, ingredients, charge and transport. I printed and anchored the personal plan and assigned the builder through gameplay. Menu interactions used mouse clicks. Overhead shots use a spectator camera after settlement. These checks establish the choice at a supplied workshop. They do not measure unaided progression, absentee production or an offline delivery rate.

## The live choice and a second load

Candidate [d51d1e25](https://github.com/zekenaulty/Coppermine/commit/d51d1e25fd67915cd0f53ccee1f5afa0758474e2), local client jar SHA-256 `36cb58d485b4ce276588decad38eb93df0bc7a958b6f682fe08efe41de4f598e`. English at 1280 × 720, GUI scale 2. I expected one click to divert four, keep the courier off, then let the ordinary builder use a refill. I expected Undo before pickup to give the first load back to the path.

I clicked **Send 4 once** before funding, closed Trip and supplied four stone. I checked the physical path and barrel and [reopened Trip](third-return.png). I supplied four more stone without changing either job. This time the last four paving stones appeared. The lamp stayed on, but both the barrel count and drive charge stayed fixed through the refill.

| Settled read | Plain home / protected | Open pavers | Plain in barrel | Lamp | Spring DU |
| --- | ---: | ---: | ---: | --- | ---: |
| Before supply | 64 / 64 | 4 | 0 | Dark | 23,288 |
| [One trip](port-done.png) | 64 / 64 | 4 | 4 | Lit | 23,110 |
| [Refill without intervention](trip-next.png) | 64 / 64 | 0 | 4 | Lit | 23,110 |

![The lamp is on, with four gaps between the lantern posts](port-done.png)

![After the refill the path is complete and the lamp is still on](trip-next.png)

I checked `TableDrawerGroups` at (180, 87, −11), `Mobility` at (180, 87, −10), and `Items` at (185, 87, −9). The dock was empty with Deliver off at each settled reading. The checks queried air and stone bricks at each of the four coordinates in the K1 replay. The comparator only indicates nonempty storage. The server readings distinguish four from eight.

## Reversing the choice

I reset the receiver, charge and workshop supplies, printed a fresh path at the same coordinates and matched the starting conditions above. I requested one delivery while unfunded, saved, quit the client and relaunched the same jar. [The live choice survived restart](after-restart.png). The preview defaulted to paving. I pressed [Undo send](after-undo.png) once, supplied four stone and then supplied four more after the path finished.

| Settled read | Plain home / protected | Open pavers | Plain in barrel | Lamp | Spring DU |
| --- | ---: | ---: | ---: | --- | ---: |
| After restart | 64 / 64 | 4 | 0 | Dark | 23,288 |
| [Undo, first supply](pave-done.png) | 64 / 64 | 0 | 0 | Dark | 23,288 |
| [Refill](pave-next.png) | 68 / 64 | 0 | 0 | Dark | 23,288 |

![Undo gave the four bricks to the path and the lamp stayed dark](pave-done.png)

The extra loose lanterns are setup drops from resetting the posts. An earlier run at f3689fcf stopped when concurrent client and server processes exhausted host memory. These tables use separate, completed runs on the revised pin. The restart above was orderly, before pickup. [Deep’s restart driver](../deep-818/README.md) checks pickup and return during separate server runs. [Archivist’s ledger](../archivist-818/README.md) covers player help, changed links, permissions, partial arrivals and recall.

## Pause with the opposite preview selected

[Examiner’s first attempt](../examiner-818/README.md) · [Steward’s comparison](../steward-818/README.md)

The integrated production code at [bb5e9b03](https://github.com/zekenaulty/Coppermine/commit/bb5e9b036c1807be67ee35ae1326e8cf4b5a813c) repeats the last path check after simulating the receiver. I replayed it with local jar SHA-256 `28779ac1ed4db773af48a9a70abd8be17000e6353be1b5196029a0cedee56836`. The changes through [61b19673](https://github.com/zekenaulty/Coppermine/commit/61b19673c3c49d86ec50f360d8d1c7f9aca13740) after this build were limited to the guide, evidence and an unrelated main test.

1. [Select If I send first and click Send 4 once](live-chosen.png). Keep the same comparison throughout.
2. [Pause the Stone Bricks order and return to Trip](live-paused.png). The live line reads **Path first · port waits**. Above it, **Order paused · builder can pave**. The lower line says how to stop the builder.
3. [Resume and return to Trip](live-resumed.png). Path first remains live. The highlighted comparison reads **Preview · path 0 port 4**. The action offers a fresh send. No hover is needed.
4. I explicitly chose Send again. From a raised Survival viewpoint I supplied four stone with the HUD hidden, watched the [worker walk](travel-4.png) and [the lamp light](walk-arrived.png), then read the inventories. The loaded receiver had four, the path still had four gaps, home had 64, and the docked spring had 23,110 DU. No worker control changed.
5. I added four more stone. [The path filled](walk-next.png). The receiver still had four, home still had 64 and the charge stayed at 23,110 DU.
