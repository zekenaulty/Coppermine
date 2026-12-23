# Texture tiling evidence

These are the before and after previews for the tiling mode in `scripts/block_textures.py` and the seam check in `scripts/texture_tiling.py`. For the commands, see [Paint seamless faces](../../block-textures.md#paint-seamless-faces). Each panel shows one 64 px face repeated 2 × 2 at nearest-neighbour scale, so any wrap seam falls on the centre cross.

The raw responses, guides, masters, request records and receipts are kept in the private library (`.local/copperline-64x-tiling`). Git holds only these two composites and the measured report.

## Before and after

![Copperline Original 64× faces before and after a periodic request](before-after.png)

"Before" is the face in `Copperline-Original-64x.zip`. "After" is one periodic request that used that face as the reference.

| Face | Before seam | After seam | After drift |
| --- | --- | --- | --- |
| `minecraft:deepslate` | 3.09 fail | 0.62 pass | 0.43 |
| `minecraft:dirt` | 1.80 fail | 0.53 pass | 0.91 |
| `minecraft:oak_planks` | 3.49 fail | 0.67 pass | 0.93 |
| `minecraft:cobblestone` | 3.08 fail | 0.60 pass | 0.64 |

The seam limit is 1.6 and the drift limit is 1.8. [`report.json`](report.json) has the full per-axis numbers.

## Cobblestone in each mode

![Cobblestone from the Original pack, the free repair, a cells request and a periodic request](cobblestone-modes.png)

- **Original:** fails at 3.08. Stones are cut at the tile edge.
- **Original repaired:** `texture_tiling.py repair` is free and removes the tone step, but it fails at 1.72 because the cut stones remain.
- **Cells request:** passes at 0.50. The mortar runs along every edge, so the block grid stays visible as squares, which reads as flagstone.
- **Periodic request:** passes at 0.60 and keeps a natural cobble.

## Requests

All six requests used `--max-requests 1`, the edit endpoint, model `gpt-image-2.6-sunburst`, medium quality and a 1024 × 1024 guide. Each returned HTTP 200. The table lists them in the order sent.

| # | Face | Mode | Total tokens | Response SHA-256 | Outcome |
| --- | --- | --- | --- | --- | --- |
| 1 | deepslate | periodic | 2849 | `dea92061da17e547…` | Rejected: the house palette and ornament wording added brass plaques |
| 2 | deepslate | periodic | 2813 | `94b180d21ba142bb…` | Kept, after the tiling prompt dropped the palette and forbade ornament |
| 3 | cobblestone | cells | 2807 | `cfb11f22519ff392…` | Kept as a sample |
| 4 | dirt | periodic | 2811 | `b5599c0d2b25cdb2…` | Kept |
| 5 | oak_planks | periodic | 2819 | `b9decd43a4a81421…` | Kept; the quiet-phase cut fixed a wrap on a plank gap |
| 6 | cobblestone | periodic | 2813 | `d4ca6c632df3b469…` | Kept |

The total is 16,912 tokens. Each request had about 1,360 input tokens (1,024 of them image tokens) and 1,449 output image tokens. Re-finishing after a change to the extractor reads the saved `raw.png` and spends nothing.

## Calibration

The check was calibrated offline before any request:

- **PureBDcraft 64× (hand-made):** all 26 natural terrain faces pass. The 22 that fail have designed edge joints, such as plank ends, brick courses and metal plates.
- **Copperline Original 64×:** 36 of 50 terrain faces fail. The free repair raises the pass count from 14 to 30 of 50.
- **Synthetic grain:** at σ = 15, the drift limit of 1.8 gives about 1% false fails. A 12-unit gradient across the tile is always caught.
