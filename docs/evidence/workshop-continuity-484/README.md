# Can I resume the same workshop task?

[First pass](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8138400204) · [Fresh player's notes](notes.md) · [Input order](inputs.jsonl) · [All 214 capture records](captures.csv) · [Controlled follow-up](controls/trials.jsonl)

A new tester played a Survival workshop, then returned for free exploration. The fixture operator and the tester were separate. The player had the #484 first-pass tasks, launch details and ordinary mouse and key inputs. I had prior implementation experience. I checked their sealed observations before reading previous findings or running the directed checks below. To verify the original note bytes, run `gzip -dc notes.md.gz | sha256sum` and compare with [the seal](notes.sha256). The readable copy trims trailing whitespace. The frame index marks the 15 archived stills. All seven clips are from the isolated game window. Reading and automation pauses preclude human timing claims.

## What the player could resume

| Task | Observed | Remaining question |
| --- | --- | --- |
| Engine and tank | [Took a complete mill from Belt and installed it](install.mp4), [added one tank](tank_after.png) and [filled from Belt](lava.mp4) inside the panels | The engine was staged. Did not craft a complete advanced mill from scratch |
| Missing ingredient | Looked up Red Alloy Wire in JEI, used bag copper and belt redstone, then [crafted a generator](gen_craft.png). A separate fueled generator was mined and installed | [Refueling hint](gen_row.png) took several detours. Eject and refill of that installed unit untried. No kiln ignition |
| Worn versus placed | E used the belt as upper storage. Placed station allowed a lower Belt view. No mobile Item sides found. [Mobile mill eject](free_mobile.mp4) returned to Inventory even with Belt visible | Reopening another panel sometimes required scrolling back. Direct same-menu switches and different menus need separate tests |
| Gear and page 5 | Split 8 of 15 brass, [swapped belts](belt_swap.mp4), saw distinct stock, [restored on page 1](belt_restored.png) and retrieved 4 of the remaining 7 after four page moves | Identity change may justify reset. Old contents did not leak into the new view |
| Full destination | [Two retries](full.mp4) left 112 sand in the belt. After making room, 64 moved and [48 remained](full_recovery.png) | Tester saw no refusal feedback. This was ordinary Shift, separate from #482 and #483 |

## Follow-up on the same graphical release

[93dbd3df](https://github.com/zekenaulty/Coppermine/commit/93dbd3df52da904ec117941215fc1353ebfea7da), Java 21, flat seed 484414, dedicated loopback server, 1280 × 800, GUI scale 2. The operator supplied a five-page belt, placed Project Table at (37, −60, 128), Advanced Refinery at (40, −60, 128), both with five pages, spare gear and supplies. The station and worn storage started with 15 brass sheets each in group 134. See the [notes](notes.md) for actions and limitations.

**1. Wrong edit target.** [First sighting](free_sides_reset.mp4). In More → Item sides on the Project Table, choose Belt page five and set Top to Input. Wait without opening JEI. Selection held for 57 ticks. Then R on the lower right brass stack, Escape. Every non-Front face returned to Front, including a second Top trial. Front itself stayed Front. The last Belt page stayed selected. No policy changed from viewing a recipe. One subsequent Output click wrote `{top: "input", front: "crafted_output"}` to the table's `TableItemSides`. Restored both faces to Store.

| Before | JEI | Return | Next click |
| --- | --- | --- | --- |
| [Top Input](controls/top-before.png) | [Brass recipe](controls/top-recipe.png) | [Front Store](controls/top-after.png) | [Front Output](controls/next-output.png) |

**2. Icons without controls.** [First sighting](components.mp4). Open Components with an empty cursor. The Project Table showed no Eject buttons and disabled paging for both 129 and 122 ticks. [After waiting](controls/table1-wait.png), clicking All [populated four rows](controls/table1-filter.png). The running refinery also [started blank](controls/refinery1-open.png) on both measured opens, then [populated without input](controls/refinery1-wait.png) within the wait. The difference matters when recreating this on a quiet station.

The directed checks used the client's visible widgets plus the server's stored face policy. The [control log](controls/trials.jsonl) records game ticks, selection, stored policy and visible Eject button counts. Zero Eject controls does not establish a missing physical component. This is a focused #484 handoff. It does not settle the rest of the interface audit or the owner's playthrough.
