# Why did the line wake up after login? · #396

**The reservation survived the logout. The ticket did not.** On each disposable server the player moved far from the machines, logged out and returned after a full restart. The two ordinary lines resumed at a distance. Neither the map nor the command was used again to start them. The hooks that had checked the original requests saw **zero** new calls.

Keep the native claim controls for normal land. For a future folded workshop, allow a legal claim but refuse a direct force load with a clear reason such as “This workshop runs while its entrance is active or someone is inside.” A refused request must spend nothing and leave the player able to unclaim. Recheck retained reservations independently before allowing work. A login can wake an existing reservation without asking for a new one.

## What the player could do

![Shift-click in the center of the claim map. The tooltip says Force loaded and the counter reads 1 of 25.](map-load.webp)

One non-op Survival player on a personal team. Normal progression, flat seed 396. Each site is an Overworld chunk at z = 24. The only special rule in the server-only fixture was a direct force-load refusal at x = 88. There is no folded dimension in this test.

| Chunk x | Action | Result in each fresh world |
| ---: | --- | --- |
| 24 | Claim by left click, then Shift-left on the map | One claim, one reservation, one native ticking ticket. |
| 56 | Player runs [claim and load](command-load.webp) with radius 0 | One more claim, one more reservation and ticket. |
| 88 | Claim on the map, then try both [Shift-left](room-map.webp) and [load 0](room-command.webp) | Claim succeeds. Two calls to the guard, zero successful load callbacks, no flag or ticket. |
| 26 | No claim. Observe the neighbor two chunks east of 24 | Resident without its own ticket while the player is away. Its hopper holds still. |

The two ordinary requests each reached FTB's `BEFORE_LOAD` and `AFTER_LOAD` once. The third site's claim brought usage to 3 of 500. Its map attempt left the force counter at 2 of 25. The client command reported zero chunks force-loaded. The probe counted calls by site. The sequence of real inputs and server reads identifies each path. The event carries no UI label.

The personal team ID matched the player ID. The separate team owner field was the zero UUID. We checked a valid player team, live membership, ownership of each claim, continuity of IDs across the stop and the original reservation times. This finding about a personal team does not settle party transfer or administrative override rules.

## What actually moved

Each line started with 1,024 cobblestone in a barrel above a downward hopper and a second empty barrel. Counts below are the lower barrels with the player at x = 152 in chunk coordinates, well beyond the server's view distance. Intervals use server game time and include no physical visits to the machines.

| Trial | Server ticks | Map 24 | Command 56 | Neighbor 26 | Stand-in 88 |
| --- | --- | --- | --- | --- | --- |
| First, away | 6488–6577 | 17 → 28 | 9 → 20 | 10 → 10 | Absent |
| First, returned | 7702–7786 | 72 → 83 | 61 → 71 | 10 → 10 | Absent |
| Repeat, away | 5125–5211 | 25 → 35 | 17 → 27 | 5 → 5 | Absent |
| Repeat, returned | 6202–6288 | 97 → 108 | 80 → 91 | 5 → 5 | Absent |

Both active lines advanced at ordinary hopper cadence. At the same samples, `ClaimedChunk.isActuallyForceLoaded()` was false even on the working lines. An online-only team's real tickets and transfers matter. A green map square alone cannot establish production. At the stand-in, a physical visit still ticked the loaded machinery. This is why denied force loading and denied player access require separate tests.

## The restart gap

1. Logout left two flagged, unexpired reservations. Once the area drained, all four sites were absent with zero controller tickets. The first stopped worlds held all 4,096 items each.
2. The probe captured the first and 41st server post-ticks automatically. No player had joined. Both starts retained the original timestamps and flags with no active tickets. The join checks happened after the client had settled. They bound the return of the tickets without pinpointing its exact tick. Only read-only observation commands preceded the login check.
3. The player rejoined at the distant site. Both original team tickets returned and production resumed before any new load request. There were no calls to either request hook between restart and the end of the remote measurement.
4. A fresh load attempt at 88 then reached the guard and failed. This positive check rules out simply losing the guard on startup. The team unclaimed 88, unloaded and released 56 by command, then [unloaded 24](map-unload.webp) by Shift-right and [unclaimed](map-release.webp) by right click. No claims, flags or tickets remained. The stopped FTB team file had an empty chunk map.

A future adapter should independently inspect retained flags, current team, offline eligibility, expiry, actual tickets, ticking, role and remaining allowance on startup and membership changes. Include native reservations in the team's budget even while their tickets are inactive. If a reservation is illegal for a folded destination, exclude it from production before activating dependent work. Leave valid ordinary tickets alone. This trial restored valid ordinary reservations. It did not create an illegal flag or test a corrupted save.

## Replay and evidence

[Setup and commands](../../../tools/mcbotty/fixtures/foldmap/) · [Scenario](../../../tools/mcbotty/scenarios/foldroom_map.py) · [First samples](map1-samples.csv) · [First stops](map1-stops.json) · [Repeat samples](map2-samples.csv) · [Repeat stops](map2-stops.json)

Each CSV keeps the final sample for each named observation. The three before columns and two after columns count calls since that server process started. The guard rejected every load attempt at 88. `sameTeam`, `actual`, `expired`, `tickets`, `present` and `ticking` list matching chunk x coordinates. `actual` is the API's `isActuallyForceLoaded()` result. `offline` is the team's offline eligibility. A dash means none or unavailable. Negative outputs mean no available rig. The probe checks native NeoForge `ftbchunks:default` team tickets, immediate chunk lookup and `isPositionTicking` independently. No test ticket is issued. The two stopped snapshots list upper barrel, hopper and lower barrel in that order. Reads after launcher exit counted 1,024 items per rig and zero loose items per scene chunk. Totals during player visits include normal local work.

[Release 42c4d9d4](https://github.com/zekenaulty/Coppermine/commit/42c4d9d442c80877fa2c6e4c4c9e85863018bb27) · SHA-256 `ee33f94f4ebd3733f9ef6d6f247decba88517d31eca595ccbb33ec2e52bee8b8`. FTB Chunks 2101.1.24. Untouched `default` mode, effective offline eligibility false. The FTB world configuration matched across both fresh pairs and both cold restarts. The [first trial](https://github.com/zekenaulty/Coppermine/commit/0cb6fa1281e7078691c8b5fced20af1c9536714f) ran in stages. The [repeat](https://github.com/zekenaulty/Coppermine/commit/f78026ffb3842a87b015de6af6d3942fc80ecd1c) ran the full driver with stricter phase, policy, stock and identity assertions. Wall-clock lag occurred during startup and UI interaction. Results exclude quota reductions, forced expiry, party transfers, simultaneous users and real folded travel.
