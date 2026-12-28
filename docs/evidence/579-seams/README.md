# Test 28 · where the blocks show

[Issue #579](https://github.com/zekenaulty/Coppermine/issues/579) · [Earlier repairs](https://github.com/zekenaulty/Coppermine/issues/579#issuecomment-8080681272) · [Rebuild the inventory](inventory.md) · [Client measurements](captures.csv)

**Start with sandstone ceilings.** The same pale band crosses each row. A periodic correction on the assembled face removes most of the hard edge. Quilting the painting before assembly moves a stripe inside the tile. Neither change is enabled in a pack recipe.

| Test 28 at 8 m | Quilt the painting | Correct the assembled face |
| --- | --- | --- |
| ![Bright horizontal bands](shots/test28-sandstone_bottom-far.png) | ![Thinner bright stripes between rows](shots/quilt-sandstone_bottom-far.png) | ![Less abrupt joins with a repeating stone pattern](shots/periodic2-sandstone_bottom-far.png) |

## How many have visible seams?

**Five of 21 inspected texture IDs** have an unintended break in these views. Another three need review. This is a deliberately selected sample. Among the 1,138 comparable IDs, 1,117 still lack a new client verdict here. No failure rate is inferred for the whole pack.

| Verdict | IDs | What I saw at 2.5 and 8 m |
| --- | ---: | --- |
| Unintended | 5 | Sandstone underside has a bright step. Upright muddy roots break at rows of knotted roots. A ruler-straight dark line crosses the melon rind. Both cut asurine and cut tuff break across the rock facets. Prioritize Y on all five, then check X on asurine. |
| Intentional joint | 4 | Smooth stone, polished andesite, tin and steel are discrete plates. Keep both axes framed. |
| Joins pass, landmark still strong | 3 | Glowstone, cobblestone and gravel carry across the edges. The same angular crystals, large cobble and cool pebble clumps give away the repetition. Preserve the earlier [mixed surface work](https://github.com/zekenaulty/Coppermine/issues/579#issuecomment-8088974304). |
| Joins pass in these views | 6 | White, black and yellow terracotta, stripped oak, supported sand and cut andesite. Sand and andesite still have directional patterns. |
| Uncertain | 3 | Faint Y steps in stripped birch and dark oak blend into the grain at distance. Smooth quartz has a low-contrast vertical break on its shared quartz underside texture. Recheck with different light and adjacent orientations. |

The root verdict concerns a row pattern and interrupted features across the large wall. Neither blind reviewer marked a sustained straight line on that material. The two tests ask different questions. All evaluations here concern **stills**. No glow add-on, animation or motion acceptance is implied.

## Check the implicated face

| Surface | Game and mods | Test 28 | Trial |
| --- | --- | --- | --- |
| Sandstone ceiling | [Near](shots/game-sandstone_bottom-near.png) · [Far](shots/game-sandstone_bottom-far.png) | [Near](shots/test28-sandstone_bottom-near.png) · [Far](shots/test28-sandstone_bottom-far.png) | [Quilt](shots/quilt-sandstone_bottom-near.png) · [Periodic](shots/periodic2-sandstone_bottom-near.png) |
| Muddy root wall | [Near](shots/game-muddy_mangrove_roots_side-near.png) · [Far](shots/game-muddy_mangrove_roots_side-far.png) | [Near](shots/test28-muddy_mangrove_roots_side-near.png) · [Far](shots/test28-muddy_mangrove_roots_side-far.png) | [Quilt](shots/quilt-muddy_mangrove_roots_side-far.png) · [Periodic](shots/periodic2-muddy_mangrove_roots_side-far.png) |
| Glowstone | [Near](shots/game-glowstone-near.png) · [Far](shots/game-glowstone-far.png) | [Near](shots/test28-glowstone-near.png) · [Far](shots/test28-glowstone-far.png) | Identical control |
| Polished andesite | [Near](shots/game-polished_andesite-near.png) · [Far](shots/game-polished_andesite-far.png) | [Near](shots/test28-polished_andesite-near.png) · [Far](shots/test28-polished_andesite-far.png) | Identical control |
| Melon | [Near](shots/game-melon_side-near.png) · [Far](shots/game-melon_side-far.png) | [Near](shots/test28-melon_side-near.png) · [Far](shots/test28-melon_side-far.png) | No change |
| Create cut asurine | [Near](shots/game-cut_asurine-near.png) · [Far](shots/game-cut_asurine-far.png) | [Near](shots/test28-cut_asurine-near.png) · [Far](shots/test28-cut_asurine-far.png) | No change |

The [measurement ledger](captures.csv) has all 108 subject captures, including both distances for the root trials. The 20 calibration frames are additional. Use the shot column for the 32 retained views.

## The automated queue

[Inventory and inputs](inventory.md) · [Per-ID expectations](expectations.csv) · [All flagged axes](flagged.csv) · [Placement shortlist](wall-pass.csv) · [Shared edge shifts](edges.csv)

| Namespace | Provider | In 64× | Comparable | Flagged IDs | Likely continuous axes flagged / total |
| --- | ---: | ---: | ---: | ---: | ---: |
| Minecraft | 1,012 | 1,011 | 560 | 243 | 27 / 413 |
| Create | 961 | 959 | 444 | 265 | 15 / 108 |
| Coppermine | 189 | 189 | 134 | 88 | 0 / 0 |
| All | 2,162 | 2,159 | 1,138 | 596 | 42 / 521 |

The pack has 1,178 opaque squares, 838 binary cutouts, 85 partial-alpha stills and 58 strips. Forty opaque squares have rectangular sources. The other 1,138 have an opaque square comparison. The 2,159 packed IDs represent 2,145 distinct pixel arrays. Model references, rotations and repeated uses are counted separately. See the [inventory post](https://github.com/zekenaulty/Coppermine/issues/579#issuecomment-8138782438) for the historic denominators.

X crosses a vertical join. Y crosses a horizontal one. The initial screen flags a step over 1.6 or drift over 1.8 that also beats 1.35 times its source ratio. Scores divide by the more demanding threshold. The 748 flagged axes include 242 of 560 likely joints, 23 of 89 directional boundaries, 335 of 892 model-specific axes and 106 of 214 unresolved axes. **40 of 305** IDs expected to carry continuously on at least one axis flag on a continuous axis. Some are masonry with intentional mortar. The classifier assigns expected use from models, names, the existing notes and layer graph before consulting numeric scores. These are hypotheses. Preserve designed joints.

* The shortlist keeps the three initial Minecraft wall cases separate and caps repeated recolors at two per base. Check quartz and stone bricks across courses, then the Create bricks and copper shingles. Use the actual top or side and compare the same orientation. Static aliases alone cannot guarantee a visible face.
* Same-sign shifts on both edges can evade the initial screen. For each of the 479 unflagged likely continuous axes, take the smaller absolute outer-line luminance shift if both have the same sign, else zero. Subtract the provider value. Inspect azalea tops, dry farmland and warped nylium in a supported overhead scene before changing them. The lowest-scoring join need not look best.

To repeat the ranking, run the inventory first. Keep the new classification output separate from its inputs.

```sh
python3 -B classify.py --src "$OUT" --out "$NEW"
for table in expectations flagged edges wall-pass
do
    cmp "$table.csv" "$NEW/$table.csv" || exit 1
done
```

## What the packer did

Follow the [Test 28 still path](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L2351-L2396). Tile paintings quilt at finish. Layout uses a periodic correction. Explicit X-only sides keep different tops and bottoms. Ordinary guided paintings can enter the pack with no wrap flag. The still pass trims eligible opaque gutters and quilts listed textures. Repeating faces resize with wrapped samples. Other edges clamp. At 64× the packer also sharpens the result.

* Layered targets are excluded from that quilt list. Restoring the ten old names changed zero pixels. The packer prepares each base and overlays its child's finished edition. No second correction follows. I reproduced the 39 selected PNGs byte for byte, including the eight earlier benchmark textures, and repeated 691 stage measurements.
* [Derivations and recolors](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L2481-L2509) run after the still pass. Create's short andesite casing first gets a layered result. Deriving it directly from the base then replaces 4,094 of 4,096 texels. The derived result matched the ZIP. Recolors inherit the source record at edition time and skip the separate still seam pass too.
* [Frame sheets](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L2511-L2545) carry each cell's recorded wrap into edition. Fixed-light and rolling paths consume a base edition. A source review cannot qualify motion or loop closure.
* Sandstone's base Y join is 1.522. The underside alone is 0.878. The region mask weights the latter 75.6% on top and 18.2% on the bottom. After assembly the join is 2.647. The roots already measure 2.022 over mud at 0.746. Wrapped resize alone yields 2.519 on sandstone and 1.620 on roots. A global quilt would remove smooth stone's rim and trade melon's Y problem for an X join of 1.989.

## Replay the field comparison

Use a separate disposable Superflat profile. These are replacement scenes. The measured client was Minecraft 1.21.1, NeoForge 21.1.268, [Coppermine 0.41.0](https://github.com/zekenaulty/Coppermine/commit/07fe98a8eb0a78afed4f3209a4eeaee169e362db), Create 6.0.10, MineClient Bridge 1.1.8 at d825eb5, McBotty and llvmpipe. Run at 1280×720, 70° vertical FOV, Spectator, yaw 0, HUD off. Fix noon and clear weather. Disable weather and daylight cycles, mob spawning and random block ticks.

1. Clear a 22 × 17 × 16 test space in the Overworld. For north-facing walls fill x 309…330, y −48…−33, z 320. Use a supporting row of stone at y −49. Add vanilla level-15 light blocks in the same plane at z 319. Use upright logs and roots. Face south at pitch 0, feet at (320.0, −41.62, 317.5) or (320.0, −41.62, 312.0). Teleport with explicit decimal coordinates.
2. For the ceiling use x 309…330, z 312…327, sandstone at y −40, light blocks at −41. Pitch −90°, feet at (320.0, −44.12, 320.0) or (320.0, −49.62, 320.0). The down face appears rotated 180°.
3. Check a centered 4 × 2 m white rectangle on black before each orientation. The measured extents were 822 × 412 and 258 × 128 pixels. Confirm the near block and face by ray hit. For both distances compare projected texels against the corresponding pack entry. Each repeated capture matched exactly.
4. Start separately with game and mod resources only, Test 28 alone, one trial above Test 28, the other trial above Test 28 and finally Test 28 alone. Each trial uses just the two target PNGs and format-34 metadata. Keep the same pack order and unchanged light. Both trials preserved the glowstone and polished andesite controls and all four calibration frames. Removing them restored every one of the 12 targeted frames.
5. The **quilt** trial adds just the child's ID to the call to `seam_fixed` after `colour_fixed`, then runs the standard `edition`, `unmagenta` and `layered` with the unchanged base. **Periodic** runs `tiling.make_periodic` at its default scale 1/32 on the ordinarily composed 64× output. Neither modifies a master.

Use complete projected blocks about the center of the frame. Pixels per block are `360 / (distance * tan(35°))`. Round the projected boundaries to pixels. Compare absolute changes between adjacent rows across internal horizontal boundaries using luma weights 0.2126, 0.7152, 0.0722. Average over the full visible width of those complete blocks. For broad bands, compare the brightest and darkest sliding row means over one eighth of a projected block. Transpose for vertical measurements.

| Mean horizontal jump at 8 m | Test 28 | Quilt | Periodic |
| --- | ---: | ---: | ---: |
| Sandstone | 14.60 | 5.41 | 2.15 |
| Muddy roots | 13.10 | 5.80 | 10.29 |

Periodic is the better starting point for sandstone. Some course repetition survives. On roots quilting softened the horizontal join but raised the vertical jump from 5.59 to 7.27. Periodic reduced broad horizontal variation from 7.74 to 3.39. Both retain the knots. Check root continuity and the repeating fork separately before adopting a repair.
