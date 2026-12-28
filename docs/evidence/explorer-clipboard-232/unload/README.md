# Losing the buyer during a clipboard preview · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

A writer at a Project Table staged **Priority 7 → 31** for a distant barrel. The writer's client dropped that chunk three times with the clipboard open. Both submissions during the drop showed the stale warning and left the rule unchanged. The third submission succeeded after the buyer returned. Only a separate departure produced a **server unload event**. The players then delivered exactly 12 copper through the selected rule.

## What changed while the comparison was open

The station at (103, −59, 102) connects east through 56 conduits. The [buyer](buyer.png) at x=160 lies just beyond the final conduit at x=159, across a chunk boundary. Follow once. Select the buyer’s west face and Rule 2/3, the terminal’s east arm, top target, **Items rule 4**. The source barrel sits north of that conduit. Its channel 4 cannot feed this rule on channel 3.

The writer checked [Priority alone](absent-preview.png). The two clocks in [the repeat ledger](trial.json) run independently. The client columns use native chunk callbacks and McBotty’s click and receipt observations. Each server interval brackets a single submission. All four finished within the 1,200-tick lease.

| Case | Client drop → load | Client click → receipt | Server Apply interval | Result |
| --- | --- | --- | --- | --- |
| Peer keeps buyer ticking | 3887 → 3935 | 3891 → 3909 | 3890–3911 | [Refused](untracked-receipt.png). Priority 7. |
| Both step west | 4007 → 4066 | 4019 → 4036 | 4018–4035 | [Refused](absent-receipt.png). Priority 7. |
| Both leave the station | No paired client callback | No click | No submission | Server unload 4169, load 4218. Priority 7. |
| Step west, restore access **before** Apply | 4478 → 4482 | 4491 → 4510 | 4492–4509 | [Saved Priority](returned-receipt.png). Routing stayed round robin. |
| Fresh comparison | Stayed loaded | 4602 → 4619 | 4601–4618 | [Saved Routing](fresh-receipt.png). Priority stayed 31. |

