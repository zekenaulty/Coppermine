# Retexture tasks

Detailed steps for [copperline-retexture](../SKILL.md). Read the section for your task; each links the feature doc that holds the facts.

## Start or extend an original pack

- For a full original pack, follow [the offline inventory and mill pilot](../../../../docs/block-textures.md#start-an-original-pack-across-minecraft-and-mods). Use `scripts/texture_inventory.py` to count all source PNGs. Keep `--mode original --minecraft-jar <1.21.1-client.jar> --client <client>` and the same separate `--out` on every block scan, plan and pack. The planner covers a subset of that inventory.
- Seed original art with `pack --workshop <dated-Workshop-zip>` for verified paintings only. Use `plan --sheet-plan scripts/art/workshop_pilot.json` for the text brief and `pack` with the same recipe and `--sheet-art <png>` for offline import. Preserve the raw sheet and receipts. A planned texture, reused painting and new painting are three different outcomes.
- Use [the layer audit and tier exporter](../../../../docs/block-textures.md#audit-entity-layers-and-export-resolution-previews) for original previews. Review at 64× first. Report actual 16× and 32× results and per-sprite fallbacks in 256× or 512× outputs. A named renderer still needs a model check.
- Record the style brief and review one mixed scene with terrain, a workstation and moving Create parts before expanding. Check shared materials on every consumer. Report dedicated paintings, material treatments and inherited textures separately.
- Verify the original and private layered exports separately with [the preview checklist](../../../../docs/block-textures.md#build-a-private-layered-preview). Keep registered materials and fitted variants queued for visual review. Check that each screenshot shows the intended model layer.

## Mend a join or a repeating face

- For a visible join, follow [the repeat diagnostics and offline wall pass](../../../../docs/block-textures.md#compare-a-repeat-and-edit-a-join). Inspect raw cell bounds first, then native repeats and placed rotations. Use the half-shifted guide for broken grain and preserve unrelated cells. Reject a filter that flattens grain even if its edge error is zero.
- For a terrain face that must repeat, [paint it seamless](../../../../docs/block-textures.md#paint-seamless-faces) with `build --tiling periodic` and a reference pack, or with `--tiling cells` for masonry. Run `scripts/texture_tiling.py check` before and after. Try the free `repair` first. It mends a tone step but not a cut stone or plank. Designed edge joints fail the check by design, so judge them in the 2 × 2 preview.
- For a boundary or missing detail, check [measured examples and exceptions](../../../../docs/texture-repeat-evidence.md). Inspect offset X/Y/XY views and alternate U only for models that reflect it. Filter connected opaque pieces as a whole before slicing. Confirm which robe, armor or mask actually covers a fitted layer before painting.

## Fit animated, masked and screen textures

- For [painted currents and fitted finds](../../../../docs/block-textures.md#fit-currents-reading-screens-and-finds), check the waterfall wall UV separately from the full flow atlas. Keep all frame timings, water and potion tint masks, pottery motifs and Lootr state markers.
- For [screen overlays and measured face detail](../../../../docs/block-textures.md#fit-the-spyglass-and-check-measured-detail), test the in-game blend over a real scene. Measure capacity per UV face. An entire sheet’s pixel count can overstate detail. Report retained renderer inputs and unreferenced paths separately from shipped artwork.

## Hand art over

- For an authorized handoff, upload a new dated file, verify the destination and file size, and preserve earlier revisions and sharing settings. Report local build, Drive upload, client installation and in-game review separately.
