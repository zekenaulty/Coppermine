# Related projects: what Copper & Canvas can learn (Dec 23, 2026)

Lumina found these during #504. I read each project's own documentation. Neither project is a dependency, and no code or assets were copied.

## linkiez/minecraft-lora (MIT)
<https://github.com/linkiez/minecraft-lora>

This is a whole-pack restyler: Qwen-Image 2.1 or Qwen-Image-Edit runs locally in ComfyUI, optionally with a LoRA trained on a reference pack. It's the closest relative we know of. Its prompts are per category and per filename: "the Minecraft block texture named {name}", plus the mod and folder. It has no per-texture descriptions, which is where Copper & Canvas goes further.

Lessons, roughly in order of value to us:

1. **Item textures drawn on 3D models are atlases, not icons.** Their `uv_model_textures.py` reads item models (elements and UVs) and paints those textures as UV sheets.
   - We had painted 24 such textures as inventory-icon silhouettes: Create's wrench, linked controller, potato cannon, extendo grip, goggles model and the eleven package skins; Coppermine's flintlock atlas and omni hammer; Minecraft's spyglass model.
   - That is why the wrench came back as an icon over its UV sheet.
   - `Sources.uses()` already finds them, so `catalog --paint` can give them the guided kind.
2. **Asking for "the same size" makes the model copy the pixel grid.** Their tuning note matches our first birch trial, which came back as square blocks. Our guided words say "…exactly where it is and the same size".
   - They also say "no pixel art, no square pixels, no dithering" in every prompt.
   - They detect a mosaic result and redraw it with another seed, keeping the least pixelated.
3. **Opaque and transparent textures get different words.** Solid textures are told "seamless and fills the whole frame". Only textures that really have transparency get the alpha wording.
   - Our guided words tell every texture to keep magenta areas magenta, including solid ones. On the birch log, that seems to have set off invented magenta squares.
4. **"It is a flat texture seen straight on, not an object."** This is the phrase they use against object renders. Our wording says "no perspective, scene, background", but it never says "not an object". Case 21 shows what that costs: dripstone cones, a studded disc, a crate.
5. **Shared variants are composed, not repainted.** Within a family of names (side0..4, lamp_on/off, level_1..3), when the game sources differ in at most 12% of visible pixels, each member takes the first member's drawing, plus its own drawing only where its source differs.
   - This would fix our inconsistent Create indicators 0–6 and keep on/off and lit/unlit pairs matched, at no paint cost, because each member is already painted.
6. **Registration.** They found the model draws atlases 2–5% narrower and shifted left, so they register the output to the source before applying its alpha. We should measure that offset on our Create UV atlases.
7. **Outline fallbacks.** If a cut-out drawing leaves over 20% of the source empty, or its silhouette mismatch is above 0.2, they use the source outline. Sprites of 8 px or less that are not blocks skip the model, because it "invented a whole tree or flower on a cloud".
8. **Animated blocks** reuse one painting for every frame. Items are painted frame by frame and may flicker, which they document. Our clock and compass composer (case 19) does better for dial sets. Animated blocks are still skipped in our pack.
9. **LabPBR normal and specular maps** for shader users. These are heuristics, not a model: normals from the gradient of blurred luminance, specular from brightness, and metal and emission from filename keywords. Our 1024–2048 px masters would give much better gradients than 16 px sources. This is optional and a later edition feature.
10. **Gap detection:** paint only what a reference pack doesn't cover, by relative path. This matters only if the owner wants Copper & Canvas layered over another pack.

## smile-minecraft/mc-asset (MIT, TypeScript, npm)
<https://github.com/smile-minecraft/mc-asset>

A deterministic CLI and MCP toolkit (31 tools) for hand-built pixel art and pack checks. It doesn't use an image model.

- **Tile analysis:** per-axis seam scores plus a *repeat* score. The repeat score catches tiles that are seamless but show an obvious repeating motif; our seam check passes those. Its 2x2, 4x4 and 8x8 previews are how a human sees it.
- **validate-pack:** pack.mcmeta structure, missing and orphan textures, model and atlas references, mcmeta animation cycles, name and case problems. A useful second check on a built edition. It is a third-party npm package, so installing it is the owner's call.
- **cleanup and quantize** (isolated pixels, fringe, holes, anti-aliasing, palette budgets): relevant to the 16x and 32x editions, where a LANCZOS reduction of a painting can look soft. Not needed at 64x.

## Datasets and models on Hugging Face
- [OVAWARE/16xModdedMinecraft](https://huggingface.co/datasets/OVAWARE/16xModdedMinecraft): 13,072 mods, about 1 million 16x textures. It's gated (access means sharing contact details), its labels are filenames, and each mod's textures keep their own licence.
- Derived from it: [sonmething/minecraft-item-16px](https://huggingface.co/sonmething/minecraft-item-16px), an item model trained on 369,342 textures with filename captions, and [TexelDiff-16-62M](https://huggingface.co/ArshPathan/TexelDiff-16-62M).
- None of these fit our pipeline. We don't train, and our sources are the game's and mods' own textures. Their captions are filenames; ours are per-face descriptions.
- For the Skin Lab part of #504, the [BLOCK paper](https://arxiv.org/abs/2603.03964) is relevant: a two-stage character-to-skin pipeline that keeps skins within strict UV constraints.

## What to adopt
Free, with no repaint beyond the faces they fix:
1. Guided kind for the 24 model-drawn item textures; about $0.40 to repaint them.
2. A mosaic (pixel-grid copy) check in `finish`, flagged for review.
3. Variant composition at pack time for near-identical families.
4. A registration check on Create's UV atlases.

These change the shared prompt words, so they repaint every face and are best kept for a deliberate v2 pass:
- drop "the same size";
- add "no square pixels";
- give solid textures their own words without magenta;
- add "not an object".

Until then, faces that misbehave get face-level words (cases 20 and 21).

## What was adopted (Dec 23)
1. **Model-drawn item textures**: `catalog --paint` now paints any item texture that a model part draws with explicit UVs as `guided`. That covers 22 of our faces; the others are FTB Quests textures outside our plans. Each face gets words saying it is an unfolded texture sheet, not an icon.
2. **Grid check**: `finish` reports `grid` (brightness steps on the game's pixel grid over steps elsewhere) and flags a score of 3 or more.
   - Paintings score about 1.2. The first birch trial scored 4.
   - The scan flagged 90 faces. Most are straight-line designs (target, crafting table, gearshifts). 27 were real grid copies: all 16 glazed terracottas, emerald block, deepslate diamond ore, reinforced deepslate, Create's rose quartz and blaze burner, and the sculk catalyst. They were repaired through words.
   - Solid textures with invented magenta are now refilled too, unless the game's own texture has magenta-hued pixels.
3. **Variant composition** in `pack` (with `--no-variants` to turn it off).
   - Rule: same folder, names differing only by a state ending (a number, on/off, lit, powered, active), and game textures differing in at most 20% of visible pixels. minecraft-lora uses 12%; at 20%, furnace and kiln fires, gearshifts, clutches and observers still composed cleanly in review.
   - Result: 55 variants share their family's painting, among them the respawn anchor charges, threshold switch levels, battery gauges, breaking stages and crossbow pulls.
   - Create's indicators change colour across half their pixels, so they need a recolour rule instead.
4. **Alignment**: unlike Qwen, gpt-image draws in place. Of 28 Create paintings with a clear edge match, 21 sat at exact scale with no shift. The few apparent shifts were stripes matching one band over. No registration step was added.
   - The overlay did expose Create's five door-side textures, edge strips painted as whole doors with windows and hinges. They are now `alone`, with words for the strips.

