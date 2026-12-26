# Dragging on the Work Belt (#553)

McBotty now makes real drags: one press, movement with the button held over several ticks, one release. Minecraft itself sends the screen its drag events ([how it works](../../../tools/mcbotty/README.md#dragging)). `belt_drag.py` used it on a worn refinery belt's Workbench. Everything passed at GUI scales 1 and 2, in a 1280×720 window. Nothing was lost, and nothing here changes the game.

The client was built from commit `2342598f`, whose belt and screen code is the same as main `8892349d`. The bridge was `d825eb5` with `screen-hold.patch`. `scale-1.json` (13 of 13) and `scale-2.json` (14 of 14) hold every row. The timeout check was added after the scale 1 run.

## A carried stack over several cells
Each round starts clean with ten dirt carried. Cells and the carried rest were counted after the release, then again after closing and reopening the screen.

| Dragged over | Left button | Right button |
| --- | --- | --- |
| Four crafting cells | 2 in each, 2 still carried | 1 in each, 6 still carried |
| Four bag cells | 2 in each, 2 still carried | 1 in each, 6 still carried |
| Three empty supply cells | all 10 in one of them | 3 in one of them, 7 still carried |
| Two crafting and two supply cells | 2 in each crafting cell, 4 in one supply cell, 2 still carried | 1 in each crafting cell, 2 in one supply cell, 6 still carried |

`held.webp` shows four of these with the button still down. The number on the last cell crossed is the carried rest, drawn at the mouse.

**Supply cells take a drag as one stock.** One item never fills two supply cells, so the whole share goes to one of those crossed. Two small things follow, neither of which loses items:
- **It can be any of the crossed cells.** Minecraft's client reports them in no fixed order, and the server uses the first it hears about.
- **The preview suggests otherwise.** While the button is down, each crossed supply cell shows its own item, without a count.

## The scrollbar thumb
Four pages of supplies, each with different blocks. The thumb was dragged down one page at a time, 40 pixels past the end, back up, and past the top.

- **It follows:** pages 1, 2, 3, 4, 4, 3, 2, 1, 1, each read before the release (`bar.webp`).
- **It stops:** released on page 3, it stayed there while the mouse moved on along the bar.

## Controls
- **Press and release without movement:** no drag event, and the gesture refuses to call it a drag.
- **A drag stopped half way:** the button comes up, the two cells passed keep one each, and eight stay carried. The next left and right clicks work.
- **A press nobody releases:** the bridge lets go after 30 seconds, and the next clicks work.
- **The screen closing under a drag:** the button comes up, all ten items are kept, and clicks work after reopening.

## Not covered
Dragging on the lower **Belt** tab, whose cells the bridge can't read. Double-click and drag together. Two players, or real latency. JEI's buttons were [checked later](../belt-jei-555/README.md).
