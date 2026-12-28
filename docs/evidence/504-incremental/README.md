# One face in a 64× edition

**Result** · The small overlay and both replacement ZIPs reproduce the clean build at every
resource path. The two complete editions differ only at the conduit hallmark. Disabling the
overlay restores the old gem. This is a disposable Test 28 comparison for #504 and #665.

| Earlier hallmark | Current hallmark |
| --- | --- |
| [![Gem on the Ender Conduit](results/before.png)](results/before.png) | [![Hook and line on the Ender Conduit](results/after.png)](results/after.png) |

The central plate is 126 pixels square in this **3× item display** view.
[Ordinary placement](results/conduit-close.png) and the [calibration wall](results/reference.png)
provide scale. For an independent run, supply only the [setup packet](setup/) and verified reference pack.

## Repeat the build

1. Follow the [checkpoint guide](../../../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md).
   Use the Test 28 producer at `f59803ec59b2669362ad728771b82bac112e4b43` and the
   [corrected snapshot 4](https://github.com/zekenaulty/Coppermine/pull/726) at
   `1768af80bb2ef52b5fddf30041f21e68f72f2830`. Verify the 1.21.1 client, all 22 locked
   provider JARs and both licensed font faces. The two runs used the same CPython 3.12.14,
   Pillow 13.0.0 and NumPy 2.3.5. Keep the verified checkout read-only during the trial.
2. Set `ART` to that clean standalone asset checkout, `WORK` to a new absolute scratch
   directory and `CODE` to the absolute path of the checkout containing this guide.
   Have [snapshot 1](https://github.com/zekenaulty/Coppermine/pull/662) available in the art
   repository. In a Bash shell in the producer checkout, with the verified providers in place,
   prepare a separate control library. Only the two hallmark files come from snapshot 1.

```bash
set -eu
mkdir "$WORK/old"
cp -R "$ART"/{masters,fonts,derived.json,recolored.json,states.json} "$WORK/old/"
for suffix in png json
do
  f=masters/coppermine/block/conduit_hallmark.$suffix
  git -C "$ART" show c4ba44c5141fe1ed2b36b9f6ed2613ecf37f4b08:"$f" > "$WORK/old/$f"
done
export COPPERMINE_OFFLINE=1 OPENBLAS_NUM_THREADS=1 PYTHONHASHSEED=0
for target in before after
do
  export COPPER_CANVAS="$ART"
  if [ "$target" = before ]; then export COPPER_CANVAS="$WORK/old"; fi
  python3 scripts/copper_canvas.py pack "$WORK/$target" --size 64 --name "Test 28" --zip "$WORK/$target.zip"
  python3 scripts/copper_canvas.py audit "$WORK/$target" --zip "$WORK/$target.zip" --json "$WORK/$target.json"
done
face=assets/coppermine/textures/block/conduit_hallmark.png
python3 scripts/copper_canvas.py compare "$WORK/before" "$WORK/after" --expect "$face"
python3 scripts/copper_canvas.py pack "$WORK/fresh" --size 64 --name "Test 28" --no-font --only coppermine:block/conduit_hallmark
```

Both packer audits passed with 4,355 PNGs among 4,515 files. The comparison reported one
change, zero additions and zero removals. Inspect the actual changed path. The two raw archives
contain a single-frame Realms trial icon paired with a six-frame timeline. Apply the existing
fallback only to new disposable copies for client use. Keep the raw controls.

```bash
cd "$CODE"
PYTHONPATH=scripts python3 - "$WORK" <<'PY'
from pathlib import Path
from shutil import copytree
import sys
import canvas_build as build

work = Path(sys.argv[1])
for source, name in (("before", "Baseline64.zip"), ("after", "Full64.zip")):
    folder = copytree(work / source, work / (source + "-qa"))
    dropped = build.vanilla_fallbacks(folder)
    if dropped != [build.TRIAL_ICON]:
        raise SystemExit("Unexpected fallback list")
    build.package(folder, work / name)
PY
python3 scripts/canvas_patch.py "$WORK/Baseline64.zip" "$WORK/fresh" "$WORK/Patched64.zip" --expect "$face"
python3 scripts/canvas_patch.py "$WORK/Baseline64.zip" "$WORK/fresh" "$WORK/Copy64.zip" --expect "$face" --copy-compressed
python3 scripts/canvas_patch.py "$WORK/Baseline64.zip" "$WORK/fresh" "$WORK/Overlay64.zip" --expect "$face" --overlay
PYTHONPATH=scripts python3 - "$WORK" "$face" <<'PY'
from pathlib import Path
import hashlib, sys, zipfile
from canvas_build import inspect_zip

work, face = Path(sys.argv[1]), sys.argv[2]
before = inspect_zip(work / "Baseline64.zip")
after = inspect_zip(work / "Full64.zip")
assert before.keys() == after.keys()
assert {k for k in before if before[k] != after[k]} == {face}
for name in ("Patched64.zip", "Copy64.zip"):
    assert inspect_zip(work / name) == after
with zipfile.ZipFile(work / "Overlay64.zip") as pack:
    assert sorted(pack.namelist()) == sorted(["pack.mcmeta", face])
    assert before | {n: hashlib.sha256(pack.read(n)).hexdigest() for n in pack.namelist()} == after
PY
```

## Measurements

One run on a shared Linux host. Times include process startup and ZIP verification where
applicable. They exclude client reload. The two full controls took 10m55s and 11m12s to pack.
The selective texture pass took 19.24 seconds. It ran once for all three outputs.

| Additional archive step | Elapsed | Entries | Bytes |
| --- | ---: | ---: | ---: |
| Recompress with Python | 5.55 s | 4,513 | 111,549,866 |
| Copy untouched streams with Info-ZIP 3.0 | 2.39 s | 4,513 | 111,549,866 |
| Overlay | 0.13 s | 2 | 9,125 |

[Hashes and versions](results/packaging.json) identify the measured archives. Comparing compressed
member data also verified 110,687,478 unchanged bytes across 4,512 entries in the copy variant.
Archive metadata and entry order can differ. No claim of matching an earlier private archive.

## In-game checks

The initial, patched, overlay and rollback captures use the same world and poses. The complete
rebuild is the reference. The copy variant was verified offline only. [Capture records](results/observations.json)
include the installed digests, actual reload order and frame hashes. The [framing report](results/framing.md)
separates differences in the animated lamps from the changed face. The static camera and
matched lamp phases give pixel-identical full and overlay frames and pixel-identical baseline
and rollback frames.

Claude supplied the original painting, packer and one-block scenario. Astra — Dispatch and Codex
QA agents ran the controlled builds and reproduction on Dec 27, 2026. The earlier #583 review
stands independently.

### Independent reproduction

A fresh evaluator [repeated the six views](results/independent.md) with the
[recorded input hashes](results/setup.sha256). The 638 × 468 pixel display and the 126 × 126
plate matched the pre-recorded predictions within one pixel on each dimension. The wall’s
width and height independently imply a vertical field of view of about 70°. The near side of
the item extends towards the camera. The apparent size follows from that depth and the 3×
display transform. Estimates for the frame rim and its insert differ by up to 3.52 pixels.
The held model is partially clipped. HUD state was checked visually and display settings
were read back in the game. Preserve those checks when repeating the capture.
