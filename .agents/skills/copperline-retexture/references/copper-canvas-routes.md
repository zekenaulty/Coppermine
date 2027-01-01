# Copper & Canvas: find the earlier decision from the symptom

Routes from a symptom to the decision or diagnosis behind it, for the Copper & Canvas pack in [copperline-retexture](../SKILL.md) ([#504](https://github.com/zekenaulty/Coppermine/issues/504), [#583](https://github.com/zekenaulty/Coppermine/issues/583)). Each route says how to tell whether it applies, the next check or tool, the evidence and when to stop. A route is a lead, not an answer: confirm it still applies before acting on it.

## Item transparency, wrong silhouette, filled opening or stair steps

If a dry-run offers to paint an opaque belt, stop. Check the [request policy](../../../../docs/canvas-items.md#preflight-an-independent-item)
and search work learning for `item request remask`. A valid final contour check can still
compare two copies of a damaged master when the request dropped transparency upstream.

Trace the effective model and all layer consumers first. For a new single-layer flat drawing,
[check the painted contour](../../../../docs/canvas-items.md) at every size. If an opening fills,
compare the original alpha to the encoded PNG before judging color. Check RGB conversion and
`edition` → `apply_alpha`. A nearest-scaled game mask can pass a provider-equality test and
still destroy the illustration. A U can fill without changing the hole count. Reject that preview.
See [owner direction](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8140197896),
[whisk and propeller](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8194456244),
[second batch](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8195350293)
and [belt regression](../../../../docs/evidence/838-connector/). Leave model-bound masks and
approved native repairs on their own routes.

## Where the evidence lives

**New checkout, no handoff, stale edition or missing files** · Search for *canvas cache inputs* and [check the published checkpoint](copper-canvas-checkpoint.md) first. Establish which asset, consumer and loaded edition the report covers. Keep unrelated work moving while a newer input is unavailable.

The packer first landed in #512. Claude’s [#516 handoff](https://github.com/zekenaulty/Coppermine/tree/ec045482e1fce408f691f34cee2b026199a9e06a) adds these resources.
- most of the pack's notes;
- the layer graph and the interface passes;
- the `audit`, `magenta` and `text` commands;
- the McBotty pack scenarios: `hud_gallery.py`, `mods_gallery.py`, `screen_gallery.py`, `brick_wall.py`, `villager_lineup.py`.

**Before relying on a route**, check that the code it names is in the build or pack in front of you.
- **Reading a note** · Use `git show "${code}:art-and-assets/copper-canvas/notes/<note>.md"` in a checkout containing the selected code commit. Compare with the links pinned to efb60103, the revision these routes were checked against. A remote name or current branch tip can vary between workers.

**Two notes to read whole rather than route:** [review-questions.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/review-questions.md) is the question battery for every batch, and [automation-handoff.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/automation-handoff.md) walks through the loop with worked judgments: a miss, a repair, a false alarm, a repair that failed.

Run the commands from the repository root as the skill does: `PYTHONPATH=scripts python scripts/copper_canvas.py ...`. On Windows, `python3` may be the Store stub; use `python` or `py -3`.

**Finding lessons** · Search by symptom with `python scripts/work_learning.py start <words>` for accepted guidance. Use `find` for pending leads too. Withhold prior findings on blind tasks until the verdict is sealed.
- That command takes a lock and refreshes its index under `.git`.
- In a read-only task, search the records instead: `rg -i "<words>" .agents/learning/records`.

**A symptom report rarely says which packs were on.** Ask for:
- the edition (Test number) and the branch it was built from;
- any add-on placed above it (varied surfaces, glow);
- for a mod's block, the jar or revision.

Many fixes exist only in later tests.

## Routes

| Symptom and search words | It applies when, and when it doesn't | Next check or tool | Evidence | Stop when |
|---|---|---|---|---|
| The game's purple-and-black checker on a **GUI sprite** (hotbar, a button), while items still draw. *checker, missing texture, hotbar, atlas, 728* | A sprite under `textures/gui/sprites/` that is larger than the game's. **Not** a block or item in the world: see the next row. | Read the pack build's `GUI atlas:` line, which comes from `guides.atlas_drops`. F3+S dumps the atlas: is the sprite in it? Don't repaint before this. | [interface.md, How Copper & Canvas does it](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/interface.md#how-copper--canvas-does-it); Test 12 commit 53607da1; lesson `canvas-gui-checker-check-atlas-first` | The build says "every sprite fits" at that edition's size, and a McBotty frame (`hud_gallery.py`, pack branch) shows the sprite. Above 256x the GUI atlas overflows whatever the anchor (a stitcher replay on Dec 26), so a larger edition needs its interface at a lower scale. |
| The checker on a **block or item** in the world, with or without a pack. *missing texture, block face, model, no resource pack* | The model names a texture, or leaves a `#slot` undefined, that nothing supplies. If it shows with no pack, the mod's own assets are at fault, not the pack. | Read the client log for `Missing textures in model <id>` and `Unable to resolve texture reference: #<slot>`, then fix the model or add the base PNG (free). `copper_canvas.py textures` lists only textures that exist and skips unresolved slots, so its silence proves nothing; an empty result can also mean a missing client jar ([Archivist's control](https://github.com/zekenaulty/Coppermine/issues/583#issuecomment-8084199055)). | the skill's rule "Models that change shape need art too"; lesson `block-checker-read-the-model-log` | The log has no missing-texture line for the model, and every face, state and the item icon are seen in a render. |
| A built pack lacks mod textures or the audit reports "no indexed game original". *mod cache, Create missing, silent skip* | New worktree, incomplete cache or duplicate JAR entries. Some pack revisions reject an empty mod cache but accept partial or stale sets. | [Match the effective client and mod sources](copper-canvas-checkpoint.md#check-the-consumer) to the edition. For authorized verification use the matching code's `audit PACK`, adding `--zip ZIP` for an existing ZIP. | [#504 audit](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8088066221), lesson `canvas-mod-cache-silent-skip` | Confirm the expected resource provider and no unexplained skips for the target. |
| Magenta specks: ear tips, the end of the block-break animation, a cut-out's edge. *magenta, pink edge, destroy stage* | The guide's magenta survived where the game's own art has no pink. **Not** amethyst, chorus, magenta wool or the dragon's eyes, whose art is pink. | Run `copper_canvas.py magenta PACK`. The pack refills edge slivers (`guides.unmagenta`) and retints magenta painted inside a face. | [magenta-and-muzzles.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/magenta-and-muzzles.md) | The report lists no stray magenta. |
| A whole model glows or tints one colour in game, e.g. the Ender Dragon all magenta. *glow, eyes layer, tint, emissive* | The game draws eyes layers additively, ignoring alpha, so colour under clear texels shows. | `blacken_clear` runs at pack time. The audit's direct check counts hidden colour in files written after it. | [description-cases.md, case 31](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/description-cases.md#31-a-clear-texels-hidden-colour-lit-a-whole-model-dec-25-test-6-in-game); lesson `canvas-clear-texels-black-for-additive-layers` | Hidden colour is 0 and the model looks right in game. |
| A haze or blur around a plant or cut-out (wheat, dripstone). *blur, haze, crop, cut-out* | The painting was made on a coloured ground and the edge pixels kept it. The owner treats this as a class of defect, not one texture. | Check the class: the cut-out profiles, then the plant's alpha against the game's. | [description-cases.md, case 25](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/description-cases.md#25-cut-outs-painted-on-a-ground-show-it-as-a-haze) | Every texture in the class passes, not just the reported one. |
| An ore, mossy or cracked variant doesn't match its base block. *ore, mossy, cracked, layer, overlay, base* | The game builds the variant as a layer over another texture. **Not** a block meant to look different. First check that the pack has the layer fix (Test 9 or later, built from #516), with no older add-on above it. | Read `layers.json` and the layer graph; fix it with math (layer over the pack's base), not a repaint. **Open gap (Dec 26):** mossy stone bricks are layered over the original stone bricks only. The varied-surfaces add-on's stone-brick alternatives sit beside them unlayered, matched only by average colour. Ask the owner before layering the moss over each alternative. | [layers.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/layers.md); commit c1e9ac49; lesson `canvas-layered-textures-follow-their-base` | Every dependent texture is rebuilt from its base, and checked side by side in game with the add-on off and on. |
| A seam where blocks meet (glowstone, terrain). *seam, tiling, edge, join* | Seamless tiling is the owner's goal for the pack. Some seams are meant to be there (a brick's mortar, a framed block), so check whether the game's own texture has the edge. | Run `texture_tiling.py compare` (a 2 × 2 preview), then read seams.md's audit and what the pack does now. | [seams.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/seams.md); lesson `canvas-seamless-tiling-is-the-goal` | The 2 × 2 preview and an in-game field show no join. |
| A field shows one motif repeating (cobblestone, gravel), though there is no seam. *repetition, repeat, pattern, grid* | Repetition, not a seam: each tile is seamless but too recognisable. | Weighted alternatives ship in the varied-surfaces add-on (`pack --alternates-addon`). See #579. | [#579](https://github.com/zekenaulty/Coppermine/issues/579) | The owner judges a field in game. |
| A face painted as a 3D object or in perspective (logs, blocks). *perspective, object, icon, isometric* | The description or the job's words asked for an object, not a flat face. | Correct the description (`art_descriptions.py preview`), then repaint that face. | [description-cases.md, cases 21 and 26](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/description-cases.md) | The repainted face is flat and fills its square. |
| A face painted as the wrong material, as the whole object or an icon, from the wrong view, or as a zigzag. *wrong material, object, icon, view, direction, shared texture, describer* | The description sent with the job misled the painter. **Not** a seam, a layer mismatch or a cut-out's edge (see those rows). | Read the texture's description (`python scripts/art_descriptions.py preview --target <namespace:texture>`) and find the matching case. Fix the description or a shared rule, then repaint only that face; `validate` lists masters painted from an older description. | [description-cases.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/description-cases.md), cases 1–5, 8–17, 20, 22, 24 and 27–29 | The description names the material and view, the description tests pass, and the repainted face reads right in a 2×2 and in game. |
| A small fault on a painting the owner otherwise likes: an ear, a speck, one part. *small fix, ear, repair, touch up, one part* | Only a few texels are wrong. **Not** a wrong material or view across the face (see the description row), and not a false alarm: the wolf's red collar is the game's. | Masked repair: `copper_canvas.py repair SPEC` (pack branch) repaints only the selected texels and leaves the rest byte-identical; with the default `--max-requests 0` it writes only the work sheet to look at first. | [description-cases.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/description-cases.md) case 32 (owner approved); [automation-handoff.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/automation-handoff.md) 2b, 2c and 2d (a repair that failed twice) | The texels outside the selection are unchanged, and the fixed part reads right in game. After two failed repairs, don't pay for a third: fix it deterministically (the azalea trunks took the game's colours) or ask the owner. |
| An image request is refused. *refusal, policy, content* | The request stopped. Keep the existing artwork intact. | Check the private receipt, record the outcome and stop automated submission. | [Spending and approval](../SKILL.md#spending-money) | No further call occurs without review. |
| A painted animation is ignored, or the game's frames show. *animation, mcmeta, frames, glow* | `pack` keeps the game's own frames for animated textures, and the audit lists those masters. | Read animation-plan.md: the lit frame strips (`LIGHT_FRAMES`), the glow add-on, and the owner's tempo notes (glowstone faster, subtler for redstone and ores). | [animation-plan.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/animation-plan.md) | The strip and its `.mcmeta` are in the pack, and the owner judges it in motion. |
| A button shows a seam, a stretched middle or the wrong border. *nine-slice, stretch, button, widget, border* | The game draws a sprite's borders once and repeats its middle at the sprite's logical size. The borders come from the `.mcmeta` in the same pack as the png. | Check `NINE_SLICE` and the sprite's `.mcmeta`. A textured middle must be one seamless tile. | [interface.md, Phase 1](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/interface.md#phase-1-dec-26); lesson `canvas-nine-slice-middle-is-one-tile` | A McBotty frame shows the widget at two widths with no seam. |
| Labels are hard to read on panels. *label, text, contrast, grey, 404040* | The game draws container labels in #404040, which the pack's oak darkens. | Run `copper_canvas.py text PACK --frames DIR`. The pack's text shader remaps the label grey in the interface only. | [interface.md, Text visibility and the font](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/interface.md#text-visibility-and-the-font-dec-26); lesson `canvas-gui-label-grey-needs-the-text-shader` | Every label is at 4.5:1 or better, measured in game frames. |
| Another mod's screen keeps its own look. *JEI, Jade, FTB, Create, Curios, mod UI* | The pack writes a mod's files only when the mod's original is indexed. | Run `copper_canvas.py audit`: targets and the originals left to each mod. | [interface.md, Phase 4](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/interface.md#phase-4-the-other-mods-dec-26) | Every intended target is in the ZIP. |
| McBotty can't open JEI's recipe window: R over an item or a click does nothing. *McBotty, JEI, hover, R key, cursor* | A candidate: JEI appears to read the game's own cursor, which a plain McBotty mouse move doesn't set. | Use main's `tools/mcbotty/jei.py` with `bridge/jei-controls.patch`, as `jei_grid_overflow.py` does with `raw-key key.keyboard.r`. If capture fails, check the [input path and bindings](../../copperline-playtest/references/mcbotty-pitfalls.md#jei-and-coppermines-keys) and report any remaining gap with the attempted build and action. | lesson `mcbotty-jei-reads-the-games-cursor` (candidate) | The recipe window frame exists, or the gap is reported. |
| A nose or face lands on the side of a muzzle (horse, camel). *nose, muzzle, face, side* | A portrait was painted across two faces of a box. | Use `guides.move_face`. See the horses' noses and case 35. | [magenta-and-muzzles.md](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/magenta-and-muzzles.md); [description-cases.md, cases 30 and 35](https://github.com/zekenaulty/Coppermine/blob/efb60103/art-and-assets/copper-canvas/notes/description-cases.md) | The front face carries the feature in game. |

## What carries beyond Minecraft

For another engine's asset pipeline, such as [zekenaulty/MazeTileLab#11](https://github.com/zekenaulty/MazeTileLab/issues/11), keep the method and drop the engine fact.

**Minecraft only.** Check these again on any other engine:
- the 1.21.1 GUI atlas stitcher and its silent drops;
- eyes layers drawn additively, ignoring alpha;
- blocks built from a base plus an overlay (ores, mossy);
- `.mcmeta` nine-slice and frame timing;
- the text shader's grey;
- JEI reading the game's cursor.

**Portable:**
- **Paint over a guide, then judge the joins:** check a 2×2 tile join for seams. Repetition is a separate check.
- **Build derived art with math over approved art** instead of repainting it (layers, recolours, glow masks).
- **Clear texels:** blacken or clear every fully transparent texel before shipping. Measure edge haze against the ground the painting was made on.
- **Faces:** paint each face of a box from its own view, and check a face's placement against the model.
- **Verify in the real renderer:** replay the engine's own packing or loading to catch silent drops, and keep the failing case.
- **Stop after a refusal.** Preserve the receipt privately and use an existing asset where possible.

## Before promoting a new route

Add a route only for a decision that cost real time and has evidence a fresh agent can open: an issue comment, a commit or a note.
- Keep owner decisions, reviewer suggestions, experiments and confirmed behaviour apart.
- If the reason should outlive this table, record it as a lesson ([learning lane](../../../learning/MEMORY.md)).
- If a check can be automated, give it a test or a validator instead.
