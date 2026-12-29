# Factory window check · #520

[Original frame digests and McBotty action/tick records](frames.json) · [Lock](../../../coppermine/mods.lock.json) · [Original scene](../../../tools/mcbotty/scenarios/connected_shaders.py)

The center of the 3×3 joins, frames a missing block, and rejoins after replacement. The outer edge stays against stone brick. The first two sets were scored with randomized labels before revealing A as ordinary and B as connected. No missing block texture or obvious sorting error was visible at these angles.

| Rendering | Face | Angle | Center removed | Replaced |
|---|---|---|---|---|
| Ordinary, shaders off | ![Ordinary, shaders off close](base-close.png) | ![Ordinary, shaders off angle](base-angle.png) | ![Ordinary, shaders off gap](base-gap.png) | ![Ordinary, shaders off restored](base-restored.png) |
| Connected, shaders off | ![Connected, shaders off close](joined-close.png) | ![Connected, shaders off angle](joined-angle.png) | ![Connected, shaders off gap](joined-gap.png) | ![Connected, shaders off restored](joined-restored.png) |
| Connected, Complementary | ![Connected, Complementary close](complementary-close.png) | ![Connected, Complementary angle](complementary-angle.png) | ![Connected, Complementary gap](complementary-gap.png) | ![Connected, Complementary restored](complementary-restored.png) |
| Connected, MakeUp | ![Connected, MakeUp close](makeup-close.png) | ![Connected, MakeUp angle](makeup-angle.png) | ![Connected, MakeUp gap](makeup-gap.png) | ![Connected, MakeUp restored](makeup-restored.png) |

## Placement and removal with virtual player input

Creative with MakeUp. Target the north face at (8, −58, 8), break with Attack, then aim at the top face at (8, −59, 8) and Use glass. The crosshair read back glass at the original position. The inner border returned only around the gap. Earlier controlled comparisons used setblock.

| Target | After Attack | After Use |
|---|---|---|
| ![Target](hand-before.png) | ![Opening](hand-gap.png) | ![Filled](hand-restored.png) |

## Reproduction and limits

- Built the 0.41.0 CurseForge export at 81c166bca945c04c5018017d3a9066325f964b7a. ZIP SHA-256 `0f9627dce444ef9ba67feb453b294b793c1c434962d61300ff131f5a6750f990`, runtime `1fe3fd2bcd7b054b377d8d29273fff5be63e1c14b6d84bec551e2c515e51d0c8`. Used the repository export validator for the manifest, runtime and overrides. Resolved all 24 required references by project/file pair against the locked cache, checked each SHA-256 and staged the client jars and two shader archives in their respective folders. Ran that fresh mods directory with plain NeoForge 21.1.268, Java 21.0.13.1 and only the patched QA bridge d825eb5 added. This is a manual import rehearsal. CurseForge app placement remains unverified.
- Linux Xvfb, llvmpipe OpenGL 4.5, 960×540 GUI 2. Creative Superflat seed 520521, spectator camera, default industrial profile. Run the original scene. Extend its wall to x=21, place single glass at x=4, 3×3 at x=7–9 and [7×2 at x=12–18](complementary-wall.png), all z=8. Compare at (8.5, −59.27, 5.0) facing south and (4.5, −58.8, 4.9) yaw −53°, pitch 4°. Toggle [Connected-Glass](checked.png) in Resource Packs. For both shader passes select in Iris and wait for the new pipeline.
- Create already provides [industrial iron windows](windows.png), [angled view](windows-angled.png) and [copper casings](casings.png) with their own [exposed perimeter](gap.png). Compare [window](complementary-window.png) and [casing](complementary-panel.png) under Complementary. Retain those native connections. The Fusion option uses the existing 80×16 pieced strip on plain glass. No approved 64× brass window tested. The long opening's upper foreground includes the demonstration cog.
- After enabling the pack, Fusion warned it could not resolve the particle material for minecraft:item/glass_pane. This check covers full blocks. Inspect that item separately. Iris warned about unsupported uniforms with Complementary. Both shader pipelines rendered here. Software rendering cannot establish GPU performance or complete compatibility.
