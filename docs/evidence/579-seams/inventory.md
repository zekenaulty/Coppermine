# Reproduce the Test 28 block inventory

[Issue #579](https://github.com/zekenaulty/Coppermine/issues/579) uses a 64× base pack with no add-ons. [inventory.py](inventory.py) reads local inputs, runs the historical scoring code and verifies seven UTF-8 CSVs against their original SHA-256 digests. It writes only these tables in a **new** directory. Keep that directory outside the checkouts. No client launch, painting, download or image export is involved.

## Inputs

Use Git and a Python environment with Pillow and NumPy. The reference run used CPython 3.12.14, Pillow 13.0.0 and NumPy 2.3.5. Use clean, trusted checkouts with the original file bytes. The script imports code from the first one.

| Argument | Local input |
| --- | --- |
| `--code` | [copper-canvas-test-28](https://github.com/zekenaulty/Coppermine/tree/f59803ec59b2669362ad728771b82bac112e4b43) at `f59803ec59b2669362ad728771b82bac112e4b43`, with the [Test 8 ledger](https://github.com/zekenaulty/Coppermine/blob/30c7d89e895ae22008a9f929fb92e166f3baa417/art-and-assets/copper-canvas/coverage/status.csv) and [first repair records](https://github.com/zekenaulty/Coppermine/blob/a2466ee267020128a169f1b3b9b3524db220a110/art-and-assets/copper-canvas/coverage/evidence.jsonl) available in local Git history |
| `--art` | [Master library](https://github.com/zekenaulty/Coppermine/tree/1768af80bb2ef52b5fddf30041f21e68f72f2830) at `1768af80bb2ef52b5fddf30041f21e68f72f2830` |
| `--client` | Minecraft 1.21.1 client JAR, SHA-256 `499f6897d1837516680f3114072d8106e11c9adcd933fe5cf051b551089b0c99` |
| `--mods` | Directory with exactly the 22 JARs in the code checkout’s `coppermine/mods.lock.json`. Names and hashes are checked. |
| `--pack` | ZIP from a full Test 28 base build. The reference ZIP had SHA-256 `dbb2bd2ee8181d9a16fcc229250e69e6d16eba4cf367448703d075d804a83ca7`. |

For a fresh ZIP, use the [Test 28 packer](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L2424-L2430) with `COPPER_CANVAS` pointing at that library and the [expected cache locations](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L41-L43) populated. Run `python3 -B scripts/copper_canvas.py pack "$NEW_FOLDER" --size 64 --zip "$PACK"` from the Test 28 checkout. Use fresh destinations outside it.

ZIP timestamps, compression and unrelated files can differ. The script prints the archive digest and requires the block manifest SHA-256 to equal `f319934796818634f883e8af0272070109981167b0dd66d8dda110d92561e895`. In sorted path order, hash the concatenated UTF-8 lines `<lowercase SHA-256 of uncompressed entry>  <path>\n` with two spaces and LF. Include the 2,159 PNGs and 58 PNG metadata files under `assets/{minecraft,create,coppermine}/textures/block/`, including subfolders. Duplicate ZIP names and block model or state overrides are rejected.

## Run

From this evidence directory, set the five input variables to the locations above and `OUT` to a new directory name under an existing parent.

```sh
OPENBLAS_NUM_THREADS=1 python3 -I -B inventory.py \
  --code "$CODE" --art "$ART" --client "$CLIENT" \
  --mods "$MODS" --pack "$PACK" --out "$OUT"
```

A successful run ends with `Matched all seven tables`. If the run stops on a mismatch, check the versions and input bytes. Pass the verified directory as `--src` to [classify.py](classify.py).

## What the rows mean

| CSV | Rows | Unit |
| --- | ---: | --- |
| `inventory.csv` | 2,162 | One provider texture ID, including three omitted from the ZIP. Compare `size` and `rgba_sha256` to count distinct pixel arrays. |
| `axes.csv` | 2,356 | X and Y for each opaque square still. Forty have rectangular originals and both rows marked `unpaired`. |
| `priorities.csv` | 748 | Flagged axes from 596 of the 1,138 paired IDs, sorted by descending score then ID and axis. |
| `historical.csv` | 406 | Earlier repair IDs, including all eight frozen seam cases. |
| `model_refs.csv` | 8,475 | Texture and model pairs. A declared slot can have zero element faces. |
| `state_refs.csv` | 26,466 | One row per texture and blockstate model occurrence with resolved faces. Filtering to packed IDs leaves 26,465 rows. |
| `model_gaps.csv` | 176 | Models with unresolved face slots or an empty parent. Only `create:block/fake_track` is directly named by a blockstate in this table. |

X joins right to left and Y joins bottom to top in texture space. The [original metric](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/art/tiling.py#L94-L150) measures each input at its own resolution. Join compares a boundary step to the typical interior step. Drift compares a broader color change to the interior 90th percentile.

Ratios are rounded to three decimals. Flag an axis when either ratio exceeds **both** its absolute limit (join 1.6, drift 1.8) and 1.35 times the corresponding provider ratio. Applying the same multiplier to drift is an audit choice. For each metric, divide its ratio by the higher of the two thresholds. The score is the larger quotient, rounded to five decimals. The two edge columns give signed differences from median interior line brightness in 8-bit units.

For historical comparison, `cohort=yes` selects 840 paired IDs with a master. The ledger comparison uses a shared variant’s base hash where applicable. Master matches alone cannot establish how packed pixels changed. The [earlier screen](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/art-and-assets/copper-canvas/notes/seams.md) also checked gutters and frames. Its flag total cannot be compared directly. The [eight frozen game PNG hashes](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/art-and-assets/copper-canvas/benchmark/manifest.json) differed on re-encoding here. Compression alone can change those hashes. All source measurements use the pinned providers directly.

## Limits and code references

* The [model resolver](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L276-L290) follows parents. Count each JSON choice once, including weighted variants and multipart entries. A possible cube face has an unrotated element spanning 0–16 on all axes with default or full UVs. State rotation, UV lock, conditions, culling, loaders, item models and runtime renderers can change what appears. Static counts cannot establish visibility or placement frequency.
* Route labels summarize the declared path. `raw_gutter_ltrb` runs the [detector](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/art/canvas.py#L276-L301) on the untouched master. Trace actual crops and wraps through [seam handling](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L1640-L1650), [still composition](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L2351-L2394) and [later derivation](https://github.com/zekenaulty/Coppermine/blob/f59803ec59b2669362ad728771b82bac112e4b43/scripts/copper_canvas.py#L2481-L2495).
* Treat flags as inspection candidates. Check the original for intentional borders or mortar, then a 2×2 repeat and a placed field in game. A low score can miss dark rims and recurring motifs. Cutouts, partial transparency and animation are counted only.
