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

**Not covered: the JEI recipe view.** McBotty couldn't open it here. R over a drawer slot, and R or a click on JEI's own item list, left the table screen in place. JEI apparently doesn't see the bridge's cursor. Returning from JEI rebuilds the screen through the same `restoreFind` that reopening exercises, but that path is still unverified in a client.

**Found along the way.** Fitting a part to a belt in survival prints "Fitted Air to your Work Belt.", because the part is consumed before its name is read. It's reported separately.
