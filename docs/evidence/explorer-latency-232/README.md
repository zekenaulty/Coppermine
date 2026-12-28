# Network Explorer input and page changes

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8141921630) · [#232](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8142253175) · [#414](https://github.com/zekenaulty/Coppermine/issues/414) · [Build](https://github.com/zekenaulty/Coppermine/commit/a5bf38ee2aad2653969b5c1042862cad3b18f7a4)

**Selecting the next block stayed local at both sizes.** Adding 200 ms of round-trip delay moved the time to a populated page. Follow varied most. All 156 measured clicks reached their expected visible state. The previous [F3 run](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8081456710) and [machine 33 run](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8110486072) covered controls and delivery. Here the endpoint is the window showing a specific selection, camera or station control. This run makes no judgment about how easy it is to stay oriented.

## Observed response in milliseconds

Each cell gives the medians of the lower and upper timing bounds across six clicks, three per GUI scale. A dash means the compact network needed no second page. See [all clicks](timing.csv) for the repetitions and individual bounds.

| Visible result | 13 blocks | 13, +200 ms | 33 blocks | 33, +200 ms |
| --- | ---: | ---: | ---: | ---: |
| Explore, first conduit | 108–167 | 271–327 | 97–146 | 268–322 |
| Next conduit | 49–119 | 45–104 | 42–102 | 47–108 |
| Quarter turn | 47–110 | 59–134 | 40–92 | 43–100 |
| Fit, initial compass | 61–137 | 50–113 | 42–104 | 41–100 |
| Follow, local page | — | — | 114–169 | 447–507 |
| Last block, south barrel | — | — | 48–107 | 48–116 |
| Start, original page | — | — | 104–165 | 266–334 |
| Back, station side | 49–109 | 42–115 | 42–112 | 45–112 |

[Selection](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/client/StationExplorerScreen.java#L422-L428), [camera controls](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/client/StationExplorerScreen.java#L382-L394) and [Back](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/client/StationExplorerScreen.java#L80-L84) can update locally while background reads continue. [Page travel](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/client/StationExplorerScreen.java#L179-L192) clears the prior scene and waits for a snapshot. [Client timing](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/client/StationExplorerScreen.java#L271-L278) allows a 10-tick minimum between reads, normally refreshes every 20 ticks, and can retry a pending read. The [server](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/StationExplorer.java#L89-L101) also gates scans for 10 ticks. Under added delay, three Follow responses fell within 263–362 ms and three within 595–754 ms. The median sits between the two groups. No packet trace isolated which reads waited on those gates.

## Repeat on a disposable save

Use the pinned build above with McBotty, play JAR SHA-256 `87d055244776a84ecd9ba2bd8e3623d0e139590e258070ade67457b9d1bb31a4`. Use a fresh dedicated flat Overworld, seed 232, Peaceful, normal industry, spawn radius zero, view and simulation distances 2. Use one non-operator Survival client in English, 960 × 720. Run GUI 2 then rejoin at GUI 3. Here the client used software rendering with a 40 FPS cap on a private X display. Use the [loopback relay](../../../tools/mcbotty/scenarios/click_latency.py) to add either 0 or 100 ms each way to game traffic. Keep bridge input and pixel observation local.

1. Build the [machine 33 U](../machine-33-232/README.md) through the last setblock. Keep both barrels empty. For the compact copy, shift all z coordinates by +12 and shorten the east end from x=53 to x=43 on both legs. Preserve both end rules. Count the south-facing Project Table, 30 or 10 conduits, and two barrels. See [block records](blocks.json).
2. Face north with empty hand, pitch 22°, from (40.5, −59, 43.5) or (40.5, −59, 55.5). Open **More… → Item sides → Right E**. After one excluded calibration visit to the larger network, do three paired visits per size and scale. Alternate delay order across pairs. Run large first at GUI 2 and compact first at GUI 3.
3. [Explore](g2-large-0-200-open.png) shows x=41. The 20-wide [block arrow](g2-large-0-200-next.png) selects x=42. The 18-wide [camera arrow](g2-large-0-200-turn.png) turns right. [Fit](g2-large-0-200-fit.png) restores the north compass while keeping the new selection. Compare [compact opening](g2-compact-0-200-open.png) and [compact selection](g3-compact-0-200-next.png).
4. On the larger network, [Follow](g2-large-0-200-follow.png) crosses the 32-block cap to the conduit at (40, −59, 36). The left block arrow wraps to [the south barrel](g3-large-0-200-last.png) at (40, −59, 37), Rule 1/3. [Start](g2-large-0-200-start.png) restores the first card. On both networks [Back](g3-large-0-200-back.png) restores Item sides with Right E selected and Explore present. [Frame metadata](frames.json) describes the examples captured after settling.

## Measurement bounds

For each click, bracket the one handled McBotty mouse POST with a monotonic clock. In parallel sample the visible window with XGetImage, starting before dispatch. Hash the raw 32-bit pixel patch with BLAKE2s, 10 bytes. In GUI units, use (width − 138, 45, 76, 10) for the coordinate line, (11, 29, 35, 36) for the compass and the inside of the Right E button inset one unit for Back. Take the first read matching the settled patch and require that match to persist through observation, then check again after moving the pointer away. A given scale, branch and action produced the same target hash in all six visits.

Measure relative to POST start in microseconds. The lower bound is the start of the preceding read minus POST duration, floored at zero. The upper bound is the end of the first matching read. The exact moment the game handles input lies within the POST. The bounds include sampling and dispatch uncertainty. They are descriptive and carry no statistical confidence level. Optional transition columns record the first intermediate patch differing from the first sample begun after dispatch. An intermediate change alone does not count as a populated card.

Across 21,768 samples the median span from one read start to the next read end was 8.04 ms, maximum 47.81 ms. [Redraw intervals](display.csv) use full-window XDamage events within each observation, skipping initial notifications. Median intervals across the eight scale, size and delay groups ranged from 49 to 56 ms over 3,118 intervals. This measures local window updates. It cannot establish simulation tick time, physical display latency or performance on a player's GPU.

## Unloaded boundary and persistence

On a third straight east branch at y=−59, z=102, place a south-facing table at x=103, the same first conduit at 104, plain conduits through 159 and an empty barrel at 160. Confirm the barrel while building near x=130.5. Open Item sides from (103.5, −59, 105.5), move to (95.86, −59, 103.60) within reach and wait for the conduit at 159 to be loaded and the barrel at 160 to be unloaded. Use zero added delay. Explore, Follow, wrap to the last card and select east. Then Start and Back.

[GUI 2](edge2-east.png) and [GUI 3](edge3-east.png) both stopped at **x=143**, block 10/10, with **Access or view limited** and **Beyond view**. No card or contents for the receiver appeared. The east face offered neither Edit nor Supply. Even the loaded conduit at 159 was omitted. The [access check](https://github.com/zekenaulty/Coppermine/blob/a5bf38ee2aad2653969b5c1042862cad3b18f7a4/coppermine/src/main/java/dev/zythis/coppermine/StationExplorer.java#L238-L242) checks tracking before load state and permissions. The last visible node cannot tell a player where the unloaded chunk begins.

[60 probes](loads.csv) include two per timed visit and six per boundary walk. At each probe, `execute if block` reported x=160 unloaded and `forceload query` found no forced chunks. All 12 boundary probes also verified x=159. These are samples, with no continuous ticket trace. [Seven comparisons](comparison.json) matched the same 104 saved block states and block entities, including the stopped world. Read with [world_files.area](../../../tools/mcbotty/world_files.py) after save-all flush and again after shutdown, omitting redundant x, y, z and keepPacked. Per-branch digests use SHA-256 over UTF-8 Python `json.dumps(records, sort_keys=True)`. No settings, stock or delivery actions were part of these clicks.
