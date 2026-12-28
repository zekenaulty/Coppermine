# [#250](https://github.com/zekenaulty/Coppermine/issues/250) · What the refinery shows during a Shift transfer

[Dispatch assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8140714508) · [Control](control/) · [Client observer](probe/) · [Direct connection](probe-direct/) · [Offline check](check.py)

**All 384 transfers balanced. One Refine withdrawal drew both slots empty for a frame.** The server had already returned the single mesh to the bag. This run did not reproduce the earlier double image on deposit. It did record a two-step update that can explain both appearances. The menu receives the mesh position first in either direction.

## Which slot changes first

The player Shift-clicks with an empty cursor. In all 256 observed commands the outgoing `QUICK_MOVE` proposed **zero changed slots** and carried zero. Each reply used **two unbundled slot updates**, each advancing the menu state by one, in increasing slot order. No matching full-content packet was observed during these clicks. The unchanged control has no packet observer.

| Transfer | First decoded update | Second decoded update | If a draw uses only the first update |
| --- | --- | --- | --- |
| Refine deposit | Mesh 1 fills | Hotbar 36 or 42 clears | Two mesh icons |
| Refine withdrawal | Mesh 1 clears | Hotbar 42 fills | Both empty |
| Smelt deposit | Hotbar 36 or 42 clears | Input 75 fills | Both empty |
| Smelt withdrawal | Hotbar 42 fills | Input 75 clears | Two stacks of 31 |

These are menu indices. The first deposit uses hotbar 36 (inventory index 2), every withdrawal goes to 42 (index 8) and subsequent deposits start there. Smelt reverses the relative order of machine and hotbar. It tests whether the sign of a possible display error follows the order of the slots.

### One intermediate draw

In [delayed Refine, trial 3](probe/3-Refine-100.json), `out0` starts in menu 14, state 3, with one installed mesh. The click names slot 1. The observer records state 4 clearing slot 1, then state 5 filling 42 **0.661 ms later**. The two decoded messages are already logged before the first post-draw observation. Draw 2517 still shows state 4 with both cells and cursor empty. Draw 2518 shows state 5 with the mesh in 42. The post-draw callbacks are 52.4 ms apart. The existing trace reports 3 → 4 at 226 ms and stops there.

The following cells come from paired reads of the actual game window. Times are milliseconds from the mouse request.

| Sample interval | Hotbar 42 | Refine 1 | Observation |
| --- | --- | --- | --- |
| 289.54–290.23 | ![empty](probe/pixels/e5e9199c5371.png) | ![mesh](probe/pixels/b75c9379dad0.png) | Previous display |
| 301.64–339.35 | ![empty](probe/pixels/e5e9199c5371.png) | ![empty](probe/pixels/e5e9199c5371.png) | Four samples of the gap |
| 350.67–351.86 | ![mesh](probe/pixels/a1f60a413493.png) | ![empty](probe/pixels/e5e9199c5371.png) | Correct destination |

All nine combined server checks from 149.67 through 506.69 ms already found the mesh in inventory and no matching mesh in the station. Each of the nine separate bank reads was also empty. This is evidence that a draw can use just the first change, even with the second update already decoded by the end of that draw. The observer cannot tell exactly when the client thread applied each one.

### Comparison with the original sighting

