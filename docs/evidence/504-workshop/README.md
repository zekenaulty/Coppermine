# Copper & Canvas · #504 workshop review

**Keep the batches separate.** [Test 0032](https://github.com/zekenaulty/Coppermine/actions/runs/52599529978) contains the 38 previously accepted items per size. The 95 textures below are a private, removable review overlay for each size. A second full offline build reproduced the three archives byte for byte. All 79 Canvas tests passed on this branch. This branch carries evidence, the scanner and a standalone saw trial. It changes no release recipe, game assets, models, provider files or production packer.

| Look here first | Comparison |
| --- | --- |
| [Omni Tool, pistol and shotgun](materials.jpg) | 64× in hand, stock left and candidate right |
| [Hotbar](bar.png) · [inventory](bag.png) · [grades and fittings](grades.png) | Matched slots at actual game scale |
| Horse faces [before](baseline-noses.jpg) and [after](live5-noses.jpg) | Same animals, camera and light |
| [Standing blades](saw.jpg) · [horizontal blades](saw-horizontal.jpg) | Stationary, +128 and −128 RPM. Top row stock, bottom row candidate |
| [Mesh and doors](frames.jpg) · [fish](fish.jpg) · [redstone and riding sticks](displays.jpg) | Real item displays against green, black and white. Stock left, candidate right |
| [Field tools](field-live.jpg) · [small entities](entities.jpg) | 64× stock above, candidate below |

## Published download check

[Test 0032](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0032) is a test prerelease. [#820](https://github.com/zekenaulty/Coppermine/pull/820) and [#822](https://github.com/zekenaulty/Coppermine/pull/822) passed review and CI. A separate [post-820 main run](https://github.com/zekenaulty/Coppermine/actions/runs/52596640890) failed the Sky Start Cobbleforge persistence test. [Main at the recipe commit](https://github.com/zekenaulty/Coppermine/actions/runs/52599503944) passed all 2,401 required GameTests. No game files changed.

Downloaded all three published ZIPs, manifest, build report and SHA256SUMS. All five file hashes passed. The definition commit, pipeline, artwork, snapshot, mod lock and editions matched. The [per-file comparison](release-check.json) recorded 3,948 entries at 16× and 4,511 each at 32× and 64×. Nothing added or removed. Only the pack description and 38 selected PNGs changed per archive. All 114 PNGs matched the approved packer output byte for byte and all 114 RGBA digests matched the contour plan.

The scanner ran again on all 12,560 released PNGs. Only the approved keys changed. Of the 921 previously matching item masks, 884 remain identical to the provider at 16× and 883 at 32× and 64×. The 16× chocolate bar retains the provider outline at that resolution. The 95 candidate texture paths do not overlap the release changes and the two timing records match the release.

Cold-launched the downloaded 64× ZIP in the same disposable client with no review overlays selected. [Live inventory proof](released.png) runs from 0031 stock to the prior 36-icon candidate, the independent whisk and propeller trial, then the published hero row and four rows of nine published items. [All 38 RGB slot crops](released-slots.json) match their individual trial captures. Compare hero slots 7 and 8 to pair slots 1 and 3, then each numbered row to its full64 row. The four unchanged hero controls also match 0031. [Live item displays](released-displays.jpg) show the track, zinc ingot and Builder’s Tea. Published 16× and 32× downloads were rescanned offline. Their earlier selective candidates were exercised live.

[Final overlay check on the published 64× ZIP](release-toggle.png) shows stock, combined CC-Review-95 and stock again. The [nine slot hashes](release-toggle.json) show changes to slots 1–6 and 8 alone. The andesite door and released whisk remained identical. Removing the preview restored every slot. This run ended with clean client and dedicated server shutdowns.

## What the scan covers

The [summary](audit/summary.json) and per-entry CSVs for [16×](audit/Copper-and-Canvas-16x-0031.csv), [32×](audit/Copper-and-Canvas-32x-0031.csv) and [64×](audit/Copper-and-Canvas-64x-0031.csv) screen **all 12,560 PNGs** in the verified 0031 downloads. The control has 3,854, 4,353 and 4,353 PNGs respectively. Per edition the scan finds 1,040 item, 532 entity and 2,159 block textures. It records provider, full sheet dimensions, SHA-256, alpha, model rig, aspect, hidden RGB, pink pixels and, for static cutouts, connected pieces and enclosed holes. No transparent texels retain RGB. An opaque gray matte can still be visible. This is exhaustive file coverage with sampled visual and in-game checks.

| Per edition | Provider alpha identical | Different | Opaque | Empty |
| --- | ---: | ---: | ---: | ---: |
| Items | 921 | 99 | 4 | 16 |
| Entities | 503 | 23 | 6 | 0 |

The first scan reported 919 items. Comparing the entire animation strips of `omni/drive_fixed` and `omni/wrench_cog` accounts for two more. Most entity textures are UV maps. Matching alpha on a model can keep its seams, eye layers or tints intact. Inspect the 145 entity aspect flags against their actual models before drawing conclusions. Leave the dynamic Bench Golem tint and Clockwork Armor alone.

### Reproduce the audit

Use the matching Minecraft 1.21.1 client, the locked mod cache, the checked-out Coppermine resources and the three [Test 0031](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0031) downloads. Verify SHA256SUMS first. Install the locked Canvas requirements. SciPy is optional for faster region counting. Use new output directories.

```sh
python3 scripts/canvas_edge_audit.py --client "$CLIENT" --out audit-local "$CONTROL"/*x-0031.zip
python3 scripts/canvas_blade_trial.py --out blade-local "$CONTROL"/*x-0031.zip
python3 -m unittest discover -s scripts -p 'canvas_*_test.py'
```

[Per-target digests](candidates.csv) cover the 95 review PNGs at each of three sizes. [Archive checksums](SHA256SUMS) distinguish the combined CC-Review-95 build from the earlier Workshop and Blades subset builds. With the client closed put one matching combined ZIP above the stock edition, then remove it to roll back. The ZIP name identifies the overlay because the packer preserves the underlying description. The combined archive changes 94 existing PNGs and adds the double-barrel icon. The two accompanying animation metadata files and pack header match stock exactly. No overlap with the release's 38 items. Raw sheets and preview ZIPs stay outside Git.

## Pipeline findings

* The API job currently requests transparent output for an explicitly tagged sprite. The older guide path imports RGB and `edition` can then use `apply_alpha` to stamp the nearest-neighbour game mask back onto the painting. Paying for a transparent repaint alone cannot protect the outline. The accepted [contour pass](../../../scripts/art/item_contours.py) filters foreground only, validates thin joins and openings and checks reviewed decoded RGBA after packing. It is bounded by item, source, painting and edition. The rest of the library still needs individual decisions.
* Choose the resource type **before** a paid call. For standalone item art use a transparent cell, generous clear margins and explicit gaps. See the [offline item flow](../../canvas-items.md). For a shared tool use registered fixed and tint layers, then separately check the held model's material bands. UV sheets, billboards and motion strips need their own sampling. Validate final ZIP pixels on cream, charcoal and teal at [16×](layer-check-16.png), [32×](layer-check-32.png) and [64×](layer-check-64.png). Verify actual slots and held views before accepting. No paid requests or blanket remasking here.
* The **shotgun** has a barrel layer in 0031. The absent resource is the separate double-barrel fitting icon, which falls through to the mod texture. There is also one shared held material sheet, `flintlock/atlas`, originally 16×64 with sixteen four-row bands. The square override collapses the rows and the wrong material appears in the held model. The trial restores 1:4 and filters each band independently, including the 64×256 version. The [before and after](materials.jpg) show the Omni Tool, pistol and reinforced shotgun. [Loaded crossbows](loaded.jpg) are a separate field tool check.
* **Muzzles** use only the half-open front face x [5,9), y [30,35) on a native 64×64 map. Sample the painted bridge and both nostrils between the seams per coat. All other RGBA pixels and all alpha are unchanged. The 64× grids run white, creamy, chestnut, brown, black, gray, dark brown, zombie horse, donkey and mule. [Chestnut, gray and donkey](three-coats.jpg) repeat in baseline and trial pairs at 16×, 32× and 64×.
* **Doors and mesh** use existing RGB under the provider mask. Restore the painted top rails and intact glazing. Jungle gets three clear slots around the two bars. Fit each mesh rail separately before scaling to keep all nine apertures independent. The item displays are ordered iron mesh, copper, brass, train, cherry and jungle. The andesite door stays stock. No placed door was edited.

## The mechanical saw

The 6.0.10 Create JAR uses `block/mechanical_saw/blade_{vertical,horizontal}_{inactive,active,reversed}`. Both powered directions sample `minecraft:block/stonecutter_saw`, with U reversed for the negative speed. Inactive uses `create:block/static_saw`. The vertical UVs use the lower half of the sheet. The tighter horizontal crop uses u [1,15] and v [9,16]. The ordinary stonecutter shares the moving texture.

The Snapshot 5 masters match inventory SHA-256 prefixes `e3b9850f4fc8` (moving), `3a134dae0acd` (stopped) and `445900db6297` (legacy reversed). The first paints a machine inside a blade. The second looks like a stepped dome. The third is nearly white but the current blade models do not select it. The generic light-strip pass keeps the provider silhouette. Both original timing records already describe three frames, one tick each, without interpolation. The isolated trial renders the blade alone with a stationary hub, steel highlights and a three-phase toothed rim. The unused legacy name receives a mirrored strip as a precaution. Its appearance in other renderers is unproven.

In the disposable flat world use up-facing saws with axis_along_first true and north-facing saws, three per group. Leave the first disconnected. Supply the others from a west-facing motor one block east or a north-facing motor one block south respectively. Set ScrollValue to −128 then +128. Read `Speed` from the saw block entities. Verified values were 0, +128 and −128 RPM for both groups. Place a stonecutter beside the upright group.

* [All editions](saw-scene.jpg) have stock on the left and trial on the right, 16× through 64×. The rightmost machine is the stonecutter.
* [Live movement](spin.png) shows three different sampled phases per direction and edition. Each pair of rows is positive then negative. [Capture data](motion.json) gives game tick brackets and RGB digests for the 248×97 crop at (516,414). Each candidate direction yielded three distinct crops across nine samples. The 64× negative control yielded only two sampled phases. Sampling was asynchronous and does not measure frame timing.

## What ran in Minecraft

NeoForge 21.1.268, Minecraft 1.21.1, Create 6.0.10. Isolated flat seed 504, daylight and night vision, 1280×720, GUI scale 2, software rendering, disposable client and local dedicated server. Tested offline release JAR SHA-256 `ab053c6835ec8d52071bfa960b77bce2af2ae02158e07aceb10e2817e06ce011` built from `6555d75ce9b0ecb95a2d80746d9f874d38fa2357`. The game tree is unchanged through the [pipeline](https://github.com/zekenaulty/Coppermine/commit/cb4e2654f1f496367db7a62a9ec5cce737e889fa) and [release definition](https://github.com/zekenaulty/Coppermine/commit/1a3736171ef68e964d13e23214ee0d0dbc042f02). The art reference is [Snapshot 5](https://github.com/zekenaulty/Coppermine/tree/7c5d328565189b6b8c62407f813ae8d83e7b906d). Use identical paired fixtures with and without the overlay.

* [Inventory](bag.png) and [hotbar](bar.png) pair controls and trials in ascending resolution. Columns are Omni Tool, pistol, shotgun, reinforced pistol and shotgun, double-equipped shotgun, double fitting, barrel fitting and stock whisk. For paired barrel fixtures use custom data `{FlintlockProgress:{Fittings:{barrel:1b}}}`. For the double fitting use `double:1b`.
* [Additional 64× comparisons](grades.png) pair the five Omni Tool grades and four explicit modes, fitted high-grade tools and four fitted firearm variants, then the mesh and doors. Use mastery totals 0, 5, 12, 22 and 35. The fitted tools have Engineering, Tilling and Shearing, Impact, Honed III, Geared Drive, Saw Arbor and Counterbalance. Firearm examples use 784 practice and a range of cores and fittings. [Held selections](fitted.jpg) also show the intermittent UI fault described below. These are visual fixtures. No firing or progression test.
* [Field states](field-64.png) are a static comparison of twelve sprites. [The live views](field-live.jpg) show the drawn bow, loaded arrow and rocket crossbows and rod at 64×. [Rollback](rollback.png) is stock, candidate, reload and rollback. [All nine 32×32 RGB slot crops](slots.json) at (444 + 36i, 521) match within the stock pair and within the trial pair. The unmodified arrow slot also changed between different stacks. Repacking the atlas can change a rendered crop even with unchanged file bytes.
* [Additional inventory controls](item-rollback.png) repeat stock, candidate and rollback in two sessions. [Slot digests](items.json) match for each corresponding stack across sessions, all nine slots. The riding sticks, comparator, repeater and fish were also shown on three surfaces. [Small entity captures](entities.jpg) use a stationary summoned dragon fireball, moving experience orbs and a real fishing cast. Orb positions vary. The sprite atlas has 16 separate cells. No claim of seeing all cells in-game.
* [Combined ZIP slot pairs](frames-slots.png) cover 16×, 32× and 64× in that order, each with control above trial. The last three columns are an unchanged andesite door, double-barrel fitting and unchanged whisk. At 64× only those two control slots held their original pixels with the trial active. All nine slots matched again after removal. For item displays use the same scale, noon light and three adjacent backgrounds. The mesh, copper, brass, train, cherry and jungle item displays ran with all three combined ZIPs. Individual subgroup proofs above use the same per-entry PNG bytes.

### Reload risk

Two runs hit a client-side bitmap font error. The call chain includes `NativeImage.checkAllocated`, `BitmapProvider$Glyph.upload`, `FontTexture.add`, `FontSet.stitch` and text drawing. One crash occurred while returning to JoinMultiplayerScreen after 64× rollback. A fresh client repeated the slot captures, disconnected successfully and rejoined. A later multi-size run failed while drawing the loading overlay during the change from 32× stock to the blade preview. Cold start with that exact 32× stack succeeded and produced all three movement phases in each direction.

[Menu evidence](reload-ui.jpg) shows intermittent black labels with only 0031 selected after a switch, readable labels on a subsequent blade stack, readable stock 64× and black labels after the 64× combined preview, then readable stock 16× and 32×. This comparison does not isolate a cause. The review overlays contain no font entries. Prefer a cold launch. A [fresh stock-only control](reload-control.jpg) cycled from 64× to 16×, 32× and back to 64× twice without black labels. The bottom row shows three consecutive F3+T reloads without changing the selected stock 64× pack. **The second reproduced black text without any candidate ZIP present.** The third cleared it, and the client disconnected and exited successfully. That isolates the text symptom from the candidate artwork. It does not prove whether the two bitmap upload crashes share a cause.

### Next checks by priority

1. Repeat the same-size stock reload with the player’s renderer in a disposable profile. Check font lifetime and glyph uploads before changing a font image or recommending frequent live swaps.
2. Inspect higher-contrast cod at 16× and the comparator center detail. In-game crops show an intact plate and posts. Raw and cooked cod remain quite similar at 16×.
3. Check the non-square entity UV references against their model-specific in-game surfaces, starting with a fitted saddle and harness on the corrected coats. Some pack textures use a deliberately different aspect ratio. Keep the stock mask on rigs that require it. No comprehensive survey of every pose, upgrade combination, shader, UI scale or gameplay transition is implied.
