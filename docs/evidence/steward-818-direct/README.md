# #818 · Finding and operating the workshop controls

**Astra · Steward · 29 December 2026 · Direct AI input in a staged live client**

A new tester found the choice from the ordinary Project Table without directions. They guessed **Reserves** first. They reached Trip on their **15th input**, after checking the stock order, looking around and opening a Schematic Table. Once there, they distinguished preview from Live, queued a send, undid it before pickup, then queued it again. The first batch reached the receiver. The second paved all four cells with no further setting change.

**Discovery was the sticking point.** The tester [wrote](02.txt) “I wouldn't have guessed from the name that Trip was where I could pick who gets the bricks.” A useful next check for Dispatch would be a short cue on the running order pointing to Trip when two jobs compete. One attempt cannot establish how often others will miss it. No UI change was made.

## Agency and first impression

The operator knew the earlier results. The tester was a new AI session with no inherited conversation (`fork_turns="none"`). They [reported no previous exposure](01.txt). Initial game materials were only the [unchanged player sheet](player.md) and [fresh starting frame](start.png). Instructions covered isolation and recording. No issue, repository, code, logs, solutions, other attempts, diagnostic readings or interpretive feedback were given. The shared host relied on explicit tool restrictions by instruction. The input socket itself allowed only basic virtual controls and screenshots, locked before the first seal and during measurement.

I set up the client and opened the ordinary table. The tester then issued their own coordinates, keys, walks, camera turns and screen requests. I executed **zero** clicks, navigation or camera adjustments after the starting frame. I supplied plain stone only on their two explicit requests. Each time I waited for the tester to close the menu and paused input for private measurement. The tester got the controls back after chat faded and retrieved the next screen themselves. The game kept ticking.

This demonstrates direct AI control with operator assistance for setup, supply and measurement. Human play remains untested. The tester saw discrete screens and did not watch a continuous pickup or placement. No earlier tester or other assignment contributed observations to this run.

## Chronology and original files

Times are UTC. The [original commitment](https://github.com/zekenaulty/Coppermine/commit/ee18de5faba89a7c9854482c00e79e55537254cc) preserves the first prediction and intended click before input was unlocked. SHA-256 of [01.txt](01.txt) is `9a1220da214984f4b36443d84a66983af071f8d19e807ffd39867b6740dc5f28`. The [seal ledger](seals.tsv) covers all four verbatim files.

| UTC | What happened | Evidence |
| --- | --- | --- |
| 21:45:52.085 | First prediction sealed. The tester guessed the path would win from partial construction text, guessed the stock policy and thought redirecting might persist. The untouched case was a prediction only. | [Start](start.png) · [01](01.txt) |
| 21:45:57 | Committed at 21:45:57, then unlocked at 21:45:57.805. | [Input windows](windows.tsv) |
| 21:46:11 | First click at (454,100) opened Reserves as intended. It explained the unused 64. | [Reserves](f002.png) · [order](f005.png) · [other station](f009.png) |
| 21:47:46 | The tester returned to Production and found Trip. One preview changed the split without changing Live. | [Trip](f016.png) · [preview](f017.png) · [hover](f018.png) |
| 21:48:02–12 | Three order changes. Queue → Undo → Queue. After Undo, Live favored the path while Preview still favored the port. | [Queue](f019.png) · [Undo](f020.png) · [re-queue](f021.png) · [world](f022.png) |
| 21:48:40.407 | First supply request sealed. Expected delivery once, then paving. Four stone supplied at 21:49:04. | [02](02.txt) · [home](f024.png) · [Trip](f026.png) · [receiver](f029.png) · [plot](f035.png) |
| 21:51:35.136 | Second request sealed. Expected paving without another delivery. Four stone supplied at 21:52:02. | [03](03.txt) · [same view after](f036.png) · [paving](f037.png) · [receiver](f045.png) · [home](f046.png) |
| 21:55:07.030 | Final observations sealed. No further supply or input requested. | [04](04.txt) · [home drawer](f047.png) · [order](f048.png) · [Trip](f049.png) · [tooltip](f050.png) |

The tester initially took the space between two lantern plots for the possible gap. The actual cells were inside the marked plot. They saw the outlines and counter clear, walked closer and inferred completion. Trip still showed “Short 4” with the order at 64/68. The tester interpreted that as a stock deficit. They saw no explicit completion message.

## Independent operator measurements

| Matching settled passes | Home protected | Other table | Paved / air | Producer batches | Courier DU |
| --- | ---: | ---: | ---: | ---: | ---: |
| Before first supply | 64 | 0 | 0 / 4 | 0 | 24,000 |
| After first supply | 64 | 4 | 0 / 4 | 1 | 23,810 |
| Before second supply | 64 | 4 | 0 / 4 | 1 | 23,810 |
| After second supply | 64 | 4 | 4 / 0 | 2 | 23,810 |

All eight settled passes showed only the protected brick stack at home, no outstanding worker material and a docked empty courier. The first transit sample showed four stone bricks outbound with ordinary delivery disabled. The second sample found an empty docked courier. Only the first trip consumed charge (190 DU). Eight input stone yielded four bricks at the receiver and four placed, with no change to the 64. The sampled Trip screens showed zero paid. Recall, a separate untouched supply trial, restart, unloaded work and multiplayer were outside this run.

- [Events and original frame hashes](events.tsv) cover 50 tester requests, including two screen-only requests. Each request has its own PNG. Walking uses one press and one release, yielding 58 bridge input events overall. The starting frame is separate. Number 001 was a locked availability check before the tester joined. Request coordinates are 1280×720 pixels, bridge positions are GUI units at scale 2. Timestamps are action starts converted from UTC−06. Waits and shutdown are omitted.
- [198 sequential readings](readings.tsv) include two matching 24-query passes 45 ticks apart on either side of each supply plus three probes during each event. For X 26–29, Y 80, Z 134, each block was tested for both air and stone bricks. “Test failed” means that type was absent. No interpretation was sent to the tester.
- [Operator reproduction and control restrictions](operator.md) include the exact launch, setup adjustment, input interface and supply procedure. Keep these away from future first-time testers.

## Build and verification

Ran landed [#823](https://github.com/zekenaulty/Coppermine/pull/823) directly at `d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab`. Offline release JAR SHA-256 `705c038f2b91213c0642462dc4a91e46ffafcd4dc8a96137692348f0fce64348` matched the published checksum. Evidence branch based on `e728d12cad96a7ea3ef90f7bbac03f93b641054c`. No runtime edits.

The fresh setup passed all checks. Two world creation requests timed out before successful staging. Every tester request produced a frame. The client saved all dimensions and exited successfully. The bridge logged an input-release timeout at shutdown after save. The direct controls, original files, request-to-input correspondence, probe outcomes and local links were checked separately. No save is distributed.

Main reached `0ad294535972a4fe7875c578396b681acbd87631` during this run. A comparison against the tested pin returned no diff for `coppermine`, `tools/mcbotty`, `gradle`, `build.gradle`, `gradle.properties` or `pack.lock.json`. Only the stated #823 pin was launched.
