# Latency and cost of upgraded item extraction

Trial for [#638](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8285938274). Fitted stages stay off in production. Nothing here sets a price, an interval or an enablement date.

## Recommendation

1. Land the kept routes on their own merit. They change no rate and remove the cost that grew with pipe length and polling.
2. If stages are enabled, start with **extra stacks in the same five-tick pull** (`TOGETHER`). It was the only upgraded service here that never took stock from a neighbor.
3. Hold one-tick service (`SPREAD`) until the owner accepts or rules out its effect on shared barrels. Server cost is no longer the obstacle. Fairness is.

Keep activation off until custody and recovery are proven on a real server.

## What was compared

Every stage adds one 64-item turn per five ticks for its own channel, up to four. The totals match at every stage count. Only the timing differs.

| Service | Turns |
| --- | --- |
| `OFF` | One shared 64-item pull every five ticks. Today's maximum. |
| `TOGETHER` | The extra turns follow the shared pull in the same tick. Four stages move 320 per five ticks. |
| `SPREAD` | One stage acts on tick 2, two on 1 and 3, three on 1 to 3, four on every tick. Four stages move 64 per tick. |

Extra turns follow only a successful shared pull. An idle arm makes no extra attempts and a blocked one stops at the first refusal. Nothing accrues while idle or across a reload. A rule set below the top rate gets none.

`SPREAD` applies only when one color has the arm to itself. Colors that share an arm use `TOGETHER`. An earlier version spread them too. With common filler to keep its turns full, the fitted color took scarce iron on every tick and the other color fell from 4,795 to 959 of 4,800. The current version leaves that color at 4,795, as with no stages.

## Workshop timing

Sets completed in 1,200 ticks by a machine that holds one stack of each ingredient and consumes a full set at once. Transport is the only limit. [All stage counts](recipe.csv).

| Service | One ingredient | Two | Three |
| --- | ---: | ---: | ---: |
| `OFF` | 240 | 120 | 80 |
| `TOGETHER`, two stages | 240 | 240 | 240 |
| `TOGETHER`, four stages | 240 | 240 | 240 |
| `SPREAD`, two stages | 720 | 360 | 240 |
| `SPREAD`, four stages | 1,200 | 600 | 400 |

One pull already walks every source slot, so a large batch carries several ingredients together. For a fixed load it is slightly faster: three iron and four copper piles finished at tick 30 with no stages, 5 with `TOGETHER` and 6 with `SPREAD`, when the stock arrived on a pull tick. [Every phase](batch.csv). Frequent turns help only when the machine frees room sooner than five ticks. A real machine with processing time will gain less than this table.

## Sharing stock

A fitted arm with four stages and a plain arm on opposite sides of one barrel, 4,800 ticks. [Data](arms.csv). [Colors sharing one arm](contest.csv).

| Iron added per tick | Plain arm, `OFF` | `TOGETHER` | `SPREAD` |
| ---: | ---: | ---: | ---: |
| 1 | 1,920 | 1,920 | **0** |
| 8 | 15,360 | 15,360 | **0** |
| 16 | 30,720 | 30,720 | **0** |
| 64 | 61,440 | 61,440 | **0** |

An arm that polls every tick collects each arrival before the plain arm's turn. Upgrading one machine's line can stop its neighbor.

## Server cost

Mean tick time above the same blocks at rest, both rounds, in milliseconds. 400 measured ticks per round after 60 warm-up ticks. The top one percent of ticks is left out of the mean. [Full results](load.csv) include p50, p95, p99, maximum, ticks over 50 ms, searches, allocation and collections.

| Case | Items per 20 ticks per arm | Search every pull | Keep routes |
| --- | ---: | ---: | ---: |
| 64 arms, 16 long, `OFF` | 256 | 0.51 / −0.74 | −0.06 / −0.12 |
| 320 plain arms, same total as the next two | 256 | 1.98 / 0.41 | 1.05 / −0.02 |
| 64 arms, `TOGETHER` | 1,280 | 0.66 / 0.81 | 0.72 / 1.00 |
| 64 arms, `SPREAD` | 1,280 | 1.03 / −0.02 | 0.72 / 0.03 |
| 64 arms, 128 long, `SPREAD` | 1,280 | **17.17 / 9.88** | 0.88 / 0.90 |
| 512 arms, `OFF` | 256 | 2.66 / 2.59 | 0.51 / 0.82 |
| 512 arms, `SPREAD` | 1,280 | **15.92 / 16.22** | 2.39 / 2.21 |
| 512 arms, `TOGETHER` | 1,280 | not run | 2.18 / 3.71 |

Treat differences under about 1.5 ms as noise. Cases with no transfers varied by that much. Single ticks over 50 ms appeared in both modes, including cases that moved nothing. With routes kept, no search ran during any measured window. No case reached a saturation point, so this gives no upper safe count beyond 512 arms.

All 64 case runs reconciled every item supplied against the sources and arrivals, with none missing. Loose items in the results first appear after a fitted rig is removed. Breaking a fitted conduit returns its stages.

"Search every pull" drops the topology before each tick, which makes each arm search again as main does. It is an approximation of main, not a run of main.

## Why a kept route is safe

A search reads conduits, their settings and links, and which chunks are loaded. Every conduit edit, closure, pairing, load and unload already replaces the shared topology object. The search also records each chunk it consulted and compares them before reuse. Inventories, filters, stock levels, signals and room are read again on every attempt. A write that changes the topology ends the pull, as before.

`ConduitTurnGameTests` checks kept routes against a fresh search after each of 400 random closures, channel, priority and block changes.

## Not covered

- No real machine, connected client, second player or Survival installation. Sources and sinks were barrels or test handlers.
- No Wash comparison. [Foundry's equal-link baseline](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8285733433) is theirs to return.
- No unload boundary under load, operating-system restart, long soak of 12,000 ticks or sustained overload. Precision ratio, batch and pulse orders passed their existing tests without stages, and were not measured with them.
- No fluid or FE service. They gain kept routes (fluid) and no rate.
- No change to purchase, gifting, custody or recovery.

## Repeat it

Copy `ConduitLatencyTrial.java` into `coppermine/src/testmod/java/dev/zythis/coppermine/`. Run locally because these are measurements, not required checks.

```bash
./gradlew --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests -PgameTests=latency_arm,latency_load runGameTestServer --console=plain
```

Results are the lines starting `TRIAL,`. Delete the copy afterwards. The measurements came from one four-core cloud VM with Java 21, which other workloads may share.
