# One channel, two viewers

[Network Explorer #232](https://github.com/zekenaulty/Coppermine/issues/232) · [Player guide](../../factory/network-explorer.md) · [Scenario](../../../tools/mcbotty/scenarios/explorer_edit.py)

The saved runs below predate shared extraction scheduling. The current scenario checks that fixed-order extraction leaves the receiver cursor unchanged, including when no cursor is stored. Round robin stays off throughout this fixture.

## Reproduce the connection

Use a disposable, loopback-only dedicated server, flat Overworld, seed `232`, with English McBotty clients at 960 × 720 and GUI scales 2 and 3. Put both players in Survival near (40, −59, 43) before placement. Use the server console or RCON for the long command. Start with air above a solid platform at y = −60. Set the view and simulation distances to 2 on the server for the edge check.

```mcfunction
setblock 40 -59 40 coppermine:project_table[facing=south]
setblock 42 -59 39 minecraft:barrel
setblock 42 -59 41 minecraft:barrel
setblock 43 -59 40 create:fluid_tank
setblock 41 -59 40 coppermine:copperline_conduit{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}
setblock 42 -59 40 coppermine:copperline_conduit{Ports:{item:{north:{Extract:1b,ExtractChannel:4b,RoundRobin:0b},south:{Insert:1b,InsertChannel:2b}},fluid:{east:{Extract:1b,ExtractChannel:13b}}},BlockFaces:[{Arm:"south",Domain:"item",Target:"up",Rule:3,Insert:1b,InsertChannel:3b,Extract:1b,ExtractChannel:11b,Priority:7,Speed:3b,InsertFilter:{Items:[{id:"minecraft:copper_ingot",count:1,Slot:0b}]}}]}
item replace block 42 -59 39 container.0 with minecraft:copper_ingot 12
item replace block 42 -59 39 container.1 with minecraft:iron_ingot 5
```

The north barrel offers yellow. The south barrel's north face touches the conduit, but its **Items · Rule 4** targets the top face. The copper-only insertion starts on light blue. The reverse direction uses blue. The first rule, station connection and fluid tank use other colors.

On both clients open the table with an empty hand, select **Item sides**, the east exit and **Explore**. Use the block arrows to select the barrel at (42, −59, 41). Select **N** and cycle to **Items · Rule 4**. Leave other RCON readers idle during the scenario.

```sh
python3 tools/mcbotty/scenarios/explorer_edit.py \
  --server-dir "$SERVER" --writer "$SCALE2" --peer "$SCALE3" --evidence "$OUTPUT"
```

## Recorded run · December 26, 2026

The [first build](https://github.com/zekenaulty/Coppermine/commit/3a3ee473c06ab5607f949c3d1d26d7def654e866) used jar SHA-256 `04c0f900655d431e6beaf17e1f550c923eb15b92b6ef62b1677882c2e951e57d`. This run reversed the writer and peer arguments above.

| Client | Proposed | After Apply |
| --- | --- | --- |
| GUI 3 · 320 × 240 | [Light blue to yellow](scale3-yellow.png) | [Channel saved, yellow](scale3-saved.png) |
| GUI 2 · 480 × 360 | [Light blue to magenta](scale2-magenta.png) | [View changed, yellow](scale2-changed.png) |

[Server samples](first-samples.json) show 12 copper and 5 iron in the source at ticks 11335 and 11604, even after Cancel and two new proposals. By tick 11737 the south barrel held all 12 copper and the north barrel retained all 5 iron. The secondary insertion changed from 3 to 4. Its extraction stayed at 11, target up, priority 7, speed index 3 and copper filter intact. The station exit, south primary and fluid rule matched. The north source’s cursor advanced from 2 to 3 for one transfer. This is a delivery check. The observation interval includes UI automation and gives no transfer-rate estimate.

After the save, switching the scale 3 player to Adventure [discarded a live From proposal](revoked-mid.png). [Inspection stayed available](revoked.png) without Edit, and Survival restored the button. The still-authorized second viewer could edit. A separate change to the empty Create tank’s **From** channel saved red instead of green. The tank was empty, so fluid throughput was untested.

### Loaded boundary and return

Place a second table at (273, −59, 40), conduits from x = 274 to 303 and a barrel at x = 304. Enable insertion on the first segment’s west arm and the last segment’s east arm. Use the previous-block arrow three times from the station exit to reach the barrel at block 31/32. The last conduit is block 32.

At player x = 267.5, `execute if loaded 304 -59 40` failed but `execute if block 304 -59 40 minecraft:barrel` passed. The first command checks entity ticking. The tracked, readable barrel remained editable here. The player saved pink on its existing insertion rule.

At tick 18180 the player [proposed a different color](leaving-edge.png) and left for x = 40.5 without applying. The menu closed. At ticks 18247 and 18325 `execute if block` returned “That position is not loaded” at both x = 303 and x = 304. Returning at tick 18473 [showed the original pink setting](edge-reloaded.png). The live check covers session loss and unload together. The separate GameTests cover lost tracking during Apply and a cold scan.

### Dedicated restart and repeat

The initial build sometimes dropped a draft on a slow refresh and the next-channel tooltip obscured Apply. The [revised build](https://github.com/zekenaulty/Coppermine/commit/cd59cfa5afe6494d58bfe9b1f89f0e6082a8d214) uses a nonblocking chunk check, retries a missed read once before expiry and keeps tooltips on the map. Its jar SHA-256 was `5423296e6b6c6b2001303561ecbe9b82d806f7a573e8e0e2914e0aa1fb2eea4b`.

After `save-all flush` and a normal server stop, the same world reopened on the revised build. The clients had timed out during the flush. Both rejoined after restart. The [five saved values](reload-samples.json) at ticks 19327 and 26919 matched exactly, including the secondary item rule and fluid extraction. Hovering over **+** now leaves both actions readable at [scale 2](scale2-hover.png) and [scale 3](scale3-hover.png). Expired proposals still need a new Edit.

We reset the insert color to light blue and returned the 12 copper to the source. With the roles reversed, [scale 2 saved yellow](scale2-saved.png) and [scale 3 discarded magenta](scale3-changed.png). [Server samples](repeat-samples.json) show unchanged settings through tick 29029, then the same single channel change, one source cursor advance and 12 copper delivered by tick 29243. All 5 iron stayed in the source. The fluid channel stayed red. The two clients used the same branch and full menu session during this check.

Repeating the boundary check on this revision gave “That position is not loaded” for both positions at ticks 30236 and 30325 after staging gray at tick 30170. The returning player found pink at tick 30426. The server was under heavy load during long teleports. These checks establish configuration and inventory outcomes only.

## Competing edits in the headless tests

[The first #661 run](https://github.com/zekenaulty/Coppermine/pull/661#issuecomment-8103213150) reported “second writer won” whenever the second verdict differed from `STALE`. Both writers requested 11 and the log omitted the verdict. [The same head passed on rerun](https://github.com/zekenaulty/Coppermine/pull/661#issuecomment-8103475392). The original verdict is unknown.

[Controlled reproduction](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8103534187) used fresh GameTest worlds on `2901296a`, with the same Java sources as #661 before test instrumentation. To force the overlap, select `-PgameTests=explorerRejectsMalformedClosed,explorerWireAndFluid,twoViewersChangeOneChannel`. In a scratch copy, hold the revocation callback and wire test until all three rooms are ready. Run them in that order immediately before the two-viewer actions in one server tick. Keep both drafts on the same insertion rule, change the second proposal to 6 and log each result before asserting.

| Test schedule | Revocation | Fluid edit and reload | First edit, replay, competing edit | Final insertion |
| --- | --- | --- | --- | --- |
| Original timing, both propose 11 | Tick 41 | Tick 43 | Tick 43 · APPLIED, STALE, STALE | 11 |
| Forced overlap, proposals 11 and 6 | Tick 44 | Tick 44 | Tick 44 · APPLIED, STALE, BUSY | 11 |
| All three ready on tick 33 with test isolation, proposals 11 and 6 | Tick 33 | Tick 34 | Tick 35 · APPLIED, STALE, STALE | 11 |

[Four scans fit in a server tick](../../../coppermine/src/main/java/dev/zythis/coppermine/StationExplorer.java#L34-L40). The [replay exits before the scan limit](../../../coppermine/src/main/java/dev/zythis/coppermine/StationExplorerEdit.java#L151-L170). In the forced failure the second viewer needed the fifth scan. Live and serialized insertion stayed at 11. The saved rule retained extraction 3, priority 7, speed 3 and its filter limit of 12 marked wheat.

[The fixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/StationExplorerEditGameTests.java) now waits for a separate tick before each independent group of edits. Both proposals and all three submissions stay together. The fixture issues the intentional replay once. Either `BUSY` or `DENIED` fails the competing edit check. Search for `Explorer competing editors` in the GameTest log. Require APPLIED, STALE, STALE, channel 11 in the saved rule and the second viewer’s refreshed scene, and unchanged surrounding settings. With the temporary timing controls removed, `-PgameTests=explorer_edits,explorer_claim` passed all six required cases in another fresh world. These checks use direct server calls and in-memory serialization.
