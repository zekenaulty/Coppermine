---
name: copperline-retexture
description: Finds Copperline art in Google Drive or local checkouts, updates resource packs, and plans original cross-mod textures. Covers the painted Copperline collection behind the shipped 16× sprites, the optional 64× overlay, procedural item and part scripts, block texture builds, conduit rails, and checking the result in a real render. Use when a new item, block, machine or GUI needs art, when sprites look wrong in game, or when a change would spend money on image generation.
---

# Retexture Copperline

## Spending money

Image requests are paid. They are `copperline_pack.py paint`, `block_textures.py build`, `copper_canvas.py paint`, and any script that calls the OpenAI Images or Responses API. **Ask the owner before any paid request**, unless the standing authorization below covers it. Then cap it with `--max-requests 1` and read the receipt before deciding to spend again. Keep `OPENAI_API_KEY` in the process environment only, never in a file, prompt or log. Planning, assembling, updating from saved artwork, and the procedural scripts are free and offline.

**Claude's standing art authorization ([#449](https://github.com/zekenaulty/Coppermine/issues/449)).** The owner has authorized Claude to use the OpenAI API for necessary Coppermine artwork, within reason. It doesn't extend to other agents, who still ask first. It doesn't override a task's own restriction, such as #268's decision to use no paid artwork.

- Reuse a suitable existing asset or earlier painting first.
- Keep the one-request cap per invocation. Inspect the output and its receipt before spending again.
- No dollar ceiling was set, so this is neither unlimited spending nor a budget. Ask before large batches, repeated costly retries or uncertain scope.
- Report the requests made and their receipts on the issue or PR, without API keys or private account details.

## Copper & Canvas: one block at a time

