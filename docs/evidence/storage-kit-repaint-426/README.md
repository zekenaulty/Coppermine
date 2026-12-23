# #426 a finished kit repaints the container it upgrades

McBotty upgraded placed containers with storage kits and checked their look before, right after, and after a save-and-quit reload. The scene is `tools/mcbotty/scenarios/storage_kit_repaint.py`: Creative Superflat, window 1280×720, GUI scale 2. The build has the same storage and finish code as main (#477).

## Scene
Four containers stand in a row. The camera faces south, so A is on the right:

| | Placed as | Then | Expected |
|---|---|---|---|
| A | Copper barrel with items in its first and last slots | bronze Iron kit | bronze hoops, Iron Barrel, 54 slots, contents kept |
| B | Copper chest, the same items | bronze Iron kit | bronze trim, Iron Chest, 54 slots, contents kept |
| C | Iron barrel, items in slots 0 and 53 | plain Gold kit | Gold's own look, Gold Barrel, 81 slots |
| D | bronze Iron barrel, placed from its item | — | the direct-craft look, to compare with A |

## Frames
- `row.webp`: the row before the kits, two ticks after the last kit, and after Save and Quit and rejoining the world.
- `opened.webp`: A, B and C opened after the reload.
- `report.json`: each container's saved items before and after, and the screen titles.

## Results
- **The look changes at once.** A and B show bronze in the first frame after the kit, with no reload and no block update needed. The barrel's hoops come from its model data, which #477 refreshes when the finish changes.
- **Kit and direct craft match.** A, upgraded with a bronze kit, matches D, a bronze Iron barrel placed from its item.
- **A plain kit gives the tier's own look.** C took Gold's look, with nothing kept from Iron's.
- **Contents are kept.** A and B became Iron containers and C a Gold one. Their saved items were identical before and after.
- **A reload changes nothing.** Every look and every container survived Save and Quit and rejoining.
