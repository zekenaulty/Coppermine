# Cobbleforge verification

![A Sky Island Cobbleforge from the approach path](station.png)

The image is a client framebuffer capture of a fresh Sky Island start. The block uses the same full cube for its world model, outline and collision.

## Continuous mining

A disposable Minecraft 1.21.1 client with NeoForge 21.1.268, Create 6.0.10 and the demo mods loaded the Sky Island preset in survival. A local test harness put brick witness blocks immediately below and behind the mining face, then equipped a Mining level 20 Omni-Tool with Efficiency VIII to force instant breaks. The client reported 1.2408333 destroy progress per tick.

For 256 consecutive client ticks the harness picked along the view ray and called the normal client continue-mining method with the hit position and direction. It checked the predicted block immediately after each attempt. Every ray hit the forge, every predicted state was still the forge, and the server recorded 256 Forging points, 256 Honing points and 256 Mining marks. Both brick witnesses survived. The held tool went from 99,000 to 99,314 Mining XP including normal player-rank scaling and Honing.

The integrated server reported a rolling mean of 2.64 ms per tick shortly after mining. This measures the whole local server in one run. It cannot isolate the block’s cost or predict multiplayer load.

The [GameTests](../../../demo/src/testmod/java/dev/mycraft/copperline/CobbleforgeGameTests.java) exercise the server break path, level rewards, pickup, persistence, crafting and drill collection. The [homestead guide](../../world-starts.md#leveling-a-cobbleforge) lists the progression.

## Texture

The [64 × 64 block texture](../../../demo/src/main/resources/assets/mycraft/textures/block/cobbleforge.png) was sampled on a square pixel grid from an original built-in ImageGen generation. The prompt was

> A single seamless square opaque block face diffuse texture, full bleed, for an original voxel crafting game. Strict chunky 32 by 32 logical pixel art with a restrained 16-color palette, nearest-neighbor large square pixels, perfectly flat orthographic straight-on image. No perspective, cube render, border, frame, bevel around the image, margins, background, characters, text or labels. Fill the entire image edge to edge with a masonry field of roughly twelve interlocking, irregular chunky cobblestones, cool medium-gray and light warm-gray with charcoal crevices, hand-clustered chiseled pixel highlights and dark shadows. Through the cracks between rocks flows a thin branching molten amber-orange seam coming in from the RIGHT and a cool turquoise-blue mineral seam coming in from the LEFT. They meet at a small bright copper diamond-shaped rivet with a dark square center, centered precisely at the middle (only 20 percent of the image width). Four subtle hammered copper staples hold the masonry together near the four corners. Mostly readable gray cobble, tiny bold highlights of copper, water and volcanic heat. Retro industrial alchemy. Crisply grid aligned, low resolution, legible as a tiny thumbnail, no noise, no smooth gradients, no shine, no glow effects. The output is the texture tile itself.
