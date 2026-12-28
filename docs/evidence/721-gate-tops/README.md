# Copper & Canvas gate tops · #721

![Original Test 28 and continuous loop playing at 20 ticks per second](gate-tops.webp)

The dungeon, hub, ocean, sky, stone and wild gates all draw `minecraft:block/respawn_anchor_top`. A charged respawn anchor shares that texture. The uncharged top, Proving Gate, Wilds Home Gate and Nether portal use other textures.

## Integrated pack

Current [Copper & Canvas builds](../../../art-and-assets/copper-canvas/README.md#gate-tops) include the continuous repair for the reviewed strips. Disable the trial overlay when using a rebuilt edition. The instructions below reproduce the original comparison on Test 28.

## Original overlay trial

Put **one** ZIP above Copper & Canvas and any other pack that supplies this texture. Disable it to restore the original. Each ZIP contains only a format 34 pack header, the charged top and its animation metadata.

- **Continuous** follows the bright core clockwise for 32 ticks (1.6 seconds). The first sheet paints about a quarter turn in eight ticks. Its next four poses overlap the next quadrant. Blend those with the incoming four poses at weights of 20%, 40%, 60% and 80% for the incoming art. Repeat the quarter at right angles without resampling. Only the interior RGB changes. Keep the original 32 alpha frames in order.
- **Reverse** keeps the whole painted interior. The sidecar plays 0 through 31, then 30 through 1, at one tick each (3.1 seconds). This removes the end jump. It also plays the two changes of painting style at 11 → 12 and 21 → 22 in both directions.

Both use the opaque two-texel surround from frame 0 at the final edition size. Compositing after sharpening keeps moving details from bleeding onto the rim. All 32 paintings have the same 12 × 12 translucent opening in the original 16 × 16 coordinates.

## Rebuild

Use an unpacked **Test 28** from [Claude’s pack work](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8107203253), or make just the gate top in a fresh directory. For the latter use the producer tag `copper-canvas-test-28` at `f59803ec59b2669362ad728771b82bac112e4b43` with the cached 1.21.1 client, locked mods and `COPPER_CANVAS` pointing to the library. The similarly numbered CI recipe uses a different source revision.

```sh
python3 scripts/copper_canvas.py pack /path/to/baseline --name Portal --size 64 --no-font --only minecraft:block/respawn_anchor_top
```

From this checkout, use Python 3.12 with [the pinned packages](../../../scripts/canvas-requirements.txt). Choose a new output path. Repeat at 16, 32 or 128 as needed.

```sh
python3 scripts/canvas_portal.py /path/to/baseline Portal-64x.zip
python3 scripts/canvas_portal.py /path/to/baseline Portal-64x-Reverse.zip --mode reverse
```

The tool checks decoded RGBA against the reviewed editions and expects default one-tick playback. Recheck the mask, direction and overlap before accepting any repaint.

## Evidence

The 32 PNGs and 32 JSON records at `masters/minecraft/block/respawn_anchor_top@00` through `@31` on [asset import 4](https://github.com/zekenaulty/Coppermine/tree/2a978de6527c6e3a52de40d6c31c107adeb703e3) matched the lengths and SHA-256 values in both inventories 3 and 4. The [snapshot ID discrepancy](https://github.com/zekenaulty/Coppermine/issues/584#issuecomment-8109431425) remains. This check covers just those inputs.

Reopened all eight overlays and checked the exact entry list, frame order, dimensions, alpha values and every pixel of the fixed surround. Each has 32 distinct physical frames. For each transition, including the wrap, take the mean absolute difference of the 8-bit RGB channels across the opening. A lower peak indicates a smaller single step. The preview above composites the 64× strips on a dark background. See [#721](https://github.com/zekenaulty/Coppermine/issues/721) for client coverage.

| Size | Rim pixels changing in original | In either repair | Peak step, original and reverse | Peak step, continuous | Wrap, original | Wrap, reverse | Wrap, continuous |
|---|---:|---:|---:|---:|---:|---:|---:|
| 16× | 112 | 0 | 30.85 | 12.18 | 19.34 | 9.07 | 8.27 |
| 32× | 448 | 0 | 29.22 | 13.50 | 21.71 | 10.79 | 9.95 |
| 64× | 1,792 | 0 | 29.29 | 14.39 | 23.52 | 12.88 | 11.88 |
| 128× | 7,168 | 0 | 28.48 | 14.05 | 22.72 | 12.80 | 11.84 |

## In Minecraft · 64× continuous

![Charged respawn anchor on the left and Hub Gate on the right](in-game.webp)

This loop uses actual Minecraft captures. McBotty sampled across multiple cycles. For each of 165 angled captures, match each top's interior to the 32 decoded frames by mean absolute RGB difference after accounting for perspective and orientation. Both blocks agreed in every sample. The replay shows one capture per pose in texture order at 50 ms per pose. It illustrates the art and omits capture delays. It cannot measure the client's frame rate.

- **Fixture** · Minecraft 1.21.1, NeoForge 21.1.268, Coppermine 0.41.0 at `07fe98a8eb0a78afed4f3209a4eeaee169e362db`, JAR SHA-256 `a938f95bf1b1cb15705dcb81bbbf47f059161c79df0919eb4e7a5a227bd976cd`. Disposable Superflat, seed 721, fixed daylight, software Mesa, shaders off, four mip levels.
- **Reload** · Game and mod resources, isolated Test 28 top, then the 64× continuous overlay from `a97d3162` (ZIP SHA-256 `01e37da4840a2d5751734fe50476ca55d37a6f687c3e24765d2b229efcbe74d0`). The block atlas loaded at 2048 × 1024 without a warning for the target. This checks the single-sprite overlay. The rest of the room uses the game's and mods’ own textures.
- **Motion** · Point straight down at the Hub Gate and the charged anchor from the same height. Across 23 and 24 captures respectively, each 262 × 262 face had **0 of 30,228** rim pixels change, while **all 38,416** interior pixels changed at least once. A second 115-capture gate pass matched all 32 distinct poses and reproduced the same pixel counts.
- **Other uses** · [The six gate types with a dark uncharged anchor in the center](gates.webp). The side-by-side view also includes another Hub Gate. Only the Hub Gate and charged anchor received the pixel checks. The other sizes and reverse mode were checked offline.
