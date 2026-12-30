# Cut asurine and four open surfaces · #579

This is a private-build comparison of [Test 0032](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0032) with a candidate for one Create texture. Keep [the field survey](../README.md), the [ranked 64× queue](../flagged.csv) and the [five-face trial](https://github.com/zekenaulty/Coppermine/issues/579#issuecomment-8140878741) as historical evidence. No new release or motion verdict.

## Which surfaces need looking at?

[Coverage by texture](coverage.csv) uses the original [inventory](../inventory.py) and [axis expectations](../classify.py). On clean main `0ad294535972a4fe7875c578396b681acbd87631`, replayed the inventory with the new checkout, library and ZIP pins, retaining client and mod digest checks and recording fresh block and table hashes in scratch space. Used the same history inputs, appearance, references, axes and role functions. Left the historical verifier and its fixed Test 28 digests intact.

| Provider | Source IDs | Packed | Comparable stills | Flagged 16× | 32× | 64× | Any size | Main stills |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Minecraft | 1,012 | 1,011 | 560 | 78 | 162 | 243 | 259 | 551 |
| Create | 961 | 959 | 444 | 117 | 202 | 265 | 291 | 444 |
| Coppermine | 189 | 189 | 134 | 19 | 48 | 88 | 91 | 134 |
| All | 2,162 | 2,159 | 1,138 | 214 | 412 | 596 | 641 | 1,129 |

Each release ZIP has 1,178 opaque squares (40 rectangular sources excluded), 838 cutouts, 85 partial-alpha and 58 animated block IDs. At 64× there are 2,145 distinct packed pixel arrays. Main's nine new animations leave the still denominator. Their static substrate scores are retained here only for 0032. Current source has 64,709 static face references and 15,807 state choices. The CSV's cube_faces counts full-UV cube faces expanded over state choices.

The 1,138 IDs, families, X/Y roles, cube counts and 64× flags match [the earlier table](../expectations.csv). X crosses left/right and Y crosses top/bottom. The 2,276 axes include 521 continuous, 560 intentional joints, 89 directed, 892 model-dependent and 214 unresolved hypotheses. A flag requires a join above 1.6 or drift above 1.8 and above 1.35 times the corresponding source metric. There were 52/182, 117/359 and 202/546 X/Y flags respectively, including 12, 22 and 42 expected continuous axes. These scores prioritize inspection. This pass sampled five previously observed breaks and one designed border, leaving 1,132 IDs outside this visual comparison.

## What changed since Test 28?

The published 0028 64× ZIP (`4336c98b2fa7ad16e9e8f800328717c29935f592289e7fd6465811c8a1a565ee`) and 0032 have byte-identical PNGs for all six faces. The paintings, records and both layer bases still match Snapshot 1. Replaying references against `f59803ec59b2669362ad728771b82bac112e4b43` reproduced both [original CSV digests](../inventory.py). All five targets' model and state rows matched main exactly.

| Texture | Models / state choices | Consumers | Route |
|---|---:|---|---|
| create:block/palettes/stone_types/cut/asurine_cut | 9 / 53 | cut asurine, slab, stairs, wall | guided |
| create:block/palettes/stone_types/cut/tuff_cut | 9 / 53 | cut tuff, slab, stairs, wall | guided |
| minecraft:block/sandstone_bottom | 6 / 44 | sandstone, slab, stairs | underside over sandstone |
| minecraft:block/muddy_mangrove_roots_side | 1 / 3 | muddy mangrove roots | roots over mud |
| minecraft:block/melon_side | 1 / 1 | melon | guided |

The three guided faces have wrap off. The layered faces bypass quilting and inherit their base before the painted overlay. The final PNG is the test point. The candidate runs the existing periodic correction on cut asurine after sharpening and before caching. It requires the reviewed master digest and opaque RGB output at a supported size. No global wrapping, source editing or alternate variants.

## Reproduce the selective build

Use [0032's manifest](../../../../releases/copper-canvas/test/0032.json), producer `cb4e2654f1f496367db7a62a9ec5cce737e889fa`, Snapshot 5 `7c5d328565189b6b8c62407f813ae8d83e7b906d`, client and providers from [the inventory](../inventory.md) and the locked authoring environment. The SHA256SUMS digest is `529a91b58ddb41f5aee29c77bb5ee731ab1b8a08cebf7dd29564e8ffeea0f3eb`.

| Size | Released ZIP SHA-256 | Candidate asurine PNG SHA-256 |
|---|---|---|
| 16 | de57a59f949fa4c4fd5e9257c1930c5db540eeda856684796e2e8ed0d40bad33 | f602cae2ae7c659b9b7a8b1155499572205a56de2f889580ff032f1a2c61c051 |
| 32 | 2ce2192f47218cf76e654999cb51ec522842dbf51331d1e472a4e9638dc8efb5 | 132d49aed105cd0568170b7297dcb37a9917d387e203a5fe01e44bb5c2725d18 |
| 64 | eb67708c427fa6fc799be6efa7ff5efa8ab8b71689c8786248eb7112bcf369c8 | 0aec265f7f57ac6f53e56646c77dd8aad78a463b206bd15e444d3ff423ad48bc |

Run in Bash on main and the candidate with separate empty destinations and COPPER_CANVAS pointing at Snapshot 5.

```bash
for n in 16 32 64; do
  python3 scripts/copper_canvas.py pack "$OUT/$n" --size "$n" --name 'test 0032' --only \
    create:block/palettes/stone_types/cut/{asurine,tuff}_cut \
    minecraft:block/{sandstone_bottom,muddy_mangrove_roots_side,melon_side,polished_andesite,sandstone,mud,glowstone,redstone_block,redstone_ore,deepslate_redstone_ore,nether_gold_ore,nether_quartz_ore,soul_sand,soul_soil,grass_block_top}
done
```

All 27/34/34 baseline files matched the prior complete motion builds, whose only differences from 0032 were nine strips plus nine metadata entries per size. Only asurine changed in each selective rebuild. No full candidate rebuild. Separate pending 0033 reader `45972d314e9044cdfe01f56d4139e3178c6ae653` and [Snapshot 6](https://github.com/zekenaulty/Coppermine/pull/826) `dea7d380cd82ce310d33a96ad030e1ccda587731` were excluded. None of the 97 repair paths targets these faces. [Conductor's independent receipt](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8200599971) covers those local packs.

## What did the correction preserve?

Measured with [tiling](../../../../scripts/art/tiling.py) and [seam_profile](../../../../scripts/art/seam_profile.py). X and Y are join ratios. Corner range is the difference between the lightest and darkest of the four meeting texels in Rec. 709 luma. Interior detail is the mean absolute adjacent luma step excluding wrap.

| Size | X | Y | Corner range | Interior X / Y |
|---|---|---|---|---|
| 16 | 1.001 → 0.648 | 1.166 → 0.737 | 8.08 → 6.50 | 10.45 / 11.43 → 10.48 / 11.23 |
| 32 | 1.674 → 1.243 | 1.599 → 0.898 | 22.43 → 14.51 | 7.93 / 9.78 → 7.92 / 9.75 |
| 64 | 2.074 → 1.580 | 2.248 → 1.373 | 25.72 → 18.15 | 6.41 / 8.05 → 6.41 / 8.07 |

Both drift scores fell at every size. The correction is not a reconstruction of crossing rock facets. At 64× the wrap's Y step score falls from 11.65 to 3.25, but the strongest stripe score rises from 2.23 to 2.89 at cut 61. At 32× the strongest Y stripe goes from 3.27 to 3.60 at cut 30. Review those near-edge shadows. The dark diagonal landmark repeats every block.

## Matched private client views

[Frame measurements and decoded RGB hashes](views.csv). Use Minecraft 1.21.1, Create 6.0.10, NeoForge 21.1.268, Coppermine at the 0032 producer, MineClient Bridge 1.1.8+drag1 and McBotty. Each cold client used a fresh disposable Superflat world, seed 579, Spectator, noon, clear sky, cycles and HUD off, 1080×640, llvmpipe. No live reload. Each QA pack starts from the matching released ZIP. For paired sampling in one world, assign the five periodic trial PNGs and unchanged polished andesite to white, orange, yellow, red, blue and lime wool respectively. At 16× and 32× swap the asurine pair so the correction appears on Create cut asurine itself and the original on white wool. At 64× the baseline uses Create and the trial uses the cube proxy. These scratch packs are separate from the selective producer builds.

| Size | QA ZIP SHA-256 |
|---|---|
| 16 | ce273b5b6b3d65642155df5e7bb8d8b45acea7c0a3ef7ca66eb96ca0b2c77cad |
| 32 | 804eaf07adfbdc2c8643cf70e2983dc25c8cb56b0376677e6f0692d4b02e7834 |
| 64 | de949fae6f570664784abe2a6a6bf8f3076fae81a8f5047b4139514a9d669615 |

Replace the same wall from (-15,77,0) to (15,94,0). Face south from (0.5,83.88,−2.5) and (0.5,83.88,−7.5). For the underside remove the wall and fill x,z −15…15 at y=90. Look straight up from (0.5,85.88,0.5) and (0.5,80.38,0.5). The ceiling lacked uniform light at 64×, so exclude both 64× ceiling pairs from judgment. At smaller sizes use level-15 lights at y=89.

Follow [the original measurement procedure](../README.md#replay-the-field-comparison) with a block centered on screen. Use the measured flying projection of 320 / tan(38.5°) pixels at one metre. Round half-block offsets to pixel boundaries, taking only complete tiles. X measures changes across columns and Y across rows. Band is the range of sliding mean luma over one eighth of a projected block. Compare within each pair only.

## Decision

Advance cut asurine alone for review. Across the six paired views, X and Y jumps fell and the horizontal band weakened. The vertical band increased by 0.12–0.42 luma units. This is less than one luma unit, but it **does not reproduce the earlier four-metric win**. At 64× close range a faint straight shadow remains. The repeating facets remain legible. No obvious new soft strip or corner knot in the sampled walls. Keep an ordinary player judgment separate.

| Asurine | Distance | X jump | Y jump | X band | Y band |
|---|---:|---|---|---|---|
| 16× | 2.5 | 7.91 → 5.44 | 9.85 → 6.47 | 10.00 → 10.42 | 10.45 → 9.32 |
| 16× | 7.5 | 7.88 → 5.42 | 9.86 → 6.48 | 10.35 → 10.76 | 10.75 → 9.62 |
| 32× | 2.5 | 10.37 → 7.31 | 12.03 → 5.74 | 9.90 → 10.04 | 9.45 → 7.90 |
| 32× | 7.5 | 10.41 → 7.30 | 12.04 → 5.76 | 9.92 → 10.04 | 10.17 → 8.63 |
| 64× | 2.5 | 10.33 → 8.15 | 14.61 → 8.11 | 9.81 → 10.01 | 9.45 → 7.55 |
| 64× | 7.5 | 10.30 → 7.61 | 13.28 → 7.56 | 9.70 → 9.88 | 9.89 → 7.97 |

Five of six polished-andesite pairs were pixel-identical. The 32× near pair differed at 316 pixels confined to screen column 449. Replacing that column with its left neighbor in both measurement arrays made the control identical and changed asurine's four readings by at most 0.004. The table uses the original frames.

Keep the other four out of this patch.

- **Sandstone underside** is next. At 32× and 8 m, Y jump fell from 15.63 to 2.98 but X band rose from 4.48 to 4.97. At 16× the four-corner luma range grew from 23.46 to 33.25. Try correcting Y on the composed face under uniform light, including a fresh 64× ceiling.
- **Muddy roots** still have knotted ends. A smoother row does not reconnect a root. Inspect the overlay against mud and check the rotated side uses before any painting decision.
- **Melon** retains a 64× Y join ratio of 2.34. The vertical rind bands grow much stronger. Preserve the X pattern in a Y-only trial.
- **Cut tuff** trades smaller jumps for stronger bands. At 64× near, Y band went from 6.48 to 9.85. Compare a local facet repair next.

No stair, slab, wall-variant, rotated-root, animation loop, alternate-neighbor or blind-review verdict. No private captures or art are included.

## Verification after #828

Rebased on `88e181dc5563f3c211fdd163ac29f32ddfa80a6a`. [The separate 0033 recipe](../../../../releases/copper-canvas/test/0033.json) landed during this pass. Of its 97 approved overrides, the five block IDs were previously cutouts (static saw, grass side overlay, sugar cane) or animated (reversed saw, stonecutter saw). None intersects this still comparison. The provider lock and model assets did not change. Repeated the selective build on the new code with Snapshot 5 using only cut asurine and polished andesite. All 23 emitted files matched the earlier candidate across sizes. Snapshot 6 production and publication remain separate.

The offline Java 21 test-profile compile passed. With no CI window requested, ran focused offline checks on the three PlanTest cases for asurine, seam_fixed and the layer graph, plus scripts.art.seam_profile_test and canvas_repairs_test. All 20 passed. No GameTests requested or run.

The three cold clients ran from 22:15 through 22:32 UTC on 2026-12-29. All 72 paired-view entries matched their own second exposure exactly, including the excluded ceiling. Projected luma correlation for cut asurine was at least 0.996 rounded to three decimals. All clients exited cleanly. No reload or font-fix claim.
