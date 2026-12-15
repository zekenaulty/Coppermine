# Underworks caverns, crossing and switchback

A fresh dedicated world with seed `716492` places Cinder Exchange one room east of the first Hold. Leave the Hold from (4133, 65, 37). The first two lantern posts on the east road frame a natural cavern, an illuminated furnace facade and a bridge one deck overhead. At the facade, turn left and follow the lit paving around to the north gate. To reach the bridge itself, go through the north mouth into the next room, climb both flights, then head south on the upper deck.

![A lantern-marked junction in the foreground, with the court and viaduct visible through the natural tunnel](cavern-cinder-approach.webp)

| Native client view | Camera feet (X, Y, Z) | Lighting | Detail to look for |
| --- | --- | --- | --- |
| [West approach](cavern-cinder-approach.webp) | 4155.5, 67.3, 34.6 | Night Vision | Both branches of the road remain visible around the building. The bridge passes over its roof. |
| [West junction](cavern-cinder-west.webp) | 4164.2, 65.1, 32.5 | Normal | Copper and an inset floor light mark the point where the road turns alongside the glowing furnace wall. |
| [North gate](cavern-cinder-gate.webp) | 4196.3, 65.1, 3.9 | Normal | The paved branch reaches the open workshop gate. |
| [Roof and crossing](cavern-bridge.webp) | 4185.5, 73.2, 11.5 | Night Vision | From near the stepped roof, the two copper-edged spans cross above the building inside the rock dome. |
| [Open junction](cavern-gallery.webp) | 4192.5, 66, −97.5 | Night Vision | Two rooms north of the vault, hanging vines and low moss shelves separate the strands of a four-way crossing. |
| [Stair landing](cavern-stair-turn.webp) | 4185.5, 73, −46.5 | Normal | This middle landing connects the two opposing flights. |
| [View down the stairs](cavern-stair-descent.webp) | 4187.5, 81.03, −33.5 | Normal | The copper threshold at the upper aisle leads back into the stair house. |

## How these were checked

All seven pictures come from the native Minecraft 1.21.1 / NeoForge 21.1.268 client framebuffer. The private client joined a new dedicated development server with the same pack. Commands positioned the spectator camera in `mycraft:dungeon`. No blocks or lights were placed for the photographs. Brightness was set to the vanilla midpoint. The originals are 1280 × 800 and the published WebPs preserve the original frame.

The west approach was also checked before and after the road and facade changes, with the same seed and west camera in two separate save directories. Reading the saved blocks at Y64 found a continuous 52-step path on paving from (4161, 65, 32) to the north threshold at (4192, 65, 11) in the second world. Every step had two open blocks above it, and the doorway beyond the threshold remained clear. The initial world had no connected route on the same paving materials. This was a block-level reachability check.

## Court variety

Four nearby courts in the photographed world all contained the Exchange. The old random seed passed aligned, packed coordinates straight to the pool. At Y64, of 5,192 eligible centers within 128 cells of the first Hold in each direction, the six pool entries received 1,722, 0, 1,674, 0, 1,796 and 0 selections. After mixing the seed for fresh cells, the same positions gave 829, 882, 876, 879, 884 and 842 selections. The change came after the camera run. The first Exchange and its orientation remain the same on this seed.

For future changes, sample actual grid-aligned sites on a single deck. Passing arbitrary seeds to a pool can exercise every entry while missing this failure. The `realGridSitesCanDrawEveryHallAndBothAnnexesOnOneDeck` GameTest uses real court positions and the structure planner. Already started cells retain their previous seed to keep the pieces of a partially generated building together.
