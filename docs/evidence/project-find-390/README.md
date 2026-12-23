# Project Table Find memory in a client (#390)

`tools/mcbotty/scenarios/project_find_memory.py`, run on `8a90ec25`. That is main `a751dd72` plus #491's change, which only touches the Hub; the Project Table code is main's. The world is Superflat, seed 390. A placed Project Table at (0, -60, 3) has a Barrel Drawer holding oak log, oak planks, stone, birch log, dark oak planks and cobblestone.

[find-memory.webp](find-memory.webp), left to right, then down:
1. **Find "oak"**: Oak Log, Oak Planks and Dark Oak Planks, "3 hits".
2. **Reopened** after closing the table and adding oak saplings to the drawer by command. The search is back and covers the saplings: "4 hits".
3. **Right-clicking the field** clears the search. Find stays open and focused, and the whole drawer shows.
4. **After Find "oak", Save and Quit, and rejoining**: the table opens unfiltered with Find closed. After a clear, close and reopen it also opens unfiltered (in report.json).
5. **The belt's own workbench, Find "oak"**: a Work Belt fitted with a Project Table and a Barrel Drawer at the placed table, then used from the main hand, opens the same belt-workshop table E opens when the belt is worn. The drawer holds oak log, oak planks, stone and birch log, and Find leaves the two oak stacks.
6. **The belt's workbench reopened**: the search is back.

Also in [report.json](report.json):
- **Item sides and back.** More… > Item sides hides Find. ‹ Tasks > Workbench brings it back with the same three oak items.
- **JEI's search stays independent.** JEI's item list stays at page 1 of 25 while Find holds "oak".

**The JEI recipe view round trip** ([jei-round-trip.webp](jei-round-trip.webp), [report-rerun.json](report-rerun.json)), rerun on main at `c39ec252`. With Find holding "oak" and unfocused, R over JEI's ingredient list opened JEI's recipe view. Escape returned to the table with Find still open, still "oak" and still the three oak items. An earlier version of this README said McBotty couldn't do this and blamed JEI's handling of the bridge's cursor. That was wrong: JEI answers the bridge's pointer.
- Over a slot of the table's own menu, R is Coppermine's sort key (`SortShortcut`), so the earlier R over a drawer slot only sorted the drawer.
- JEI keeps R over its own list, which is where a player reaches it from this screen. The earlier attempts there probably missed the list. [report.json](report.json)'s `jei_not_driven` keeps that record.
- The rerun points inside the list's grid, near its right edge.

**Stocking the belt's workbench uses Ctrl+Shift-click.** A plain Shift-click there moves between the hotbar and the backpack, by design since #132. The rerun stocks the drawer with Ctrl+Shift-click and gets the same result as above: Find "oak" leaves the two oak stacks, and the search is back on reopening.

**Right-click and the tooltips in the combined belt view** ([right-click-and-tips.webp](right-click-and-tips.webp)), in the same rerun, with "oak" remembered:
- **The Find field's tooltip** ends "Right-click to clear."
- **The Find button's tooltip** says Ctrl+F over the drawer opens Find and selects the search text. It also says right-clicking the field clears it, and that each table keeps its search until you clear it or log out.
- **Carrying a picked-up stack of 8 cobblestone,** right-clicking the field cleared the search. The stack went back to its slot whole, and no item was dropped.
- **Right-clicking the field** (with "oak" typed again) cleared it, kept Find open and focused, and brought back the whole drawer. Closing and reopening opened it unfiltered.
- **Right-clicking a backpack stack** outside the field still picked up half (4 of 8), as usual.

**Found along the way.** Fitting a part to a belt in survival prints "Fitted Air to your Work Belt.", because the part is consumed before its name is read. It's reported separately.
