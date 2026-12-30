# Mechanical Belt motion • #838

**Test 0033 lets the moving belt sample the next row of the block atlas.** A 34-PNG overlay made from the same paintings removes the bands. Taking it back off restores them. No Java, shader, model, connector, master or release input changed in the candidate.

[Inventory entry](entry.webp) • [Full scene](scene.webp) • [Phase and rollback](phase.png) • [16× and 32×](editions.png) • [Placed control](world.png) • [Slopes, stops, reversal and dye](placed.png)

![At the same three scene ticks, the 64× release shows shifting gold bands and the provider and corrected runs stay leather.](ponder.png)

## Reproduce

1. Use a disposable 1.21.1 client with the pins below. Load only the verified Test 0033 64× ZIP over the required mod and default resources. Hover the Mechanical Belt item in Survival inventory and hold W. Watch **Using Mechanical Belts**, the first scene (`create:belt_connector`, 640 ticks). Keep its default camera. The shaft at (4,1,2) runs at 32 RPM. See ticks 122 and 126 for the broad band and its return to a thin line.
2. On a platform at y=99 put Z-axis shafts at (2,100,2) and (8,100,2). Power the first from (2,100,1) with a south-facing Creative Motor at +32. Use the connector on the shafts. Look north from (5.5,103,9.25), pitch 24°, F1. Repeat both tests after removing the ZIP in Resource Packs. Provider-only retains the same mod stack.
3. Add an incline at (2,100,0) to (6,104,0), with a second motor at (2,100,-1) set to −32 RPM. Re-enable 0033. Capture both, remove both motors for a stop and reverse both signs. Restore speeds. Reload with the matching correction above 0033, replay Ponder and repeat those controls. Use red dye on both belts, then remove the correction and replay. Test 16× and 32× with their own matching overlays. Never mix tiers.
4. The 64× client started cold. Every subsequent change used the resource selection screen, a completed resource reload and fresh scene entry. A read-only QA listener on `RenderFrameEvent.Post` sampled the framebuffer at distinct rendered ticks. It recorded PonderUI's active scene time, AnimationTickHolder render time, controller speeds and stitched block sprite rectangles after each change. Screens and placement used ordinary inputs via McBotty. Commands supplied fixtures, motor settings, camera and game mode. No production hook.

## What the client showed

[Runs](runs.tsv) record the first and last sampled tick, controller speeds and the atlas matching each run. Ponder clocks can differ at the same scene tick. Software rendering skips intermediate ticks. The comparison uses identical intervals and the labelled frames match scene ticks exactly.

| Ponder run | Scene ticks | Frames measured | Gold pixels per frame |
| --- | --- | ---: | ---: |
| 64× 0033 | 96–285 | 48 | 10–739 |
| Provider-only | 96–285 | 73 | 0 |
| 64× corrected | 96–285 | 60 | 0 |
| 64× rollback | 96–285 | 56 | 15–739 |
| 16× 0033 / corrected | 96–270 | 66 / 68 | 7–744 / 0 |
| 32× 0033 / corrected | 96–270 | 58 / 59 | 3–735 / 0 |

[Samples](samples.tsv) count pixels with R > 160, G > 90, R ≥ G and R − B ≥ 72 in a fixed top-face region of the 1024×640 framebuffer. For x=421…504 take 16 rows starting at y=243+floor(0.38×(x−421)). The last field is the first 16 hex digits of SHA-256 over row-major region RGB. Pearson correlation of the 64× count with `fract(clock × 32 / 504)` is 0.99917 and returns to 0.99923 after rollback. The corrected region has 60 distinct samples by digest. Colour is a diagnostic for this stitch only.

![Running, reversed, stopped and dyed belts before and after correction.](placed.png)

The ordinary top-face control uses x=385…639, y=355…372. Gold appears on all 82 straight-only release frames and none of 82 provider frames. On the two-belt rig the corrected top is clear in all 82 forward and 82 reverse samples. Its region has 80 distinct digests in each direction and one across 35 stopped samples. With 0033, stopping clears the straight top but leaves bands on the underside and incline in Flywheel. The still offset explains why a stopped top alone is insufficient. Red dye was checked visually on straight and inclined belts at all three tiers. The gold counter excludes red dye and the incline.

