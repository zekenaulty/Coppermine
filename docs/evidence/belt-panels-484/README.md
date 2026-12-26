# Belt pages, filters and window size (#484)

McBotty on main `4d32e664` in a Linux cloud container, 1280x720, GUI scale 2, single player. `belt_panels.py` passed 15 of 15 rows (`panels.json`). The worn belt held 34 kinds of item on two pages.

| Check | Result |
| --- | --- |
| Click the scrollbar's track, or turn the wheel over it | the Workbench drawer changes page each time |
| Click the track with an item on the cursor | the page stays, and the page arrows are grey |
| Click the track on Engines' lower Belt tab | the page changes (`lower-second`) |
| Filters, Building: only, then hide, then Reset | 27 blocks, then the other 7 items, then everything |
| Close and reopen the screen with a filter on | the filter is still on |
| Escape with the filter panel open | only the panel closes |
| Carry a stack, grow the window to 1600x900 and shrink it back | the stack stays on the cursor (`carry-1600`) |
| Then close the screen | the stack is back in the belt and the bag is empty |

- **Lower Belt tab:** judged from the frames, because the bridge can't read its cells.
- **Not checked:** dragging the thumb, which was [checked later](../belt-drag-553/README.md). Also the Belt task's own filter panel, hiding a whole mod, other GUI scales and networked play.
