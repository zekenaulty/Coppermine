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

## Repetition: cobblestone and gravel (#579, Dec 26)

The owner saw "extreme visible repetition" on cobblestone and gravel. A seamless tile still repeats: the same stones
come back every block, on a grid. That is a separate problem from a seam.

**What the add-on does.** The varied-surfaces add-on (`pack --alternates-addon`) now carries six cobblestone and three
gravel alternatives. No paint request was made.

The game picks each block's model on its own, so any alternative can stand beside any other. Each one therefore:
- keeps the main pack's own texture at the outer edge, pixel for pixel;
- takes another painting only inside four minimum-error cuts (`art/variety.py`).

The cuts lie where the two paintings already agree. Each pixel of the original kept costs something, and an unusually
pale or dark one costs more. Otherwise a pale stone at a corner became the new landmark, repeated at every corner.

**Sources, all already painted:**
- **Cobblestone:**
  - three placements of its own painting;
  - three of the cobblestone painted on Dec 23. It is the same style with different stones; promoted from history to
    `masters/minecraft/block/cobblestone_earlier.png`.
- **Gravel:** three placements of its own painting.

**Left out:** the first cobblestone and gravel paintings. One has rounder, warmer stones, the other finer and darker
grain. Even matched in tone, they read as patches of another material.

The placements are fixed in `alternates.json` (`shift`), so every edition cuts alike.

**Measured on 10 × 10 walls, three placement seeds.** The score is the correlation between a wall and itself moved one
block (1.0 is one picture repeated). It measures repetition, not quality: blur lowers it too, and none is used here.

| | Main pack alone | With the add-on |
|---|---:|---:|
| Cobblestone | 1.00 | 0.31–0.33 |
| Gravel | 1.00 | 0.41–0.42 |

**Checked:**
- About 20% of each alternative is still the original's, mostly within a few pixels of the edge.
- Every alternative's outer two pixels equal Test 20's texture exactly, so every join is the main pack's own join.
- The add-on is 131 KB.

**In game (Test 20, with and without Varied Surfaces 1, the same wall and floor and the same cameras).** These are
McBotty `brick_wall.py --floor` frames, kept locally in `.local/mcbotty/canvas-varied1-cobble` and `-gravel`.
- **Cobblestone:** with the main pack alone, diagonal rows of the same pale stones run across the wall and floor. With
  the add-on they are gone, and no block edge shows.
- **Gravel:** improved, but less. Its painting has a diagonal grain of its own, and that grain is still visible across
  a floor at eye height.
- **Client log:** no missing textures.

**Left:**
- **The owner's judgement, and a blind recognition test** for #579 (Lumina's design).
- **Gravel:** fixing it further needs a new layout: another gravel painting, which would be a paid request and the
  owner's call. The other route is a texture spread over several blocks.
- **Moss, dirt and crack overlays,** from the layered cobblestone pilot: not started.
- **Mossy cobblestone, mossy stone bricks and cracked stone bricks:** done in Varied Surfaces 2 (Dec 26). An
  alternates.json entry with `over` takes one alternative for each alternative of the texture beneath it, with the
  same suffix and weight, and lays its own layer over that one. So the stone under the moss or cracks varies with the
  plain blocks beside it.
  - Mossy cobblestone keeps the main edition's edges exactly.
  - Mossy and cracked stone bricks follow the stone-brick alternatives, which were always separate guided
    paintings.
  - Wall repetition score, single → varied: mossy cobblestone 1.0 → 0.57, mossy stone bricks 0.94, cracked 0.93.
  - In game, all three load with no missing textures and no block edges.
  - The moss and cracks still repeat block to block, since they keep the game's layout. Moving them would break the
    shared edge; a moss layout spread over several blocks would be its own piece of work.
- **The Fusion waterline pilot.** Done: see below.

## Moiré sweep (#579, Dec 26)

Lumina asked for a sweep of regular materials, brickwork included, across camera distance and angle with animation
frozen. The aim was to tell sampling artifacts from repeated artwork by varying the mip filtering. Zeke hadn't seen
moiré; this was a coverage request.

- **Fixture:** McBotty `moire_sweep.py` builds eight panels at x 300, six blocks wide and sixteen high, with a floor of
  the same panels: stone bricks, bricks, deepslate tiles, deepslate bricks, nether bricks, mud bricks, polished
  blackstone bricks and end stone bricks.
- **Shots:** square on at 4 to 64 blocks, turned 30, 60 and 80 degrees, the floor at a grazing angle, and a dolly
  back a quarter block at a time.
- **Rounds:** Test 21 with Varied Surfaces 2 at the game's default mipmap level 4; the same with mipmaps off; and the
  game's own textures at level 4 as the control.
- **Score:** per panel, the spread of lightness left after a blur one block wide. A flat wall has almost none, so
  beats and bands are what survive.
- **Result:**
  - At level 4 every panel stays under 1 (of 255) at every distance, the same as the game's own textures. No moiré.
  - With mipmaps off, beats appear at 32 and 64 blocks: up to 5.6 on end stone bricks, 2 to 3 on the others. There's
    sparkle along the 80-degree wall and on the grazing floor.
  - That is sampling, not our artwork. It shows in the pack's frames and goes away with mipmaps.
