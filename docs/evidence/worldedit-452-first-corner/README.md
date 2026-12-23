# #452 first-corner marker: blind before/after captures

These are McBotty's first graphical check (#401, #447). Two Coppermine builds ran the same scripted scene in fresh, disposable clients:

- **before-454**: `a39d2a4f`, the main commit before #454.
- **after-454**: `5f43d03f`, the #454 merge.

The builds ran under random labels. The verdict below was written from the pictures and pixel diffs before the label mapping was opened.

## Scene
- **World.** Creative, Superflat, seed 452, created through the normal screens by McBotty's virtual input.
- **Setup.**
  - `sendCommandFeedback`, `doDaylightCycle`, `doWeatherCycle` and `doMobSpawning` set to false; time 6000; clear weather.
  - A stone pad at y 199 from x -4 to 4 and z -9 to 4.
  - One oak plank target at (0, 200, 0).
  - The WorldEdit wand in slot 1; `worldedit sel clear` and `worldedit sel show on`.
- **Camera.** At (0.5, 200, -3.5), facing south at pitch 0. The crosshair stays off the target, so vanilla's hover outline can't be mistaken for the marker.

## Frames
Every frame records the game tick before and after capture (`*-ticks.json`).

after-454's F0 and F4 were pixel-identical to before-454's, so only before-454's copies are kept.

| Frame | Step |
|---|---|
| F0-view | Before any selection, after a 300-tick settle. |
| F1-click | 5 ticks after a wand left click on the target's north face. |
| F2-view | Look east for 40 ticks, then back to F0's camera for 100 ticks. |
| F3-far | Teleport 4 blocks further back. |
| F4-cleared | `worldedit sel clear` from the far camera. |

## What the pictures show
- **Both builds** show the server's "Pos1 set to 0 200 0" in F1, so the selection happened in both.
- **before-454.** F2 matches F0 pixel for pixel (threshold 24/255), and F3 shows no marker. The lone first corner is invisible.
- **after-454.**
  - F2 differs from F0 in 606 pixels, all inside one box on the target: MazeEdit's small wireframe cube, centred in the block and drawn through its solid face.
  - F3 still shows the cube.
  - F4 matches before-454's F4 exactly, so clearing leaves no stale marker.

The blind verdict named after-454 as the build with the fix, and that was correct.

## Corner cases
Run with `tools/mcbotty/scenarios/worldedit_corner_cases.py` on `8a90ec25`, which has main's #454. The world is Superflat, seed 452, with oak targets at (0, 200, 0) and (2, 200, 0). [corner-cases.json](corner-cases.json) holds each case's chat.

The frames are taken looking level from (0.5, 200, -3.5), so the crosshair is off both targets. Facing south, the block at x = 2 is on the left. [corner-cases.webp](corner-cases.webp) shows:
- **A, pos2 first with the wand's right click:** the small red cube inside (0, 200, 0).
- **B and C, `worldedit sel pos1 0 200 0` and `sel pos2 0 200 0`:** the green and red cubes in the same place.
- **D, pos1 moved to (2, 200, 0):** the green cube moves there, and nothing stays at (0, 200, 0).
- **E, a lone corner can't be used for a region edit:** `worldedit set minecraft:glass` answers "Selection incomplete. Set selection points first.", and both oak blocks remain.
- **F and G:** `sel show off` hides the cube, and `sel show on` brings it back.
- **H, pos2 added at (2, 201, 2):** the normal inclusive box. `sel size` reports "3x2x3, 18 blocks … from 0 200 0 to 2 201 2", and both corner cubes show.
- **I, both corners on (0, 200, 0):** a one-block box, "1x1x1".
- **J, after `sel clear`:** nothing left.

In [polygon-convex.webp](polygon-convex.webp) the points are clicked with the wand on the stone pad and framed from above:
- **Poly**, at (-3, 199, 1), (3, 199, 1), (3, 199, 4) and (-3, 199, 4). Each point gets a small yellow cube, and cyan lines join them in click order. The first point, on solid stone, shows from the first click. `sel point close` adds the closing edge and the prism: "7x1x4, 28 blocks".
- **Convex**, the same four points plus a fifth on top of the oak at (0, 200, 0). Orange cubes and lines appear in click order. After closing, the hull is a pentagon taking in the fifth point: "7x2x5, 58 blocks … from -3 199 0 to 3 200 4".

## Artefact in every frame
In the before/after frames above, the gray column behind the target is FTB Chunks' "Transient Dev-Mode Waypoint" at (0, 65, 0) (#459). Both of those builds show it. The corner-case frames come from a build with #460, so they don't.
