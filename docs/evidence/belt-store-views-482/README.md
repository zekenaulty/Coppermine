# The store gestures across drawer pages and filters (#482)

This is `tools/mcbotty/scenarios/belt_store_views.py` on main at `b50563fc`, run by McBotty in a cloud container with software rendering. It is a singleplayer Superflat world with seed 482, a survival player and the default storage key, Ctrl. The belt is fitted as in [belt-store-482](../belt-store-482/README.md). Its drawer then has two pages of 27 cells, and each cell holds up to four stacks, 256 logs.

[views.webp](views.webp) has one frame per step, left to right and top to bottom.

| Step | Result |
| --- | --- |
| Ctrl+Shift-click 26 different items | They take the first 26 cells of page 1 |
| Ctrl+Shift+double-click birch logs (10, 7 and 2) | All 19 go into page 1's last free cell |
| Page 1 shown and full: Ctrl+Shift+double-click oak logs (40, 30 and 6) | All 76 go into page 2's first cell |
| Page 2 shown: Ctrl+Shift+double-click new birch logs (12 and 5) | They join the birch logs on page 1, now 36. Page 2 still shows only oak |
| Filters hides Building, so no log shows: Ctrl+Shift+double-click new oak logs (50 and 9) | They join the hidden oak logs. The view stays filtered |
| Still filtered: Ctrl+Shift+double-click oak logs (64, 64 and 30) | 121 fill the cell to 256. The other 37 stay with the player |
| Reset the filters, then close and reopen the workbench | Every stack is in the same cell. Page 2 shows 256 oak logs |

The 26 other items keep their cells throughout, and the loose stack of 20 stone never moves.

[report.json](report.json) holds each step's cells and player totals. The bridge reports a cell's count only up to one stack, so its 64 for oak means "64 or more"; the frames show the real amounts.

This was singleplayer. It doesn't cover resync with a dedicated server, which #482 also asks for.
