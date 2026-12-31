# Builder’s Wand repair in Survival · #895

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Directed engineering check in an isolated, disposable McBotty client. Keep separate from independent players. The implementation is at [ee6cd6acad2a](https://github.com/zekenaulty/Coppermine/commit/ee6cd6acad2a51d1bd4e6893fe2819663304caaf). This branch adds evidence only.

## Setup

I staged a flat world, a plain Project Table without a Toolmaking Module, an anvil, 30 levels, the camera positions, two stopped rows with space for three and five placements, and the following inventory. The builder had eight stone bricks in the backpack, five in a worn Work Belt, four copper nuggets and three copper ingots. Both wands used existing components. The first was set to Stone Bricks, Line, 498 placements, one durability left. The other was set to Oak Planks, Column, 2,017 placements, zero durability left.

The builder used the normal Survival use key, Equipment slots and anvil. I took the actual results, quit the client, started the same packaged JAR again and opened the same save. I reopened Equipment, collected the full repair, reopened it again to read the workpiece, and tried the previously refused row.

## Observed

| Check | First wand work | Durability left | Belt / bag bricks | Loose copper on player |
| --- | ---: | ---: | --- | --- |
| [Before](before.png) | 498 | 1 | 5 / 8 | 4 nuggets and 3 ingots |
| [Final Line](last-use.png) | 501 | 0 | 2 / 8 | unchanged |
| [Two further uses](refused.png) | 501 | 0 | 2 / 8 | unchanged |
| [Equipment](partial.png) | 501 | 85 | 2 / 8 | 3 ingots |
| [Second wand on anvil](anvil-quote.png) | 501 | 85 | 2 / 8 | 2 ingots |
| Cold restart | 501 | 85 | 2 / 8 | 2 ingots |
| [Full repair](full-quote.png) | 501 | 384 | 2 / 8 | 3 nuggets |
| [Five more blocks](built.png) | 506 | 383 | 0 / 5 | 3 nuggets |

The [worn tooltip](final-tooltip.png) shows Grade II, 501 placements, Line, Stone Bricks, the material and both locations. The [reopened bench](wand-ready.png) asks for copper. The second wand kept Grade III, 2,017 placements, Column and Oak Planks with 96 durability left after the anvil and restart. The first kept its grade, work, selection and mode through the [full repair](mended-tooltip.png) and could [preview the second row](retry.png) again.

For an unobstructed HUD check after this run I supplied a third wand set to [Single at 499](clean-before.png) with one point left, waited for command text to fade, placed one real brick and tried again. [Last use](clean-last.png) and [refusal](clean-refusal.png) show one persistent warning. The third wand reached 500. The first two remained unchanged.

## Reading the measurements

[checks.json](checks.json) includes the JAR digest, frame ticks and hashes, client stacks, server reads and input/material/result slots. Damage in this file runs from 0 to 384. Remaining durability is 384 minus damage. The server rows begin with the command feedback flag and inventory including belt stock. The next eight predicates test stone bricks at y=81, x=1 and z=0…2, then x=4 and z=0…4. The last predicate tests for loose items within ten blocks. “Test failed” in these command reads means the queried block or entity was absent, as expected for unbuilt cells and the drop check. The separate HUD placement at (10, 80, 0) is outside both measured rows.