[Copper & Canvas](../../../art-and-assets/copper-canvas/README.md) ([#504](https://github.com/zekenaulty/Coppermine/issues/504)) is the original pack painted from full-size masters into 16× to 512× editions. Use it for a new or repaired block texture unless a procedural script owns the asset.

1. Describe the object first ([#506](https://github.com/zekenaulty/Coppermine/issues/506)). Run `python scripts/art_descriptions.py generate --target <namespace:block/name>` with `PYTHONPATH=scripts`. It makes one small text request and only for a missing record. Correct the record by hand, especially family and materials, and check it with `preview`. Shared materials and families live in their own files; `affected` lists what a change to one reaches.
2. Run `python scripts/copper_canvas.py textures <block>`. It lists every texture the block's states, partial models and item draw, including textures borrowed from other namespaces, with size, alpha, animation and biome tint.
3. Add `{"object": "<asset>"}` to a plan under `art-and-assets/copper-canvas/plans/`; the description supplies each face's [job kind](../../../art-and-assets/copper-canvas/README.md#job-kinds) and text. Add a `derive` entry for each Create connected or short variant.
4. Run `paint` with `--dry-run` first, then with `--max-requests` and `--budget`. A saved job is never paid for twice.
5. Check `review`, write an edition with `pack --size 64`, and see it in game: McBotty's `pack_scene.py` captures fixed views ([visual QA](../copperline-playtest/SKILL.md)).
6. Rebuild finishes for free with `finish`. Repaint only after editing the description, a shared rule or the anchors; `validate` lists masters painted from rules that have since changed.

Reference images go out as labelled layout guides or style anchors, never as a base to retouch. Third-party packs are never sent.

## Find the right collection

Search connected Google Drive for the **Copperline Assets** folder and list its children. Match the date, inspect archive contents and compare hashes before choosing a source. Keep private URLs, asset IDs and collection files out of this public repository. If Drive is unavailable, use the matching local copy or the dated [Workshop exports](../../../art-and-assets/README.md) and state which inputs are missing.

| Need | Where to look | How to recognize it |
| --- | --- | --- |
| Continue the private 64x collection | Main development checkout under `.local/copperline-64x` | Look for `collection/manifest.json`, painted sheets and receipts in `collection/jobs`. A new Git worktree usually lacks them. A finished ZIP alone cannot resume painting. |
| Recover a published overlay | In Drive, inspect `Copperline Local Compatibility.zip` for the root `Copperline-64x.zip` | Check the nested ZIP for `pack.mcmeta` and `assets/coppermine/`. Compare its contents with the installed copy before assuming they match. |
| Inspect first-party Workshop art | Dated `Copperline-Assets-YYYY-MM-DD.zip` in Drive or the repository snapshot | The Workshop pack also uses the name `Copperline-64x.zip`. Its `copperline-overlay.json` lists original paintings separately from registered material finishes. Verify the dated checksums where available. |
| Play with both art sets | Dated `Copperline-Combined-64x-YYYY-MM-DD.zip` in Drive or the Windows Copperline Assets folder | Private preview. Retain existing art, fill missing paths and refresh only the selected Workshop paintings. Never use a combined preview as the master for baking defaults. |
| Plan a full original pack | Dated `Original-pack-inventory-YYYY-MM-DD.csv` alongside the combined ZIP | A point-in-time list of source paths, dimensions, hashes and review hints. Recount after changes to the game, mod locks or Copperline assets. |

## Decide whether to generate

- Run `python scripts/copperline_pack.py plan --client <client> --out <collection>` offline first. Compare the proposed sheets with the latest Workshop manifest, source hashes and model references. A missing private job can already have suitable published art. Keep fitted masks, animation timing and static multi-tile profiles intact.
- For a full original pack, follow [the offline inventory and mill pilot](../../../docs/block-textures.md#start-an-original-pack-across-minecraft-and-mods). Use `scripts/texture_inventory.py` to count all source PNGs. Keep `--mode original --minecraft-jar <1.21.1-client.jar> --client <client>` and the same separate `--out` on every block scan, plan and pack. The planner covers a subset of that inventory.
- Seed original art with `pack --workshop <dated-Workshop-zip>` for verified paintings only. Use `plan --sheet-plan scripts/art/workshop_pilot.json` for the text brief and `pack` with the same recipe and `--sheet-art <png>` for offline import. Preserve the raw sheet and receipts. A planned texture, reused painting and new painting are three different outcomes.
- Use [the layer audit and tier exporter](../../../docs/block-textures.md#audit-entity-layers-and-export-resolution-previews) for original previews. Review at 64× first. Report actual 16× and 32× results and per-sprite fallbacks in 256× or 512× outputs. A named renderer still needs a model check.
- Record the style brief and review one mixed scene with terrain, a workstation and moving Create parts before expanding. Check shared materials on every consumer. Report dedicated paintings, material treatments and inherited textures separately.
- For a visible join, follow [the repeat diagnostics and offline wall pass](../../../docs/block-textures.md#compare-a-repeat-and-edit-a-join). Inspect raw cell bounds first, then native repeats and placed rotations. Use the half-shifted guide for broken grain and preserve unrelated cells. Reject a filter that flattens grain even if its edge error is zero.
- For a terrain face that must repeat, [paint it seamless](../../../docs/block-textures.md#paint-seamless-faces) with `build --tiling periodic` and a reference pack, or with `--tiling cells` for masonry. Run `scripts/texture_tiling.py check` before and after. Try the free `repair` first. It mends a tone step but not a cut stone or plank. Designed edge joints fail the check by design, so judge them in the 2 × 2 preview.
- For [painted currents and fitted finds](../../../docs/block-textures.md#fit-currents-reading-screens-and-finds), check the waterfall wall UV separately from the full flow atlas. Keep all frame timings, water and potion tint masks, pottery motifs and Lootr state markers.
- For a boundary or missing detail, check [measured examples and exceptions](../../../docs/texture-repeat-evidence.md). Inspect offset X/Y/XY views and alternate U only for models that reflect it. Filter connected opaque pieces as a whole before slicing. Confirm which robe, armor or mask actually covers a fitted layer before painting.
- Verify the original and private layered exports separately with [the preview checklist](../../../docs/block-textures.md#build-a-private-layered-preview). Keep registered materials and fitted variants queued for visual review. Check that each screenshot shows the intended model layer.
- For [screen overlays and measured face detail](../../../docs/block-textures.md#fit-the-spyglass-and-check-measured-detail), test the in-game blend over a real scene. Measure capacity per UV face. An entire sheet’s pixel count can overstate detail. Report retained renderer inputs and unreferenced paths separately from shipped artwork.
- Before requesting new artwork, [check the earlier Workshop jobs](../../../docs/block-textures.md#recover-earlier-workshop-paintings). The dated source archive contains only a subset. Reuse a historical painting only after checking the current native pixels, mask pairing and motion. Add the count of restored sprites separately from newly painted cells.
- For an authorized handoff, upload a new dated file, verify the destination and file size, and preserve earlier revisions and sharing settings. Report local build, Drive upload, client installation and in-game review separately.

## Which pipeline owns the asset

| Asset | Pipeline | Read |
| --- | --- | --- |
| Shipped 16× item and block sprites | Downsampled from the painted Copperline collection, with one sheet per new item | [docs/block-textures.md](../../../docs/block-textures.md) "Add items to the overlay", then `copperline_pack.py plan`, `paint` and `update` |
| The optional 64× overlay pack | `scripts/copperline_pack.py assemble` and `update`, `scripts/block_textures.py pack` | [docs/block-textures.md](../../../docs/block-textures.md) |
| Block faces | `scripts/block_textures.py plan`, `build` and `pack`, one block or texture glob at a time | [docs/block-textures.md](../../../docs/block-textures.md) "Add a block" |
| Refreshing defaults from a finished 64× ZIP | `scripts/art/bake_collection.py <zip>`; validate first, then add `--write` | [docs/copperline-art.md](../../../docs/copperline-art.md) |
| Conduit casings and rails | `scripts/art/conduit_windows.py`, then `node scripts/art/conduit_rails.mjs --models-only` | [docs/copperline-art.md](../../../docs/copperline-art.md) |
| Multi-part item models such as guns, tools and equipment, plus machine parts and GUIs | Procedural scripts in `scripts/art/`, for example `flintlock.py`, `omni_tool.py`, `equipment.py` and `work_belt.py` | The script's docstring and its feature doc |
| Copper & Canvas pack textures and editions | `scripts/art_descriptions.py` for the briefs, then `scripts/copper_canvas.py` (`textures`, `paint`, `finish`, `pack`, `review`, `log`) with plans in `art-and-assets/copper-canvas/plans` | [art-and-assets/copper-canvas/README.md](../../../art-and-assets/copper-canvas/README.md) |
| Watchable machine mechanisms | Design guidance | [docs/clockwork-machine-art.md](../../../docs/clockwork-machine-art.md), [docs/machine-visuals.md](../../../docs/machine-visuals.md) |

## Rules

- **Use the right interpreter.** On the owner's workstation, `python` has Pillow and `py -3` may not. Install NumPy too for full overlay renders.
- **Never repaint from the 16× output.** Keep the private collection outside Git, including the client's `resourcepacks/` and the entire `.local/copperline-64x` folder with its manifest and receipts. Save approved, first-party Workshop exports in [art and assets](../../../art-and-assets/README.md) with checksums so the Windows copy tool can pick them up.
- **A new item gets its own sheet.** Sheets that were already requested keep their cells. `update` renders only new sprites and keeps published ones.
- **Painted art replaces procedural output.** Once the painted collection has replaced a procedural script's output, that script's `--check` reports the replaced files as "outdated". `flintlock.py --check` does this on main. Compare with main before calling it a regression. Don't rerun the script without `--check` over painted art.
- **Third-party packs stay local.** PureBDcraft and the Create community patch are read on your machine for palette and layout only. Never copy their files into the repo or the shipped pack.
- **Models that change shape need art too.** A new model part with no texture is skipped by the loader, or renders as the missing texture. List every part the model loads, and either ship a sprite for each or state which are placeholders.

## Verify in a render

`--check` modes and image diffs prove files match their generator. They can't show how the art looks in game. Check these:

- the inventory icon at 1×;
- the item held in first and third person;
- a placed block from an angle, with the 64× overlay both on and off;
- animated strips, which need animation metadata;
- legibility of small marks.

That needs a real client. Hand it to the owner via [copperline-playtest](../copperline-playtest/SKILL.md), and list the exact views to check. The texture gallery (`Copperline Textures.cmd`) gives an offline side-by-side view of the source and generated art.
