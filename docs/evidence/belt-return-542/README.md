# A held belt stack returns to the belt (#542)

McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player. `belt_carry.py` starts each row with 64 dirt in the belt. Results are in `carry.json`, grouped by build.

| How the carry ends | Where the 64 are afterwards |
| --- | --- |
| Escape, bag empty or full | all in the belt |
| Wheel, then Escape | all in the belt |
| Right-click outside | one dropped, 63 back in the belt |
| Left-click outside | all dropped |
| Another dimension | all in the bag |
| Belt taken away by command | all in the bag |
| Death, with keepInventory on or off | all dropped, as before |

- **Builds:** all Workbench rows ran on `2275ee65`. All Engines rows, and three Workbench rows again, ran on `cfa36420`, which has the review fix. Later commits change only a test and these notes.
- **Frame:** `full-bag-before-escape.webp` shows 64 dirt held over its cell with a full hotbar.
- **GameTest:** `closingReturnsHeldBeltStockAndOnlyThatStock` covers merged stacks, stacks from the bag, a full belt and a removed belt on three screens.
- **Not checked:** networked play and dragging. Drags were [checked later](../belt-drag-553/README.md); McBotty couldn't drag inside a screen then, so `spread` and `ones` in `carry.json` were a press and a release, and an earlier version of this page was wrong to call them drags.
