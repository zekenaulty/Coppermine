# Cobbleforge verification

![A Sky Island Cobbleforge from the approach path](station.png)

The image is a client framebuffer capture of a fresh Sky Island start. The block uses the same full cube for its world model, outline and collision.

## Continuous mining

A disposable Minecraft 1.21.1 client with NeoForge 21.1.268, Create 6.0.10 and the demo mods loaded the Sky Island preset in survival. A local test harness put brick witness blocks immediately below and behind the mining face, then equipped a Mining level 20 Omni-Tool with Efficiency VIII to force instant breaks. The client reported 1.2408333 destroy progress per tick.

For 256 consecutive client ticks the harness picked along the view ray and called the normal client continue-mining method with the hit position and direction. It checked the predicted block immediately after each attempt. Every ray hit the forge, every predicted state was still the forge, and the server recorded 256 Forging points, 256 Honing points and 256 Mining marks. Both brick witnesses survived. Reopening that save restored all three counts at 256. Empty-hand inspection showed level 3 for Forging and Honing and level 0 for Screening and Flywheel. The held tool went from 99,000 to 99,314 Mining XP including normal player-rank scaling and Honing.

The integrated server reported a rolling mean of 2.64 ms per tick shortly after mining. This measures the whole local server in one run. It cannot isolate the block’s cost or predict multiplayer load.

The [GameTests](../../../demo/src/testmod/java/dev/mycraft/copperline/CobbleforgeGameTests.java) exercise the server break path, level rewards, pickup, persistence, crafting and drill collection. The [homestead guide](../../world-starts.md#leveling-a-cobbleforge) lists the progression.

## First night in the Wilds

![The open wheat field, new fort and Cobbleforge in the Wilds](wilds.png)

[The approach from the path](fort.png) and [the interior at dusk](interior.png) show the door, bed and workshop. These are Minecraft client captures.

A disposable Normal-difficulty save used seed 672941 and the [previously checked clearing](../nearby-villages/README.md) at 8725, 70, 281 in the Wilds. The harness checked the site and called the same home builder used after village selection. It used a spectator camera outside, then switched to Survival inside, advanced the clock to night and interacted with the bed through the client.

The first run exposed two issues that a flat test room missed. Newly cleared hillside cells still had underground light when neighboring crops checked whether they could survive. And the Wilds reads the Overworld clock, so the usual dimension-local time write woke the player while it was still night. Sowing now avoids intermediate shape updates, and the Wilds forwards the completed sleep event’s time to the shared clock after Minecraft checks the sleep threshold and daylight rule.

In the repeat run the client counted all 24 wheat plants. At tick 13,696 the player was sleeping and the respawn point was the bed head at 8722, 70, 289 in the Wilds. At tick 24,027 the player was awake at 8723.5, 70, 289.5 with clear collision space. This was a one-player check. The automated tests separately verify door access, an enclosed room, wake-up clearance, the starter tree and the four open fields.

## Shared dawn regression

A second disposable client test used a Survival player in the Wilds fort and a server player with a mock network connection at a Sky Island bed in the Overworld. The harness started each case at 13,600 and recorded the actual sleep events and shared clock. The second player was a test fixture. This check did not measure network performance.

When both dimensions finished sleep on the same tick, the Overworld requested 24,000 and the Wilds then requested 48,000. Starting in the Wilds one tick earlier reversed the order and still lost a day. The first dimension to finish now wakes the other group and refreshes its sleeping count before that group can process another dawn.

| Sleep order | Clock before fix | Clock after fix |
| --- | ---: | ---: |
| Same tick | 48,004 | 24,005 |
| Wilds one tick earlier | 48,016 | 24,016 |
| Overworld one tick earlier | 24,017 | 24,017 |
| Wilds alone | 24,022 | 24,022 |

Each pair of samples uses the same observation tick shortly after waking. With daylight progression disabled the clock stayed at 13,600. With the sleeping percentage set to 101 for an unreachable threshold, the player remained asleep and the clock advanced normally by 165 ticks.

## Texture

The [64 × 64 block texture](../../../demo/src/main/resources/assets/mycraft/textures/block/cobbleforge.png) was sampled on a square pixel grid from an original built-in ImageGen generation. The prompt was

> A single seamless square opaque block face diffuse texture, full bleed, for an original voxel crafting game. Strict chunky 32 by 32 logical pixel art with a restrained 16-color palette, nearest-neighbor large square pixels, perfectly flat orthographic straight-on image. No perspective, cube render, border, frame, bevel around the image, margins, background, characters, text or labels. Fill the entire image edge to edge with a masonry field of roughly twelve interlocking, irregular chunky cobblestones, cool medium-gray and light warm-gray with charcoal crevices, hand-clustered chiseled pixel highlights and dark shadows. Through the cracks between rocks flows a thin branching molten amber-orange seam coming in from the RIGHT and a cool turquoise-blue mineral seam coming in from the LEFT. They meet at a small bright copper diamond-shaped rivet with a dark square center, centered precisely at the middle (only 20 percent of the image width). Four subtle hammered copper staples hold the masonry together near the four corners. Mostly readable gray cobble, tiny bold highlights of copper, water and volcanic heat. Retro industrial alchemy. Crisply grid aligned, low resolution, legible as a tiny thumbnail, no noise, no smooth gradients, no shine, no glow effects. The output is the texture tile itself.
