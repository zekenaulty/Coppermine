# #426 storage finishes: per-look trims in game

McBotty captured these from a disposable client running the #426 branch build. The scene is `tools/mcbotty/scenarios/storage_finishes.py --world`.

## Scene
- **World.** Creative, Superflat, seed 426, made through the normal screens.
- **Setup.**
  - `sendCommandFeedback`, `doDaylightCycle`, `doWeatherCycle` and `doMobSpawning` set to false; time 6000; clear weather.
  - A smooth stone pad.
  - One chest facing north and one upright barrel for each of the 11 looks, 2 blocks apart.
- **Camera.** HUD hidden. Each look gets a frame from 2 blocks away, looking down at 35 degrees.
- **Items.** The hotbar holds the nine Copper, Iron and Gold barrels, then the nine chests, with the HUD shown.
- **Pack.** Vanilla wood from the default resource pack.

## Frames

| File | What it shows |
|---|---|
| `placed.webp` | Every look placed in the world: a chest on the left, a barrel on the right. |
| `items.webp` | The hotbar zoomed three times. Barrels on top, chests below: Copper, zinc, tin, Iron, bronze, brass, Gold, rose gold, steel. |
| `chest-copper.webp` | One full frame, the Copper chest. |
| `barrel-iron_bronze.webp` | One full frame, the bronze Iron barrel. |

## Checked
- Each finish has its own colours, on placed blocks and on items in hand.
- The latch matches the trim's metal.
- The wood is vanilla's, untinted.
- Each tier keeps the same shape whatever its finish.
