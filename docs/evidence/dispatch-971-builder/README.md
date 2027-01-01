# Builder manufacturing at the station

Directed server checks for [#781](https://github.com/zekenaulty/Coppermine/issues/781) and [#971](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8288816779). Keep this setup separate from first-time players.

## What these fixtures establish

Start with main `c64c7fed` and this branch. [ConstructionProductionGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionProductionGameTests.java) creates disposable powered stations in the normal test profile. The tests supply the outstanding cell choices and a revocable check directly. They call the station again after delivery to represent another pass over the drawing. Worker selection, protected drawer stock, debits, work, output and delivery run on the game server.

| Check | Staged | Observed |
| --- | --- | --- |
| Manual control | Advanced Refinery, Coordinator, Artisan and one #165 request through the server handler | The finite order cleared on delivery. Two batches spent two Andesite Alloy and one oak plank. One cogwheel and seven shafts remained. |
| Same bill at each station | Project Table without a Coordinator, then an Advanced Refinery with one. Each had an Artisan, the same inputs and one outstanding cogwheel | The first debit produced eight shafts. The second used one shaft and the plank. Each drawer ended with seven shafts and one cogwheel. No manual queue entry. |
| Upgrade boards | Five dark oak planks required, five oak planks on hand. Supply one dark oak log, then a second after the shortage | The shortage dropped to one after the first batch. Eight dark oak planks were in the drawer before placement. All five oak planks remained. |
| Upgrade glass | Working Refinery and 12 sand. Continuous saved on the Artisan | Withdrawing consent before the charge kept all 12 sand. The renewed drawing paid for one glass and left 11 sand. The unbounded control had consumed all 12. |
| Press partner | Three iron ingots and one sheet needed. Revoke before payment, supply a sheet by hand on retry, then remove it and request again | The first two cases spent nothing. The Press Golem paid once. Revoking the request after payment still left one sheet and two ingots. |
| Existing order | A single finite sheet order and five iron ingots. Pause, check the drawing, then resume | The paused row stayed paused. One Press Golem completed the same row. One sheet and four ingots remained. |
| Two lots | The first owner needed the last oak plank. Another had a cogwheel to make | The second Artisan waited. Revoking the first claim let the second spend the plank and a shaft once. |
| Delayed alternative | One Artisan paid for dark oak planks. A second could use spruce or dark oak. Save and read the first worker, fill the drawer, then free a slot | The pending four counted while absent. The full drawer delayed delivery. Four arrived once. The spruce log remained. A separate exact spruce quote still needed spruce. |

The rotated Sawmill V drawings have 177 non-clearance, non-flowing positions. The IV to V difference by position is 11 additions, consisting of five dark oak planks, two spruce planks, one glass, one shroomlight, one Artisan Golem and one advanced compact water mill. A drawing comparison cannot determine actual replacements in a modified lot.

## Reproduce

Use an isolated development checkout with the pinned dependencies and JDK 21. The focused run was local so a station failure could be isolated ahead of the physical placement handoff.

```sh
bash gradlew --offline --no-daemon --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=construction_manufacturing,construction_golem,construction_supply781,threelivegolemsmakediamond,brassdemandkeepswashing,brickdemandreservesrawclay,cancelledandunpoweredorders,anorderfireswholestacks,stockorderfiresonly,differentsmeltsforoneorder,ingredientmatchinghandles,stationordersplitssheet,stationandpersonalpress,personalandstationpress,largequeuesurvivesreload
```

The local run passed 43 required tests. It included 12 manufacturing, 12 construction, seven supply, eight ingredient smelting and four order regressions. Count the three-worker test once. It requests multiple successful attempts.

## Still to verify

An actual anchored job must identify the shortage and resume after each delivery on its own. These counts do not measure a player assigning through the controls, elapsed construction time, hand placements, mobile travel, commissioning actions, finished fittings or a log reaching the correct receiver. The worker save/read check does not simulate a complete server restart. The other profiles, families, upgrades and refits remain separate obligations.
