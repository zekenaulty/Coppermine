# Witch and strider texture repair for review

Test 0033 reproduces a detached witch hat, missing arms, blank strider face and a saddle down the front. The overlays live outside the release. Select just the matching size above Test 0033 and remove it to revert.

## Why it broke

All four Minecraft 1.21.1 resources are static 64 by 128 model sheets. None is a vertical animation. At pipeline `45972d31`, `enlarged` and `apply_alpha` in `scripts/art/canvas_guides.py` treat any tall source as a strip and use the first square. The witch face painting still has the full grid in RGB under an incorrect alpha cutout. The three strider sheets have a different failure. Their painting or dye saw the wrong grid from the start. Replacing only the alpha would keep the wrong paint.

1. Use the complete witch RGB, restore the full UV mask before filtering in premultiplied alpha and check for unpainted guide color.
2. Keep the painted strider top square. Complete the second leg from the same part on the other side, 23 rows earlier. Fit the two short tufts from their matching middle rows. The saddle needs only the correct sheet extent. Keep fractional source alpha, even faint coverage.
3. The first in-game trial still showed warm red on the shivering strider. Apply the existing masked cold dye from the **completed** warm grid. The final change affects only the cold PNG in each overlay. Exactly 1,655 provider texels per base sheet belong to the packer's dye region. Every other painted texel stays as in the warm coat. This is a UV repair on fixed model faces. The independent contours of hand-painted inventory items use a different path.

For an eventual production repair, classify static model sheets by resource role, provider and animation metadata before guide creation and edition assembly. Carry both UV dimensions through each step and generate state variants last. Fail if a static sheet loses coverage on a measured face. Preserve existing animation frame handling and approved native item plates. A blanket change to square conversion would affect real animated strips.

## Reproduce from the released inputs

Use the locked Canvas environment, the Minecraft 1.21.1 client, a local checkout of `assets/copper-canvas` at `dea7d380cd82ce310d33a96ad030e1ccda587731` and pipeline `45972d314e9044cdfe01f56d4139e3178c6ae653`. Set PACKS to the directory containing the three unchanged 0033 ZIPs. Set OUT to a fresh directory. Run from here.

```sh
export PYTHONPATH="$PIPELINE/scripts" PACKS CANVAS_CLIENT_JAR
python3 test_repair.py
python3 repair.py "$CANVAS_CLIENT_JAR" "$ART" "$PACKS" "$OUT" > run.json
diff -u outputs.json run.json
python3 ../uv.py "$PIPELINE" "$CANVAS_CLIENT_JAR" "$PACKS" "$OUT" > checks.json
diff -u faces.json checks.json
```

[Input checks](inputs.json) cover the exact packed images. The provider and witch master digests are pinned in [repair.py](repair.py). Each of two independent builds produced the same [PNG and overlay hashes](outputs.json). Each ZIP has just four PNGs and the original pack metadata. Tests also reject a changed provider, changed master, wrong edition or mismatched mask.

[Static UV results](faces.json) compare normalized alpha at threshold 128 on the 145 static Minecraft entity aspect flags in each edition. 98 have measured non-assumed model layouts. The other 47 have only an alpha comparison. Four differ at that threshold. For the four, the repaired sheets match all provider alpha bytes after nearest scaling. In the report, faces counts nonempty-area UV rectangles before and after. The 16× square crop collapses six witch rectangles to zero height. The before and after pairs count faces that unexpectedly lost or gained any visible coverage. In each size, 30 lost faces return and no spurious faces remain. This test cannot judge art direction or clear every other model.

## Actual game views

[16×](16x.jpg) · [32×](32x.jpg) · [64×](64x.jpg) · [measured changes](render.json)

Columns are stock, trial, rollback. Rows are the witch, ordinary strider, saddled strider from the front and saddled strider from above. All three overhead views at 64× were recaptured on the final pass. The three other PNGs used here are byte-identical between the original trial and the cold correction. The rollback returns the bad layout. Moving parts, lighting and idle animation mean that the return frames differ from the first stock frames. `python3 render_check.py CAPTURES 16 32 64` counts changed pixels inside the central 380 by 491 crop on the original 1280 by 720 frames. These measurements supplement visual checks.

Use an isolated McBotty client at `cb5e766e9165357af07013afb1f457fab597caef`, identical game sources to #828. Client JAR SHA-256 `5395553bf7577c27c165f5f890e4fac3447b0122849fd9126cc19b5652de48b9`. No diagnostic agent. Fresh flat single-player creative world, seed 50433, fixed noon, clear skies, night vision, HUD hidden. Light blue concrete wall at z 14. Put stationary adults facing north at x 3.5, 8.5 and 13.5, y −60, z 10.5. Give the last strider a saddle. Stand at the same x, y −60 and z 7.3 with yaw 0 and pitch 5. For the second view subtract 2.2 from x, use z 8.1 and yaw −42. The upper view is (13.5, −57, 7.5) at yaw 0 and pitch 46. Switch packs with the in-game selector and check the active filenames after each reload.

[Cold trial comparison](color.jpg) shows the 32× stock texture, the rejected first pass that restored the face but left it red, and the corrected dye in that order. [Cold results](cold.jpg) show stock, final overlay and rollback at 16×, 32× and 64× from top to bottom. Enable AI on the unsaddled strider on dry stone and give it Slowness 255. Return it to the same position and yaw between switches. It can shiver, step and turn. The most comparable angles of three consecutive frames per step are shown here. No mounted or shader checks.

The session logged 20 resource applications including startup. It returned to the title screen and exited successfully. The QA bridge logged an input release timeout during shutdown after Minecraft stopped. No bitmap upload failure appeared. The original disposable pack selection and options were restored.
