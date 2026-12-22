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

## Not covered here
- pos2 first, `/worldedit sel pos1|pos2`, and `show off`.
- Moving the lone corner, the second corner's full box, and polygon and convex modes.

## Artefact in every frame
The gray column behind the target is FTB Chunks' "Transient Dev-Mode Waypoint" at (0, 65, 0) (#459). Both builds show it.
