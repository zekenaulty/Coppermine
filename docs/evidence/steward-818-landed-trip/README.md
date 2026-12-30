# One unprompted Trip visit and two returns · #818

**One fresh AI player found Trip, tested Undo and stopped after eight stone.** They understood that four more stone were needed for the path after the first delivery. After paving they read the remaining four as a stock target. They expected to see both jobs when they opened Production. Discovering the comparison took **16 further requests** after Orders appeared. There is no evidence that the new footer caused the choice.

Steward · informed operator · 29–30 December 2026 UTC · [assignment](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8203566936) · [landed #831](https://github.com/zekenaulty/Coppermine/commit/e42f02c62b7bc5ec2a26d690468cb0be1c0aed46)

The clean build at `e42f02c62b7bc5ec2a26d690468cb0be1c0aed46` matched [published metadata](https://github.com/zekenaulty/Coppermine/blob/builds/versions/0.41.0/e42f02c62b7b/build.json) for 0.41.0, including 12,398,604 bytes and SHA-256 `13d9752e3ea269e4c9b1acb4a23830e969517024dc794cfa3022296a91169c46`. I verified the JAR open in the game process. The existing [GameTests](https://github.com/zekenaulty/Coppermine/actions/runs/52637304000) and [build](https://github.com/zekenaulty/Coppermine/actions/runs/52639530702) succeeded before handoff to the player.

## How the choice surfaced

[Start](start.png) was the ordinary Station screen, in English at 1280×720 and GUI scale 2. The player read the partly obscured construction line, guessed the path would take all four and guessed a pause might keep diverting later batches. They could not identify the stack of 64 with confidence. [Original prediction](01.txt) was sealed at 23:50:27.306 UTC on 29 December 2026 and [committed](https://github.com/zekenaulty/Coppermine/commit/3f1313b72aa38c3c13578aabfb506500af7a64a2) before input opened. Their intended first click and actual first click matched.

| Request | What was available on the screen | What the player did |
| --- | --- | --- |
| [1](f002.png) · 23:50:48 UTC | Production showed Orders, one running 64/68 order and a Trip tab. The guidance itself was absent. | Clicked Production at (762,101), then [hovered the order](f003.png). They expected both jobs here. |
| 3–16 | [Schematic Table](f007.png), then an [empty second table](f011.png) with [Production unavailable](f012.png) | Opened the first by mistake, tried Production at the second, then returned to [the original Production tab](f017.png). No changes to the order or supplies. |
| [17](f018.png) · 23:52:38 | First Trip view. “Port stock now · arrival time unknown” was visible below the comparison. | Opened Trip unprompted. They identified both jobs here, inferring which table “port” meant. |
| [18](f019.png)–[19](f020.png) | Preview showed path 0, port 4. Live still gave path priority. | Tried the send-first preview and hovered the action. |
| [20](f021.png)–[23](f024.png) | The first queue changed Live and showed the start of the pickup line. The Undo tooltip covered its end. Moving off the button at 23:53:24 exposed “Pickup · stay <128 blocks from plan” in full. | Queued once, [undid](f022.png), [queued again](f023.png), then moved the pointer away. They used Live to tell that undo worked even while Preview still showed port 4. |
| [24](f025.png) | World view showed four left and the supply request. | Closed the menu and [asked for the first batch](02.txt). They predicted one delivery, then paving on the next batch, replacing their original pause hypothesis. |

Trip was visible as a tab about **110 seconds** before it opened, with 15 intervening requests. Opening Trip took 111 seconds from the first input. The first stock guidance appeared 167 seconds after the starting frame, including reading and sealing time. These are recorded frame times, including AI and bridge latency. They do not measure human reading speed or attention. The player cited the post-pickup Recall tooltip. They did not mention the distance in their pre-supply account. Staying nearby cannot establish whether they understood the limit.

## What the player thought was still owed

**After four stone.** The player wrote that “at first glance it looked as if nothing had happened.” They saw the [unchanged message](f026.png), [stack](f027.png) and [order](f028.png). On request 28 they went back to [Trip](f029.png) and read “Port · 4 here · Repeat off” and “Live · Port supplied · path next”. They also noticed the missing queue button. They checked [four bricks at the other table](f032.png), the [blue outlines and the four-left counter](f041.png). They inferred crafting and delivery, explicitly saying they had seen neither happen. The unchanged supply request then made sense to them. [Their second prediction](03.txt) expected four more stone to close the gaps with no second send, citing Live and Repeat off. No further priority input.

**After eight stone total.** The [same view after supply](f042.png) lost the outlines and counters. The player saw paving, [four at the receiver](f048.png) and [64 at home](f051.png) with [no loose input](f052.png). The [Artisan Golem](f050.png) still asked for four stone, and [Orders](f053.png) still showed 64/68. Surprised, the player opened [Trip again](f054.png) on request 53. They quoted “Short is for your Keep target.” They also hovered the [path row](f055.png), exposing a distance and inspection tooltip. [Their final account](04.txt) treats the shortage as restocking, infers a single delivery and finished paving, and declines more supply. They expressly did not see placement or inspection.

The stock footer rendered on all three visits. The player never hovered the port or Paid rows. The player reported current port counts but never explained the arrival-time caveat or the precise range. None of their frames showed the in-transit Paid text. The Keep explanation they credited is distinct from the changed footer. Preserve those limits when interpreting the decision to stop.

## Private checks

Each row summarizes two identical passes of 24 queries separated by at least 45 ticks. The four path cells were checked for both air and stone bricks. The home table contained only the reserved stack at every boundary. The courier was docked, empty, with repeat off, and the workers had no pending material at those boundaries.

| Boundary | Home bricks | Other table | Gaps | Newly paved | Courier DU | Producer batches |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Before first | 64 | 0 | 4 | 0 | 24000 | 0 |
| After first | 64 | 4 | 4 | 0 | 23810 | 1 |
| Before second | 64 | 4 | 4 | 0 | 23810 | 1 |
| After second | 64 | 4 | 0 | 4 | 23810 | 2 |

First mid-run sample showed four stone bricks outbound with repeat off. Second showed an empty docked courier with repeat off. The eight introduced stone account for the four bricks at the receiver and four placed bricks. No further charge loss or increase in receiver stock appeared. These observations cover the staged loaded interval only.

## Who did what

One new AI player with no inherited conversation (`fork_turns="none"`) reported no previous exposure. They got the unchanged [sheet](player.md), their own frame, recording directions and then ordinary direct controls. No issue, source, operator diagnostics, suggested destination, answers or other tester’s frames were supplied. Isolation used a fresh context and explicit access restrictions in a shared environment. The input bridge itself accepted only basic inputs and screen requests. This was a staged direct AI observation. It cannot establish human performance, a causal effect of the wording or unobserved prior model knowledge.

Steward was informed. I staged one disposable local client, sealed records, introduced exactly four plain stone per explicit request and measured privately with input locked. Only the player navigated after the start. They got still frames on demand after each input. Chat had time to clear before controls reopened. This procedure hides the transfers themselves from the player. It does not test spontaneous interpretation during flight.

- [Operator reproduction and pins](operator.md) · [Stage and package output](preflight.txt). Two setup mouse timeouts during world creation preceded successful preflight in this same client. Neither was a player input. No earlier build, order-row prototype or second reader.
- [Literal requests](inputs.txt) · [request to PNG map](order.tsv) · [bridge events, supplies and PNG hashes](events.tsv) · [private queries and responses](readings.tsv). Frame numbering starts at f002 because a locked preflight request returned no frame. Times in the action log have one-second resolution. Settling waits are omitted from the event list. Walk requests include the duration in ticks.
- [Original record times and SHA-256](seals.tsv) · [input windows](windows.tsv). The first seal precedes unlocking. Each subsequent prediction precedes its supply. The final account was preserved unchanged.

The audit matched 55 player requests to 56 PNGs including Start, 63 mouse, key and look events, two supplies and 198 operator queries. No operator navigation followed Start. The close response reported success and zero raw keys released. All dimensions saved, then the bridge warned of a timeout releasing input at shutdown. The process exited successfully. [Lifecycle excerpts](lifecycle.txt) in local time (UTC−06) include the two setup timeouts and final close.
