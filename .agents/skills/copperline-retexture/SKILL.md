---
name: copperline-retexture
description: Adds or changes Copperline textures and models. Covers the painted Copperline collection behind the shipped 16× sprites, the optional 64× overlay, procedural item and part scripts, block texture builds, conduit rails, and checking the result in a real render. Use when a new item, block, machine or GUI needs art, when sprites look wrong in game, or when a change would spend money on image generation.
---

# Retexture Copperline

## Spending money

Image requests are paid. They are `copperline_pack.py paint`, `block_textures.py build`, and any script that calls the OpenAI Images or Responses API. **Ask the owner before any paid request.** Then cap it with `--max-requests 1` and read the receipt before deciding to spend again. Keep `OPENAI_API_KEY` in the process environment only, never in a file, prompt or log. Planning, assembling, updating from saved artwork, and the procedural scripts are free and offline.

## Which pipeline owns the asset

| Asset | Pipeline | Read |
| --- | --- | --- |
| Shipped 16× item and block sprites | Downsampled from the painted Copperline collection, with one sheet per new item | [docs/block-textures.md](../../../docs/block-textures.md) "Add items to the overlay", then `copperline_pack.py plan`, `paint` and `update` |
| The optional 64× overlay pack | `scripts/copperline_pack.py assemble` and `update`, `scripts/block_textures.py pack` | [docs/block-textures.md](../../../docs/block-textures.md) |
| Block faces | `scripts/block_textures.py plan`, `build` and `pack`, one block or texture glob at a time | [docs/block-textures.md](../../../docs/block-textures.md) "Add a block" |
| Refreshing defaults from a finished 64× ZIP | `scripts/art/bake_collection.py <zip>`; validate first, then add `--write` | [docs/copperline-art.md](../../../docs/copperline-art.md) |
| Conduit casings and rails | `scripts/art/conduit_windows.py`, then `node scripts/art/conduit_rails.mjs --models-only` | [docs/copperline-art.md](../../../docs/copperline-art.md) |
| Multi-part item models such as guns, tools and equipment, plus machine parts and GUIs | Procedural scripts in `scripts/art/`, for example `flintlock.py`, `omni_tool.py`, `equipment.py` and `work_belt.py` | The script's docstring and its feature doc |
| Watchable machine mechanisms | Design guidance | [docs/clockwork-machine-art.md](../../../docs/clockwork-machine-art.md), [docs/machine-visuals.md](../../../docs/machine-visuals.md) |

## Rules

- **Use the right interpreter.** On the owner's workstation, `python` has Pillow and `py -3` may not. Install NumPy too for full overlay renders.
- **Never repaint from the 16× output.** Keep the private collection outside Git, including the client's `resourcepacks/` and the entire `.local/copperline-64x` folder with its manifest and receipts. Save approved, first-party Workshop exports in [art and assets](../../../art-and-assets/README.md) with checksums so the Windows copy tool can pick them up.
- **Identify the original pack.** If the local collection is missing, check the owner's private **Copperline Assets** folder on Google Drive when connected. The compatibility archive contains the original `Copperline-64x.zip` at its root. The Workshop preview has the same filename and includes `copperline-overlay.json`. Keep the two copies separate and check coverage before baking newer sprites.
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
