# What reached machine 33?

[Using Supply](../../factory/network-explorer.md#check-an-item-supply) · [First 32 blocks and Follow](README.md) · [Server readings and capture intervals](supply/observations.json)

The first case needs a setting change. The second reaches the configured extraction limit. Both use the same item input on the south barrel beyond the first view. Check the **From** and **To** colors, then account for items left at the source, delivered to this input and delivered elsewhere.

## Replay the two cases

Use two disposable McBotty clients on a fresh, flat, loopback server with seed 232. Choose Peaceful and Industry normal. Join with two distinct non-operator names in Survival. Use English, 960 × 720, scales 2 and 3 respectively. Close the screens. Leave hotbar slot 8 and the offhand empty and keep both players free of copper and iron ingots. The [scenario](../../../tools/mcbotty/scenarios/explorer_supply.py) moves both players, builds the [U](README.md#reproduce) on a clear site, briefly switches the peer to Adventure, checks the inventories and leaves the fixture in place. Substitute your own disposable directory names and use a new evidence directory.

```sh
python3 tools/mcbotty/scenarios/explorer_supply.py \
  --server-dir runs/qa-server-m33 \
  --writer runs/qa-client-m33a --peer runs/qa-client-m33b \
  --evidence .local/m33/supply1
```

Check both rendered panels manually. The script verifies inventories, settings, the source cursor and timing. It cannot read the pixels. **Done** must show 100 ticks on both clients. The windows can overlap. Never add readings from the two clients. A result that ran out of stock or room before the windows finished is inconclusive.

## Paired check after the scheduler repair

[Scheduler on main](https://github.com/zekenaulty/Coppermine/commit/6cf8ca51dfc1997b884862c5669496659f9ceffc) · [Two-client replay](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8113147952) · [Samples and frame intervals](integrated/samples.json)

The same setup with `--check-shared` used the combined local revision `4ad2965e07a0480766cd3c499259e77d3553b36c`, play JAR SHA-256 `c97b6451b490e6b1b7489008f8e3c28de909763fdc1a84201f6b53afd406624c`. It includes the navigation fix. The later changes to closing an observation and replacing an earlier machine are separate checks.

1. The [mismatch](integrated/mismatch-2.png) produced five no-route checks. Both players saw zero deliveries. Five offers of the same 12 copper accounted for 60 offered. The staged change left everything in place at tick 13929. The read-only peer saw yellow after one Apply. By 14197 the receiver had the 12 copper.
2. After adding 26 stacks, two pulls had already completed at the first sample. From ticks 14231 to 14472 north went from 1,536 to 768 copper and south from 140 to 908. All 12 scheduled pulls moved 64 each. Both [pressure readings](integrated/limit-3.png) started between 14234 and 14325. They overlap and each reported five full pulls, 320/320 here and zero elsewhere.
3. At 16373 south held all 1,676 copper and north retained the five iron. We appended one duplicate pull. The [first rule](integrated/primary-2.png) reported filtering. The [duplicate](integrated/deferred-3.png) had five turns deferred, no allowance and no offers. Both viewers saw the same distinction. The two samples at 16394 and 17092 matched. The fixed-order port settings, including cursor state, stayed unchanged from the first sample. No test ingots appeared in player inventories, the station or nearby drops.

One client reconnected after a login timeout. Both first readings expired while rendering. We confirmed the untouched baseline and reopened Supply. After capturing the pressure summaries the detailed Counts view expired. We rechecked the earlier samples and resumed at drain. We did not repeat Apply, restocking or the duplicate setup. These readings use server game ticks. The server warned about lag during startup and the replay.

## Replacing a source outside the visible page

[Second ledger and capture intervals](integrated/readings.json) · [Review and regression](https://github.com/zekenaulty/Coppermine/pull/680#issuecomment-8113324262)

A second fresh world used the same scheduler with the observation fixes, local revision `1a9dfb15f74abfea245db9be79aaa8d7d5fd39bc`, play JAR SHA-256 `b637eebe9e49d89b829bc544bdda7f20f88d418d0fa003e497ffa4b480e6088e`. The second client reconnected during login. Both viewers remained on the first page after the first **Follow** click during slow rendering. We checked the unchanged setup and repeated just the navigation before continuing the script. We used one Apply, one restock and one duplicate.

This time the first sample after restocking at 16492 showed 1,600 copper north and 76 south. At 16771 it was 704 north and 972 south. Fourteen scheduled pulls moved 896 items. Both [Counts panels](integrated/limit-counts-2.png) showed 345 offered and 320 delivered in 100 ticks. Each pull also offered the same five iron and the receiver filtered them out. At 17169 the inventories matched the first drain. The [duplicate](integrated/copy-3.png) again showed no allowance and five deferrals.

To check a source outside the current page, keep both players in Survival at the same receiver. Add an empty barrel near the station and a third extraction rule on the first conduit. A raw data edit alone left the north arm disconnected in our test. The temporary block above the conduit triggers a neighbour update.

```mcfunction
setblock 41 -59 39 minecraft:barrel keep
data modify block 41 -59 40 Ports.item.north set value {Extract:1b,ExtractChannel:7b,RoundRobin:0b}
setblock 41 -58 40 minecraft:stone keep
setblock 41 -58 40 minecraft:air
execute if block 41 -59 40 coppermine:copperline_conduit[north_link=extract]
```

Use **Start** and **Follow** to revisit the same receiver. Both players saw three sources. At tick 20238 we replaced the empty earlier barrel using `setblock 41 -59 39 minecraft:chest`. Both returned to settings with the old counters [cleared](integrated/retired-2.png). A new click on **Supply** brought back [three sources](integrated/reopened-3.png). Both tried **Again**, then one used **Settings** and **Back** while the other used **Back** directly. Both returned to the station. The two barrels, terminal settings and new exit configuration were unchanged through 21306.

The GameTest for a replacement keeps even the same barrel model. That failed before the fix. The tests also check that a delayed close cannot cancel a new reading. The live test checks navigation and the displayed result. It cannot establish the precise server tick when the close packet arrived.

## Shared extraction schedule

[Server samples and frame intervals](shared/samples.json) · [Schedule](https://github.com/zekenaulty/Coppermine/commit/d35e37fdc7f46440b240934cda317a6fee7f860b) · [Fixed-order check](https://github.com/zekenaulty/Coppermine/commit/35d6aa3b8b7c393a3df486e3f80c8ca49101ffed)

Two new disposable servers used the same setup and the combined development build `d687a0ce`, play JAR SHA-256 `0cec7d66fb682fce0260e41180756863af90c6aa8af7ade3462fa8d44b9939bd`. Round robin was off. The fixed-order source kept exactly the same saved fields across every delivery. The older cursor increments below belong to the earlier transport build.

**Fresh run.** The script above completed without intervention. With different colors, [five checks found no route](shared/mismatch-counts-2.png). The 60 items offered were five presentations of the same 12 copper. Staging left channel 3 and both barrels unchanged. One Apply changed only the receiver’s insertion channel to 4. The [read-only peer](shared/saved-3.png) saw yellow. The first 12 copper reached the receiver by tick 4736.

| Server tick | North copper | South copper | North iron |
| --- | ---: | ---: | ---: |
| 4757, after restocking | 1,600 | 76 | 5 |
| 4956, after both readings | 960 | 716 | 5 |
| 5270, after drain | 0 | 1,676 | 5 |

One batch had moved before the restock sample. In the next ten scheduled pulls, 640 copper left north and entered south. The [scale 2](shared/limit-2.png) and [scale 3](shared/limit-3.png) readings each cover 100 ticks within that interval. Both had begun by tick 4823, within 66 ticks of the first click, so these two readings overlap. Each showed five full pulls and 320 items. The [counts](shared/limit-counts-3.png) included five filtered offers of the iron. The camera centers the selected barrel and can crop the far barrel. **Fit** restores the overview.

**Recovery on the other server.** Both initial readings [expired](shared/expired-2.png) during slow rendering, before staging. The screen returned to the same receiver. After checking the barrels, ports and rule against the baseline, we [reopened Supply](shared/reopened-3.png) and resumed at the first capture. No Apply was retried. Fourteen scheduled pulls between 14255 and 14531 moved 896 copper. The final counts matched the fresh run.

**Duplicate rule.** For this extra check, append `--check-shared` to the command above. After drain on the recovery server, with both viewers back in Survival, we added a second copy of the north pull. This command sets up the test on the disposable server.

```mcfunction
data modify block 40 -59 36 BlockFaces append value {Arm:"north",Domain:"item",Target:"south",Rule:1,Extract:1b,ExtractChannel:4b,RoundRobin:0b}
```

Reopen **Supply**, wait for **Done**, then cycle **Source**. The [original](shared/original-3.png) reported receiver filtering. The [second rule at scale 2](shared/copy-2.png) and [scale 3](shared/copy-3.png) showed a deferred pull. [All five turns](shared/counts-3.png) were deferred with no allowance, offers, empty-source findings or route failures. Changing the [peer to Adventure](shared/revoked-3.png) cleared only that viewer’s reading and removed Edit. From 15516 through closing both screens at 17812, the saved rules and barrel contents stayed unchanged.

## Compact station label and restart

The first view [clipped the station label](shared/before-3.png) at scale 3. Both map labels now use the same placement bounds. On the restarted fresh server the [scale 2](shared/label-2.png) and [scale 3](shared/label-3.png) views fit both labels and **Follow** still reached the receiver. We used only the display change on top of the combined build, revision `bb90009d`, play JAR SHA-256 `06f8954662f488ce6f66286a8d7a120e7c67a6840557835518ecb0a754ed68f6`.

The barrel contents, settings on both conduits and secondary rule at ticks 14890 and 18630 matched the pre-shutdown sample at 5270. An expired inspection returned to the same saved yellow input. Both clients opened a [new reading](shared/restart-3.png) and saw zero new deliveries with the remaining iron filtered. The old counters did not return.

These development runs preceded the [separate cursor repair](https://github.com/zekenaulty/Coppermine/pull/685#issuecomment-8112057134). They cover an ordinary fixed-order pull. They do not test a collector advancing a live cursor between scheduler updates.

## Earlier transport build

| Check | Observed result |
| --- | --- |
| Mismatch · [GUI 2](supply/mismatch-2.png) · [GUI 3](supply/mismatch-3.png) | North extraction yellow, south item rule 4 light blue. Both showed 0 delivered, 0 elsewhere and 0/5 full pulls. [Counts](supply/mismatch-counts-2.png) showed 5 no-route checks. The same 12 copper were offered five times. All 12 copper and 5 iron remained in the source at tick 19816. |
| Single Apply · [read-only peer](supply/saved-3.png) | To changed from light blue to yellow. At 20172 the barrel held 12 copper. The five iron stayed behind. Only that insertion channel changed, with one north cursor advance. No second Apply. |
| Pressure · [GUI 2](supply/budget-2.png) · [GUI 3](supply/budget-3.png) | Added 26 stacks of 64 copper with the iron still in slot 1. Each viewer measured 320 here, 0 elsewhere, 5/5 full pulls, budget 320/320. [Peer counts](supply/budget-counts-3.png) show 345 offered because the five iron were offered five times too. They were filtered each time. |
| Independent inventory check | Between ticks 20210 and 20430 the source fell from 1,536 to 832 copper, the receiver grew from 140 to 844 and the source cursor went from 3 to 14. All 11 scheduled pulls moved 64. Both windows began after 20216 and were underway by 20283. Even at the end the receiver had 884 free places and the source held 832 copper. |
| Final drain | At 20791 all 1,676 copper were in the receiver. The source retained only the 5 iron. No test ingots in player inventories, the table or nearby drops. |

The default source had one turn per 20 game ticks. Each of its turns moved the maximum despite having more to send and space for it. This establishes a transfer limit in this fixture. A player deciding whether to increase the rate also needs to know what the machine consumes. The panel reports the listed sources only.

## Additional in-world controls

These steps follow the replay on the same disposable world. Use **Again** for a fresh observation or reopen **Supply** after a configuration change. Wait for **Done** each time.

1. Leave the five iron in the source. The [receiver filter](supply/ironFilter-3.png) excluded [five offers](supply/ironCount-2.png). Power the terminal from (40, −58, 36) with a redstone block. [Redstone](supply/powered-3.png) then blocked all five pulls.
2. Put a downward hopper under the source at (40, −60, 35). Once it holds all five iron, lock it with a redstone block at (40, −60, 34). Remove the power directly above the conduit. The panel now shows [no extractable input](supply/exhausted-2.png).
3. Add one stack of 64 copper to source slot 0. The receiver took its remaining 52, reaching 1,728. The source kept 12. [Receiver refused offers](supply/fullcase-3.png) corresponds to [five refused attempts](supply/fullCounts-2.png), zero filter exclusions and zero deliveries.
4. Power the terminal again. Put a downward hopper below the south barrel at (40, −60, 37). On the terminal use `data merge block 40 -59 36 {Ports:{item:{north:{Speed:1b},west:{Insert:1b,InsertChannel:4b,Priority:33}}}}`. Put a barrel at (39, −59, 36). Add 64 copper to each of source slots 1–4. Once the hopper below the south barrel has drawn at least 20, lock it with a redstone block at (40, −60, 38). Remove power from above the terminal. Immediately check Supply on the same south rule.
5. The [higher-priority receiver](supply/competing-3.png) took all 20 units of the five four-item pulls. The [selected rule](supply/compCounts-3.png) had no failed attempts. It had 101 places free. From 27951 to 28482, north fell by 104, west gained 104 and south remained at 1,627. The two locked hoppers held 101 copper and 5 iron.

These are game-tick measurements. Software-rendered frames sometimes span many ticks. The server also warned of lag at login. Neither frame intervals nor login delays establish steady-state TPS.

## Access and recovery

During the [competing pulls](supply/competing-2.png), changing the second viewer to Adventure removed the active reading and Edit. Supply remained available for a fresh inspection. Removing (48, −59, 40) removed both remote reports. Both players followed again after the link was restored.

Once north had emptied, both players left with the screen open. With disposable spawn radius zero, individual block checks at x = 40, y = −59, z = 35 through 37 confirmed full unload at 31201. On return the [read-only viewer](supply/surveyAfterTravel-3.png) saw zero new deliveries, with the saved yellow rule. Before departure, after return at 31397 and after close, 1,627 copper were in the selected barrel, 101 in its hopper and 268 in the west barrel. The north hopper retained the five iron. The source cursor was 95 throughout those final checks.

## Earlier build and limits

Two simultaneous English clients on a disposable NeoForge 21.1.268 dedicated server ran the combined development build with the [#672 navigation](https://github.com/zekenaulty/Coppermine/pull/672) and [#675 observation](https://github.com/zekenaulty/Coppermine/pull/675) code. The local build was `8a775501`, play JAR SHA-256 `b5c51b71d16612bcd05c0b4fd292b5c4c2bab6b001c788c575ba75dc18568f93`. The fixture preceded the inactive-input message, additional cap and access tests and a longer wait for the saved peer frame. The first empty-source inspection on GUI 3 returned to settings during a slow refresh. Reopening Supply completed the check. The GUI 2 and GUI 3 captures can span different ticks.
