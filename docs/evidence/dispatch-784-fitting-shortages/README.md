# Which fitting parts are missing?

Directed engineering evidence for [#784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8227583536). Keep separate from independent play. The parent commit contains the candidate. [checks.json](checks.json) records the source, local release jar digest, ten paired readings, button clicks and frame digests. The same belt ID was checked before redaction.

## Setup

Reused the isolated disposable Survival fixture from [the earlier refusal](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8227531952). The completed Tier III Pressing House, builder, installed pair and Brass Sheet filter were already present. No production run. Staged loose parts, barrel stock and position. Used the existing one-page worn belt and moved stock into Supplies through the belt screen. Two plain sheets stayed in the collection barrel throughout. No input or in-transit stock.

Crouch-used a book on the press in each case. Selected **How to**, **Fit 2 funnels** and **Yes** once each. The [offer](outside-cost.png) showed the full cost before confirmation. Each refusal ended with “Carry plain parts in your inventory or worn Work Belt.” At 1280 × 720 and GUI scale 2, even the longest response fit in three lines of unfocused chat without scrolling or clipping.

| Loose parts | Worn belt | Observed result |
| --- | --- | --- |
| 2 Brass Funnels, 2 Comparators | Empty | [Missing 2 Brass Sheets.](outside-answer.png) |
| None | Empty | [Missing 2 Brass Funnels, 2 Brass Sheets, 2 Comparators.](empty-answer.png) |
| 1 Brass Funnel, 2 sheets named Keep | 1 Comparator | [Missing 1 Brass Funnel, 2 Brass Sheets, 1 Comparator.](combined-answer.png) |
| 2 Brass Funnels, 1 Comparator, 2 sheets named Keep | [1 Comparator and 1 plain sheet](partial-belt.png) | [Missing 1 Brass Sheet.](partial-answer.png) |
| Same plus 1 plain sheet | 1 Comparator and 1 plain sheet | [Fitted two Precision Funnels.](exact-answer.png) |

Compared the client slots with server inventory and belt readings on both sides of every confirmation. Each refusal left the inventory and belt identical. The exchange spent two plain parts of each kind, emptied the belt and put the pair together in hotbar slot two. The book and named stack stayed intact. Neither port, the Depot nor either barrel changed during any action. No loose items within 32 blocks in any sample.

The separate focused GameTests cover a named comparator and an offhand spare, multiple shortfalls, split supplies, full-pack reuse, space for only one output and retry, and a belt with 128 sheets and saved controls. These cases use server fixtures. They do not measure human discovery.
