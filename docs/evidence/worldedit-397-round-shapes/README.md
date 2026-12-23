# #397 round shapes after #475

McBotty captured WorldEdit's round shapes from a disposable client running main with #475 (radius plus half a block, and cones built as stacks of cylinder layers). The scene is `tools/mcbotty/scenarios/worldedit_round_shapes.py`.

## Scene
- **World.** Creative, Superflat. Window 1280×720, GUI scale 2, HUD hidden, spectator camera.
- **Pad.** A smooth stone pad at y 99. The scenario clears the space above it first, so it can rerun in the same world.
- **Shapes, west to east:**
  - one-layer discs of radius 1 to 5, a block apart;
  - a sphere of radius 4;
  - an ellipsoid with radii 6, 3 and 4;
  - a solid cone `5 5 5` and a shallow elliptical cone `6 4 3`;
  - the round tower from `docs/worldedit.md`, a hollow cylinder `4 4 6` under a hollow cone `5 5 5`.

## Frames

| File | What it shows |
|---|---|
| `discs-top.webp` | Discs of radius 1 to 5 from straight above, north up. |
| `sphere-top.webp`, `ellipsoid-top.webp`, `cones-top.webp` | Each group from straight above. |
| `sphere-side.webp`, `ellipsoid-side.webp`, `cones-side.webp` | Each group at eye level from the south. |
| `tower.webp`, `tower-eaves.webp`, `tower-inside-up.webp` | The tower from outside, from under the eaves, and looking up from inside. |

## Findings
- **Discs and cylinders.** Every radius is round with no single-block nub at the compass points. Since every layer uses a whole radius plus half a block, the outermost row is always at least three blocks wide.
- **Cones.** Each layer is one of those discs, so the cones are nub-free too. They taper evenly to a one-block tip: `5 5 5` steps 5, 4, 2, 1, 0. A height of radius + 1 steps one block a layer. The shallow elliptical cone `6 4 3` goes from a 13 × 9 base to a 7 × 5 layer to the tip.
- **Spheres and ellipsoids.** Round from the side, with no nubs at the poles or along the axes. Some middle layers of a sphere end in a single block. For radius 4, the layers two above and below the centre reach x = 4 only at z = 0. That gives the small bumps in `sphere-top.webp`, which looks down from close range. Upstream WorldEdit voxelises spheres with the same rule, so it builds the same shape.
- **Tower.** The roof overhangs the wall by one block, closes onto it without a gap, and leaves the inside open up to the tip.