## Source and atlas

Create 6.0.10's middle, bottom and diagonal models use `belt`, `belt_offset` and `belt_diagonal`, with V spanning 0–16. BeltRenderer with Catnip's scrolling UV shift and BeltVisual with Flywheel's ScrollInstance retain the source span. They translate it by the target origin plus a fraction of target height. The fraction is `fract(signedRPM × clock / 504 + offset)` times ½ for straight or ⅜ for diagonal. The opposite run is half a turn out of phase. A square target leaves no room below a full face.

[Stitched rectangles](atlas.tsv) on the 8192×4096 atlas show `belt_scroll` at (2816,3392), 64×64, directly above `create:block/brass_block` at (2816,3456). The diagonal at (2688,3392) borders `minecraft:block/brain_coral_fan`. Red targets border different sprites again. The provider has 16×32 targets without animation metadata. The fixed 64× targets are 64×128. The same symptom follows phase, geometry and rollback in one process on both renderer paths. No renderer cache change was needed.

## Build and bounds

- Client base `564beacd18627e313029bb2ccf0649883b27e07b`, published Coppermine 0.41.0 SHA-256 `562db01bbd7846a42bbd99e21fd140ad63c08e353ee2f2f5b8a3816e46f2eb63`. Minecraft 1.21.1, NeoForge 21.1.268, Java 21.0.13.1, Create 6.0.10 SHA-256 `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`, Ponder 1.0.82, Flywheel 1.0.6, Colorwheel 1.3.3, Sodium 0.8.13, Iris 1.8.14-beta.1.
- Xvfb, Mesa llvmpipe LLVM 19.1.7 (256 bits), OpenGL 4.5 core Mesa 25.0.7-2+deb13u1, GUI 2, mipmaps 4. Flywheel DEFAULT logged a fallback from `colorwheel:indirect` to `flywheel:indirect`. Iris logged shaders disabled with no valid shader pack selected.
- [Test 0033](../../../releases/copper-canvas/test/0033.json), snapshot 6 `dea7d380cd82ce310d33a96ad030e1ccda587731`. [SHA-256 inventory](artifacts.json) records original ZIP and private overlay per tier, with original then corrected PNG digests in each pair. Run the normal pack command below with the locked mod cache and snapshot. All 37 selected PNGs per tier matched 0033 byte for byte before correction. Each private overlay contains the generated pack metadata and only the 34 changed entries. The 17 straight targets repeat the square twice exactly. Inclines fit one turn to ¾ of the width and repeat through the partial final turn. Static faces stayed byte-identical. No additional animation metadata.
- Producer commit `c76f8eea434a16b090ecbd936c5f44e8ce2218a8` rebased onto `a3ecd9542c91f9273ba2e54389f6d03b270be91d` after #839. All 111 rebuilt PNGs matched the tested outputs. No replay on #839's jar. The overlay comparison isolates the change. A complete combined release, other GPUs, shader packs, other backends and every dye in play remain untested. The separately rendered connector icon and bogey belt are outside this scope.

```bash
python3 -m unittest discover -s scripts -p 'canvas_belt_scroll_test.py'
# Set COPPER_CANVAS to the snapshot. Use a new scratch directory.
scratch=$(mktemp -d)
for n in 16 32 64
do
    python3 scripts/copper_canvas.py pack "$scratch/$n" --size "$n" --no-font \
        --name "838-local-proof-$n" --zip "$scratch/$n.zip" --only \
        create:block/belt{,_offset,_diagonal,_scroll,_diagonal_scroll} \
        create:block/belt/{white,orange,magenta,light_blue,yellow,lime,pink,gray,light_gray,cyan,purple,blue,brown,green,red,black}_{scroll,diagonal_scroll}
done
```
