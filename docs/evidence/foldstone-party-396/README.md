# Can the old writer still deliver?

**Changing the party leader did not remove the writer’s permissions.** Removing the writer from the party did. The claim kept working through both changes. When the writer rejoined, both land permissions returned. Our test inlet kept the route closed until a new grant named the successor.

For a future workshop, keep the cargo at the sender and retire outstanding offers on a leadership change. If the same builder still has permission and route consent, allow a new offer. After membership loss, withdraw consent. Show “Delivery paused. Choose a writer for this inlet.” Let the new leader inspect the outstanding order without silently assigning it to them. Keep the exit and independent machines working.

![GateKeeper sees the leadership handovers and removal beside the control hopper and the two barrels.](lost.png)

## Two players, one working claim

McBotty joined two Survival non-operators to a new flat world in each trial. GateKeeper (A) created the party and invited GateSmith (B). A claimed and force-loaded the Overworld chunk (24, 24) **after** both joined. Neither player brought in an earlier claim. Both stood in (56, 24) during the transfers. B owned a simulated room. A had builder access and was its only approved writer. Their roles in the room stayed the same throughout.

The table uses the [second trial](strict-measurements.csv). Times are server ticks. The [five callbacks](strict-events.json) came before the corresponding console observations. The two permissions are the party’s server-side block edit and interaction decisions for A.

| Callback tick | Observation tick | A’s party rank | Edit and interact | Delivery check |
| --- | --- | --- | --- | --- |
| — | 2544 | Owner | Both allowed | A can preview. B cannot. |
| 2666 | 2697 | Officer | Both allowed | Held offer delivers zero. A can preview again. |
| 2809 | 2840 | Owner | Both allowed | An offer held through both changes delivers zero. |
| 2871 | 2901 | Officer | Both allowed | B now leads the party and still has no route. A can preview. |
| 2933 | 2963 | None | Both refused | Held offer delivers zero. A cannot preview even before route consent is cleared. |
| 3117 | 3147 | Member | Both allowed | Delayed offer delivers zero. Neither player has route consent. |
| — | 3178 | Member | Both allowed | Grant B the route. A cannot preview. B delivers four. Replay delivers zero. |

Three `OWNERSHIP_TRANSFERRED` events, then two `PLAYER_CHANGED` events. The probe invalidated the same cached inlet on **both** kinds of event. Listening only for membership changes would miss the round trip. It explicitly cleared the grant after testing the kick. FTB did not clear a Foldstone grant. This is a proposed rule for the adapter.

The original claim, claim time, force flag time and party remained at all five callbacks. We observed the party’s ticking `ftbchunks:default` entity ticket and the ticking source chunk each time. In the second run, each hopper moved ten cobblestone during each observation window (2580–2662, 2724–2806, 2994–3075). Both copper barrels stayed at 16 and zero through those windows. We sampled service at events and checkpoints. We did not trace every individual machine tick.

## After both clients left

B released the flag and claim. We stopped normally, waited for the server launcher to exit and read the saved containers. Each line began with 1,024 cobblestone. Counts run from source barrel to hopper to output barrel. Neither save had loose item stacks in the two measured chunks or any remaining FTB claims.

| Stopped save | Remote line | Nearby line | Copper sender / receiver |
| --- | --- | --- | --- |
| [First, tick 3643](first-events.json) · [measurements](first-measurements.csv) | 900 / 1 / 123 | 913 / 1 / 110 | 12 / 4 |
| [Repeat, tick 3431](strict-events.json) · [measurements](strict-measurements.csv) | 894 / 1 / 129 | 909 / 1 / 114 | 12 / 4 |

The commands, players, ranks, FTB claims, tickets, hoppers and barrel transfers were real. The isolated probe simulated installation, room roles and authorization. A console command requested each probe attempt. No player operated a live workshop. These trials do not establish safe public automation, crash recovery, grant persistence, coverage of every policy change or behavior with absent players.

## Repeat the check

- Use [the disposable setup](../../../tools/mcbotty/fixtures/foldtransfer/#two-player-leadership-trial) and [the driver](../../../tools/mcbotty/scenarios/foldroom_party.py). Both trials used [release 3e5afc44](https://github.com/zekenaulty/Coppermine/commit/3e5afc4473c70741618987a9425b9dade653291a) with SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`, FTB Teams 2101.1.12 and FTB Chunks 2101.1.24. Seed 396, Normal industry, Peaceful, English. Console setup supplied the two rigs, copper and positions. The clients issued the party and claim commands.
- [First fixture 864448e2](https://github.com/zekenaulty/Coppermine/tree/864448e2885a5670ca4bcebd9d5ab85e687d4a35/tools/mcbotty/fixtures/foldtransfer/) checked each attempt as it happened. A failed observation could also reject a preview.
- [Repeat fixture 699b20a7](https://github.com/zekenaulty/Coppermine/tree/699b20a707542f03134a8cf90d53cd91704c35e0/tools/mcbotty/fixtures/foldtransfer/) additionally failed the trial on incomplete service or reservation data during authorization, asserted all five callbacks, logged every delivery result and rejected duplicate positions or invalid saved slots. Both historical fixtures used the pinned release’s exact dormant room sources from [#728](https://github.com/zekenaulty/Coppermine/pull/728). The CSVs retain the last observation of each listed step.
