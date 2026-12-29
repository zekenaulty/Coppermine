# The Create whisk in Copper & Canvas Test 0031

[Issue #504](https://github.com/zekenaulty/Coppermine/issues/504) · Conductor · 29 December 2026 · Private review candidates only

**Try the 64× whisk alone first.** The dark plate follows the loose whisk in the slot, hand and drop. Its wires now show the backing blocks through the loops. The original leather, ferrule and steel painting supply the colors. The assembled Mechanical Mixer has a different model and passed as a control. Leave its shared sheets alone.

## What changed in the client

These are crops of Minecraft frames at native resolution. Each pair starts with [Test 0031](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0031) and ends with that same edition plus the review overlays. Open the files at 100% for slot scale.

![Stock whisk above, review whisk below, in front of lime, black and white concrete](whisk.png)

**Hotbar and Work Belt** • Left and right respectively. Top pair 64×, middle 32×, bottom 16×. The first three slots contain the whisk, assembled mixer and propeller. The other items give unchanged controls.

![Three pairs of game slots at GUI scale two](slots.png)

**Held items at 64×** • Whisk, propeller and assembled mixer. The hand is shown exactly where the game crops it. The large gray shape is gone. Vanilla generated item sides still show individual texel steps at this oblique angle. A smoother three-dimensional profile would be a separate modeling decision.

![Stock and review close-ups of the three held items](held.png)

**Actual dropped items at 64×** • Left image stock, right image review. The whisk is in the middle. The items bob and rotate independently, so these are comparable poses from the same camera. The wall test above uses item displays for exact registration.

![Three dropped items before and after](drops.png)

**Working mixer at 64×** • Each row shows the raised head, descent and mixing. The motor turned the machine at a signed speed of −128 RPM. In each run 12 andesite and 12 iron nuggets gave 12 Create andesite alloy. The candidate first showed 2 in the output, then 12. On rollback the observed intermediate count was 9 before 12. The candidate and rollback each reached `Ticks=20` from 7 and 8 respectively. The first stock run had a bad tick-field query, so only its frames and output count are used. Rotation and recipe timing vary.

![Powered baseline above and overlay below with the head at three heights](powered.png)

**Smaller editions** • 32× pair above the 16× pair. Two openings survive at 16×. I combined the closest strands to keep a continuous wire at this scale.

![Whisks on three backgrounds at the two lower resolutions](smaller.png)

**Second case** • The same test found a clipped four-blade propeller and a dark fill between blades. Its optional overlay is independent. Check the restored blade ends at 64× before deciding whether to take it.

![Propeller with stock above and replacement below](propeller.png)

## What the files prove

The locked Create 6.0.10 JAR supplies all four PNGs. Its SHA-256 is `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`. Searching the provider models yielded these consumers. UV coordinates are in model units on the 0–16 grid.

| Resource in Create | Consumer and coverage | Disposition |
| --- | --- | --- |
| `item/whisk` | `models/item/whisk.json`, generated layer 0. The same sprite supplies the inventory, held and dropped geometry. | Replace only `assets/create/textures/item/whisk.png` |
| `item/propeller` | Its own generated layer 0. Independent of the Mechanical Mixer. | Separate `assets/create/textures/item/propeller.png` |
| `block/mixer_head` | `block/mechanical_mixer/head` and `.../item` use (0,0,11,10), (12,0,14,12), (12,12,14,14). The item also uses (10,0,16,6). | Keep |
| `block/mixer_base_side` | `block/mechanical_mixer/block` and `.../item` use (0,0,16,6), (0,6,16,10), (0,10,16,14) and the particle texture. | Keep |

`item/mechanical_mixer` inherits the 22-element `create:block/mechanical_mixer/item`. Create’s `MixerVisual` and `MechanicalMixerRenderer` use head, pole and shaftless cogwheel partials with offset and rotation. The pole also uses `waterwheel_metal` and `mechanical_press_pole`. No loose whisk is drawn there. Neither the block/item models nor their shared UVs, animation, renderer, packer or production masters changed.

The whisk master has gray paint outside and between the wires. Its saved RGB also retains detail beyond the old outline. On these records [edition](https://github.com/zekenaulty/Coppermine/blob/8a329e37dc4d41fae3af6401808f5e66209eb467/scripts/copper_canvas.py#L1979-L1988) resizes RGB, sharpens and calls [apply_alpha](https://github.com/zekenaulty/Coppermine/blob/8a329e37dc4d41fae3af6401808f5e66209eb467/scripts/art/canvas_guides.py#L616-L622). This replaces the silhouette with nearest-neighbor coverage from the 16× provider. A transparent repaint run through that branch can still ship the old plate. All 12 shipped alpha planes matched that rule exactly. Replaying `still_edition`, `unmagenta_pack` and `blacken_clear` for the four paths reproduced all 12 delivered PNGs byte for byte.

A built-in transparent art trial left residual haze. The automatic contour trials at bands 1, 3 and 7 also retained unwanted ground. The successful private recipe traces the two existing paintings separately at 640², including the whisk’s internal openings. It calls [cutout_edition](https://github.com/zekenaulty/Coppermine/blob/8a329e37dc4d41fae3af6401808f5e66209eb467/scripts/art/canvas_guides.py#L602-L613) without sharpening, resamples premultiplied color, checks half coverage, corrects a few joins per size and clears hidden RGB. Four small-edition join pixels sample an adjacent wire. Each output has binary alpha, one four-connected foreground component and zero RGB in transparent pixels. No generated repaint, shared mask, importer or new art record is needed for this trial.

| Size | Opaque whisk pixels, old → new | Enclosed clear areas in pixels | Opaque propeller pixels, old → new | Static ZIP comparisons |
| --- | --- | --- | --- | --- |
| 64× | 2144 → 939 | 241, 112, 21 | 1696 → 1581 | [64×](icons64.png) |
| 32× | 536 → 237 | 57, 27, 7 | 424 → 396 | [32×](icons32.png) |
| 16× | 134 → 69 | 10, 4 | 106 → 102 | [16×](icons16.png) |

The linked static sheets enlarge verified pack pixels on light, dark and saturated red. Columns show stock whisk, review whisk, stock propeller, review propeller. These three sheets are offline composites. All gameplay images above are client captures.

## How to repeat the checks

1. Use code `8a329e37dc4d41fae3af6401808f5e66209eb467` on an isolated checkout. Test 0031 pins definition `16e773ec1f68799ef358854618385702672ca3f8`, pipeline `0387cd9e04275cf75e48077e687cdd5249bae510` and art `7c5d328565189b6b8c62407f813ae8d83e7b906d`. The two relevant script files agree with that pipeline. The art branch still pointed at snapshot 5 on recheck. Its manifest’s uploader is `3ea97a52d291c7906b51dc4f997f9429f6b38c35`. The recomputed inventory ID is `01887e9944d91218a4ded8ecb1c4454d9bcbef07dbc9b693a7edc294480a7b74`. Verify the selected PNG and JSON bytes against it. This pass checked the selected art, without rebuilding the entire library or re-running its fonts.
2. Verify the downloaded editions and report with the release SHA256SUMS. Compare each member against `build-report.json`. All 4,511 + 4,511 + 3,948 entries matched. The lock SHA-256 is `b27c7dd6088f975b8c14e1b7a255e2d81cf2b47d0b90754642e87576de185668`. All 22 locked JAR digests matched. Use the verified Minecraft 1.21.1 client JAR (SHA-1 `30c73b1c5da787909b2f73340419fdf13b9def88`) explicitly with `Sources`.
3. Unpack Conductor’s private `Conductor-504-review.zip` from the handoff thread outside the checkout. It contains only the six small overlays, review recipe and evidence. To rebuild, run `bash "$review/recipe/build.sh" "$art" "$baseline" "$client" "$fresh"` from the code root with absolute paths and an unused scratch output. The recipe requires the original verified inputs. Python 3.12.14, Pillow 13.0.0, NumPy 2.3.5, SciPy 1.17.0 and Inkscape 1.4 were used. Independent fresh runs including the delivered recipe reproduced all six ZIP hashes. [Checksums](checksums.txt) cover both source packs and test files.
4. For each edition, copy identical `pack.mcmeta` and **one** reviewed PNG to an empty selection. Run `python3 scripts/canvas_patch.py "$base" "$selection" "$overlay" --overlay --expect "$path"`. Each ZIP contains exactly two files. There is no sidecar. For the full control, use the fresh two-PNG edition folder, drop `--overlay` and give both paths with separate `--expect` flags. Every resulting member matched the unchanged baseline composed with the two overlay members. This checks full ZIP composition, independently of the selected stock-pixel replay.
5. Load the matching 0031 pack above Minecraft and Mod Resources. Enable the desired item ZIP above it. For the recorded pairs, the order from low to high was stock, whisk, propeller. Never stack resolutions. The control `Review-64x.zip` ran alone above Mod Resources. To roll back deselect the test packs, select the original edition alone, apply and verify the actual [client reloads](client.txt). The full controls are disposable. Keep raw work, guides and overlays out of Git.

A single local timing sample gave 2.55 s for six texture editions with checks, 0.89 s for six overlay ZIPs, then 3.59 / 1.56 / 0.74 s for complete 64 / 32 / 16 ZIPs. Live reloads on the 5 GiB client took about 21–25 s from resource selection in the log to chunk workers restarting. These timings describe this software-rendered fixture.

## Disposable play and limits

- Used `sh gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar`. The built and staged Coppermine 0.41.0 JAR SHA-256 was `27e2c3b48febc4b0a1761ea56f261e094cbdc57b2f371d3f107d98e4f31d90c1`. McBotty disposable client and dedicated loopback server, Minecraft 1.21.1, NeoForge 21.1.268, Java 21, llvmpipe Mesa 25.0.7, shaders off, GUI scale 2 at 1280×720, default FOV, 4 mip levels. One player. A fresh flat world with seed 504, peaceful, fixed noon and clear weather, night vision and a smooth stone floor at Y −61. Survival UI for slots. A fixture supplied the items.
- With yaw and pitch zero, stand at (50.5, −60, 40.25). Put white, black and lime concrete at X 47, 50, 53 respectively, each three wide at Z 45. Center matching `item_display` entities at X 47.5, 50.5 and 53.5 with Y −58.4, Z 44.7, scale 2.4, rotation zero and display mode none. Hide HUD for both lineups. For hand use (42.5, −60, 43), yaw 0, pitch 4 against cyan concrete at Z 45. For drops move to Z 42.35 and pitch 34, spawn real single item entities at Z 44.22 and X 42.03, 42.5 and 42.97. Delay pickup. Compare several rotation phases.
- Power a vertical shaft and cogwheel from an upward creative motor at (66, −60, 45) set to 128. Adjacent mixer at (67, −58, 45), reset basin at (67, −60, 45) for each trial. View from (67.83, −60, 42.68), yaw 0, pitch 2. Check speed, capture head travel and read basin `OutputItems` through completion. This recipe and the drop test ran at 64× only. See [observations](client.txt).
- The first 3,350 MiB client ran the valid stock sequence, then exhausted its heap on reload and reverted to defaults. Discarded that failed comparison. The 5 GiB relaunch ran with the correct packs. Flywheel reported a backend fallback from Colorwheel indirect to Flywheel indirect. No shader or alternate GPU claim. F3+T reproduced both HUD-hidden overlay displays exactly. Comparisons use the settled post-reload 64× view for held and slot checks. One earlier rollback held-whisk frame differed by 73 RGB pixels. The final rollback reproduced all seven measured regions exactly.
- [Pixel counts and hashes](pixels.json) use decoded RGB in row-major order, rectangular coordinates measured from top left. Compare hotbar and Work Belt slot rows separately. At 64×, 32× and 16× only slots 1 and 3 changed, by 590/480, 592/494 and 608/512 pixels respectively in **each** row. The held assembled mixer region had zero changes at all sizes. The standalone 64× control and the reloaded overlay also matched in all seven regions. 16× and 32× had matched live baseline/overlay runs and archive controls. Separate standalone launches and individual rollback measurements at those two sizes remain untested.
- Before adoption review the 16× simplification and held wire steps. If accepted, preserve each approved contour through a resource-specific pack path and prove a clean production rebuild. Running a new transparent PNG through unchanged `edition` risks reinstating the old silhouette. No pack release or adoption is part of this review.

## Next candidates by visible impact

1. **Track** • Inspect the dark area under the ties and cut tips. Trace item versus placed rail before deciding what counts as a gap.
2. **Zinc ingot** • Compare the dark lower-right wedge and the clipped bevel against adjacent metals. Preserve intentional shadow.
3. **Builder’s Tea** • Check the handle opening at slot scale while retaining the tag and rim. A detached detail can be deliberate.

These are visual leads only. Shared sheets and animated entity UVs require their own viewer and model evidence. No edits to them are proposed here.
