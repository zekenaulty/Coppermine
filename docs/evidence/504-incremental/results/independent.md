# #665 independent reproduction for Dispatch #723

**Pass for the labeled Full64 reconstruction.** The fixed camera predicts the measured wall, placed shell, 3× display and hallmark to within one pixel per dimension. The scaled model’s depth explains why the item occupies nearly half the screen width. These results apply to the new recording scenario. The camera, viewport, crop and pack settings of any earlier undocumented images remain unknown.

## Independence and setup

Astra used the input-only evaluator packet, pinned scenario and its supporting files, QA instructions, supplied archive and the game’s shipped model data. The prediction manifest was sealed at 2026-12-28T03:09:31Z with SHA-256 3b79ec8a77d1768e90a2ddb5995167d776b7b66a07fa14da36105e724493e4a2. Its integrity check passed after the run. I did not consult other runs, captures, measurements or the original operator.

The fresh disposable client started at 03:14:15 UTC and exited normally at 03:16:40 UTC on 2026-12-28. McBotty used an exclusive loopback port, isolated input, private Xvfb and a 1280×720 window. I used the supplied options, pinned record.py and one_block.py unchanged, one fresh world and one pack. The staged Coppermine 0.41.0 build from 07fe98a8, bridge 1.1.8, scenario at 3b8de3bc, Full64.zip and its hallmark matched the input SHA-256 values. The archive had 4,513 entries. The one resource reload matched exactly and ended with file/Full64.zip. Options, renderer and GL version also matched.

All six captures and their SHA-256 records verified at native dimensions. The saved level independently confirmed seed 665, flat generator, Creative, noon, clear weather, no mob spawning, fixed weather and daylight, and zero random ticks. Player state showed Creative, grounded with zero effects, yaw 0°, Overworld day time 6000 and no precipitation throughout.

| View | Feet XYZ | Pitch | Entity XYZ | Frame ticks |
|---|---|---:|---|---|
| Close | 250.5, −60, −199.5 | 15° | Frame 251.5, −58.5, −197.03125 | 606–607 |
| Far | 250.5, −60, −205.5 | 8° | Same frame | 653 |
| Hand | 250.5, −60, −199.5 | 15° | Same frame | 708–709 |
| Zoom | 250.5, −60, −199.5 | 0° | Display 250.5, −58.38, −196.5 | 816–819 |
| Reference | 250.5, −60, −199.5 | 0° | None | 934–935 |
| Empty | 250.5, −60, −199.5 | 0° | None | 970 |

The frame faced north at yaw 180°. The display had yaw and pitch 0°. Entity queries reported context none, a scale of [3,3,3], billboard fixed and sky/block brightness 15/15. Visual inspection confirmed the HUD was visible only in the hand view. The top right and lower right of that frame include the map and clipped held item, respectively.

## Measurements

All bounds below use zero-based pixels and exclusive right/bottom edges. The reference minus empty image changes across the grass because the wall shades it. The initial unfiltered difference reached the bottom edge and would overstate the wall height. I retained pixels whose largest absolute RGB difference exceeded 12 and whose reference RGB spread was below 20. This gives a completely filled 422,508-pixel rectangle, unchanged at spreads 15 and 25. The black/white seam is x=537. The display difference required no color filter and gave identical bounds at difference thresholds from 0 to 48. The emblem was checked against the supplied 64×64 texture at its UV sample positions. A fitted 126-pixel centered square gave mean absolute channel residual 0.23 after fitting brightness, compared with 24.06 if mirrored. This measures the entire plate, including the border.

| Object | Forecast width × height | Observed width × height | Observed bounds (left, top, right, bottom) |
|---|---:|---:|---|
| 5×2 concrete front | 1028.27 × 411.31 | 1028 × 411 | 126, 282, 1154, 693 |
| Scaled display | 638.92 × 467.39 | 638 × 468 | 321, 126, 959, 594 |
| Display hallmark | 126.54 × 126.54 | 126 × 126 | 577, 297, 703, 423 |
| Placed close | 174.73 × 205.14 | 174 × 205 | 553, 398, 727, 603 |
| Placed far | 41.60 × 44.96 | 42 × 45 | 619, 338, 661, 383 |
| Frame rim close | 179.48 × 165.44 | ~183 × 165 | 331, 163, 514, 328 |
| Frame rim far | 46.83 × 46.42 | ~47 × 46 | 555, 272, 602, 318 |
| Framed item close | 65.27 × 36.39 | ~63 × 35 | 391, 232, 454, 267 |
| Framed item far | 16.20 × 9.83 | ~16 × 10 | 570, 290, 586, 300 |
| Held item | 256.36 × 384.00 before clipping | ~255 × 133 visible | 914, 587, 1169, 720 |

The placed shell and frame measurements use color separation within broad regions of interest. The approximate close rim width exceeds the predicted front-face width by 3.52 pixels. The projection ignored the rim’s visible side. The framed insert is about two pixels narrower than the rough estimate, which assumed a depth offset. Neither approximation enters the camera calibration. The hand is rendered with its own right-hand transformation and extends below the viewport, as predicted. Its visible height cannot be used to infer an ordinary world distance.

## Scale

The wall’s front is 2.5 blocks down the camera axis. Its 1028-pixel width across five blocks gives 205.6 pixels per block and f=514.0 pixels. Its 411-pixel height across two blocks gives 205.5 pixels per block and f=513.75 pixels. Using 2 atan(frame span / (2f)) gives 70.014° vertical and 102.462° horizontal from width, or 70.040° vertical and 102.490° horizontal from height. Both agree with the configured 70° vertical and 102.448° horizontal after raster rounding.

At eye height 1.62, the display center is 3 blocks straight ahead. A hypothetical flat plane of width 3 at depth 3 would span f, about 514 pixels. The actual item’s widest near flange is at depth 3−3×3.125/16. The height comes from posts spanning 10/16 of the model at depth 3−3×5/16. The hallmark face spans 3.10/16 at depth 3−3×3.405/16. In each case, multiplying the 3× physical span by f and dividing by that depth predicts the observed extent. This 3× model scale also moves front geometry closer. At the identical camera an unscaled item display would project to approximately 183×120 pixels, a calculation only. Ordinary placement uses the separate remote_conduit_frame shell and a different pitch. A framed item uses the fixed presentation context and a held item the first-person context. None is a 1× equivalent of this display.

## Limits and reproducibility notes

No blocking setup gaps. The scenario, camera wrapper and QA helper versions supplied enough information for a clean reproduction. A repeat requires the approved game and bridge binaries or matching builds, their offline dependencies, the exact pack and a private display. The adapter records HUD intent from the frame name and saves pose immediately before its settle wait. The four display data replies live in private chat output, outside the six setup records. The wrapper sets the item ID by command and never queries the entity’s item ID directly. The rendered hallmark agrees with the pack. If distributing a self-contained measurement record, include sanitized entity values and state the concrete color test to exclude shadows.

The private directory contains the locked forecast, prediction code, measurements, selected observations and save checks. Raw run files and local launch scripts stay private. No public posts, commits, installation changes or server EULA actions were made.
