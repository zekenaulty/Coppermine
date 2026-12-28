# Layers: faces that are another face plus a layer (#504, Dec 25)

## What the owner found

The game draws many faces as another face with something on top: an ore is stone plus ore, mossy stone bricks are
stone bricks plus moss, a grass side is dirt plus grass, cracked bricks are the bricks plus cracks. We painted every
face on its own. So the iron ore's stone was not our stone, and the mossy bricks were not our bricks. In a wall the
derived block stood out as a different material, not as the same material with a layer.

## The graph (`layers.json`)

Found from the game's own pixels: 832 opaque still 16 px block faces, compared in pairs.

- A pair counts as a candidate when it shares at least 30% of its texels exactly.
- It is kept only when that share is by design: the match drops when one face is shifted against the other.
  This rule dropped 18 chance matches, such as the froglight sides or snow against a lightning rod.
- The more plainly named face, or the one more faces share with, is taken as the base.
- Kept: 280 pairs, plus 14 pairs the game draws identically.

The curated graph is in `art-and-assets/copper-canvas/layers.json`. Each face lists its base, a method and a family.

| family | faces | what |
|---|---|---|
| ore | 23 | 8 ores on stone, 8 on deepslate, zinc on both, 2 nether ores, gilded blackstone, crying obsidian, budding amethyst |
| moss | 2 | mossy cobblestone, mossy stone bricks |
| crack | 5 | cracked stone, deepslate, nether and blackstone bricks, cracked deepslate tiles |
| soil | 9 | grass side, snowy grass side, podzol, mycelium, nylium sides, coarse and rooted dirt, mangrove roots |
| stone | 3 | sandstone and red sandstone bottoms, smooth stone slab side |
| suspicious | 8 | suspicious sand and gravel, 4 stages each, on plain sand and gravel |
| state | 76 | states of one block that the variant name rule missed (sharing at least 75%), such as a crafter triggered or crafting, a dispenser beside a dropper, trial spawner and vault states, Create diodes and casings |
| same | 14 | faces the game draws alike, such as obsidian and the enchanting table bottom, or the note block and the jukebox side |

Not composed: 119 pairs under `review`. These are mostly a machine's front on its casing (furnace, smoker, piston,
observer) and Create palette cuts. They share their casing in the game, but less than 75%. They need a look before
any composing, because their edges are designed. They stay as painted.

## How many needed it

All 126 non-identical faces were painted independently of their base. In the region that should be pure base, our
texels differed from our base's by a median of 8 to 17 ΔE per family (0 would mean the same base). In 36 faces the
average colour of the base itself had drifted by more than 3 ΔE:

| family | faces |
|---|---|
| state | 18 |
| ore | 10 |
| soil | 6 |
| moss | 1 |
| suspicious | 1 |

The worst were:

- crying obsidian: 17 ΔE
- coarse dirt: 14 ΔE
- muddy mangrove roots: 13 ΔE
- mossy cobblestone: 13 ΔE
- mycelium side: 7 ΔE

## The fix: all math, no paid calls

At pack time a layered face is its base's edition with only its own layer on top (`canvas_guides.layer_over`,
`copper_canvas.still_edition`). The layer's region is where the game's two faces differ
(`canvas_guides.layer_region`). When the game redrew or shifted the base (copper and lapis ore), the region is instead
the texels whose colour lies outside the base's own.

The methods:

- **paint** (ores, moss, grass, nylium).
  - Our painting's own version of the base material is learnt from its texels where the game face is pure base,
    kept only where they also resemble our base.
  - The layer is whatever departs from that, inside the game's layer region grown by a texel.
  - With `key`, it is the texels that lean toward a hue beyond the base's own lean: purple for crying obsidian, gold
    for gilded blackstone. For those two the painting does not follow the game's layout (`follows: false`).
- **region**: our painting kept where the game's layer is, softened at the edge. Used for podzol and mycelium bands,
  sandstone bottoms, budding amethyst, coal on deepslate (dark on dark, which no colour test separates), and every
  state.
- **shade**: cracks. The game's own change of lightness, deepened 1.6×, scaled up crisply with EPX, then multiplied
  over our bricks. A crack is a darker line in the same material, so no colour test finds it.
- **tint**: the game's whole change of colour, for a layer our painting lost.
  - Lightness changes as a ratio, hue as a shift.
  - Used for coarse dirt's pebbles, rooted dirt's roots (at 0.7×), and the buried find in suspicious sand and gravel.
- **same**: the base's edition is shipped for both faces.

A layered face takes its tiling from its base and is never quilted itself. The 10 such faces that were in
`seamless.json` were taken out: redstone ores, mossy cobblestone, cracked nether bricks, the sandstone bottoms,
budding amethyst, mangrove roots side, the enchanting table bottom and the bamboo gate particle. `pack --only` on a
base also rebuilds every face layered on it (`layer_dependents`). The glow add-on's ores glow from the layered stills.

## Checked

- Contact sheets of every composed face, each as a 3 × 3 wall of the 64 px edition: its base all round, the face in
  the middle, before and after.
- In game, McBotty `villager_lineup --animated --rows layers,layers2,layers3` (evidence `.local/mcbotty/canvas-layers1`,
  benchmark case `layers-dec25`) showed:
  - iron ore in stone
  - deepslate diamond ore
  - mossy and cracked stone bricks
  - a grass side in dirt
  - nether gold ore in netherrack
  - mossy cobblestone
  - glowing redstone ore
  - crying obsidian

  Each one's stone, bricks, dirt or obsidian runs on from its neighbours, with only the layer standing out.

## Left

- The 119 `review` pairs (machine fronts on casings, Create palette cuts).
- Recoloured variants of a layered face still take the painting, not the layered edition:
  - the oxidised copper bulb and roof stages
  - the Create palette stone types recoloured from andesite cuts
  - the connected-texture sheets derived from a layered face
- Rebuilding the candidate list: compare every pair of opaque still 16 px block faces by the share of identical
  texels (at least 0.3), keep a pair when that share drops by at least 0.2 under shifts, and curate by hand into
  `layers.json`.