- With only the writer moving west to x=103.5, the server still had the buyer. Tracking ended at 3887. With the writer at x=95.86 and peer at x=93.5, full access ended at 4012. The server reported “That position is not loaded” for the buyer while the terminal remained readable. No sampled return until deliberate reentry at 4062. Neither submission produced a server load event. Sampling at tick boundaries cannot rule out a change confined to one tick.
- The [tracking and access checks](../../../../coppermine/src/main/java/dev/zythis/coppermine/StationExplorer.java#L233-L243) reject untracked positions first. The second case does not isolate the later loaded check. Loss of full access alone cannot establish server eviction. For that control both players moved beyond x=480. By 4204 the menu was closed and the event had fired. Their order is unknown. No request was forged from the closed menu.
- When the players returned before submitting, the buyer was absent from the full lookup at 4481 and tracked and available by 4483. The [server rechecks the current view](../../../../coppermine/src/main/java/dev/zythis/coppermine/StationExplorerEdit.java#L222-L247). An unchanged target can still pass after brief tracking loss. Each matching Apply [spends its proposal](../../../../coppermine/src/main/java/dev/zythis/coppermine/StationExplorerClipboard.java#L189-L231), including on refusal.

## Read delivery at the buyer

The fixture put one cobblestone in each of 27 slots. The writer used **Edit**, **+**, **Apply** to change the rule’s insertion channel from 3 to 4. The two 100-tick readings each covered five pulls from one listed source. During the second reading the peer shift-clicked slot zero once.

| Reading | Offered | Tried here | Refusals | Filter or stock | Delivered here | Elsewhere |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| [Full barrel](blocked-counts.png) | 85 | 60 | 5 | 5 | 0 | 0 |
| [One slot freed, repeat](received-counts.png) | 49 | 24 | 1 | 5 | 12 | 0 |
| [One slot freed, pilot](pilot-counts.png) | 37 | 12 | 0 | 5 | 12 | 0 |

The same five iron were offered every pull. The copper could be offered repeatedly until accepted. In the repeat the first pull failed, then all 12 moved together. The [summary](received.png) still calls out the filter. Use the delivered count and [actual barrel](arrived.png) to check settlement. These are partial, listed-source readings.

The repeat opened Supply no earlier than server tick 5052. It was visible by 5083. The peer click completed by 5093 and an authoritative slot check found 12 copper by 5095. Both [stopped saves](stopped.json) agree with the live readings. The buyer held 12 copper and 26 cobblestone. The source retained five iron. The peer took one cobblestone. Neither player, the table nor nearby loose items held any of the ingots at settlement. Filter samples are ghosts. The terminal retained priority 31, nearest-first routing, the copper insertion filter, speed and extraction channel 11. The saves followed clean disconnects and shutdown. Different chunk save times preclude an interrupted-save claim.

## Reproduce

1. Build [93dbd3df](https://github.com/zekenaulty/Coppermine/commit/93dbd3df52da904ec117941215fc1353ebfea7da) with [McBotty](../../../../tools/mcbotty/README.md). Use a fresh marked loopback server named `unload232`, seed 232, `minecraft:flat`, view and simulation distances 2, no operators. Set Peaceful, Normal industry, noon, daylight cycle off and spawn chunk radius 0. Install the separate [observer](../../../../tools/mcbotty/fixtures/cliptrace/) in the server and writer before launch.
2. Join two marked English Survival clients at 960×720, render distance 4. Use `ul232a` / Delta232 / GUI 2 and `ul232b` / Echo232 / GUI 3. Leave slot 8 and offhand empty, with no loose ingots or cobblestone in the bags. Close the screens and stop other RCON readers. The replay builds into air and supplies a prepared Omni-Tool clip by command. Local Copy is outside this trial.
3. Run [the replay](../../../../tools/mcbotty/scenarios/explorer_unload.py) from the checkout root. Inspect the two receipts, two saved comparisons and both Supply readings. Stop on an ambiguous click. Never repeat a submission or withdrawal.

```sh
python3 -B tools/mcbotty/scenarios/explorer_unload.py \
  --server-dir runs/qa-server-unload232 --writer runs/qa-client-ul232a \
  --peer runs/qa-client-ul232b --evidence NEW_DIR
```

`trial.json` preserves each case, the server trace slice, the writer callback stream, complete block readings and the delivery interval. The `clientStart`, `clientDrop`, `clientApply` and `clientHold` counts are rows observed so far. [Regression checks](../../../../tools/mcbotty/explorer_unload_test.py) use the same data with whitespace compacted.

For an independent cold check, disconnect both players. On the empty server, [stop and verify](../../../../tools/mcbotty/recovery_stop.py#L29) the shutdown saves and release of the world lock. Check that the launcher exited successfully. Then use [world_files.py](../../../../tools/mcbotty/world_files.py) to read the barrels, table and terminal in the Overworld region and the two player inventories.

The [pilot](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8137259554) ran in stages with a server observer only. Capturing the world required a frame without a GUI pointer. The single-source selector was visible but disabled. The second world (`ul232b`) ran continuously with both observers. The clients used 3,584 MiB heaps after 2,500 MiB failed during startup, software rendering and a 15 FPS cap. The server used 2,500 MiB. Client frame times do not measure simulation throughput. No purchases, external claim overrides or production deployment.

| Artifact | SHA-256 |
| --- | --- |
| Play jar, both worlds | `a938f95bf1b1cb15705dcb81bbbf47f059161c79df0919eb4e7a5a227bd976cd` |
| McBotty bridge 1.1.8+drag1 | `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a` |
| Observer, repeat | `87ca01bf883866479cad0d30d0a9981ebd4da5dee9d7c57ebcb5a23b7f8fbeff` |
