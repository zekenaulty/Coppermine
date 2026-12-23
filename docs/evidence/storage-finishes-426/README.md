# #426 storage finishes: per-look trims in game

McBotty captured these from a disposable client running the #426 branch build. The scene is `tools/mcbotty/scenarios/storage_finishes.py --world`.

## Scene
- **World.** Creative, Superflat, seed 426, made through the normal screens.
- **Setup.**
  - `sendCommandFeedback`, `doDaylightCycle`, `doWeatherCycle` and `doMobSpawning` set to false; time 6000; clear weather.
  - A smooth stone pad.
  - One chest facing north and one upright barrel for each of the 11 looks, 2 blocks apart, plus a vanilla chest and barrel at the west end.
- **Window.** 1280×720 (`launch --window 1280x720`), GUI scale 2.
- **Camera.** HUD hidden. Each look gets a frame from 2 blocks away, looking down at 35 degrees.
- **Items.** The hotbar holds the nine Copper, Iron and Gold barrels, then the nine chests, with the HUD shown.
- **Pack.** Vanilla wood from the default resource pack.

## Frames

| File | What it shows |
|---|---|
| `placed.webp` | Every look placed in the world: a chest on the left, a barrel on the right. |
| `items.webp` | The hotbar zoomed three times. Barrels on top, chests below: Copper, zinc, tin, Iron, bronze, brass, Gold, rose gold, steel. |
| `compare-level.webp`, `compare-high.webp` | Vanilla's chest (right) beside Copper, zinc and tin, then Iron, at eye level and from above. |

## Fixed during this check
- **Barrel items.** The first capture showed every barrel item in its tier's own look. `BakedModelWrapper.applyTransform` returned the unswapped model. Fixed, then recaptured.
- **Lid seam.** Vanilla's lid overlaps its body by one row on all four sides. The first trims painted different colours there, and the two z-fought into a sawtooth on the sides. The trims now leave that row to the pack's own seam line.
- **Too tall.** The owner read the chests as too tall. They are vanilla's exact size (see `compare-level.webp`), but a strap across the body made it read as two boxes. The chest strap is gone, and plates sit only on the outer corners.

## Checked
- Each finish has its own colours, on placed blocks and on items in hand.
- The latch matches the trim's metal.
- The wood is vanilla's, untinted.
- Each tier keeps the same shape whatever its finish.
- Chests match vanilla's height and width.
- No flicker at the lid seam from any of the captured angles.
