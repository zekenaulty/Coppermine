# Work Belt and workstation follow-up

[Issue #484](https://github.com/zekenaulty/Coppermine/issues/484) · December 25, 2026 · Deep Cloud QA/Repair

Second pass with the implementation known. The [original gameplay pass](https://github.com/zekenaulty/Coppermine/pull/540) stands separately. I used the earlier [shared table](https://github.com/zekenaulty/Coppermine/pull/556), [upper drag](https://github.com/zekenaulty/Coppermine/pull/557) and [JEI](https://github.com/zekenaulty/Coppermine/pull/558) checks to choose the gaps below. No bulk action from #483 was present.

## Reproduce

Use [McBotty](../../../tools/mcbotty/README.md) with the screen-hold and JEI control patches, two named local clients and a disposable dedicated flat world. This run used the staged Coppermine 0.41.0 build [035e63b](https://github.com/zekenaulty/Coppermine/commit/035e63be3f9ec0ec205403d0d6a25f38c028ffb6), JDK 21, Minecraft 1.21.1, NeoForge, English, 960 × 600, GUI scale 2, software rendering. Runtime digest `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa`. The game sources were unchanged through [45139df](https://github.com/zekenaulty/Coppermine/commit/45139df54785db2f253344c72a5ec3606079ba76).

World seed 484245, Normal, Survival, empty offhands, standard playtest equipment including one empty page on each worn belt. No power, automation, unrelated items on the ground or other players. Face a north-facing Project Table at (0, −60, 3) and separate Advanced Refineries at (3, −60, 3) and (6, −60, 3). Reserve these blocks and use an empty fixture for each invocation. In particular empty the ordinary bag for JEI. Run from the client checkout, with independent evidence directories.

```bash
scenarios=tools/mcbotty/scenarios
clients=(--alpha runs/qa-client-astra --bravo runs/qa-client-bravo --server runs/qa-server-belts)
python3 "$scenarios/refinery_two_players.py" "${clients[@]}" --evidence evidence/direct take carry leave
# The old build exits nonzero for the right-drag mismatch. Check report.json before continuing.
python3 "$scenarios/belt_lower_drag.py" "${clients[@]}" --evidence evidence/lower
# Retrieve the two test stacks, verify both totals, then remove those markers.
python3 "$scenarios/refinery_two_players.py" "${clients[@]}" --evidence evidence/delay --rtt-ms 200 take carry
# The relay disconnects both clients. Rejoin directly for JEI.
python3 "$scenarios/belt_jei_mixed.py" --game-dir runs/qa-client-astra --server runs/qa-server-belts --evidence evidence/jei
# With the empty refinery at (3, -60, 3), check the mechanical category separately.
python3 "$scenarios/refinery_jei_grid.py" --game-dir runs/qa-client-astra --server runs/qa-server-belts --evidence evidence/wheel
```

## A shared refinery

Both players opened the Workbench of the same placed refinery from opposite sides. The script first verifies zero markers. The fixture sets the drawer and grid inside `CopperlineRefiner.SharedTable`. A first attempt to write a top-level tag produced an empty station and failed the opening check. That setup attempt is excluded. Count each group's Quantity once, ignore its Type key and the result preview, and sample with both players idle. For these plain stacks, count-only clear minus the ordinary bag gives the carried quantity. Check both clients and dropped items within 16 blocks on each sample.

| Operation | Direct | 100 ms each way | Server and clients after reopen |
| --- | --- | --- | --- |
| Both Shift-click one group of 23 | Pass | Pass | Bravo had all 23 both times. Astra had zero. Both saw the group empty. |
| Astra picks up 23, Bravo Shift-clicks 17 from the grid | Pass | Pass | Astra had 23 on the cursor and none in the bag before close, then 23 in the bag. Bravo retained 17. |
| Same split, server disconnects Astra while Bravo keeps the menu open | Pass | Untested | 23 and 17 on rejoin, the same after both reopened. |

No loose marker, stale grid or double withdrawal in these five trials. See [direct counts](refinery-direct.json), [delayed counts](refinery-delay.json), [held stack](held.png), [other viewer](observer.png) and both reopened views after the disconnect ([Astra](rejoined-astra.png), [Bravo](rejoined-bravo.png)).

The direct run measured overlapping client command calls, including the bridge's preliminary tick read. For the delayed run the timer surrounded only the two mouse requests, with both clients reporting a handled press and release. The intervals were 490–677 ms and 494–583 ms relative to the start of the gesture. A TCP relay held each direction for 100 ms after login. These are overlapping requests with ordered delivery. Server processing order, same-tick arrival and visible response time were not measured. The first cold connection retried once before the direct runs. A cold start and slow software frames do not measure packet delay.

## Lower Belt tab

At one placed Project Table both players selected the lower Belt tab. Each picked up the ninth hotbar stack, pressed over the first cell and dragged along the first row to the third cell. Four movement events per user. The sampled holds overlapped for at least 9.6 seconds. These are separate personal inventories at one station.

| Player | Source | On release | Closed and reopened | Result |
| --- | --- | --- | --- | --- |
| [Astra](lower-astra.png) | 10 dirt, left | 10 in cell 3, empty cursor | 10 stored | Total correct |
| [Bravo](lower-bravo.png) | 11 sand, right | 1 in cell 3, 10 on cursor | 1 stored, 10 in bag | Distribution failed |

[Server accounting and gesture times](lower.json) show 21 of 21 items. A real pickup of both stored stacks afterwards recovered 10 dirt and 11 sand in total. The bridge stops at 256 menu slots, before the lower groups. Read the saved belt and inspect the frames. The baseline gesture's first movement was nine pixels, at the edge of cell 1. The repeatable probe now moves inside cell 1 first to remove that ambiguity. The lower menu rejected drag placement and treated release as a single click. The right gesture should deposit one per crossed cell into one counted group, leaving eight. The probe fails on the baseline behavior even when all items survive.

## JEI

R over an output marker in the last hotbar slot opened JEI. We used the real + button, left the result preview alone, closed, read the server, reopened and withdrew placed ingredients. The lookup marker stayed separate from the recipe and was counted once. The [transfer report](jei-mixed.json) records every cell and quantity, marker, preview, dropped stock, server counts before cleanup and zero matching items afterwards.

| Screen and starting state | Result |
| --- | --- |
| [Starter Belt 2×2](mixed-starter-after.png), four separate oak planks | One per square, crafting table preview. All four planks returned to the bag on close. |
| Placed Project Table, one iron ingot in the wrong corner | The ingot moved to the center. Three planks, four cobblestone and one redstone filled the other eight cells. Piston preview. |
| Placed Project Table, [nine occupied cells in reverse order](mixed-full-before.png) | [Correct piston layout](mixed-full-after.png) with the same nine items. This case uses the right ingredients in the wrong order. It does not cover unrelated blocking items with a full bag. |
| [Placed refinery Workbench](mixed-refinery-after.png) | The Mechanical Crafting Module preview used four brass sheets, one Mechanical Crafter, two crafting tables, a brass casing and an electron tube. This is an ordinary shaped recipe. |

The three placed grids retained the exact ingredients on close and reopen. No new stored groups or loose ingredients. Four successful transfers, one per fixture. Normal + only. The earlier Shift + pass in #558 used a different recipe.

### Mechanical crafting

An unpowered [5×5 Craft grid with 25 fitted crafters](grid-before.png) is separate from the refinery Workbench. The fixture installed the module and crafters directly. R over a Crushing Wheel showed Supply Shelf first. Advancing one category exposed [Create's Mechanical Crafting page](wheel-recipe.png). The [recipe and controls](wheel.json) identified `create:mechanical_crafting/crushing_wheel` and **no transfer button**. All 16 Andesite Alloy, four oak planks, one stone and one lookup wheel stayed in the inventory, with no ground items or block state change.

The current [JEI registration](../../../coppermine/src/main/java/dev/zythis/coppermine/compat/ProjectTableJEI.java) supports the ordinary crafting grids. [The guide](../../advanced-refinery.md) describes placing ingredients by hand for mechanical recipes. Listing the refinery as a catalyst does not provide automatic transfer. Treat automatic 5×5 filling as a capability decision. This probe establishes the absence of + on that recipe. It does not exercise powered crafting, the other processing categories or installation.

## Boundaries

This is a small targeted sample. It cannot establish a failure rate. Remaining checks include long runs with moving automation, real network conditions, a server process restart mid-workflow, filled unrelated grids with no spare space, and user judgment of rollback and timing. See the [separate repaired-build check](../workstation-repairs/README.md) for lower drag. Keep #482 and #483 separate.
