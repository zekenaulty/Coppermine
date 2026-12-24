# JEI's + button on the Work Belt (#555)

Clicking JEI's + from the belt's Workbench works. It fills the grid exactly, uses the belt's items before the bag's, and returns to the same page. All 8 checks passed in each of three runs: GUI scale 2 (`scale-2.json`), GUI scale 3 (`scale-3.json`), and scale 2 on a dedicated server (`server.json`). No game code changed.

Scale 3 ran in a 1920×1080 window and scale 2 in 1280×720, so the layout is the same size in both; only the scaling differs. A smaller window at scale 3 was not tried.

The client was built from commit `2342598f`, whose game code is the same as main `b493a439`. JEI is 19.76.1.484. The bridge was `d825eb5` with both patches from `tools/mcbotty/bridge/`. The script is `belt_jei.py`.

## Why McBotty couldn't press it before
- **It couldn't find the button.** JEI draws its own buttons, so the screen lists no widgets at all.
- **Its click never reached JEI.** `mouse click` calls the screen directly, past the input events JEI listens for. With the mouse on the +, JEI showed its tooltip, but the click did nothing. A press through Minecraft's own mouse handling worked the first time.

The button itself was never at fault. `Session.press` and `jei.py` now cover both gaps ([how to use them](../../../tools/mcbotty/README.md#clicking-what-a-mod-draws-itself)).

## Transfers
The recipe was picked by its id while several with a + were on screen. Counts were read after the click, and again after closing and reopening. On the server, the player also left and rejoined in between.

| Planks | Recipe | Click | Grid | Left over |
| --- | --- | --- | --- | --- |
| 20 in the belt, supplies on page 2 | Sticks | + | 1 in each of 2 cells | 18 in the belt |
| 20 in the belt, supplies on page 2 | Sticks | Shift and + | 10 in each | none |
| 4 in the belt, 8 in the bag | Oak stairs | + | 1 in each of 6 cells | 6 in the bag |
| 4 in the belt, 8 in the bag | Oak stairs | Shift and + | 2 in each | none |

Every plank was accounted for in the grid, belt or bag, so none was left on the cursor. The Workbench came back on the page it was on. `split.webp` shows the third row before, with the mouse on the +, and after. `trace-split-shift.json` is the input for the fourth.

## When it can't transfer
`refused.webp` shows the first two and Engines.

| Case | The + | Clicking it anyway |
| --- | --- | --- |
| 5 planks, one too few for stairs | greyed out: "Missing Items" | JEI stays open, nothing moves |
| The grid is pinned | every + greyed out: "Unpin the current pattern to lay out a different recipe." | JEI stays open, nothing moves |
| JEI opened from **Engines** | not there, only the bookmark button | not applicable |

Engines has no crafting grid, so no + there is expected. The earlier audit's missing button was this, not a fault.

JEI lists what you can craft now first. A recipe that is short of something moves to a later page, which `jei.turn_to` handles.

## Not covered
Recipes with a mix of ingredients or tags, a full grid before the transfer, the starter belt's 2×2 grid, placed tables and refineries, the refinery's own recipes, and real network latency.
