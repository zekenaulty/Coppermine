# Test 0032 · sugar cane and grass sides

[Zeke’s cane report](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8198460755) and [grass report](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8198670780) reproduced. This is an optional private trial with two PNGs per edition. It changes no pack recipe, production defaults, master, grass top animation, dirt base, block model or growth behavior. It shares no texture paths with the [95 other review candidates](../504-workshop/README.md). Tested separately. Place the matching CC-Botanical-Review ZIP above [Test 0032](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0032) with the client closed. Remove it to roll back.

## In Minecraft

Each row pairs the released pack on the left with the trial on the right. Rows run 16×, 32×, 64× from the top. Click for the larger views.

[![Side cap in badlands](badlands.jpg)](badlands.jpg)
[![Side cap in jungle](jungle.jpg)](jungle.jpg)
[![One-, two- and three-block cane, close view](near.jpg)](near.jpg)

[All three heights head on](cane.jpg) · [angled view](angle.jpg) · [stacked tile pairs](stacks.png) · [measurements and hashes](measurements.json)

| Size | Cane lanes crossing the join | Changed cane texels | Painted cap outside old tint | Old tint over soil | New left and right depth |
| --- | --- | --- | --- | --- | --- |
| 16× | 2 → 4 of 4 | 17 | 19 of 64 | 0 | 4 and 4 |
| 32× | 2 → 4 of 4 | 61 | 77 of 257 | 0 | 8 and 8 |
| 64× | 2 → 4 of 4 | 249 | 301 of 1,016 | 5 | 15 and 15 |

**Cane.** At half alpha on the 1024² Snapshot 5 painting, the first and third roots span x 99–181 and 541–611. Neither intersects a visible top pixel. All three packed sprites match the standard master conversion after premultiplication. At each size only lanes two and four support a continuous path. The trial carries each stem through the upper leaf boundary to meet its own base. It retains gaps and removes clipped leaf tips. The 16× version also bridges a diagonal break. The root and upper rows now match exactly. Four independent four-neighbor paths cross two stacked copies, with no floating fragments. The same tile renders at every height, so a single plant still has four blunt tips. A separate leafy crown would require a distinct growth-state model.

**Grass.** [Layer comparison](layers.jpg) shows the overlay above the base side. Columns show the painting with alpha, its underlying RGB and the packed 64× pixels. The old mask cuts the blade band and leaves a smooth tinted area above bright fixed-color flecks. The trial maps the base side’s painted grass to a neutral light-and-shadow layer. Minecraft supplies biome color. The measured cap uses a color test specific to three hash-pinned inputs. The field looks continuous across the row in both biomes. The silhouette is a straight four pixels at 16× and has more edge variation at 32× and 64×. No global mask or tint rule follows from this experiment.

## Spill diagnostic

[Fixture](fixture/comparison.png) · [strict mask on the grass overlay](grass/comparison.png) · [broader pink probe](grass-pink/comparison.png)

The [standalone diagnostic](../../../scripts/canvas_spill_audit.py) records each first successful fill round and direct wrap donors in separate arrays. Zero means untouched, −1 unresolved. Crossing bits 1 and 2 indicate X and Y. A near donor filled using a seam in a previous round does not count as another direct crossing. Heatmaps highlight those crossings with outlines. The four views exclude wrapping, enable X only, enable Y only, then enable both. Each both-axis result must match the corresponding production despill byte for byte.

* [Synthetic fixture](fixture/summary.json) has 36 targets out of 221. Each mode fills 35. Maximum depth is 7, 4, 5 and 4 respectively. Direct crossings total 0, 5, 7 and 11, with one overlapping X and Y donor location in the last case. The isolated target remains unresolved. Current production leaves its RGB black with the original alpha, despite the docstring describing magenta. Read the depth map to detect this case.
* [Strict spill](grass/summary.json) finds zero hits on the saved overlay. The [pink mask](grass-pink/summary.json) selects 31 of 1,048,576 pixels. All fill at depth one. Only (1023, 125) takes a direct horizontal donor. Disabling X changes one output pixel, disabling Y changes none. There is no support here for attributing the broad smear to wrapping. These probes cannot reconstruct cleanup before the saved master. Preserve current defaults.

## Reproduce

Use the published 0032 ZIPs and the [Snapshot 5 art tree](https://github.com/zekenaulty/Coppermine/tree/7c5d328565189b6b8c62407f813ae8d83e7b906d). Set PACKS to the download directory, ART to the checkout root and OUT to an empty scratch directory. The [offline replay](../../../scripts/canvas_botanical_trial.py) rejects other inputs. The three ZIPs from the portable replay matched those loaded in the client byte for byte. All 86 local Canvas tests passed, including seven new ones. No release or CI request for this evidence branch.

```sh
python3 scripts/canvas_botanical_trial.py --packs "$PACKS" --master "$ART/masters/minecraft/block/sugar_cane.png" --out "$OUT/replay"
diff docs/evidence/504-botanical/measurements.json "$OUT/replay/measurements.json"
G="$ART/masters/minecraft/block/grass_block_side_overlay.png"
python3 scripts/canvas_spill_audit.py --fixture --out "$OUT/fixture"
python3 scripts/canvas_spill_audit.py "$G" --out "$OUT/grass"
python3 scripts/canvas_spill_audit.py "$G" --mask pink --rounds 16 --out "$OUT/grass-pink"
python3 -m unittest discover -s scripts -p 'canvas_*_test.py'
```

Used a disposable Minecraft 1.21.1 client and dedicated superflat server, seed 504, game checkout `a5d1347cd1d1ad87336172345ee9214a8f06eaee` with the same tree as the released tag `1a3736171ef68e964d13e23214ee0d0dbc042f02`. Viewport 1280×720, HUD hidden, noon and night vision. Random ticks paused for fixed growth states, restored to 3 afterward. No timed growth test. Build sugar cane 1, 2 and 3 blocks tall at x 124, 126 and 128 with bases at y −60, z 99 on sand, water at y −61, z 100. Use positions (126.5, −60, 94.6), (130.5, −60, 95) and (128.5, −60, 97.1) with yaw/pitch 0/1, 38/1 and 0/2. Make 13-block rows of non-snowy grass over dirt centered on x 110 and 142, y −59, z 71 in jungle and badlands. View from x + 0.5, y −60, z 68.5 at 0/5. The server confirmed all three upper cane blocks and both biomes in all seven captures per view.

[RGB frame checks](frames.json) compare stock 64×, trial 64×, stock 16×, trial 16×, stock 32×, trial 32× and stock 64× again. Use the original RGB bytes before JPEG or resizing. Grass crops are 886×165 from (197,182). Full-width cane crops retain the first 460, 420 and 540 rows for front, angled and near. The [uncropped rollback difference](rollback-water.png) shows why the lower region is excluded. Animated water changes between captures. All five 64× crop hashes returned to their initial values and the trial changed every intended view. Both processes exited successfully. As with the workshop trial, a cold launch avoids relying on [repeated font reloads](../504-workshop/README.md#reload-risk).
