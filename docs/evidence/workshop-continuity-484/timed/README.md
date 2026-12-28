# [#484](https://github.com/zekenaulty/Coppermine/issues/484) · Refine and Smelt during production

[Dispatch scope](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8139436460) · [Scale 2 records](scale2/) · [Scale 3 records](scale3/) · [Offline checker](check.py) · [Prior placed refinery measurements](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8093937329)

**All 36 completed trials balanced through close and reopen.** With room for six, the player took six of the 16 completed items and the barrel took the remaining ten. With no barrel, ten remained in the station. A rejected two-stick placement briefly looked successful in Smelt. The server kept both sticks on the cursor. Refine refused the sticks without a visible correction. A separate valid transfer briefly showed one mesh in two places. The page number changed on the round trip through Workbench, including the idle control.

Known-code follow-up to the [sealed play session](../README.md) and [capacity comparison](../capacity/README.md). One disposable dedicated loopback pair per scale, English, stock controls, 1280 × 800 at 40 FPS cap. Logical widths 640 and 427. Release [3bfac62f](https://github.com/zekenaulty/Coppermine/commit/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3) on both sides, jar SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. No relay, extra delay or second player.

## What moved

One trial per row **per scale** for each applicable view, with a fresh machine, inventory and belt identity. Same input order and capacity across scales. Matching idle trials hold a finished lot under redstone. The live machine starts with 16 kelp in Smelt or 16 washed iron grain piles in the drawer. Removing the redstone block starts real processing with a 16 RPM industrial heavy water mill, 1,000 mB each of water and lava and lava below. Stone generation is disabled. No output is injected in a timed trial.

| Trial | Player input per view per scale | Server result |
| --- | --- | --- |
| empty | Right-click four sticks for two. Attempt three invalid placements. Put the sticks back. Then Shift in and out three times each. | All three placements refused. All three valid pairs moved one copper mesh or 31 raw iron each way. |
| full | Three Shift attempts with a valid item, copper position occupied or [all nine Smelt inputs at 64](scale3/Smelt-full-start.png). | Zero moved. Player kept the extra mesh or 31 raw iron. No observed change on the clicked stack or cursor in the two-second trace. |
| wait / held | Keep two sticks on the cursor. Attempt the invalid placement against a finished lot / just before completion. Hold pointer still for 880 ms after the click. | Two on cursor and two in bag. All 16 products waiting in the drawer or tray. Return both sticks to the bag. |
| idle / timed | With a finished lot / near the end of work, issue 12 rapid Shift-clicks. No barrel. | Refine moved the fitted mesh to the bag. All 16 iron waited in the drawer. Smelt took six dried kelp into the last partial stack, leaving ten in the tray. |
| race | Same 12 requests near completion with rear Products → To block and a barrel. | Refine returned the mesh while the barrel received all 16 iron. Smelt split 6 to player and 10 to barrel. |
| drawidle / drawer | From Refine open Workbench. Shift-click drawer slot 10 twelve times against finished stock / live completion with barrel. | Six iron to the player. Ten left in the drawer when idle, ten in the barrel with extraction. |
| long / longdrawer | 72 rapid Shift-clicks on Smelt output / Workbench drawer during production and export. | Six to player and ten to barrel. Both barrel transfers occurred during the burst. |

All burst trials first split the sticks, try one invalid placement and return them. In Smelt and direct drawer trials, 33 other slots hold 64 cobblestone each, plus the sticks and valid input. Hotbar 8 is the only matching destination and begins at 58. Hotbar numbers here use the server’s zero-based indexing. Refine has a fitted copper mesh and a separate spare. The mesh is an input. Finished iron lives in the shared drawer. The Workbench trials cover direct competition for that iron using a different menu.

## What the player saw

[Scale 2 before](scale2/Smelt-held-before.png) · [after](scale2/Smelt-held-after.png) · [Scale 3 before](scale3/Smelt-held-before.png) · [after](scale3/Smelt-held-after.png)

**Smelt** showed a cursor change in 18 of 18 rejected clicks, 17–32 ms in the client trace with unchanged menu state. **Refine** timed out with no observed change in 22 of 22 rejections. All twelve full-target attempts also timed out. Both views retained two sticks on the cursor and two in the bag after every invalid attempt.

The fixed-pointer trials separate the correction from moving the mouse away. In [scale 2 Smelt](scale2/Smelt-held.json), the input went from empty to [two highlighted sticks](scale2/pixels/e22d6d0b705b.png) by 57 ms and back to [the held stack over the cell](scale2/pixels/4979ea139f82.png) by 93 ms. In [scale 3 Smelt](scale3/Smelt-held.json) the same change appeared by [87 ms](scale3/pixels/3ee1d478ad0d.png) and [135 ms](scale3/pixels/f4a4cf7ad350.png). The idle controls gave 63 → 112 ms and 75 → 124 ms respectively. These are sample end times from mouse request, on a different clock from the menu trace. All four Refine controls showed the held stack alone before the pointer moved away.

The [menu](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryMenu.java#L45-L71) checks mesh identity on the client. The client Smelt input permits placement with the block entity absent. The [server tray](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java#L213-L216) checks for a matching heat recipe. That difference fits the observed correction for sticks. The same result in the idle control means timed production is unnecessary to reproduce it.

[Earlier #250 evidence](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8093937329) covered separated actions on a cold machine, with baseline and added delay, and one temporary double appearance of a mesh. The invalid placement here is a different gesture. [Normal Shift moves in this menu](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryMenu.java#L362-L378) require the server player. Workbench uses ProjectTableMenu. The [trace](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/client/StationClickTrace.java#L24-L71) stops at the first observed change, overlapping input or timeout. A later automatic export can change the clicked slot too. For example, [Smelt race](scale2/Smelt-race.json) ends with a 1,172 ms slot change while the barrel is taking stock. Counting that as input latency would conflate these events. No diagnosis of the wider #250 report, packet loss or rapid-click failure rate follows from these trials.

### One mesh briefly visible twice

In the original 24 separate valid Shift moves, two Smelt inserts gave one sample apiece with both crops occupied. [Scale 2 insert1](scale2/Smelt-empty.json) spans 118.42–120.72 ms. [Scale 3 insert0](scale3/Smelt-empty.json) spans 156.86–159.46 ms. Those reads were sequential. A screen update between the two calls could produce either pair.

I repeated ten deposits and ten withdrawals per view at scale 3 with [one X image read per pair](passive.py). [Smelt](controls/Smelt-joint.json) showed no such pair in 20 movements. [Refine](controls/Refine-joint.json) showed it on **one of ten deposits** and zero of ten withdrawals. All 40 moves reached the intended slot.

On Refine `insert9`, menu 92, the player Shift-clicked hotbar cell 42. Four consecutive samples between 88 and 126 ms show both the [highlighted source mesh](controls/pixels/011dc518aefb.png) and the [mesh at position 1](controls/pixels/b75c9379dad0.png). At 137 ms the source was [empty under the pointer](controls/pixels/22fc485022ff.png). Samples can repeat the same rendered frame. The client trace recorded state 37 → 39 and a slot change after 66 ms. Server tick 16381 had one mesh in hotbar 8. At tick 16410 it was fitted, with none left in the bag. After withdrawal and reopen the single mesh was back in the hotbar. This reproduces the visual overlap from #250. It gives no evidence of a second physical item.

## Repeated input and extraction

Each scale had **310 item clicks in 18 trials**, including 240 rapid clicks in ten bursts. The trace produced 370 rows at scale 2 and 363 at scale 3, of which 300 and 293 respectively came from bursts. The bridge reported every mouse press and release handled. A trace row is a client observation. For acceptance, use the paired server deltas. In particular, 72 requests against a six-item vacancy give a six-item gain. They do not identify which request moved it.

The four long trials show the server routing the last ten items while input continued. Each column after the trigger is the first single-tick sample with that quantity. The remaining drawer or tray stock at these three observations is ten, two and zero. Each pair of export observations falls between the first mouse request and the last request start.

| Scale and clicked slot | Trigger tick | Hotbar 8 at 64 | Barrel at 8 | Barrel at 10 | Burst duration |
| --- | ---: | ---: | ---: | ---: | ---: |
| [2 Smelt 84](scale2/Smelt-long.json) | 17788 | 17791 | 17816 | 17824 | 2,881 ms |
| [3 Smelt 84](scale3/Smelt-long.json) | 13289 | 13293 | 13316 | 13324 | 2,882 ms |
| [2 Workbench 10](scale2/Refine-longdrawer.json) | 18508 | 18511 | 18532 | 18540 | 3,471 ms |
| [3 Workbench 10](scale3/Refine-longdrawer.json) | 14013 | 14018 | 14030 | 14038 | 3,874 ms |

For [Workbench at scale 2](scale2/Refine-longdrawer.json) the tooltip obscures the target hotbar cell during part of the burst. The first clear crop showing 64 comes around 1,710 ms, long after the server observed 64. Client speed sets the duration. Check the overlap on a repeat, as a faster client may exhaust the burst before export.

## Page, stock and equipment

Selecting the Belt again in the same menu kept [page five](scale3/Refine-empty-page.png) in **30/30** trials. All six round trips through Workbench returned to [page one](scale2/Refine-drawidle-back.png), including both idle controls. A separate [navigation run](controls/navigation.json) moved no stock. Refine → [Smelt](controls/smelt.png) → [Refine](controls/before-workbench.png) stayed at 5/5 in menu 84. Opening Workbench replaced it with menu 85. [Returning to Refine](controls/after-workbench.png) opened menu 86 at 1/5. This isolates the reset from production and item transfer. It concerns the lower Belt page. The selected station task is a separate setting.

The live checks read native bag slots, offhand shield, diamond helmet, the exact worn belt ID, five pages and the sole stock record of 13 brass sheets at slot 134. They compare the native cursor count with the workshop recovery record and look for dropped items within 16 blocks. Each total counts the recovery copy, Curios inventory mirror and drawer type exemplar zero additional times. The belt stock is verified separately. A pending product queue, unexpected grid stock, mismatched cursor count, or unknown quantity stops the run. The same gear, stock and counts survived closing, reopening and closing again. No disconnect, restart or other player's action is covered here.

## Reading and repeating the checks

Run `python3 check.py` in this directory with a current Python 3. The default run checks the published data, including the specific four paired mesh samples. With a directory argument it checks the main trials only. The checker reads saved observations and referenced pixel files without starting Minecraft. It rechecks per-item counts, expected routes, pages, active slots, event targets, retained cursor and settled barrel samples. Look at the linked images for the visual judgment.

* Each trial JSON has ordered `states` and `events`. `ticks` bracket consecutive server reads, followed by a separate client menu snapshot. `normalized` converts only the two one-for-one lots. Filler cobblestone stays in totals and is elided from slot maps. Brackets spanning a tick boundary can mix instants.
* `mouse` gives request start and response end in ms relative to first Shift or ordinary mouse request, then the bridge handled flag. The bridge also checks press and release. Navigation, Shift key down/up and pointer moves are separate from the counted item clicks. The rapid series waits for each control response, with no inventory wait between requests.
* `observed` identifies two client cells in order. `frames` gives the sample start/end in ms on that same clock and two image keys in `pixels/`. Each key is the first twelve hex characters of SHA-256 on the X11 BGRX bytes. The PNG preserves RGB. The sampler reads 14 × 14 GUI units per cell on a private Xvfb display, aiming for a 12 ms period. Main trial reads are sequential. The supplementary joint capture reads both cells together. Either can miss frames. Hover, highlight and cursor overlap can obscure the underlying slot. `clearMs` records the move-away response.
* `samples` contains opening tick, closing tick, remaining heat work, finished items at station, hotbar 8 quantity, barrel product count and fitted copper mesh count. The independent sampler is read-only. Where present, `msFromTrigger` brackets the same reads from just before the first mouse call. The earliest scale 2 trials only carry world ticks. `trigger` is the last heat read and a separate tick query.

Use [McBotty](../../../../tools/mcbotty/README.md) from the pinned checkout and [replay.py](replay.py) with [passive.py](passive.py). Prepare fresh marked disposable pairs on loopback, flat seed 484, Survival player `QA_Conductor`. The replay clears this player's inventory and Curios and places fixtures. Use the same release jar on both sides and enable `-Dcopperline.traceInventory=true`. Join alone with all menus closed. Use the QA client's private display and X authority with xwininfo, libX11 and Pillow. Export C and S as the two game directories, TRACE as the client log, and OUT as a fresh empty directory ending in 2 or 3 for the selected GUI scale. Run from the checkout root with proof set to this evidence directory.

```sh
export PYTHONPATH="$PWD/tools/mcbotty:$PWD/tools/mcbotty/scenarios"
python3 "$proof/replay.py"
python3 "$proof/check.py" "$OUT"
```

Repeat the [navigation](navigation.py) and [joint capture](joint.py) controls in that order on the scale 3 pair after the main trials. Set a separate empty OUT for each. These use new sites at x = 147, 152 and 157. The script needs the full matching checkout, including the scenario helpers.

### Exclusions and limits

* Two preliminary scale 2 fixtures at x = 37 and 42 were excluded while checking the redstone gate and barrel setup. The timed fixtures put the barrel in place after starting the machine. Idle controls have no barrel.
* The first scale 2 Workbench return tripped a page-five assertion after settlement. I read the same menu again, recorded page one, then closed and reopened it. The subsequent idle control and navigation run also returned to page one.
* One [incomplete scale 3 Refine burst](limits/scale3-incomplete.json) at x = 82 stopped on a sampler parse error before saving the burst timings or pixel references. Twelve Shift trace rows survived. The two meshes were in the hotbar, 16 iron in the drawer, cursor clear, gear and Belt intact through reopen. This run is excluded from every trial total. I serialized the read requests and used a fresh machine at x = 142 for the replacement. The replay combines the measured steps with those safeguards.
* This evidence covers one client and a machine exporting to a barrel on a local dedicated server. Samples do not establish ordering between ticks or rule out a shorter visual transient. Both disposable pairs were shut down after the checks.
