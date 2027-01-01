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

**Start with the [checkpoint and handoff](references/copper-canvas-checkpoint.md)** in a new workspace, after a sync or when an input is missing. Check pending imports, the specific master and record, code compatibility and actual resource providers. Published inputs can lag production. Continue independent work and defer only the affected result. Confirm ownership before overlapping edits.

Apply the checklist below to authorized new work with verified inputs. The spending rules include description requests. A checkpoint omits private job history. Missing receipts never authorize another request. The `textures` inventory covers resolved inputs only. Check missing providers and unresolved model slots before interpreting an empty result. Inspect item models and renderers too.

[Copper & Canvas](../../../art-and-assets/copper-canvas/README.md) ([#504](https://github.com/zekenaulty/Coppermine/issues/504)) is the original pack painted from full-size masters into 16× to 512× editions. Use it for a new or repaired block texture unless a procedural script owns the asset.

To pick a repair, run `python -m art.face_audit --pack ZIP --out DIR` from `scripts`: it ranks the faces that look least like the game's texture. The README's [worked example](../../../art-and-assets/copper-canvas/README.md#worked-example-the-conduit-hallmark-dec-26) runs every step below on one real repair, with exact commands and before/after evidence.

1. Read the [illustrated style guide](../../../art-and-assets/copper-canvas/style-guide/) and check the object's description ([#506](https://github.com/zekenaulty/Coppermine/issues/506)). Prefer an existing record or a hand-written brief. `art_descriptions.py generate` makes a **paid** text request for a missing record. Check authorization first. [Preview one edit or try another style](../../../docs/canvas-brief-edits.md) before painting. Use `affected` to trace a shared rule. Compare the order of the sentences as well as their words. Accepting a proposal preserves hand edits and deliberate removal of generated optional fields by default.
2. Run `python scripts/copper_canvas.py textures <block>` on the block ID. It lists resolved resources and reports size, alpha, animation and biome tint. If empty, verify the namespace, provider JARs and unresolved slots. Trace the item, parent models, partials and renderers before deciding that a sprite is unused.
3. Add `{"object": "<asset>"}` to a plan under `art-and-assets/copper-canvas/plans/`; the description supplies each face's [job kind](../../../art-and-assets/copper-canvas/README.md#job-kinds) and text. Add a `derive` entry for each Create connected or short variant.
4. Check existing masters and private job history first. A public checkpoint omits paid responses and receipts. A missing job there cannot establish a need to repaint. Use `paint --dry-run` for planning. For an authorized request use `--max-requests 1` and a `--budget` based on the reconciled ledger. Stop on missing inputs or scope changes.
5. Check `review`, write an edition with `pack --size 64` and the same `--name` as the edition before the change, and see it in game. McBotty's `pack_scene.py` captures fixed views ([visual QA](../copperline-playtest/SKILL.md)); `scenarios/one_block.py --block ID` shows one block placed, framed, held and enlarged, and the same command before and after the change gives a matching pair.
6. For a single texture, [build a patch or overlay](../../../docs/canvas-patches.md) with a verified ZIP and fresh `pack --only` output. Test reload and rollback in a disposable client. Compare the full result with an independent clean rebuild. On pack folders `compare BEFORE AFTER --expect PATH` rejects unexpected changes but permits a no-op. Check the complete changed, added and removed lists against the plan.
7. `finish` can rebuild from saved jobs offline. Keep original masters and work on a disposable copy. If the saved input is unavailable, record that gap. `validate` lists masters whose rules have changed.

For procedural animation of a normally static material, follow the [motion plan](../../../art-and-assets/copper-canvas/notes/animation-plan.md#main-pack-procedural-motion-december-29-504). Use the final packed still at each edition; scale texel-area thresholds by resolution, keep accepted timing and protected regions, and check the joined surface throughout the loop. Do not assume a mathematically dynamic 64px strip stays visibly animated when rebuilt at 16px. Keep native animation metadata and independently verify the loaded client.

Reference images go out as labelled layout guides or style anchors, never as a base to retouch. Third-party packs are never sent.

Before drawing or importing an item, record the effective model parent, layer consumers and
alpha policy. For a new independent static generated or handheld cutout, [use the transparent
item workflow](../../../docs/canvas-items.md) even for a private preview. Before a request,
[preflight the policy](../../../docs/canvas-items.md#preflight-an-independent-item) with
zero allowed requests. An unresolved renderer blocks the job. Verify every final PNG
against its untouched cell. Never fill its gaps, flatten to RGB or impose the old provider mask.
Check passages open to the exterior separately from enclosed holes. Stop on any discrepancy.
Start from a fresh illustration and keep its outline at the destination resolution. Give each item
its own brief, source hash and cell. Inspect the inventory, grip and dropped model. Keep block
seams, animated textures and layered models on their own paths. A sheet experiment is a private
overlay. It leaves approved masters and the separate Copperline collection alone.

**Something in the pack looks wrong?** Follow the [symptom routes](references/copper-canvas-routes.md) before repainting. Check the selected code revision for the tools, notes and tests you need.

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
- Before requesting new artwork, [check the earlier Workshop jobs](../../../docs/block-textures.md#recover-earlier-workshop-paintings). The dated source archive contains only a subset. Reuse a historical painting only after checking the current native pixels, mask pairing and motion. Add the count of restored sprites separately from newly painted cells.
- Then follow the steps for your task in [references/retexture-tasks.md](references/retexture-tasks.md):

  | Task | Section |
  | --- | --- |
  | A full original pack, Workshop seeding, tier previews and layered exports | [Start or extend an original pack](references/retexture-tasks.md#start-or-extend-an-original-pack) |
  | A visible join, a seamless terrain face, a missing boundary detail | [Mend a join or a repeating face](references/retexture-tasks.md#mend-a-join-or-a-repeating-face) |
  | Painted flows, fitted finds, the spyglass and other screen overlays | [Fit animated, masked and screen textures](references/retexture-tasks.md#fit-animated-masked-and-screen-textures) |
  | Uploading a finished pack to Drive | [Hand art over](references/retexture-tasks.md#hand-art-over) |

- Before you judge a result or plan a repaint, read [references/art-review.md](references/art-review.md). It covers telling a pipeline result from a one-off repair, tracing a visible defect to its layer, and choosing views that can show the defect.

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

Use [copperline-playtest](../copperline-playtest/SKILL.md) to capture these views in a disposable client and check the results. Bring the owner only the visual judgment still needed, with the relevant views. The texture gallery (`Copperline Textures.cmd`) gives an offline side-by-side view of the source and generated art.