[Earlier unmodified Refine deposit](https://github.com/zekenaulty/Coppermine/tree/5a7578e060fd4376dcf3a978ae3272c0c75a7875/docs/evidence/workshop-continuity-484/timed#one-mesh-briefly-visible-twice) · [Raw `insert9`](https://github.com/zekenaulty/Coppermine/tree/5a7578e060fd4376dcf3a978ae3272c0c75a7875/docs/evidence/workshop-continuity-484/timed/controls/Refine-joint.json)

At the same GUI scale with the same product jar, four joint samples in the earlier trial showed a [highlighted hotbar mesh](control/pixels/011dc518aefb.png) and [installed mesh](control/pixels/b75c9379dad0.png) together from 88.22 to 125.24 ms. By 137.47 ms the [hotbar was empty](control/pixels/22fc485022ff.png). Its clicked-slot trace jumped 37 → 39. The source clears second on deposit, so that trace alone cannot rule out an intermediate draw. The original trial did not record packet order.

In this follow-up the unchanged control had 128 clean sampled transitions. The observer through the relay had 127 clean transitions and the gap above. The direct observer had 128 clean transitions. All 256 observed post-draw sequences agreed with the paired samples. Across 35,596 paired reads we saw no new double image. The direct supplement used the same observer and player but no relay. It helps separate the connection path from the menu behavior. These are small, ordered sets of trials on one pair and do not measure incidence in other environments.

## Measurements

One unchanged control and one observer run went through the same private FIFO loopback relay. Each used Refine 0, Smelt 100, Smelt 0 and Refine 100, then the reverse order. Delay is added **each way** in milliseconds. Each trial used a new idle station, eight deposits and eight withdrawals. Each row below has 16 transfers in each run. A separate observer run bypassed the relay for 32 transfers per row.

All numbers are medians in ms. **Trace** measures click handling to the first observed change at the clicked slot in the existing client trace. **Final** measures mouse request to the end of the first paired screen sample with settled occupancy. **First** measures outbound click callback to first matching decoded slot callback. **Gap** measures the interval between the two decoded slot callbacks. The different clocks and starting points preclude subtracting these columns to get a render time.

| View | Move | Each way | Control trace | Control final | Probe trace | Probe final | First | Gap |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Refine | in | 0 | 100.0 | 184.67 | 81.5 | 162.12 | 3.405 | 0.922 |
| Refine | out | 0 | 83.5 | 168.3 | 80.0 | 164.05 | 2.856 | 1.87 |
| Refine | in | 100 | 257.0 | 337.06 | 254.5 | 334.11 | 203.41 | 0.274 |
| Refine | out | 100 | 258.0 | 354.42 | 251.0 | 331.37 | 203.951 | 1.748 |
| Refine | in | direct | — | — | 71.0 | 146.74 | 2.223 | 0.444 |
| Refine | out | direct | — | — | 73.0 | 146.4 | 2.368 | 1.402 |
| Smelt | in | 0 | 83.0 | 161.83 | 81.5 | 158.08 | 4.973 | 0.186 |
| Smelt | out | 0 | 75.5 | 167.34 | 73.0 | 166.61 | 6.283 | 0.137 |
| Smelt | in | 100 | 256.0 | 335.98 | 254.5 | 331.12 | 205.498 | 0.179 |
| Smelt | out | 100 | 255.5 | 333.92 | 246.5 | 326.76 | 204.536 | 0.067 |
| Smelt | in | direct | — | — | 65.5 | 136.47 | 4.088 | 0.206 |
| Smelt | out | direct | — | — | 66.0 | 136.54 | 4.023 | 0.034 |

Adding 100 ms each way moved median first replies from 2.86–6.28 ms to 203.41–205.50 ms. The median gap within each pair stayed below 2 ms in every condition. The delay shifts when updates arrive without necessarily separating them. Across the measured click intervals the relay held chunks for median 0.150 / 0.137 ms toward server / client at zero added delay, and 100.100 / 100.103 ms with the added delay. The longest individual holds in the delayed condition were 106.495 / 138.672 ms.

## Server custody and limits

In all 24 trials the server returned the full lot to hotbar 8, left the cursor empty, retained the belt identity, 13 brass sheets and selected belt page through the Inventory round trip, and left no loose drop. All 384 settled checks and all close/reopen checks agreed. After a verified clean shutdown the four inspected banks were empty at every site and the last player inventory contained one mesh in slot 8.

We collected 3,224 sequential pairs of server reads (3,008 within one tick, 216 spanning ticks). Four pairs conflicted, all described below. In [control trial 0](control/0-Refine-0.json) `out3`, clearing the pointer completed at 546.27 ms, past the 510 ms start cutoff for the sampler. That event has no in-flight reads. Its trace, screen samples and settled counts remain included. All 2,230 successful combined checks on the observer passes placed the full lot on one side only.

Separate reads of machine then inventory can straddle a transfer even when both surrounding game-time reads match. For example, [control trial 4](control/4-Refine-100.json) `out0` and `out7` returned one in the station then one in inventory at ticks 6100 and 6664. The following reads each had one in inventory alone. In [probe trial 1](probe/1-Smelt-100.json) `in3`, tick 14562, the opposite order gave two zeros. Successful combined checks at 151.79 and 203.07 ms bracketed that 160.75 ms sample with 31 in the bag then 31 in the input. [Trial 6](probe/6-Smelt-100.json) `in6` also gave two zeros at tick 19759.

The observer trials add a server command that checks for an exact-size matching station stack and reads player inventory in the same execution. Each successful `if` or `unless` branch is one independent check. A negative predicate excludes the full matching stack. By itself it would miss a partial Smelt stack. The separate bank reads, settled inventory, client slots, cursor and close/reopen checks cover the full counts at their sample points. No claim is made about intermediate server states between samples.

## Why the order matters

The [menu builds the mesh slots before the player slots and the tray later](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryMenu.java#L45-L72). [Quick move](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryMenu.java#L350-L380) requires the server player and the active menu. [StationInventoryMenu](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/StationInventoryMenu.java#L16-L51) delegates the normal slot broadcast to vanilla. The [input trace](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/StationClickTrace.java#L56-L71) reports the first observed cursor or clicked-slot change.

In the local NeoForge 21.1.268 build, `MultiPlayerGameMode.handleInventoryMouseClick` compares client slots after local processing to build the proposal. `ServerGamePacketListenerImpl.handleContainerClick` suppresses remote changes while processing and then broadcasts. `AbstractContainerMenu.broadcastChanges` visits slots in order. `ServerPlayer` sends a state increment for each changed slot. `ClientPacketListener.handleContainerSetSlot` applies each via `AbstractContainerMenu.setItem`. The observed sequence matches this path. The probe sees logical packets at the client, without inspecting raw network content.

The next narrow check for any proposed fix would be both directions with the two opposite slot orders, a refused transfer and a stale menu. Keep server authority and require the same settled counts and no intermediate wrong frame. This trial covers isolated successful Shift moves. It does not assess crafting, rapid clicks, invalid placement, loss on a live network or the rest of #250. No product changes here.

## Repeat or audit

Run `python3 -B check.py` here with Python 3 and Pillow. This reads the committed evidence offline. It checks the full matrix, start and end inventory, every settled move, menu replacement, the observed packet counts and order, changed draws, crop keys and relay coverage. It prints conflicting sequential reads for inspection. The assertion about the specific empty draw is a check on this retained evidence. Another live run need not reproduce that timing.

* Each JSON holds 20 states and 16 events. `states` covers start, every move, closed, reopened and closed again. `events` includes request time in Python monotonic ns, response and pointer-clear times in relative ms, trace, sampled pairs and server reads. `in0` and `out0` are the first round trip.
* `frames` rows hold the start and end in relative ms and crop keys for hotbar then station. [JointWatch](passive.py) takes a single X image for both cells roughly every 12 ms, then crops two 42 × 42 regions. Keys are the first 12 hex characters of SHA-256 over native BGRX bytes. Empty backgrounds are plain `e5e9199c5371` and highlighted `22fc485022ff`. Several samples may show one frame. Sampling can miss a brief change.
* `samples` rows contain surrounding server ticks, station count, bag count and elapsed ms. `guarded` rows give full-lot predicate as a count, bag count and elapsed ms. `observer` rows start with JVM monotonic ns, event type, menu and state. `click` adds action, source, button, changed-slot count and cursor count. `slot` adds index, count and bundle flag. `frame` adds counts at 1, 36, 42, 75 and cursor, then the post-draw index. Only changes are logged. A post-draw record alone cannot prove what reached the window.
* [Relay records](relay-ms.json) contain variant, trial, phase, requested one-way delay, then lists of excess ms at send start toward server and client. [Extraction](timing.py) uses chunks from the request to the end of the final screen sample. Chunks include other traffic and do not map one-to-one onto slot packets.

* After `recovery_stop.stop_and_verify` and a clean server process exit, [stopped.py](stopped.py) reads the marked save using McBotty's world reader. [Saved counts](stopped.json) give the final player slots and four bank totals per station in Meshes, TrayIn, TrayOut, KilnBay order. The fixture resets inventory between trials, so only the final player inventory persists.

### Isolated live setup

[Claim](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8140949332) at [35b107b0](https://github.com/zekenaulty/Coppermine/commit/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0). Both sides used the staged [33b1115b](https://github.com/zekenaulty/Coppermine/commit/33b1115b1133ea83b548fbf44c7ee75191407894) jar, identical product sources, SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. No new server mod. One fresh disposable McBotty pair, private Xvfb, English, scale 3, 1280 × 800, 40 FPS cap, render and simulation distance 4, dedicated flat seed 484, view distance 5, simulation distance 4, sole player QA_Conductor in Survival. Server and client use `-Dcopperline.traceInventory=true`.

1. With McBotty's disposable QA workflow prepare **new** client and loopback server profiles `f250r` with a locally accepted EULA. Use isolated input, private ports and the same staged build. Start the server. Set `S` and `C` to absolute paths to those marked run folders, `RELAY` to a new temporary directory path and `TRACE` to the current client console log. Include `tools/mcbotty` and `tools/mcbotty/scenarios` on `PYTHONPATH`. Run [relay.py](relay.py) separately. Join the address written to `$RELAY/address` in the ordinary QA client. Use a fresh output root `DATA`. From this directory on the private display run `OUT="$DATA/control" VARIANT=control python3 -B replay.py`.
2. Disconnect, quit the client and confirm zero players. Keep the server and relay up. From the client checkout root run `python3 docs/evidence/refinery-order-250/build.py "$C/mods/refinerytrace.jar"` with JDK 21. Our [observer](RefineryTrace.java) jar SHA-256 was `e77b7b33a1826364b9bd2f63ff2d81cfc6c5a1290be4292fe83b5d05595d61ce`. Write the single word `refinery250` to `$C/.refinery-trace` for this marked disposable client only. Relaunch, rejoin through the relay, verify the observer ready line and use `OUT="$DATA/probe" VARIANT=probe python3 -B replay.py` from this directory with the new display and log. This pass also adds combined server reads. Logging and extra reads can affect timing.
3. Disconnect and verify zero players. Join the private server port directly with the same client. Use `OUT="$DATA/probe-direct" VARIANT=probe DIRECT=1 python3 -B replay.py`. This repeats the original direct connection separately. The unused relay remains set to zero. After the last checks, disconnect, verify zero players, quit the client, stop and verify the server as above, run `python3 -B stopped.py > "$DATA/stopped.json"` and create `$RELAY/stop`. Once the relay exits run `python3 -B timing.py "$DATA" "$RELAY/times.json"`.

[Replay](replay.py) uses a fresh redstone-locked Advanced Refinery per trial and a worn five-page belt with 13 brass sheets on its last page. The active tab for transfers is Inventory. Every move uses the bridge's Shift key and mouse. The initial control setup reached the aim guard before the client saw the block. After confirming untouched stock and no open screen, the setup waited for the crosshair and used that unopened fixture. No measured input was repeated or discarded.
