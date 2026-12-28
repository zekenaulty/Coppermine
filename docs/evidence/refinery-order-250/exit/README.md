# [#250](https://github.com/zekenaulty/Coppermine/issues/250) · Closing a refinery before its Shift reply

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8141616711) · [Claim](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8142265589) · [Matched steady-menu controls](../README.md) · [Trial records](records/) · [Offline checker](verify_exit.py)

**36/36 balanced. The second station never displayed the first station’s stock in the recorded menu draws.** All 12 successful delayed transfers closed A and requested the next station before either old slot update reached the observer. The second update always arrived before the next menu opened. The experiment covers a late reply to a closed menu. It does not establish behavior for a packet arriving after the next menu opens.

Two closing callbacks caught a partial change on a zero-delay connection. Neither partial state appeared in a recorded draw callback. The [earlier double mesh](https://github.com/zekenaulty/Coppermine/tree/5a7578e060fd4376dcf3a978ae3272c0c75a7875/docs/evidence/workshop-continuity-484/timed#one-mesh-briefly-visible-twice) remains consistent with that mechanism, with no direct packet trace for the original event.

## What the player did

Two adjacent idle, redstone-locked Advanced Refineries. Start at **A**. Shift-click once, press Escape immediately, then sneak-use A or the adjacent **B**. Inspect the requested view, close it, and use the normal Workbench route back to A for a third check. The client was pre-aimed at the next block via an isolated look action while the first menu was open. This compresses the timing and removes a turn between Escape and use. Click, close, use and navigation all go through the client's normal handlers. The connection is FIFO. No click is replayed or forged.

| View | Deposit | Withdrawal | Refusal | Other stock in A |
| --- | --- | --- | --- | --- |
| Refine | Copper mesh from 36 to mesh 1 | Mesh 1 to 42 | Four sticks stay in 36 | 31 raw iron in input 75 |
| Smelt | 31 raw iron from 36 to input 75 | Input 75 to 42 | Four sticks stay in 36 | Copper mesh at 1 |

On refusal the selected destination starts empty. B always contains **one iron mesh at 3 and seven raw gold at 75**. Neither item belongs in A. The selected hand and offhand stay empty. Menu indices 36 and 42 correspond to inventory indices 2 and 8. Before each new fixture the player Shift-clicks any retrieved or refused stack into a dedicated empty chest. There is no inventory clear between trials.

## When the replies arrived

The first 24 trials cover both views × three moves × both next targets × two relay settings. Trials 24–35 repeat B with paired screen samples. Each row below gives medians in ms from the outbound click callback for successful transfers. Close and use are outbound callbacks. The next open is the decoded refinery open payload. Draw is the first observed post-draw for its new menu ID.

| Run | Added each way | Transfers | Close | Use | Old first | Old second | Next open | Next draw |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Main | 0 | 8 | 52.85 | 134.47 | 4.39 | 4.43 | 136.71 | 191.76 |
| Main | 100 | 8 | 48.17 | 125.39 | 204.87 | 205.01 | 330.35 | 381.98 |
| With samples | 0 | 4 | 49.75 | 136.46 | 2.82 | 3.06 | 140.87 | 188.53 |
| With samples | 100 | 4 | 41.39 | 105.12 | 205.35 | 205.53 | 311.40 | 352.85 |

All clicks proposed zero changes and an empty cursor. All 24 successes gave two updates in increasing slot order, mesh before hotbar and hotbar before Smelt tray. All 12 refusals left four sticks in 36, with no old-menu slot update or replacement snapshot. With zero added delay both changes decoded before closing. At 100 ms added each way, the next use went out 50.75–109.97 ms before the first change. The old second update arrived 92.19–152.90 ms before the next open.

An unanswered refusal is not counted as an in-flight reply. For each accepted click we use a strict test. The outgoing close, the closing-screen callback and the next use must all precede the first decoded update for the old menu. A new menu request and a new menu appearing on screen are separate events. The relay holds both directions equally, without reordering bytes.

[Trial 02](records/trial-02.json) shows the sequence on a withdrawal. Menu 12 closes at 57.53 ms. Use on B leaves at 128.34 ms. At 209.76 and 216.21 ms two updates for 12 clear mesh 1 and fill hotbar 42. Menu 13 opens at 335.83 ms. Its first draw at 375.04 ms shows B’s iron mesh in 3 and the player's copper mesh in 42. Its hidden tray holds seven raw gold. Reopening A shows no installed mesh and all 31 raw iron in the hidden tray.

## Draws and custody

All 108 refinery opens had the expected first full snapshot and first observed draw. The cursor remained empty at the monitored points. Each window had one distinct draw state. At close the old screen still had its initial state in 34 cases. Two callbacks had advanced only once, despite both slot messages already being decoded.

* In [trial 12](records/trial-12.json) the closing screen’s menu held one copper mesh in **both** 1 and 36. The second station opened with just its own iron mesh and raw gold. Returning to A found one installed copper mesh, none in hand. This trial used draw callbacks only.
* In [trial 32](records/trial-32.json) the closing screen’s menu held the copper mesh in **neither** 1 nor 42. The [last sampled source](records/pixels/a32de5f5d12e.png) was occupied. The first sampled replacement showed [B’s iron mesh](records/pixels/83219a0263c1.png) and the [returned copper mesh](records/pixels/a1f60a413493.png). The closing callback observed a state between the two sets of screen samples.

The 12 extra trials used a single X image per sample. The 2,371 reads yielded 2,145 retained menu samples, 434 before the gap and 1,711 after. Ten samples had a tooltip obscuring a monitored empty cell. The remaining readable cells matched. No stale A stock was visible in the sampled B cells. B opens on Refine and the Smelt trials then select Smelt, revealing [seven raw gold](records/pixels/d3206adace64.png). Brief changes may fall between reads.

Each `pixels` row contains start and end ms from the mouse request, then the crop keys for 1, 3, 36, 42 and 75. The sampler keeps only reads with the blank inventory background at unused slot 35. The checker separates the two intervals at the unique gap over 70 ms. It examines active cells by tab, using the same key convention as [the parent](../README.md). Five crops at inactive positions lost the fourth X byte during RGB export. They use separate RGB digests and carry no item attribution. The Python sample clock and Java callbacks have different origins.

Every live count checkpoint checked the player, both stations, the live and recovery cursors and nearby drops. After verified shutdown, **all 72 stations and 36 receipt chests** matched site by site. The A stations held 24 copper meshes and 744 raw iron. The B stations held 36 iron meshes and 252 raw gold. The chests held six copper meshes, 186 raw iron and 48 sticks. The player retained no stack or recovery cursor.

## Audit and reproduction

Run `python3 -B verify_exit.py` here with Python 3 and Pillow. The checker reconstructs expected stock from [cases.py](cases.py), checks the old, next and reopened menu IDs, matches their initial snapshots, changed draws, closing callbacks and clicks to the trial, then compares the final state at each site with [the stopped save](records/stopped.json). The private server, client, relay and display exited before the saved files were inspected.

* Each record has `states` at start, next menu and final A. The `client` field gives active nonempty slots. Other fields give observed station and player contents, cursor, drops and surrounding ticks. `after` is the first server check after exit and use, `closed` follows the last close, and `end` follows any chest deposit. These commands sample settled stock. Packet times establish the order around Escape.
* Each sorted `observer` row begins with Java monotonic nanoseconds, event, menu ID and state. A value of −1 denotes an unused field. `use` includes block coordinates and hand. `open` includes the menu type. `click` includes type, source, button, proposed slot-change count and cursor. `close` is outbound. `slot` lists index and stack. `full`, `frame` and `away` list items and counts at 1, 3, 36, 42, 75 and cursor in that order. Incoming packet rows end with the bundle flag. Screen rows end with the running draw index. Unchanged draws are suppressed. `away` samples the closing screen's menu and is **not a draw**.
* [ExitTrace.java](ExitTrace.java) observes decoded objects on the loopback QA client, keeps tracking a refinery ID after close until reuse and forwards the original objects. It records a screen's state after drawing. It never consumes the open payload's buffer. Post-draw counts can differ from what reaches the display. Code, command reads and passive sampling can affect timings.
* Use the [parent setup](../README.md#isolated-live-setup) including the same product digest `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` in a new **f250s** pair. The approved fixture uses a fresh seeded flat world, Survival, one player, 1280 × 800, GUI scale 3 and 40 FPS cap. Use separate clean McBotty roots for client and server. Set `C`, `S`, `TRACE` and `RELAY` as in the parent with a fresh `OUT` folder. Include this directory and its parent on `PYTHONPATH` along with McBotty and its scenarios.
* Prepare the diagnostic client with the pinned build and the same QA flags. Run Gradle tasks `createMinecraftArtifacts prepareClientRun` before building the observer from the client root with `python3 /path/to/exit/build.py "$C/mods/refinerytrace.jar"`. The recorded observer SHA-256 was `7a77ea46846a91549278133b0b0f59dec2b824eef5f031ab9d2842df9fe84529`. Use the same `.refinery-trace` opt-in word as in the parent. Start the [private relay](../relay.py), join its address, and confirm the observer ready line. Remove the starter gear and book once in the new marked test world. Run [run_exit.py](run_exit.py) on the private display. Only fresh sites, empty inventory and the matching disposable pair are accepted.
* The first fixture was opened in stages to confirm aim and both stock identities before the first Shift. The remaining cases use the same open sequence. After disconnect, zero players, `recovery_stop.stop_and_verify` and a clean server launcher exit, run `python3 -B stopped_exit.py > "$OUT/stopped.json"` and stop the relay via `$RELAY/stop`.
