# Second static wall and ceiling comparison · #579

[First pass and exact released ZIP hashes](../0032/README.md) · [Native measurements and hashes](tiles.csv) · [Paired client measurements](views.csv)

The first pass at `989fe10c55b76b702b88af71be66aaa97f2f3aa1` is the control for the packer. Its base is main `88e181dc5563f3c211fdd163ac29f32ddfa80a6a`. Use the published 0032 entries for the four surfaces below. All four and the polished-andesite control match that first pass. Leave the 97 native overrides, all animations and the existing asurine correction alone.

## Compare three treatments

- **base** is the released still.
- **period** is the existing `tiling.make_periodic` at the default scale on the finished image.
- **trial** uses a local correction. In each channel, transfer 35% of the signed edge difference to the opposite side, tapering linearly toward the interior. Round the transfer to a whole channel value and limit it to the available range on both sides. This leaves some variation at the join. No wrap resampling or painting. Only the exact six reviewed RGB inputs can use the new production path.

The [tiling report](../../../../scripts/art/tiling.py) gives X and Y join ratios. Xband and Yband are the ranges of sliding mean luma over one eighth of a tile along each axis. Corner is the four-corner luma range. Detail is mean absolute adjacent luma change inside the tile. Step and stripe use [the existing profile](../../../../scripts/art/seam_profile.py) at the join and the strongest stripe at any cut, respectively. All comparisons are within size. RGB is the SHA-256 of row-major RGB bytes and PNG is the hash of the encoded trial or control.

### Sandstone underside

The transfer operates only on rows of the **composed** sandstone bottom, over one eighth of the tile at each end. The first and last columns share an offset. Every column's RGB sum and every left/right edge difference remained exactly unchanged. The center 75% of rows stayed byte-identical. The normalized X ratio can still move because its denominator uses interior steps.

| Size | Y join, base → periodic → trial | Corner, base → periodic → trial | Trial X band vs base |
|---|---|---|---|
| 16 | 1.77 → 0.71 → 0.54 | 23.46 → 33.25 → 19.88 | unchanged |
| 32 | 2.37 → 0.54 → 0.69 | 12.23 → 6.22 → 6.72 | unchanged |
| 64 | 2.65 → 0.49 → 0.80 | 10.73 → 4.51 → 5.29 | unchanged |

The trial leaves more broad horizontal variation than periodic at 32× and 64×. It avoids increasing the vertical bands or damaging the 16× corners.

### Cut tuff

Apply the transfer on rows then columns within one sixteenth of each edge. The central 14², 28² or 56² pixels stay identical. At 64× the original X/Y joins of 1.42/1.98 become 0.43/0.59. Y band remains 7.49 versus 13.25 with periodic. Both broad band ranges stayed at their original values to two decimals across all sizes. This does not realign every individual rock facet. The 16× peak Y stripe score increased from 3.49 to 3.77.

### Melon side

For this experiment alone, copy the second and penultimate rows to the outside before the same one-sixteenth row transfer. The dark rim is strongest at 64×. Do not mix neighboring rind columns. Y join falls from 2.76 to 1.38 there, but interior Y detail falls from 9.06 to 7.93. The 32× corner range grows from 9.21 to 10.90. This trial is excluded from the packer.

### Upright muddy mangrove roots

Recreated each published image exactly using the unlayered edition, mud edition and the source-derived region mask. At source resolution both outside rows select nine of 16 columns. They disagree at zero-based columns 6, 8, 12 and 13. The painted strands already form a horizontal knot where they meet. Smoothing the final colors cannot choose which displaced branch should continue.

| Y join | 16× | 32× | 64× |
|---|---:|---:|---:|
| Mud | 0.635 | 0.725 | 0.746 |
| Painted roots before layering | 1.387 | 1.698 | 2.022 |
| Final composite | 1.534 | 1.718 | 1.860 |

Hold for an art decision on strand routing with Conductor. The mask follows the game's own placement. No painting changed and no speculative connection was made.

