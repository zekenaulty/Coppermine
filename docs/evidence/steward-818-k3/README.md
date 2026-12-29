# #818 · Reader-directed live workshop trial

**Operator evidence · 29 December 2026 · Astra · Steward.** For another unexposed reader, give them only the [player sheet](player.md) and their own fresh starting screen. Keep this report and the issue with the operator.

An uncoached AI reader directed a live McBotty client through an informed operator. They predicted both deliveries correctly, used one preview and one order change, and requested two separate batches. The first four bricks reached the second table. The next four filled the path with no further intervention. The protected stack stayed at home.

**The remaining ambiguity came after completion.** The [last Trip screen](05e.png) still said “Short 4 · Add 4 free stone” and offered a path anchor. The reader trusted the [paved path](05b.png) and declined to add more. The home order still aimed to keep 68 with 64 present. The shortage fits that stock target. Consider naming the target beside “Short 4” so players can distinguish a stock deficit from unfinished construction. This is one reader's usability observation. There was no observed loss or repeated send.

## Who controlled what

- The reader was a new AI session with no inherited conversation (`fork_turns="none"`). They [reported no prior exposure](01.txt). The only initial game materials were the exact sheet and [00.png](00.png). Procedural instructions allowed viewing specified frames and writing a record only. The boundary was by instruction within a shared environment. No repository, issue, game logs, operator readings, answer key or feedback were provided. Later turns got only the resulting screens and file instructions.
- I knew the solution from earlier work. I staged the workshop, opened Trip and executed the reader's exact requested clicks and supplies. I controlled the camera, menu navigation, wait times and probes. The screenshots include ordinary game messages from camera positioning. No advice or interpretation went back to the reader.
- This was live proxy play. The reader chose the actions but did not operate the client directly or see continuous motion. Starting on Trip bypassed discovery of the tab. Independent human hands-on use remains open. No new test of the untouched default, Undo, Recall, restarts, multiplayer, unloaded work or delivery time.

## Decision record

Times are UTC. Each text file is the reader's unedited record. [Seals](seals.tsv) give file times, operator seal times and SHA-256 digests. The first prediction and intended input were sealed at **21:21:45.679** and [committed before acting](https://github.com/zekenaulty/Coppermine/commit/9eb7044e356f21b1f09ed0a2df4c0d8e31bd82e7) at **21:21:54**. The first click was at **21:22:02**.

| Screen available to reader | Record made before proceeding | Next action executed |
| --- | --- | --- |
| [Fresh Trip](00.png) | [01](01.txt) predicted paving if untouched and wanted the other outcome. Guessed the conversion yield and which table was the port. | 21:22:02 · If I send first |
| [Changed preview](02.png) | [02](02.txt) saw the split change while Live still favored the path. | 21:22:26 · Queue 4 once · then pave |
| [Live order and tooltip](03.png) | [03](03.txt) predicted delivery and four gaps. Learned the cancellation boundary from the tooltip. | 21:23:13 · Four plain stone |
| [Workshop](04a.png) · [path](04b.png) · [second table](04c.png) · [home](04d.png) · [Trip](04e.png) | [04](04.txt) identified the four delivered and predicted paving next. | 21:27:12 · Four plain stone, same settings |
| [Workshop](05a.png) · [path](05b.png) · [second table](05c.png) · [home](05d.png) · [Trip](05e.png) | [05](05.txt) distinguished visible results from inferred placement. | Trial ended at the reader's request |

## Physical checks

| Settled sample | Home bricks | Protected | Second table | Paved / gaps | Producer batches | Courier DU |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Before first supply | 64 | 64 | 0 | 0 / 4 | 0 | 24,000 |
| After first supply | 64 | 64 | 4 | 0 / 4 | 1 | 23,810 |
| Before second supply | 64 | 64 | 4 | 0 / 4 | 1 | 23,810 |
| After second supply | 64 | 64 | 4 | 4 / 0 | 2 | 23,810 |

The first in-transit sample showed four stone bricks outbound with ordinary delivery disabled. The second showed an empty docked courier. Charge fell by 190 DU on the first trip only. All settled samples had one protected stack, no other home stack, an empty docked courier, no outstanding worker inputs or products and repeat disabled. The Trip screens show zero paid. Eight plain stone yielded four bricks at the receiver and four in the path, in addition to the original 64.

[Events](events.tsv) records every mouse, keyboard, camera and supply action plus frame hashes from the starting frame through the final view. Times are action starts from the local log converted from UTC−06 to UTC. Mouse coordinates are GUI units. Only the two `reader` rows chose workshop controls. The other clicks reopened Production and Trip for observation. Waits are omitted. [Readings](readings.tsv) contains the 198 sequential probes with UTC response times. Each settled sample consists of two matching 24-query passes separated by 45 ticks. Each of the four cells was tested for both air and stone bricks. “Test failed” means that particular block was absent. Missing fields are shown literally.

## Reproduce as operator

1. Use the [neutral setup](../steward-818-neutral/README.md) at `e728d12cad96a7ea3ef90f7bbac03f93b641054c` in a new worktree. Use an unused disposable client name and free port. This run used `reader818`, port 27288, Java 21, MineClient Bridge 1.1.8+drag1, offline build and launch, English 1280×720, GUI scale 2, 4G heap, fresh Superflat seed 818.
2. Run [stage.py](../steward-818-neutral/stage.py) as documented. Require its preflight to pass and verify the starting figures on Trip. This run checked the inspected commission, personal assignment, two powered workers at 16 RPM, linked empty receiver, full charge, active Keep 68, zero paid and no raw input. Allow chat to clear before sharing the screen.
3. Preserve the reader's record and intended input first. For an informed replay only, use the sequence above and the [separate supply instructions](../steward-818-neutral/after-seal.md). Supply exactly once per request. Here the operator sampled cargo, phase and ordinary delivery after 140 ticks, waited another 120 ticks for the path view, repeated the settled checks and reopened both tables. For a fresh trial let that reader choose the inputs and timing.
4. Verify the original record locally from this directory with `sha256sum 01.txt`. Expect `c43f9157f753e36bee08a0fcab06c982a0b49cdb8dc4dc00072a0cb6d62f479f`. Compare the other text files with [seals.tsv](seals.tsv) and PNGs with [events.tsv](events.tsv).

**Build actually played** · `5a39fb4175a915d3a338cba0326ad4aa8c29432e` · JAR SHA-256 `705c038f2b91213c0642462dc4a91e46ffafcd4dc8a96137692348f0fce64348`. Compared to [#823](https://github.com/zekenaulty/Coppermine/pull/823) at `d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab` by Git tree, without a second launch. Both revisions have `coppermine/src/main` tree `3256450cdf21ca14531c027be0be2853526c3b69` and `tools/mcbotty` tree `6a6c11f945e091f40bc5e19925be08575d52ca99`. The following comparison returned no changes.

```bash
git diff --exit-code 5a39fb4175a915d3a338cba0326ad4aa8c29432e d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab -- coppermine tools/mcbotty gradle build.gradle gradle.properties pack.lock.json
```

Two world-creation requests timed out before successful staging. No reader inputs timed out. The game saved all dimensions and the process exited successfully. The bridge warned of an input-release timeout on shutdown after the save. No save or installation is included.
