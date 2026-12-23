# FTB Chunks dev-mode waypoint (#459)

McBotty captures from a disposable client in a fresh Superflat world. Both use the same camera at (0.5, 200, -3.5) facing south, after a 300-tick settle.

- [before-fix](before-fix.webp): build `5f43d03f`. FTB Chunks' gray "Transient Dev-Mode Waypoint" beam rises at x 0, z 0, behind the oak target.
- [after-fix](after-fix.webp): this branch. No beam. The frame differs from before-fix only in the beam's column.
- [after-fix-nether-round-trip](after-fix-nether-round-trip.webp): this branch, after a teleport to the Nether, 100 ticks there and a return. Pixel-identical to after-fix, so the beam did not come back when FTB reopened the Overworld map.

The client log has no "Attempted to access MapManager before it was setup" warnings.

## A world made before the fix, and a player's own waypoint (owner check for #414)

`tools/mcbotty/scenarios/origin_waypoint.py` made a Superflat world (seed 459) on `f57e6b89`, the commit just before #460, then reopened it on main `a751dd72`. The camera is the one above, with the HUD on: FTB Chunks draws no waypoint beams while F1 hides the HUD, so a frame taken under F1 cannot show the bug.

- [existing-save-before](existing-save-before.webp): `f57e6b89`. The gray beam rises behind the target.
- [existing-save-after](existing-save-after.webp): the same world on `a751dd72`. No beam. FTB Chunks' Waypoint Manager lists nothing.
- [player-waypoint](player-waypoint.webp): `/ftbchunks waypoint add "Origin survey" 0 65 0 minecraft:overworld red` on `a751dd72`. FTB replied "Added waypoint 'Origin survey'". Left to right, then down:
  1. its red beam at x 0, z 0;
  2. the Waypoint Manager listing it;
  3. after a trip to the Nether and back;
  4. after Save and Quit and rejoining;
  5. the manager again.

  The player's waypoint stays throughout, and no gray beam appears.

[report-existing-save.json](report-existing-save.json) records the builds and steps.
