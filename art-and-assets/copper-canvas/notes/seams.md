# Seams (#504, Dec 25)

The owner saw a block grid on walls of glowstone and on many other blocks: "the entire goal is SEAMLESS TILING ...
some are valid but many are not". This note records why it happened, how every face was checked, and what the pack
now does about it.

## Why

- **Sheet paintings were never made to wrap.** A face painted on a sheet from a traced game guide gets kind `guided`.
  Its record says `"wrap": false`, because `WRAP` holds only `tile`, `layout` and `overlay`. So these paintings were
  never quilted, never resized across their wrap, and never seam-checked. Silhouettes and doors were the same.
- **The crop caught the sheet's gutter.** Many sheet crops include a few pixels of the sheet's dark gutter at an edge:
  glowstone had 7, 4, 6 and 3 px of 640 on its four sides. Tiled, those slivers draw a dark line round every block.
- **Some paintings have a rim.** A few faces were painted with a lighter or darker rim of their own (the redstone
  block's bright edge). The game's face has no such rim.
- **The seam check could not see it.** `tiling.seam_report` compares the step across a join with the steps inside
  the face. A dark frame line looks like an ordinary step to it, so glowstone "passed". Trial 1's report repeated
  that pass, which was wrong.

## The audit

Every opaque, still, square block face that Test 8 ships (840 faces) was measured at 64 px against the game's own
16 px face, axis by axis:

- **Join:** the seam step is clearly worse than the game's own join (1.35 times it, and over the 1.6 limit), or
  the drift is.
- **Frame:** the outermost texel lines stand out from the face's other lines, while the game's do not.
- **Gutter:** a flat, near-black sliver sits within 12/640 of an edge (`canvas.trim_gutter`, below).

| result | faces |
| --- | --- |
| fine as shipped | 247 |
| flagged | 593 |

The numbers alone cannot tell a flaw from a design: the game's furnace front "tiles" by the measure, but nobody wants
its frame quilted away. So every flagged vanilla face was looked at as a 3 x 3 wall. Every candidate fix was then
looked at before and after, as 2 x 2 walls at 64 px.

- **Valid seams, kept.** Faces designed with a border or a composition keep it: machines, furnaces, smokers,
  crafters, dispensers and droppers, pistons, structure and jigsaw blocks, trial spawners and vaults, carved
  pumpkins, trapdoors and doors, framed metal blocks (iron, gold, diamond, lapis, netherite, copper), polished and
  cut stone, chiseled blocks, bookshelves, log tops, glazed terracotta, froglights and most of Create's and
  Coppermine's machine faces. Quilting these mangled them: a pumpkin's face cut off, a barrel lid lost its rim.
- **Seams that should not be there, fixed.** 51 faces of natural and building materials, listed in
  `seamless.json`. Vanilla: ores (redstone, deepslate redstone), corals (live and dead), sponge and wet sponge,
  terracotta, sandstone and red sandstone faces, mossy cobblestone, nether wart block, nether bricks, glowstone,
  shroomlight, the redstone block, ancient debris, budding amethyst, brown mushroom block, hay, azalea top, muddy
  mangrove roots, melon top, bamboo block and planks, dark oak log, stripped log and stem sides. Modded: Coppermine's forged conduit, and Create's cut andesite (face and pillar), rose quartz and cardboard.

## What the pack does now

At pack time (`still_edition`, then `seam_fixed`), for every opaque still block face that was not already made to
wrap:

1. **Trim the gutter.** `canvas.trim_gutter` cuts an edge run only if all of these hold:
   - its lines are dark (under 0.6 of the median luminance) and flat (spread under 0.15 of it);
   - its darkest line is near-black (under 0.35);
   - it ends within 12/640 of the size.

   If a flat dark run goes on past that, it is a designed border and is kept. Textured dark edges, like bark, are
   kept too. The crop is resized back to the master's size.
2. **Quilt the listed faces.** A face in `seamless.json` is quilted against itself (`canvas.seamless`: a cyclic
   min-cut on each axis, then a periodic blend) and resized across its wrap.

The masters are untouched and nothing is painted, so the fix costs nothing. In Test 8 it changes 406 faces: 51
are quilted, and 355 only lose a gutter sliver. Sand, blue concrete powder and the bamboo fence particle were
candidates, but they already wrap (kinds `tile` and `layout`), so they are not listed. Designed faces change only where a gutter
sliver is cut, which removes a doubled dark line and leaves their frames as they were.

## Left over

- **Melon side:** a horizontal band crosses the painting, and quilting does not remove it.
- **Grass-style sides** (grass, mycelium, nylium): these may tile across but must not wrap top to bottom. None was
  quilted.
- **Faces the free fix cannot reach.** These would need paint: roll the master by half, repair the seam cross with
  masked repair, roll back. That is a paid flow, and it is not run without the owner's yes, a count and a cost.
- **In game** (`canvas-seams1`): 3 x 3 walls of mossy cobblestone, sponge, redstone ore, stripped oak log, nether
  bricks and terracotta show no block seams. The stage's own floor, back wall and ceiling still show a grid. Those
  are designed borders: the game's smooth stone and polished andesite are framed too.
- **The owner's review (Dec 25):** "most are vastly improved", with regressions where an edge held real detail
  rather than a plain tile seam: the structure blocks, an edge case between machines and building blocks. The
  structure blocks were quilting candidates, and they were left out of `seamless.json` for exactly that. They only
  lose their gutter line, which was checked at the join, with every edge detail kept.
- **The glow add-on** carries the seamless stills, so its band crosses a wall with no grid (`animation-plan.md`).