- **Not measured:**
  - the game's own textures with mipmaps off, so how much more a 64x pack aliases than 16x without mipmaps is
    unknown;
  - other window sizes or GUI scales;
  - anisotropic filtering, which the game doesn't offer.
- **Spectator FOV:** a spectator is always flying, which widens the field of view by a tenth. At FOV 70 the camera
  sees 77 degrees; the scenario's projection uses that.

## Fusion waterline pilot (#579, Dec 26)

Lumina asked whether cobblestone could show moss where it meets water using only pack assets and the Fusion the game
already ships: no Java, dependencies or block IDs. Stop before Java whatever the answer.

- **Fusion 1.3.18.1 loads in the QA client.** The client's mod cache lacked Fusion, Sodium, Iris and Colorwheel. I
  copied them, and the two shader packs, from the owner's client after checking each file's SHA-256 against
  `mods.lock.json`. The launch ran offline, so the client matched the owner's mods and nothing was downloaded.
- **Probe** (`fusion-waterline/probe`): a block model modifier on cobblestone appends a small marker square to its
  north face, one colour for each neighbouring position checked with `match_block` (water) or `match_state` (a
  waterlogged stone slab).
  - Water in front of the block below (offset 0, -1, -1) lights the face just above the waterline. This is the bank
    case Lumina flagged, and it works.
  - Water directly in front, in front of the block above, and below each light as expected.
  - Flowing water counts as water at any level, but only where it actually reaches.
  - A waterlogged slab is not `minecraft:water`; only `match_state` naming the slab with `waterlogged: true` finds it.
  - Placing and draining water updates the markers at once, with no resource reload: the chunk redraws and Fusion
    checks again.
  - Cobblestone's weighted alternatives (Varied Surfaces 2) keep their random choice; the appended models sit on
    top of whichever one the game picked.
- **The accent** (`scripts/art/waterline.py`, an add-on pack; tests in `waterline_test.py`):
  - The moss is the pack's own: the green texels of its mossy cobblestone (greenness over 8, where plain cobblestone
    never passes 3). Nothing is painted.
  - Two bands meet across the waterline. **above** is the bottom edge of a face with water in front of the block
    below it and none in front of the face. **at** is the top edge of a face with water in front of it and none in
    front of the block above it.
  - Each band has four one-face cutout models, 0.1 texel outside the face, culled with it. Fusion's `and` and `not`
    hold each band to its own face.
  - The cut line is a sum of waves with whole cycles per face, so the band meets itself at every block joint.
  - 9% of an above face and 6% of an at face carry moss, so plain cobblestone stays plain and mossy cobblestone
    stays different.
- **In game:** McBotty `waterline.py` builds a cobblestone bank 23 blocks long with a pool along 15 of them. The two
  dry ends, a return wall's dry back and the drained states are the controls; the inner corner and a pillar in the
  pool test the sides. Evidence is in `docs/evidence/579-waterline/`.
  - Dry: no moss anywhere. One and two blocks deep: the band runs the whole wet stretch, around the inner corner and
    all four sides of the pillar. The return wall's wet side gets it and its dry side doesn't.
  - Drained: gone without a reload. Flowing: only where the water reaches the bank.
  - Waterlogged slabs at the foot: the bank stays plain, because the rule only knows water.
- **What Fusion can't do here:**
  - Waterlogged blocks need naming one by one; the documented predicates take no block tags.
  - Pilot 1's moss repeats once per block along a long bank. Pilot 2 fixes that (below).
  - Only cobblestone is covered. Other stone would need its own moss source and an entry in `TARGETS`.
- **Not tested:** shader packs on, and Sodium's own options beyond the defaults.
- **Pilot 2: a bank that doesn't repeat every block** (`waterline.py --blocks 7`, `bbcf45a6`).
  - **Why not random:** Fusion's random texture type picks per block. The upper and lower bands sit on different
    blocks, so they'd stop meeting across the waterline.
  - **What it uses instead:** Fusion's continuous type. Each band is one texture 7 blocks wide, and a block shows the
    slice its position picks, so a bank repeats every 7 blocks. Fusion allows 1 to 9 columns.
  - **New moss without paint:** the alternatives in Varied Surfaces 2 share one moss layer, so they add nothing new.
    Instead, the strip is the mossy face with its rows drifting down two face heights across the strip, about half a
    pixel a column. Both bands of one block column come from the same drifted face, so they still meet across the
    waterline. The drift wraps where the strip does. The cut line's waves run over the whole strip, so no two blocks
    share one.
  - **In game:** the same scenario and states as pilot 1. A hue-ramp marker in place of the moss showed Fusion reads
    the strip left to right on the bank, the return wall, the pillar and both walls of the inner corner. The hue runs
    on across every joint, and the upper and lower bands match.
  - **Evidence:** `pilot2-states.jpg`, `pilot2-detail.jpg` and `pilot2-marker.jpg`.
  - **Also untested here:** Fusion's continuous type under shader packs.
