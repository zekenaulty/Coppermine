# Which tanks can I fit?

Use an empty Copper Fluid Tank. A new fitting must have no `TankContent` field or the empty compound written by Create. An already fitted tank keeps its components, even when the workshop cannot interpret the contents. **−Tank** returns the last fitted tank first when the remaining storage can hold the pool. A tank's item data never supplies the pool.

[Player guide](../../advanced-refinery.md) · [Case and scope](https://github.com/zekenaulty/Coppermine/issues/692#issuecomment-8113520477) · [Locked writer samples](https://github.com/zekenaulty/Coppermine/issues/692#issuecomment-8113620938) · [Original saved machines](https://github.com/zekenaulty/Coppermine/issues/692#issuecomment-8113751004)

## Same offer, different result

Both clients held **Gauge 375** over the Advanced Refinery’s Fluids page. Each station began with Toolmaking, one plain tank and 1,125 mB of water. The command-supplied item had a custom name and `minecraft:block_entity_data` containing `{id:"create:fluid_tank",TankContent:{Fluid:{amount:375,id:"minecraft:water"}}}`.

| After attempting **+Tank** | Original, ticks 5261–5264 | Candidate, ticks 4009–4019 |
| --- | --- | --- |
| Sockets and water | 2/32, 1,125/21,000 mB | 1/32, 1,125/13,000 mB |
| Gauge | Installed. Recovered with **−Tank**. | Button disabled. Returned from the cursor to the original slot. |
| Readback | [Original frame](accepted.png) · [Server data](original.txt) | [Refusal frame](refused.png) · [Server data](candidate.txt) |

The water row, socket count and red hint are legible. The existing summary beside **Pool** runs out of space on both builds. Check the server data for components and cursor returns. The held item is absent from the bag while on the cursor. Returning it restored the exact inventory. The candidate also refused direct, legacy and conflicting contents. An empty compound fitted and came back once.

## Recovery and reachability

- **Ordered input** at x=48 used three one-item stacks, each with its own name. Direct 375 had `{amount:375,id:"minecraft:water"}`, Legacy 375 had `{Amount:375,FluidName:"minecraft:water"}` and Gauge 375 used the wrapper above. The original reader wrote Direct, Gauge, plain. The candidate retained Direct, Legacy, Gauge. Ejection stacked Gauge then Legacy 1 → 2 in their respective hotbar slots, with no other inventory change. [The last tank stayed fitted](guard.png) with 1,125 mB still in the pool. A count-only pair at x=52 loaded as two on both builds.
- **Control-pick and mining** at x=36 used one ordinary tank placed in Survival. A bucket put water beside it. We collected that source and supplied 1,000 mB to the controller by command. Creative Ctrl-pick copied the nested fluid to the item. The [readback](pickup.txt) begins in Survival and records the copy after switching back. A Survival diamond pickaxe on the same block dropped one plain tank, which stacked 1 → 2. This does not demonstrate a filled Survival drop. Both refinery **+Tank** and [Project Table Shift-click](table.png) refused the copy. Each inventory and machine matched after return.
- **Limits** include the existing 32 sockets and one item per socket. The reader preserves parseable Create tanks. It cannot reconstruct an item from a count or undo a prior write that discarded a component. No change to the removal guard. `Water` in a refinery readback is a compatibility view of the same pool. Do not add the two numbers. The server extracts omit the QA player identifier and redact the owner UUID in block data.

## Builds and reproduction

Disposable loopback dedicated servers, flat seed 692, Normal industry, Peaceful, English, McBotty at 1280 × 720 and GUI scale 2. Commands provided the original and candidate stations at y=−59, z=40, stock, water and positioning. Client input performed the inventory moves, button clicks and pickup. The menu tests used Survival.

| Pin | Play JAR SHA-256 |
| --- | --- |
| Original `4a7aa13b5060e154b16d9aea2e2d7e5c276b5ba8` | `a36f1b3f40f141290486de9ea2bad3e875a48030edd9c9460a1971b219ed8838` |
| Candidate `64555c777a43c19aebddbab42515cce151f3e656` | `65ee06003bf21b1bacd2e3de2ada3d54533794086295b9d6533ce62a6c9012ae` |
| Notice negotiation `56c268f690b14612f5d799262099c7d631345d78` | `7728a57f45d2156b9e2c9253196b584b71da157bae182c52fdee1d07fd507e86` |

The candidate used the previous notice version. [Joining the v3 server from that v2 client](mismatch.png) stopped before entering play, naming only `coppermine:station_notice`. Update both peers together.

[Five GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/TankAdmissionGameTests.java) cover actual Create controller serialization, ambiguous data, ordered recovery, real table mining and placement, stale equipment output, both station menus with Belt storage visible, and portable workshops. Before the change two focused checks failed with “Accepted or changed Gauge 375” and “Installed tank reordered or replaced during reload”. The same checks passed with the new reader. [Focused run](https://github.com/zekenaulty/Coppermine/issues/692#issuecomment-8113911003).

### Matching v3 client and server

Run [tank_admission.py](../../../tools/mcbotty/scenarios/tank_admission.py) against a fresh flat 692 fixture. We cleared the QA starter kit and used a new site at 40, −60, 128 after correcting the setup height and waiting for the buttons to synchronize. The script supplies the full named controller format, including Boiler and Window, in the hotbar and beside a plain installed tank. Compare all six [server snapshots](station.jsonl) with the [carried item](cursor.png) and [Shift-click notice](shift.png).

- Tick 10,039 → 10,096. Offering the new Gauge left **+Tank** disabled. The machine and inventory matched after returning it to the original slot.
- Tick 10,137 → 10,176. A plain tank fitted as the third, then came back. The old Gauge returned next, stacking 1 → 2. The last socket was guarded.
- Tick 10,338. Shift-clicking the pair left both in place. The notice above the tooltip read “Use an empty Copper Fluid Tank.” All six checks found 1,125 mB of water and no loose items.

[Independent replay on a stopped save](https://github.com/zekenaulty/Coppermine/issues/692#issuecomment-8114359146) used matched candidate peers. It compared 13 saved records, repeated four original injections and moved one packed refinery in Survival. One returned controller stacked with its refused twin. One bucket plus 125 mB left in the refinery accounted for all 1,125 mB in the pool.
