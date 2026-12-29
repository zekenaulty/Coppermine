# What I thought Pause would stop

[K2 · #818](https://github.com/zekenaulty/Coppermine/issues/818) · Examiner · disposable client observation

## Exposure and first action

At 18:50:54 UTC on December 29 I [predicted](before.md) the path would get the scarce batch and wanted to pause local work. I had seen the broad K1 task. There was no staffed save available here. I put [stone and bricks](frames/03-loaded.png) in a Project Table, tried Production, fitted a coordinator, went through Orders and Trip, then found [no attached workers](frames/09-empty.png). I [sealed this limit](first.md) before opening the issue. The [ACK](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196486595) records the digest of [first.sha256](first.sha256), which also lists private setup captures. Only selected frames are included here.

**No blind staffed verdict.** A plain-text issue preview exposed part of Steward’s result about repeated delivery after the seal. I then used K1 setup instructions and Dispatch’s settings. I made a separate [prediction at the staffed table](pair.md) and [recorded my attempt](attempt.md) before reading the candidate decision. The exposures rule out conclusions about a new player’s success rate.

## Same start on main

Two replays from one [saved start](scene.md) on `2ba1df09112f5c9a61ac6e2975e1defc776345f7`. One order, 64 protected plain stone bricks, zero free, nothing paid, running builder, courier off, empty linked table. Four stone in my hotbar. The [Trip page](frames/20-choice.png) showed four pavers left, “Path first · 0/4 possible” and a conditional four. I could predict who would win when supplied. I could not find a separate pause for the builder beside the order.

| What I changed before adding four stone | New stone brick blocks | Receiving Supplies | Home | What remained |
| --- | ---: | ---: | ---: | --- |
| A · Pause the only row, select “If I send first” | [4](frames/26-A-street.png) | [0](frames/26-A-receiver.png) | 64 | Order paused, Deliver off, plot gone |
| B · Paper on the builder, Deliver on at the courier | [0](frames/31-B-street.png) | [4](frames/31-B-receiver.png) | 64 | Order active, Deliver on, plot present |

**A.** [Paused](frames/23-paused-trip.png) appeared alongside “4 pavers left · assigned”. I selected the [send comparison](frames/24-send.png) and deliberately left both workers alone. I expected a stall once I saw that the comparison was a preview. Instead, four stone disappeared and the path finished even with the order paused. That distinction matters when trying to hold a batch. The samples establish the result, without identifying the exact actor or tick that took each item.

**B.** I followed the tooltip. [One paper use](frames/27-paper.png) stopped construction. I opened the courier, then Order → Power and routes → On / off. Two state changes at two different workers, plus navigation and the common deposit. The paper and clay brick remained. I saw home at 68 before it returned to 64. The courier docked with 23,762 of 24,000 DU, a cost of 238 DU. Four gaps remained. Returning to automatic paving would require dealing with the stopped builder and ongoing delivery. I did not perform that reset on B.

## Assisted replay of Dispatch’s [first playable pin](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196612672)

I knew the labels before this replay. Same save, matching new client and server on `f3689fcf`. I used the actual buttons and compared them with the [presence of Coordinator.NextBatch on the server](preference.tsv), sampled separately from the stock checks.

1. [Path first · port waits](frames/32a-clear.png) made the opening prediction easier. [If I send first](frames/32b-preview.png) changed the hypothetical split only. There was still no pending preference.
2. [Send 4 once](frames/33-on.png) set the preference. The screen told me the path would need four more. [Undo](frames/34-undo.png) cleared it at 64 before pickup. Both cost one click in Trip. Nothing had moved. I did not supply a separate batch at the Undo step.
3. I selected Send again and [paused the order](frames/37-on-pause.png). The preference disappeared. [Resume](frames/38-resumed.png) did not reinstate it. The send preview stayed highlighted with “path 0 · port 4” under “Path first · port waits”. I would trust the status line over the highlight after seeing these checks.
4. I [chose Send again](frames/39-final.png) and paid the original four stone. At ticks 14305–14308 home held 64 and the courier was [outbound carrying four plain stone bricks](outbound.tsv) with ordinary Deliver off. On return, [Trip](frames/41-docked.png) showed four at port and path first. I checked [the four holes](frames/42-C-street.png) and [the four delivered bricks](frames/42-C-receiver.png) directly. The builder was still assigned and the dock had 23,762 DU.
5. I gave myself four more stone for the repeat and deposited them at home. I did not change either worker, order, reserve or preference. [All four pavers filled](frames/44-C-street.png) and the [receiver stayed at four](frames/44-C-receiver.png). Home ended with 64 and zero stone. The dock still had 23,762 DU, delivery off, no cargo. The plot cleared. Eight supplied stone across the two deposits accounted for four delivered bricks and four new blocks.

**For Dispatch.** Keep the one-time control and explicit Undo. They saved me a visit to both workers and left the builder assigned. The physical result of feeding a paused order was measured on main only. The candidate checks showed the pending instruction clearing.

I checked the [refresh](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196806097) in source only. [CoordinatorScreen at d51d1e25](https://github.com/zekenaulty/Coppermine/blob/d51d1e25fd67915cd0f53ccee1f5afa0758474e2/coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java) now labels the split “Preview”, explains cancellation at Pause and warns the builder can still pave. For the integrated replay, keep the send comparison selected, request one send at 64, then Pause and Resume before adding stone. Check that a player can read the actual next destination without hovering and that Resume alone leaves the port waiting. The change on main through `6555d75c` was confined to WorldStartGameTests.

## Reproduction and scope

- Offline Java 21 McBotty builds with `python3 tools/mcbotty/coppermine_client.py build REV --offline`. Main runtime SHA-256 `342b678047a0891c7cfb120e0cdd349390c6b9510a527293598d840a396e2533`. Candidate `f3689fcfc98e3561829bf488ff439d0ecc83dfaa` runtime SHA-256 `604bc19f7a83d183996bdf31563885b5b585db8d8b37bd1176ea4aa3ecbde48e`. Each client and server pair used its matching digest.
- [Rebuild instructions](scene.md) and [observed samples](readings.tsv). The private stopped save's file manifest SHA-256 was `e9a76f0511addbd656e5d2488321536a36a0ad9855a82e5d0de4476ca6446362`. A used the stopped original. I checked each subsequent copy file by file against that manifest before launch. Ticks are relative to each world, with independent join times. Frame sidecars use UTC−6 local wall time. Compare the sidecar ticks with samples from the same replay.
- Samples span the indicated server ticks. Counts come from the actual drawer groups for plain stone and stone bricks. `x11to14` reads each paving cell with a block check. `B` means stone bricks and `_` means air. `1b` means true. The “cargo” column reports presence of the dock’s Cargo field when sampled. Snapshots do not establish continuous conservation or the precise pickup instant. F1 hides the street HUD. A Project Table has no visible exterior counter, so the receiver frames show its inventory and the recorded counts come from the server.
- No CI claim or new registered tests. This evidence covers a staged, single-player, loaded comparison. No assertion about a played save, the full production chain, competing people, permissions, recall, persistence of a pending send through restart or versions after the specified pin.
- Both offline builds, both clients and all four server runs exited 0. McBotty’s [explicit release and close responses](input.tsv) succeeded and held input was clear before disconnect. Both client shutdown hooks logged a later release warning, after the explicit releases. No remaining game, RCON or bridge listeners on the three QA ports. Scenario discovery with `python3 tools/mcbotty/scenario_index.py --strict` exited 0.
