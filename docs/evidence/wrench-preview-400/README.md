# #400 the wrench's aim preview against what each click does

McBotty clicked all nine regions of three faces on three blocks with an Omni-Tool in explicit Wrench mode. Before each click it captured the preview; after it, the same view with the HUD hidden. It read the block's real state with `execute if block`. The scene is `tools/mcbotty/scenarios/wrench_preview.py`: Creative Superflat, window 1280×720, GUI scale 2, a build of main with #400's preview (#438, #439).

## Scene
- **Blocks.** A furnace facing north, an upright oak log, and oak stairs facing north (bottom half). Each is reset before every click.
- **Faces.**
  - The north side, from the floor.
  - The top, from the south edge of a glass post.
  - The bottom, from the floor with the block raised two blocks.
- **Aim.** Every click is aimed at the middle of its region with an exact yaw and pitch from the eye. On the stairs' top face, aims move onto the real surface. From the tall side, the back half hides all but a strip at the far edge of the lower step, so the far row is aimed into that strip.
- **Ctrl pass.** The furnace's and the log's side faces were clicked again in Smart mode with Ctrl held.

## Frames
Each sheet is one block and face: nine cells, laid out as the regions appear on the face. Each cell shows the preview, then the block after the click. Its label gives the region, the preview colour (from the frame's own pixels) and the state after.

| Sheets | |
|---|---|
| `furnace-side`, `furnace-top`, `furnace-bottom` | furnace, Wrench mode |
| `log-side`, `log-top`, `log-bottom` | log, Wrench mode |
| `stairs-side`, `stairs-top`, `stairs-bottom` | stairs, Wrench mode |
| `ctrl-furnace-side`, `ctrl-log-side` | Smart mode with Ctrl held |

`report.json` has every click: the hit point and its region, the preview colour and pixel counts, and the state before and after.

## Results
- **99 clicks, all on target.** 81 in Wrench mode and 18 with Ctrl. Every click hit the aimed block in the aimed region.
- **The colour always matched the outcome.** Of the 81 Wrench clicks, the 49 green ones turned the block, and the 9 amber and 23 red ones left it as it was:
  - **furnace:** 12 green, 5 amber, 10 red;
  - **log:** 23 green, 4 amber;
  - **stairs:** 14 green, 13 red.

  Amber marks a turn that leaves the block as it is, such as the centre of a furnace's front or the top of an upright log. Red marks a state the block can't take, such as a furnace facing up or stairs on their side.
- **Refused clicks leave the block intact.** After every red or amber click the block was in its starting state. Nothing broke and nothing dropped. The action bar says why, for example "Oak Stairs can't turn that way. Try another part of the face, or crouch-use to step through its directions."
- **Ctrl matches Wrench.** On all 18 side clicks, Smart mode with Ctrl held gave the same preview colour and the same result as Wrench mode.

## For the owner's judgement
- **Corners on a top or bottom face.** A corner tips the block, then swings it, both about the player's original axes. On a top face the second axis runs away from the player. So for an upright log, a corner gives the same result as the near or far edge (lying north–south), and the arrows show that. See `log-top.webp`.
- **A furnace's corners on a top or bottom face.** Neither edge of a corner can turn a furnace: the far and near edges would tip it to face up or down (red), and the side edges leave it facing north (amber). The corner composes the two quarter turns into one, which lands on a legal sideways facing (green). So the far-left corner turns it east and the near-left corner turns it west. See `furnace-top.webp` and `furnace-bottom.webp`.
- **A stair's top face from its tall side.** The far row lies on the lower step, and the back half hides most of it. Only a thin strip at the far edge can be aimed at from the usual stance. See `stairs-top.webp`.
