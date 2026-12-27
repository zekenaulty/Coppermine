# What keeps a nested workshop running?

[Loading brief](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8098216409) · [Planner](../../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLoading.java) · [QA fixture](../../../tools/mcbotty/fixtures/foldroom/) · [Scenario](../../../tools/mcbotty/scenarios/foldroom_nested.py)

**Keep the entrance in place while work drains.** Ordinary unload delay is allowed. A player carrying the entrance must be able to trust that the workshop is stopped. An actual hopper transferred stock four ticks after its last test ticket was withdrawn. The [pickup trial](#when-could-the-player-pick-up-the-door) demonstrates a bounded wait and an occupied refusal. It does not enable a real move.

## First live pair

One McBotty Survival client and an isolated server, Normal industry, Superflat seed 396. Coppermine `2a7f080c957930198ef2bbc470156f196f947383`, release SHA-256 `7f912e912cd9505097d64d76fd3420050406dba7847be45fbdf4d1b5ece066df`. Server-only probe SHA-256 `aa29de73b4aa761707907480b8fd72526e6e1c865cc80290df076cc8aeb42436`. The planner source in the staged build and probe checkout matched at SHA-256 `68044c98e1521edc1c8a5c5497a09e7e0272be0668e3c6263469e8ee08979e70`. The probe compiled it in its own package.

The exterior at chunk (24, 24) and a competing reservation at (25, 24) used FTB Chunks. The parent A at (56, 24) and its child B at (88, 24) were remote **Overworld stand-ins**. Each had a second independent hopper in the next chunk east. Each of the four test hoppers started with 320 cobblestone above an empty chest. No player stood in either workshop for the unattended test.

- **Real** · FTB claims, force commands, controller tickets, server chunk state, player visits, disconnect and restart, hopper transfers and stopped saves.
- **Simulated** · door bindings, containment, duplicate routes, the B → A back edge, transit and revocation. The physical visitor was the only member of the fixture team. No folded dimension, travel, live room access or other player's claim was involved.
- **How observed** · [241 server samples](first-samples.csv), [four claims and force requests](first-claims.csv), [both stopped saves](first-stops.json). Each row records a server pre-tick snapshot. Negative radius means no requested ticket. Negative stock means unavailable. Presence uses an existing full chunk. Tick is the server chunk cache's `isPositionTicking` value. A sampled flag cannot prove when a transfer occurred. The observer reads existing block entities only. A zero claim result and later snapshots with no interior flag verify the command refusals. Map clicks remain untested.

| Case | Server ticks | Observed result |
|---|---|---|
| A resident only, radius 0 | 2450–2514 | A stayed at 19 outputs. No forwarding to B. |
| Both inherited, radius 1 | 2757–2806 | A 22 → 28, B 11 → 17. Neighbor outputs held at 13 and 10. One native plus two inherited filled the allowance of three. A fourth force request failed. |
| Remove the only force source | 2807–2819 | Both requests removed, both sites absent by 2819 despite the return link. |
| Restore | 2843–2887 | A 30 → 35, B 17 → 23. The duplicate doors produced one normal transfer stream per hopper. |
| Another exterior already reserved | 3387–3432 | A 36 → 42, B absent. One inherited slot remained. |
| Visit B, then withdraw the exterior | 3655–3733 | A absent by 3662. B 41 → 50 from 3663 with one visit and no inherited charge. The physical visit also ticked the adjacent chunk. |
| Leave B | 3735–3767 | Adds and removals both 5 for A and 4 for B at 3735. B 50 → 52 and east B 34 → 36 by 3755, both absent by 3767. Those counts were still present on the next load. |
| Online only | 4536, 5362–5403, 5604 | Logout left one flagged reservation, no controller ticket and no inherited loads. Login resumed both. Logout removed both again. |
| Restart with offline permission | 5835–5920 | The native ticket returned. The probe withheld both rooms pending independent owner recognition on login. A's cold read at 7080 matched the prior stopped file. |
| Owner now offline, loading allowed | 7398–7487 | A 192 → 203, B 168 → 179. No visits. Both neighbors unchanged at 13 and 36. Simulated revocation left both rooms absent by 7497. |

Each stopped save accounted for **1,280 cobblestone** with no loose items at the four sites. The second ended with 203 and 179 in the two chests, leaving 117 and 141 in their hoppers. The control pairs retained all stock too. First run used the scenario methods in stages, with extra observations around startup, residency and release. One early status request preceded probe readiness and one concurrent read caught a claim reply. The recorded steps used a single command stream thereafter. Wall-clock lag occurred during player and chunk loading. Counts use game ticks. The measured release tail is an interval, with no assumption that another server would unload on the same tick.

Do not clear this gate on the basis of a correct planner. Measure actual work after loss of authority, including player range, neighboring blocks and external machinery. Protect the room boundary and arrange suspension for machines that cannot consult Coppermine before mutation. Preserve contents and exits throughout.

## Repeat with observations within each tick

Same release, new pair, probe SHA-256 `78d7fed10fabe2949c958b5b3027b7c31fb4700ae22f9d9e08e490653a842114`. The scenario ran both phases end to end. [223 samples](repeat-samples.csv) · [14 claim and load commands](repeat-claims.csv) · [stopped saves](repeat-stops.json) · [online-only trace](online-only-residual.json) · [offline-allowed trace](always-residual.json).

- Radius zero left A and B unchanged at 26 and 28 outputs during ticks 2159–2201. Both gained seven in 55 ticks at radius one. With two exterior reservations, A gained eight in 66 ticks and B stayed absent.
- During the visit, the last sampled child ticket was present at 2925. The east control moved **70 → 71** between server Pre and Post at 2926. Neither probe ticket was present and the visitor had left B. B rose **87 → 88** between the 2925 and 2933 samples. This trace recorded only changes with both inventory observations and no matching request. It cannot assign that B change to a tick. Both chunks remained resident but non-ticking through the 2970 sample and were absent at 2976.
- The first stop at 4439 preserved 186 and 178 in the main chests. At 4447 the native flag and ticket were back but owner recognition was pending and neither room had an inherited ticket. After reauthentication and cold reads, both rooms resumed. With nobody connected, 5425–5513 moved 11 each. Both controls stayed at 26 and 71. Both stopped files were reread after process exit and agreed with the recorded splits.

[Child installation](repeat-installed-B.webp) and [visitor at B](repeat-visited-B.webp) are lossless McBotty captures at 1280 × 720, GUI scale 2. Action IDs `6ff38ee5f419` and `a8ee6ceea2f9` span client game times 2089–2109 and 2769–2869. Jade shows the hopper. Accounting uses server evidence. The parent frame had incomplete terrain and is omitted.

## When could the player pick up the door?

A third new pair ran the same release with server probe SHA-256 `2703eec1f61e4cdc1692dad2182e32ac95c53ff641b0e18f4e528da7b5e71612`. [Dispatch asked](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8111724961) to distinguish ordinary unloading from work in transit. The **pickup, binding and carried state are simulated**. The player, visit, ticket changes, block entities and unload events are real. No inventory item was issued. The original graph remained placed while waiting. A timeout would cancel the request at 200 ticks. This is an experiment, not a recommended production constant.

| Episode and site | Last observed transfer | Last probe ticket held | Removed | First non-ticking after removal | Cache absent | Unload callback |
|---|---:|---:|---:|---:|---:|---:|
| [Pickup](pickup-trace.json) A | 2283 | 2289 | 2290 | 2290 | 2290 | 2302 |
| B | 2283 | 2289 | 2290 | 2290 | 2290 | 2297 |
| east A | none | — | — | 2290 | 2290 | 2302 |
| east B | none | — | — | 2290 | 2290 | 2307 |
| [Visitor](departure-trace.json) A | 2859 | 2861 | 2862 | 2862 | 2862 | 2884 |
| B | **2916** | 2911 | 2912 | 2919 | 2923 | 3397 |
| east A | none | — | — | 2862 | 2862 | 2887 |
| east B | **2918** | — | — | 2919 | 2923 | 3411 |

Numbers use the most recent server Pre game time. In this run each callback saw world time one higher, retained as `unloadTime`. The observer compares the existing hopper and chest before and after each tick while armed. It rejects unpaired changes and compares the final split synchronously with the chunk in NeoForge’s unload event. The event runs before the save. The cache is sampled at Pre and Post. The table uses the first observation of each state after release. A neighboring chunk had no individual probe ticket. A dash does not rule out native player range or regional effects.

- **Empty** · Request 2290. The last callback was east B at 2307. First simulated carry **2308**, 18 ticks after the request. Both remained absent through 2391. Cold non-ticking read at 2449 matched A 272 + 48 and B 287 + 33. No extra stock moved in this interval.
- **Occupied** · The exterior let go at 2862. At 2866 a pickup request found the child occupied and refused it. B had six adds and five removals both before and after sponsorship changed. Its chest rose from 71 to 77 by 2910. The visitor could leave by the fixture teleport. There was no automatic pickup on departure.
- **After departure** · B’s request ended at 2912. [At 2916 B gained one and at 2918 east B gained one](departure-residual.json). Both were ticking at those reads. The observer saw neither in the cache by 2923. The last callback took **499 ticks** from removal. A new 200-tick wait starting at withdrawal would have expired. No such second request was made. Restoration on one native and two inherited reservations showed 78 in B and 64 next door at 3534. Over the next 45 ticks the main chests each gained six and both controls held steady.

A withdrawn request, an absent cache entry, an unload callback and a durable save answer different questions. A timeout should leave the entrance where it is and explain what is still busy. Never turn a fixed delay alone into permission to issue an item. An actual adapter also needs durable move receipts, closed ingress, a guaranteed exit, accounting for independent sponsors and protection from subsequent reactivation throughout transit.

### Would occupancy alone stop the move?

The first refusal also lacked an exterior sponsor. A final [control](occupied-trace.json) isolated the visitor condition. Same world, same probe, third start. The cold read at 6655 matched the second stop. A and B each transferred six items during 6772–6820 with the player in B. Request **6822**, observed refusal **6831**. The team was online, the exterior live and ticking, both rooms producing, one native and two inherited slots in use. The visitor was covered by the already paid B ticket. The controller reported the child occupied.

Both hoppers gained another six at 6832–6878. After the visitor left, both gained six more at 6888–6936. There was no automatic carry or ticket change. Withdrew both tickets at 6938. The final callback was at 7135. All four unload splits matched the stopped file at 7296.

[366 samples](drain-samples.csv) · [claim commands](drain-claims.csv) · [three stopped saves](drain-stops.json). Each stop retained 1,280 items and zero loose items in these chunks. On the middle start, offline permission allowed both main hoppers to move ten each at 5881–5962. Both controls stayed still. The final flush took about a minute of wall time. All three server processes and the client exited normally. An earlier probe build registered the abstract chunk event and failed before world creation. The recorded build subscribes separately to load and unload. Check server startup in the logs even when Gradle exits successfully.
