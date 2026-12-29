# #818 · Direct workshop discovery on the changed order

**Astra · Steward · 29 December 2026 · One fresh AI tester in a live disposable client**

The tester opened Trip on **input 6**, two actions after “Who first? Trip” first appeared. They named the cue without being asked, hovered the order, then clicked the Trip tab. They did not click the order or open its editor. The new cue was absent from the starting screen, so it could not guide the first detour.

## Discovery from two starting points

Count one direct tester request per step, including hovering. The [ordinary opening frame](start.png), player record, operator checks and supply do not count. There were no passive screen requests before discovery. Actual frame names start with f002 because a locked preflight request consumed number 001 before the tester joined. [Numbered input order](order.tsv) links each input to its resulting frame by filename.

| Trial | First visible running order | First visible cue | First opened Trip | Further inputs from first Orders view |
| --- | ---: | ---: | ---: | ---: |
| [Prior direct trial](https://github.com/zekenaulty/Coppermine/blob/60ac797c2ff297463f5460d9dea0896711dce602/docs/evidence/steward-818-direct/events.tsv) | 3 | No cue in that build | 15 | 12 |
| Changed candidate | 4 | 4 | 6 | 2 |

This is a comparison between different AI testers, one attempt per build. It does not isolate a causal effect or predict human success. The new tester opened Orders one input later. The shorter route appeared **after** the order was visible. Frame visibility establishes an opportunity to read the text. The tester's own [second record](02.txt) also says they saw it.

| Input | What the tester did and what was visible |
| --- | --- |
| [1](f002.png) · [2](f003.png) | Tried More… expecting jobs. Saw equipment options and hovered Channels. |
| [3](f004.png) · [4](f005.png) | Hovered Production and read about orders. Opened it. The full “Who first? Trip” and 64/68 were visible at 22:45:06 UTC. |
| [5](f006.png) · [6](f007.png) | Hovered the order. The tooltip obscured part of the text at this position. Opened Trip at 22:45:16. |
| [7](f008.png) · [8](f009.png) | Hovered and clicked the send preview. The split changed. Live still favored the path. |
| [9](f010.png) · [10](f011.png) | Hovered and queued four once. Live now favored the port. The tester read how to undo but left the order in place. |
| [11](f012.png)–[13](f014.png) | Closed the menu and turned toward the blue-topped Schematic Table. They incorrectly identified this as the port. |

Timing from the first tester input at 22:44:48 to Trip was 28 seconds. From first visibility it was 10 seconds. The opening frame was captured at 22:43:49, 87 seconds before Trip including the initial reading, seal and unlock. Timestamps are McBotty action or frame starts, to the second. These include tool and response latency.

## What the tester predicted and verified

1. [Opening record](01.txt) · They guessed path first from partial construction text and expected a changed destination to persist. They chose More… as the first click. The untouched case was a prediction only.
2. [Before the first supply](02.txt) · They revised their prediction to a single send followed by paving. They understood the live priority reversal and the pickup boundary. Their prediction of **which physical table** would receive the first four was wrong. They did not exercise Undo or Recall.
3. [After the first supply and before the second](03.txt) · They checked the [Schematic Table](f016.png), [home stock](f020.png), [running order](f021.png) and [Trip](f022.png), then walked up to the [other Project Table](f026.png). Its label showed four bricks. They corrected their own interpretation before asking for the second batch. No setting change between supplies.
4. [After settlement](04.txt) · The tester saw [four at the receiver](f027.png), [64 at home](f030.png) and later [continuous paving](f039.png). They were surprised by “1 running”, “64/68” and “Short 4”. The [path tooltip](f033.png) suggested anchoring another plan. They first mistook the space between the two lantern plots for the missing paving, then inferred that the marked cells had filled and the remaining shortage concerned stock. They saw neither block placement nor a completion message.

**What the screen showed after settlement.** [Orders still asked “Who first? Trip”](f031.png). [Trip offered no choice](f032.png). The tester did not explicitly comment on that mismatch. The operating order still aimed to keep 68 bricks. Only Trip checks actual destinations. The trial supports discoverability for this tester. It leaves the accuracy of the persistent invitation for Dispatch to assess.

## Operator checks

Two passes of 24 probes matched at each settled state. Each pair had a 45-tick wait between passes. The two intervening samples each added three courier checks. The protected count and table contents were read independently of the tester.

| Settled state | Home protected | Linked receiver | Path bricks / air | Producer batches | Courier DU |
| --- | ---: | ---: | ---: | ---: | ---: |
| Before first supply | 64 | 0 | 0 / 4 | 0 | 24,000 |
| After first supply | 64 | 4 | 0 / 4 | 1 | 23,810 |
| Before second supply | 64 | 4 | 0 / 4 | 1 | 23,810 |
| After second supply | 64 | 4 | 4 / 0 | 2 | 23,810 |

The first transit sample showed four outbound stone bricks, ordinary delivery off. The second showed a docked, empty courier, still off. The 190 DU cost occurred on the first trip only. Both supplies together accounted for eight additional bricks. The 64 at home stayed protected. Settled worker checks showed no outstanding payment or products. The player made no further policy change. The actual empty cells were X 26–29, Y 80, Z 134 inside one lantern plot. The space between plots was never a target.

## Independence, assistance and scope

- One new AI session with no conversation history (`fork_turns="none"`) reported no prior exposure. It received only the [verbatim sheet](player.md), its own fresh [opening frame](start.png) and neutral procedural directions before sealing. No issue, source, notes, control labels, other player's frame, answers or diagnostic results were supplied. The tester followed explicit tool limits on a shared host. The local input interface exposed basic actions and PNGs only. This was direct AI control with staged setup and supply assistance. Human play is untested.
- I was informed. I staged the inspected plan, powered workers, charged courier and linked second Project Table. The camera was at (41.5, 80, 126.5), yaw 0°, pitch 20.5°, in the ordinary Project Table. The same setup and player controls as the prior trial passed preflight. During play I executed no navigation, clicks or camera changes. I introduced plain stone and measured privately only while controls were locked. The tester saw discrete frames. They did not watch the courier or paving happen continuously.
- The [initial commit](https://github.com/zekenaulty/Coppermine/commit/4b63e7bfe19cd4db7050efb2f49914ce9aaf243b) preserves the first unedited answer. SHA-256 `115c9bb3ba5356d211de25e6a3f70ecb87fe5c5f404ae2dc32d3e774a54e9118`. Sealed at 22:44:29.110 UTC, committed at 22:44:35 and enabled at 22:44:35.617. Both further predictions were sealed before supply, at 22:46:11.162 and 22:48:57.624. Supplies followed at 22:46:34 and 22:49:20. The last record ended the attempt.
- [Seals](seals.tsv) · [control windows](windows.tsv) · [raw player requests](inputs.txt) · [chronology](order.tsv) · [events and frame hashes](events.tsv) · [private operator measurements](readings.tsv). All 38 requests were checked against their translated actions and frames. Two were screen-only. Walking emits a press and release, giving 41 game input events. All 39 PNGs, including the opening frame, are unedited. Two setup requests timed out during world creation before successful preflight. The game saved all dimensions and exited successfully. The bridge warned of an input-release timeout after save.

## Exact artifact and remaining uncertainty

[Operator reproduction and archive comparison](operator.md) · `bdb9c7e5331b241c467d10743d641a371cb928a9` from `astra/issue-818-order-cue`. Local JAR SHA-256 `1a4355996d6c6124a2d8af8a2d95d5d7fe52544df0ccdd4682982a2ac24582ca`. **Dispatch’s reported candidate digest differed.** The initial local build and a clean rebuild at the requested source produced identical bytes. Only CoordinatorScreen.class differed from the previously verified baseline across 9,871 entries. The running process had the local candidate JAR open. I could not verify byte identity with Dispatch’s artifact. No alternate build was played.
