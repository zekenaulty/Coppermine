# Test 30 · seams between rotated floor blocks

The same tile can meet itself in 16 ways along each axis. At 64×, **blue concrete powder** passes
all eight comparisons in which both tiles face the same way. All 24 mixed orientations flag for
inspection. The strongest pair places a north tile turned 180° against a south tile at 0°.
The join measures 2.394 times the typical internal change, versus 0.883 for the same game pair.

| Edition | Mixed joins flagged / 480 | Materials affected / 20 | Straight joins flagged / 160 |
|---|---:|---:|---:|
| 64× | 50 | 7 | 0 |
| 32× | 22 | 5 | 0 |
| 16× | 12 | 3 | 4 |

The seven at 64× are sand and blue, purple, green, red, light gray and cyan concrete powder.
Only blue has straight flags at 16×. See [one row per material](recorded/rollup.csv),
[every orientation](recorded/ranked.csv) and [selected file and decoded pixel hashes](recorded/members.csv).
The marks rank where to look. They count possible pairs, without weighting by how often they occur
or deciding whether the line is distracting during play.

## What the floor looks like in the client

**Keep the natural turns for now.** Locking the texture orientation removes all numeric flags
for blue powder. It also lines up a pale wedge and a dark stripe across every row. Sand loses
its conspicuous alternating rectangles but gains a smaller diagonal repeat. Check other sand faces
and oblique views at walking height before choosing a repair.

| Material | Test 30 at 64× | Same painting with UV lock |
|---|---|---|
| Blue powder | ![Brush marks change direction at square boundaries](floors/blue_concrete_powder-staged.png) | ![An uninterrupted dark stripe across each row](floors/blue_concrete_powder-locked.png) |
| Sand | ![Areas of alternating grain](floors/sand-staged.png) | ![Finer, aligned diagonal ripples](floors/sand-locked.png) |

The original, unscaled screenshots cover the same 16 × 16 floor. Each row of blocks has 15
eastward neighbors and each column has 15 southward neighbors. These are 480 actual joins per
material, a different denominator from the synthetic pairs above.

| Wide view | Screen flags out of 480, natural → locked | Locked N-S / W-E ratios | Locked band N-S / W-E |
|---|---:|---:|---:|
| Blue powder | 365 → 0 | 1.568 / 0.757 | −13.48 / −1.40 |
| Sand | 59 → 0 | 0.780 / 0.960 | +3.44 / −0.42 |

Compare corresponding orientations against the game at native texel steps. Screen rounding can
shift a ratio slightly. The band column measures the change in brightness along the seam. On
each side subtract the mean of lines two through five pixels in from the boundary line, then
average both sides. Use encoded 8-bit RGB weighted by 0.2126, 0.7152 and 0.0722. Negative is darker.

The blue 180° → 0° pair appears 19 times at −25.32. Locking improves those 19 cases but
extends the −13.48 stripe across **all 240** north–south joins. The sand 270° → 90° pair
appears 18 times at +0.01 despite its 2.341 ratio. A change in grain can reveal a square even
without a bright or dark line. Each locked floor repeats exactly at a one-block offset on
both axes. [The screenshot check](test_floor.py) matches every unlocked tile to a quarter
turn of the locked image and verifies these counts and band readings.

### Repeat the floor trial