## Client method and limits

One cold, private McBotty launch, same 0032 game and software renderer as the [first run](../0032/README.md), with a fresh Superflat world. The mixed-resolution diagnostic ZIP had SHA-256 `8088d6f585bfe82f2a710a19999ce980f754365219e021cd2344d4a7c2ad7603`. Starting from 64× Test 0032, it changed 34 existing PNG entries for the trials and proxy cubes. This ZIP is separate from the packer builds.

The 64× trials occupy the real sandstone, melon and Create cut tuff textures. Roots and the border use their originals. All other views use ordinary opaque full-cube faces with the corresponding PNG bytes, including the 16× and 32× inputs. The block column records the mapping. This checks rendered samples at each size within a single atlas. It does not exercise the smaller standalone ZIPs in separate clients.

Repeat the first comparison's camera setup with decimal distances **2.5 and 8.0 m** for both orientations. Fill the underside at Y=90 and the entire plane below with level-15 light blocks, including at 64×. Clear both planes before the north-facing walls. For projection checks, repeat the decoded texture at the measured pitch of 320 / tan(38.5°) divided by distance, sample at pixel centers and compare luma by Pearson correlation. The underside rotates 180° relative to the PNG. The weakest sandstone projection was 0.9849. The earlier dark ceiling is excluded.

At 8 m, sandstone Y jumps fell from 16.33 to 4.90 at 16×, 15.63 to 4.65 at 32× and 15.05 to 5.45 at 64×. The periodic 64× trial reached 2.79 but increased X band from 4.35 to 4.63. The local correction held it at 4.33. The bright ruler line softens to a visible course. The grain and diagonal repeats remain. Advance as a reduction in the join, with the remaining course visible for review.

## Build comparison

Repeat the [first selective pack command](../0032/README.md#reproduce-the-selective-build) with Snapshot 5. Against the first-pass branch outputs only sandstone_bottom.png and tuff_cut.png changed in each edition. All six resulting PNGs matched the trial bytes loaded into the client. The remaining 89 of 95 files matched byte for byte, including asurine, polished andesite and all nine strips and their metadata at each size. No complete pack rebuild or Snapshot 6 production run.

The offline Java 21 test-profile compile passed. Without a CI claim, ran the earlier 20 focused offline checks plus two regression cases in copper_canvas_test.PlanTest for the local transfers. A synthetic clipping failure prompted the paired channel bounds. All 22 checks passed after the change. No GameTests or shared writer action.

## Review disposition

- Advance sandstone and cut tuff alongside the existing asurine change. The tuff facets remain readable in the paired views, with the same diagonal repeat. Both join measures fell in every tuff pair. At 64× and 8 m, X/Y jumps went from 9.49/13.14 to 4.33/5.26. Y band went from 8.09 to 7.14 instead of the periodic trial's 10.68. X band moved slightly from 9.82 to 9.84.
- Keep melon on hold despite a visibly softer dark rim and retained vertical stripes. At 64× and 8 m, Y jump fell from 18.97 to 9.22, but the neighboring edge rows lost detail. Review the rim against actual fruit top and bottom transitions before adopting a correction.
- Hold roots for the art decision above. The upright repeats still show rows of knots. No new rotated-root or variant claim.

Test 0032 was still the latest published pack at this check. The separate 0033 recipe pins a different producer and Snapshot 6. No conclusion about a future production ZIP or blind player acceptance.

All 72 views matched their second exposure byte for byte in decoded RGB. Five of six unchanged polished-andesite comparisons matched across blocks. At 64× and 8 m, 825 pixels differed on screen row 193 only. Omitting boundaries touching that row still reduced the Y jump from 14.86 to 5.24 on sandstone and from 13.14 to 5.26 on tuff. The minimum projected correlation was 0.9773 on the 64× roots at 8 m. The client closed cleanly and the private display stopped. No raw assets or captures included.
