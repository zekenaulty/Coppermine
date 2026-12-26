# Individual paintings against sheets (#504)

The owner asked, through Lumina on #504, for a matched comparison before any sheet layout is used for broad
production. Nine assets were painted with the same model, quality, style reference, descriptions and finishing:
- individually;
- on a 2x2 sheet (the first four);
- on a 3x2 sheet (the first six);
- on 3x3 sheets of 1024, 2048 and 2880 pixels.

The nine assets:
- four core assets: oak planks (grain), stone, Create brass casing (fine metalwork) and the Coppermine integrated kiln front (a machine face with precise alignment);
- five more: dirt, cobblestone, Create andesite casing, the mechanical press side and the precision mechanism item.

The plans are `art-and-assets/copper-canvas/plans/compare-*.json`. The boards and report come from
`scripts/art/compare_layouts.py`. The in-game shots are McBotty's pack scene with only these textures swapped, using the same cameras and the same 64x base edition.

## Measurements

| Layout | Returned canvas | Cells | Crop per cell | Master (tiles lose a band to the seam) | 512x needs | Cost per texture |
|---|---|---|---|---|---|---|
| individual | 1024x1024 | 1 | 1024 | 1024 (896) | none | $0.068 |
| 2x2 | 1024x1024 | 4 | 480 | 480 (420) | 1.22x upscale | $0.020 |
| 3x2 | 1536x1024 | 6 | 480 | 480 (420) | 1.22x upscale | $0.013 |
| 3x3 | 1024x1024 | 9 | 319 | 319 (279) | 1.84x upscale | $0.010 |
| 3x3 | 2048x2048 | 9 | 640 | 640 (560) | none | $0.017 |
| 3x3 | 2880x2880 | 9 | 900 | 900 (788) | none | $0.024 |

How the measurements were taken:
- Costs are the receipts' token counts at list prices. No cell was rejected outright, but the planks would need repainting (see below).
- The API takes any size in multiples of 16, with a longest edge of at most 3,840 and a pixel budget: 2880x2880 is accepted and 3840x3840 is refused.
- Output cost grows far more slowly than area: 1,756 output tokens at 1024x1024, 3,568 at 2048x2048 and 5,930 at 2880x2880.

## What the comparison shows

### At 64x in play
- **Machine faces and items read the same on every layout.** The brass casing, andesite casing, press side, kiln front and precision mechanism differ only in small weathering details (`ingame-assembly.png`, `ingame-floor-brass_casing.png`, the 64x rows of the boards).
- **Planks show the block grid on every sheet.** The individual planks floor reads as one continuous floor; every sheet version shows faint lines at each block edge (`ingame-floor-oak_planks.png`). Sheet planks fail the repeat-seam check in four of five layouts (seam 1.92 to 2.21 against a limit of 1.6; individual 0.90).
  - **Why:** the painter treats each cell's margin as background, fading the cell's edge into it. All six sheets painted their margins (100% of margin pixels) instead of leaving them flat magenta.
  - Plain tiles (stone, dirt, cobblestone) are re-seamed by trimming a band from each edge, which removes the fade; they pass on every layout. Planks keep their edges so their joints stay registered, so the fade survives.
  - The same applies to any surface that must repeat edge to edge and keeps its edges: masonry, ores in their host rock, metal storage blocks.
- **Natural terrain is best painted individually.** Individual stone has finer facets and a calmer repeat on a large floor; sheet stone is painted in larger, bolder plates, so the repeat shows more (`ingame-floor-stone.png`).

### Up close (native detail)
- **The individual painting carries the most character** (`native-detail-kiln-front.png`): brush-marked stone, verdigris on the copper. Sheet cells are cleaner and more uniform. That is consistent across a family, but plainer.
- **A larger canvas adds pixels, not painting.** The 2880 cells are 900 px but filled with stipple-like noise rather than brushwork. The 3x3 on 1024 is visibly soft (319 px).
- **No cell took another cell's words.** Every cell kept its own materials and layout. The press side resembles the andesite casing on every layout, but the game's own sprites are nearly identical too.

## Recommended layout by family

| Family | Layout |
|---|---|
| Surfaces that repeat edge to edge and keep their edges: planks, masonry, ores, metal storage blocks | individual |
| The most-seen natural terrain (stone, deepslate, dirt, grass, sand, gravel, cobblestone, netherrack and the like) | individual |
| Doors, and hero machines painted from model regions (cogwheels and other atlases) | individual |
| Machine, workstation and furnishing faces; casings | 3x3 on 2048 |
| Less-seen natural tiles, cloth, leaves | 3x3 on 2048 (re-seamed by trimming) |
| Plants and every item icon | 3x3 on 2048 |

3x3 on 2048 is the sheet layout to use:
- 640 px per cell needs no upscaling for 512x;
- it costs a quarter of an individual painting;
- its cells kept more detail than 3x3 on 1024.

The 2x2 and 3x2 layouts on 1024 and 1536 have no advantage over it, and 2880 costs more per texture without adding painting.

Possible pipeline fix (not yet made): paint repeating surfaces on sheets with a deeper crop and quilting, as plain tiles are. Until a trial shows that works, they stay individual.