Use a fresh disposable Superflat client at [the earlier survey revision](https://github.com/zekenaulty/Coppermine/tree/07fe98a8eb0a78afed4f3209a4eeaee169e362db)
with Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10 and Coppermine 0.41.0. Run defaults,
then the staged Test 30 64× ZIP alone. For the trial add a local format 34 resource pack
above that ZIP. Copy only the client's blue_concrete_powder and sand blockstate JSON definitions
into the corresponding Minecraft blockstate paths. Keep all four Y choices and add
`"uvlock": true` to each variant. Leave models and textures alone. Exit, remove the trial
pack and reload Test 30 alone to verify recovery.

* At clear noon, freeze weather, daylight, random ticks and mob spawning. At X and Z 310…329
  inclusive, place stone at Y −42, the dry sample at −41 and level-15 light blocks at −40.
  Repeat with purple and light blue powder as controls.
* Use Spectator without effects, HUD hidden, yaw 180°, pitch 90°, 1024 × 1024, fixed FOV 70°,
  no bob or FOV effects, gamma 0.5, four mip levels and render/simulation distances 6/5.
  Teleport feet to (320.0, −30.1948159, 320.0) for 64 pixels per block. For 128 and 256
  use (317.0, −35.9074080, 324.0) and (317.0, −38.7637040, 324.0).
* Compare two settled captures per view. Here both control materials and one calibration
  matched in all seven views throughout. After removal all 13 views matched Test 30 byte
  for byte. The four wide screenshots above suffice for the included band check.

These observations cover perpendicular top views on Mesa llvmpipe without shaders. They
exclude side and bottom appearance, oblique play, other sizes and motion. The diagnostic
overlay is outside the pack and the producer.

## What the numbers measure

The audit covers dirt, rooted dirt, sand, red sand and 16 concrete powders. Each has an opaque,
continuous, full top face with four equal-weight horizontal orientations and no UV lock. It verifies
the model chain and checks for overrides. This comparison excludes cross-material joins, walls,
connected textures, directional variants and animation.

Look down from above with north at the top. A positive quarter turn moves north-west to north-east.
For N-S, read the north tile's bottom row against the south tile's top row. For W-E, compare the
left tile's rightmost column with the right tile's leftmost. Keep the order along each border.

The numerator is the root mean square difference across corresponding RGB channels on a 0–255 scale.
Divide by the larger of the two tiles' typical changes on the crossing axis after rotation, with a
floor of 2. The typical change is the median interior step on the detected texel grid. Straight
controls agree with the [producer metric](../../../../scripts/art/tiling.py). The 64× pixels and
straight controls also match the earlier [Test 28 survey](../inventory.md).

Round each ratio to three places. A flag requires a ratio **above both** 1.6 and 1.35 times the
game's ratio for that exact pair. The score divides by the higher limit. A score of 1 is on the
boundary. A join below the limit can still show a broad stripe or repeating landmark.

## Reproduce

Start in this directory with Python 3.12, NumPy 2.3.5 and Pillow 13.0.0. Set `CLIENT` to the
1.21.1 client JAR, `MODS` to the 22 locked JARs and `CONTROLS` to the earlier
[inventory run's output](../inventory.md#run). Use unmodified LF sources. Set `PRODUCER` to
[the pinned #762 checkout](https://github.com/zekenaulty/Coppermine/tree/3aa8dd84847b252109d4cccc79ae31276e85ccd6),
`PACKS` to the folder with the three [Test 30 ZIPs](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0030)
and `OUT` to a new directory under an existing scratch folder.

```sh
python3 -B -m unittest test_audit test_floor
OPENBLAS_NUM_THREADS=1 python3 -I -B audit.py \
  --client "$CLIENT" --mods "$MODS" --producer "$PRODUCER" --controls "$CONTROLS" \
  --pack64 "$PACKS/Copper-and-Canvas-64x-0030.zip" \
  --pack32 "$PACKS/Copper-and-Canvas-32x-0030.zip" \
  --pack16 "$PACKS/Copper-and-Canvas-16x-0030.zip" \
  --out "$OUT" --compare recorded
```

The three published ZIPs [match staging](https://github.com/zekenaulty/Coppermine/issues/668#issuecomment-8148444849)
byte for byte. The published files passed this replay. The client views above used the staged 64×.

The script verifies all three ZIP hashes, 20 default and 60 pack inputs, 640 straight controls
and 1,920 ordered comparisons. A successful replay matches all three committed CSVs byte for byte.
The run also writes a local summary with tool versions and input hashes. No painting is requested.
