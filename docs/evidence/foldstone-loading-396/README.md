# What keeps a nested workshop running?

[Loading brief](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8098216409) · [Planner](../../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLoading.java) · [QA fixture](../../../tools/mcbotty/fixtures/foldroom/) · [Scenario](../../../tools/mcbotty/scenarios/foldroom_nested.py)

**Activation blocker.** With both QA tickets removed, after the visitor left the child, the child's chest still gained two cobblestone. Its eastern neighbor gained two as well. Both went dormant. Withdrawing a ticket removes a request to tick. A machine may still transfer stock during unloading.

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
