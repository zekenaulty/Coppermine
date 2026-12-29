# Copper & Canvas • Item edges, batch 2

[Issue #504](https://github.com/zekenaulty/Coppermine/issues/504) · Astra · Conductor · 29 December 2026 · Private candidates for review

**Start with the track, zinc ingot and Builder’s Tea.** The three silhouettes in Test 0031 follow the original game icons, while the painted objects sit elsewhere inside the canvas. The tea is especially clear. The original mask opens a hole in the drink and cuts a handle out of the background on the right. The painting has a real handle on the left. The proposed coverage follows that handle and preserves the tea, string and tag.

![Minecraft 64×. Original row above the repaired row](primary.png)

[Three backdrops in the client](panels.png) · [Held items](held.png) · [Actual dropped items](drops.png) · [Placed track](placed.png)

## How to review

Unpack the private **Conductor-504-edges-review.zip** in the handoff thread. Enable **one** inner ZIP above its matching [Test 0031](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0031) edition. Start with `overlays/CC-0031-create-trio-64x.zip`. The combined option is `CC-0031-edges-64x.zip`. The previous whisk and propeller are independent. Turn off the overlay and apply to roll back. Nothing here requires a change to the installed mod.

| Group | Items | What to check |
| --- | ---: | --- |
| create-trio | 3 | Open track ties, zinc bevel, left handle and unbroken tea surface |
| boats-and-rafts | 18 | Two oak paintings and their 14 wood variants, plus two bamboo rafts. Compare wood colors and the bottom-right plate. [Held examples](boats.jpg) |
| metals-and-tools | 15 | Nine other ingots, wooden axe and hoe, shears, piercing cartridge, red alloy wire and chocolate bar. Pay particular attention to the narrow handles at 16×. |

Each item is also available separately. [Order of all 36](order.txt) · [ZIP digests](overlays.sha256). The 120 ZIPs include alternative groupings, with 36 individual choices, three groups and one combined choice at each resolution.

### Native slot comparisons

Stock above each candidate, 64× then 32× then 16×. Six controls include the assembled mixer, andesite alloy, stone, whisk, propeller and apple.

![Hotbar at GUI scale 2](bars.png)

In the Work Belt rows, stock is on the left. Each pair contains nine items. Open at full size for native pixels.

![All 36 in the live 64× Work Belt](rows64.png)

[32× Work Belt](rows32.png) · [16× Work Belt](rows16.png)

### Static ZIP checks

[64×](icons64.png) · [32×](icons32.png) · [16×](icons16.png). The sheets show stock and candidate pairs enlarged with nearest sampling on light gray, dark blue and saturated red. The private kit includes the same checks across all 36 items. These sheets are offline composites.

| Pixel test | 16× | 32× | 64× |
| --- | ---: | ---: | ---: |
| Track openings between ties, areas in pixels | 1, 1, 1 | 6, 6, 5 | 26, 26, 26 |
| Tea handle opening | 3 | 18 | 67 |
| Zinc opaque pixels | 99 | 400 | 1,616 |
| Changed RGB pixels in the first three settled hotbar slots | 496, 476, 448 | 494, 464, 436 | 493, 456, 422 |
| Changed RGB pixels in the six controls or in the placed track frame | 0 | 0 | 0 |

## Where transparency is lost

The paid path already supports alpha. [The catalogue](../../../scripts/art/catalog.py) opts in selected plant silhouettes and separates them after a previous transparent sheet rearranged the subjects. Of 977 item silhouette **entries** in the checked-in paint plans, 934 have a named sheet and 13 set `sprite`. Those are plan counts. No paid job history or spending is inferred from them.

All three targets were ordinary 3×3 sheet cells. Their saved records identify silhouette jobs, with no sprite flag. [The painter](../../../scripts/copper_canvas.py) normally requests a sheet with layout guides on magenta. Only a sprite job adds `background="transparent"`. The conventional path converts to RGB and restores the source alpha in finishing and again at edition time. A transparent repaint sent through that path can still fail. The existing material and family layers are prompt text. The pack’s layer graph composes dependent faces such as ores over stone. Neither automatically provides editable foreground layers for these icons.

**The proposed path** keeps RGB from approved art, with separate registered coverage for the rails and timbers or the handle, body and tag. These are saved contours over existing art. They do not reconstruct hidden surfaces. Composite back to front at master resolution, resize premultiplied color once, threshold area coverage, check the openings after scaling and zero every invisible RGB pixel. At 16× and 64× explicit reviewed joins and tip decisions keep the hoe and shears continuous. Every candidate is one four-connected subject. Individual 16× openings can be as small as one pixel.

For future commissions, spend zero requests when a usable painting exists. For a confirmed single-layer item needing new art, preview one subject with actual transparency. Inspect the returned alpha and its registration before assigning any master. Keep reusable parts on aligned layers only when they actually vary. Standard dimensioned sheets, seams, animation, tinted layers and model UVs still need their original constraints.

## Proposed pipeline changes on the review branch

- [Offline item review](../../../scripts/canvas_item_edges.py) inventories model references and checks the delivered mask. Its `transparent_request` helper builds a single-item job in memory with a clear background and item-specific wording. It cannot send a request itself. The three real plan entries gave transparent previews with the style reference explicitly omitted for this offline test. The snapshot omits the private style reference and paid responses. Real provider response quality, cost and fidelity remain untested. No call or production plan edit.
- Mixed sprite and ordinary cells previously inherited the first cell’s background and decode mode. The proposed guard rejects both orderings before painting or decoding. It does not split the sheet into more chargeable jobs.
- [Sprite coverage](../../../scripts/art/canvas_guides.py) uses a summed-area calculation for the binary growth operation. It gives the same result as checking for any opaque pixel under the old square maximum filter. The old 56-test plan group took 130 s here. The expanded focused run took about 9 s with a different test mix and client load. Treat this as a local observation. Regression fixtures compare actual pixel masks, including corners, holes and non-square canvases.
- No changes to the approved-item importer. These external-provider trials remain separate. The branch contains review code and derived evidence only. Before adoption, review the individual contours and run a clean full art build and normal PR checks. The current optional preview helper deliberately has no connection to a paid queue.
## Reproduce

Use the [0031 release](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0031) with definition `16e773ec1f68799ef358854618385702672ca3f8`, pipeline `0387cd9e04275cf75e48077e687cdd5249bae510`, approved art `7c5d328565189b6b8c62407f813ae8d83e7b906d` and snapshot 5 ID `01887e9944d91218a4ded8ecb1c4454d9bcbef07dbc9b693a7edc294480a7b74`. Review code is on `astra/issue-504-item-edges` based on `ca4d18f759f5d4b1a6f4c7c656fbce2e91287a03`. Art and packer were unchanged since the [whisk trial](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8194456244) when this work began.

1. Verify the original ZIPs against the release checksums and the locked provider cache. This run checked all 22 mod JARs, vanilla client SHA-1 `30c73b1c5da787909b2f73340419fdf13b9def88`, the selected 22 PNG/JSON master pairs against the manifest and the 14 dependent boat recolors. The installed Create provider was 6.0.10 with SHA-256 `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`.
2. From the code root, use Python 3.12.14, NumPy 2.3.5, Pillow 13.0.0 and Inkscape 1.4. Keep the art checkout separate. Run the following with the kit extracted, absolute paths and a new scratch output. This is offline. The private recipe uses the verified masters and the real recolor rules. It draws selected SVG coverage planes, combines them, validates shapes and uses `canvas_patch.build` with an exact expected member list.

```bash
python3 scripts/canvas_item_edges.py "$baseline/Copper-and-Canvas-64x-0031.zip" --client "$client"
PYTHONPATH=scripts python3 "$kit/recipe/build.py" --art "$art" --client "$client" --base "$baseline" --out "$fresh"
diff -u "$kit/overlays/SHA256SUMS" "$fresh/overlays/SHA256SUMS"
PYTHONPATH=scripts python3 -m unittest copper_canvas_test.PlanTest canvas_item_edges_test canvas_item_sheet_test canvas_patch_test
```

3. [Provider trace](providers.txt) gives source identifiers, digest prefixes and variant parents. The block resource inventory includes the track item alongside the block resources. The direct model check finds the icon only on `create:models/item/track.json`. Placed variants resolve through the track block models and use resources such as `standard_track` and `standard_track_crossing`. Both other primary items are also direct generated icons. All 108 stock PNGs matched the actual 0031 members byte for byte on selected replay. The full ZIP controls were constructed from the originals. Every member of all three controls agreed with the original plus the selected changes. Exactly 36 item PNGs changed per edition. Metadata is identical. This is a full archive comparison and a selected master replay. A complete repaint or rebuild of the whole art library was outside the trial.
4. Rebuild into a second fresh directory. All 120 overlay hashes and all three full controls matched. The focused Python checks passed locally for this offline review. No release or PR workflow was run.
5. For client proof, the isolated QA build used `sh gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar` at the code base above. Coppermine 0.41.0 SHA-256 `0dd8ac694fc25e1327f9a371bdbbefc1f055e35ff88915976ec402383d747ca6`, Minecraft 1.21.1, NeoForge 21.1.268, Java 21, McBotty with a dedicated loopback server and disposable flat seed 504. One player, fixed noon, night vision, peaceful, clear weather. Client at 1280×720, GUI 2, default FOV, mips 4, 5 GiB, llvmpipe without shaders. Flywheel reported its Colorwheel-to-Flywheel backend fallback. [Loaded file order, captures and control digests](client.txt).
6. Use a floor at Y −61. Center three item displays at X 47.5, 50.5 and 53.5, Y −58.4, Z 44.7, scale 2.4, yaw 0, display mode none. Place white, black and lime concrete at Z 45 respectively. View from (50.5, −60, 40.25) with yaw/pitch 0. Check the hand in front of cyan concrete from (42.5, −60, 43), pitch 4. Drop single real item entities at X 42.03, 42.5 and 42.97, Y −59.94, Z 44.22, and view from (42.5, −60, 42.35), pitch 34. Rotations vary. Compare six real straight tracks from (57, −60, 45) through (62, −60, 45), shape xo, viewing from (59.5, −60, 42.45), pitch 26.
7. At every size, load the matching original, then the combined overlay above it. Check the three main lineups, track control, three held items and all 36 slots. At 64× also capture each candidate held, representative drop groups, F3+T, removal of the overlay, the standalone patched pack and a final return to stock. Individual and subgroup ZIPs were compared by member hash. Only the combined candidate stack was exercised live. The 32× and 16× standalone controls and separate rollbacks were file checks only.

[Pixel checks](measurements.json) use decoded RGB in the listed rectangles with right and bottom excluded. The first 64× load varied in background and first-person shading across reloads. Use the settled stock capture `back64` for the matched hotbar and held comparison. Original and rolled-back 64× Work Belt rows and all three full display views matched exactly. The standalone 64× control matched the overlay in all measured regions. The reloaded and final rollback hand crops for track differed from their respective controls by 48 and 45 pixels. No pixel-exact claim for those two held frames. All other measured regions in the final rollback matched the settled stock capture. Client and server exited cleanly.

## Scope and next review

- [Item triage](item-triage.json) is identical for all three editions. Out of 1,040 item texture entries, 534 were simple direct cutouts matching source alpha. I screened those visually at 64×. The rest comprised 179 without a direct match, 162 shared or indirect, 105 custom or layered, 59 with independent alpha and one solid or translucent. These categories describe file structure. An exact mask is often correct.
- [Entity triage](entity-triage.json) is a separate 64× static pass using the project rig matcher. Of 532 resources, 512 matched a named rig, four matched by size only, ten had no match and six had opaque source sheets. Keep model-specific UV checks for these. No entity texture was changed. A texture matching the old alpha can still be correct for folded or moving geometry.
- **Next in order** • inspect the three clipboard override states together, then compare partial and finished track for intentional end treatments, then verify the three custom mechanical mob skins against their actual renderer UVs. These require state or model evidence. Avoid extrapolating from the flat item trial. Review the smallest tie gaps, hoe grip and boat shapes before further adoption.
