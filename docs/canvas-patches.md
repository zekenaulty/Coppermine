# Try one Copper & Canvas texture offline

For a new illustration of a flat item, [extract a selection from a transparent PNG](canvas-items.md).
For a block or an approved master, start below.

Keep a verified baseline ZIP and record its SHA-256. Work outside the game and source trees.
Use Python 3.12 with the [pinned dependencies](../scripts/canvas-requirements.txt).
Follow the [checkpoint checklist](../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md)
to pin the packer, providers, art, edition name and settings. Trace the **old and new** dependents,
including layers, variants, models, states and animation. Use a clean full build if the set is unknown.

For example, after an offline change on a disposable copy, run the matching packer's
`pack` command in its own checkout. The [hallmark example](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8104868254)
uses one texture. Set `work` to an existing scratch directory and `edition` to the baseline's name.
Start with a new output directory. Skip the unrelated font pass for this block.

```bash
python scripts/copper_canvas.py pack "$work/fresh" --size 64 --name "$edition" --no-font --only coppermine:block/conduit_hallmark
```

In the checkout with [canvas_patch.py](../scripts/canvas_patch.py), choose a complete replacement
ZIP or a small add-on for the same edit. Both commands leave the inputs untouched.

```bash
face=assets/coppermine/textures/block/conduit_hallmark.png
python scripts/canvas_patch.py "$work/base.zip" "$work/fresh" "$work/patched.zip" --expect "$face"
python scripts/canvas_patch.py "$work/base.zip" "$work/fresh" "$work/overlay.zip" --expect "$face" --overlay
```

- `--expect` lists **every changed or added path**. Missing edits, no-ops and unrelated files fail.
  A family build can also emit unchanged siblings. Compare all of them first, then stage only the
  verified edits and necessary companion files in a new folder. If unsure, do a clean full build.
  Keep the byte-identical `pack.mcmeta`. If a PNG had a sidecar, supply the regenerated
  `.png.mcmeta` even if unchanged. List it in `--expect` only if its bytes changed.
  For a timing-only edit, the overlay also carries the matching PNG from the baseline.
- `--remove PATH ...` explicitly retires baseline files absent from the selection. Retire both
  PNG and sidecar when dropping a pair. An overlay cannot delete lower files by omission.
- Python 3.12 recompresses the complete replacement by default. Add `--copy-compressed` with
  Info-ZIP 3.0 on PATH to copy unchanged compressed entries and deflate only edits.
  Both paths still write a full ZIP and read back every output entry to verify names and SHA-256.
  ZIP bytes are repeatable for fixed inputs, mode and toolchain. Compare member bytes across modes.
- Use trusted, file-only pack ZIPs with ordinary ASCII resource paths. The output directory must
  support hard links for atomic publication. Existing paths are never replaced.

Compare **every** patched member and its bytes with a clean full rebuild of the same edit.
The tool checks affected PNGs and animation geometry, frame indices and timing. Inspect the actual
motion and the wrap between loops in game. For separate client QA, try the
patched ZIP alone, then the overlay above the untouched baseline. Restore the baseline alone
and reload to check rollback. Record texture processing, archive work and reload time separately.

[The 64× handoff](evidence/504-incremental/) has the two-build recipe, exact patch commands,
before and after views, matched rollback and independent camera check.
