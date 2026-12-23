# Review art before and after you change it

Three methods for judging generated or edited art in [copperline-retexture](../SKILL.md). They are adapted from lessons Codex recorded while working on the owner's Maze Tile Lab and Maze Battle projects, and from #337. Transfer the method, not those projects' numbers or fixes.

## Judge the pipeline and a one-off repair separately

Two different questions get asked about the same image:

- **Does the process work?** Judge the generator's raw output: `copperline_pack.py paint`, `block_textures.py build`, a bake. Hand-retouching a near-success doesn't show that the process works. Report the defect and keep the original output.
- **Is this one asset fixed?** A separately authorized one-off repair, such as a crop or border fix, is a different result. Keep the raw, generated and repaired versions, and say the asset was repaired by hand.

In a PR or on an issue, count pipeline output, restored paintings and hand repairs separately. Keep every frame and its timing for an animated texture, and review it in motion. An experiment can close with known limits; it doesn't have to become an open-ended polishing project.

## Trace a visible defect to its layer before repainting

When a texture still shows an edge, a missing mark or a low-contrast label in a real renderer, find where the defect comes from before you spend on new art. Trace the failing pixels back through:

1. which model layer is actually visible, and which robe, armor or mask covers it;
2. the UV, rotation and orientation of each placed face;
3. the cell bounds or crop the sprite came from;
4. sampling, mipmaps and resource-pack priority;
5. the display: shaders, GUI scale and the 64× overlay on or off.

Then classify it: missing art, a wrong UV phase, a duplicate face fighting another (z-fighting), or shading. Each needs a different fix, and only missing art needs a new painting. Try a fix that keeps the geometry before changing a model's dimensions.

A seam score can improve while a repeated band or a reversed feature gets worse. Look at the 2 × 2 preview (`scripts/texture_tiling.py compare`) as well as the number. Verify a focused correction from the same camera as the report. The lesson record is [visible-surface-check-before-repainting](../../../learning/records/visible-surface-check-before-repainting.json).

## Pick views that can show the defect

Before changing anything, turn the owner's report into a check that could show the reported problem, then choose the view and the state that expose it:

- **Held items:** first and third person, in both hands.
- **Placed blocks:** an angle that shows the faces in question, with the 64× overlay on and off.
- **Moving parts and animations:** in motion. A still frame can't show z-fighting or frame timing.
- **Lids, doors and other states:** each state, from the side as well as the front.
- **Screens:** at each GUI scale the owner plays at.
- **Overlays:** with the HUD on where it matters. F1 hides some of Coppermine's previews and FTB Chunks' waypoint beams.

A top-down frame can't show a stair riser, and a loaded atlas can't show skinning. Keep the failed frames alongside the passing ones. Then say which gap remains between the generator's check, the rendered result, in-game use and the owner's approval. With McBotty, aim each frame at the face under review and check the crosshair, as `tools/mcbotty/scenarios/wand_modes.py` does.
