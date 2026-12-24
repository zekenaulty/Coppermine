# #389: a one-player QA server at 3G and at 2G

At the owner's request (relayed by Lumina on #389), McBotty ran the whole #389 scenario twice with its dedicated server's heap capped at 3G, then at 2G. The scenario is `tools/mcbotty/scenarios/server_profile_jei.py`, built from main at `6499ccc0`. `tools/mcbotty/server_memory.py` sampled the server's JVM, and nothing else, every 2 seconds:
- the G1 heap from `jstat -gc`;
- the process working set;
- `neoforge tps` every 15 seconds;
- every GC pause, from a GC log turned on with `jcmd VM.log`.

The client stayed at 4G. Each run is one player in a flat world, through these phases:
1. startup, then two minutes idle with nobody on;
2. Normal join and checks;
3. Expert queued, server restart, join and checks;
4. a client restart, which leaves the server idle;
5. a fresh login and checks;
6. back to Normal, with a restart and checks.

Every check passed at both sizes. `summary-3G.json` and `summary-2G.json` have every phase. The GC log starts a few seconds into startup, once the sampler finds the process, so the first dozen young pauses of each start are missing from it.

## The live set is the same at both sizes

**Live set** here means the heap left after G1's mixed collections. A young pause leaves old garbage in place, so its "after" figure overstates what's alive.

| Phase | Live set at 3G | Live set at 2G |
| --- | --- | --- |
| Startup | 129–386 MB | 81–516 MB |
| Normal join | 597–610 MB | 578–641 MB |
| Normal checks | 658–767 MB | 636–809 MB |
| Expert restart and join | 129–555 MB | 81–549 MB |
| Expert checks | 562–667 MB | 572–685 MB |
| Back restart and join | 130–558 MB | 126–664 MB |
| Back checks | 550 MB | 542 MB |

During play the server keeps 0.55–0.81 GB live. G1 lets the young generation fill before collecting, so the heap peak follows the cap rather than the need. It reached 2.14 GB at 3G and 1.90 GB at 2G, both in the Normal checks.

## Pauses, ticks and the process

| | 3G | 2G |
| --- | --- | --- |
| Peak heap used | 2,140 MB | 1,905 MB |
| Peak heap committed | 2,420 MB | 2,048 MB |
| Peak working set | 2,934 MB | 2,550 MB |
| Settled working set, last checks | 1,457 MB | 1,885 MB |
| Longest GC pause | 42 ms | 29 ms |
| GC pauses, total time | 223 pauses, 2.2 s | 285 pauses, 2.2 s |
| Full GCs | 0 | 0 |
| Lowest TPS | 20.0 | 20.0 |
| Worst tick | 27 ms | 11 ms |
| `Can't keep up` or `OutOfMemoryError` | none | none |

At 2G the server collects a little more often, in shorter pauses. Total GC time is the same, and no tick came near the 50 ms budget. The worst ticks were in the Normal checks, while the scenario gave items and placed blocks through RCON.

## Recommendation

**2G is enough for a one-player QA server like this.** That covers a flat world, the JEI and crafting checks, and restarts. It keeps more than twice the live set free, and on a shared machine it saves about 0.4 GB of working set.

Keep 3G for two-player runs and for anything that generates a lot of terrain, such as random travel, the Wilds, or the Hub preset. Neither run here tested those.

The server default is unchanged. Without `--heap`, `launch-server` passes no `-Xmx`, so the JVM takes its own default, a quarter of RAM. Lumina asked to review these numbers before changing that.

**Decision.** After review, the owner made 2G the default for `launch-server`. Two-player runs pass 3G.
