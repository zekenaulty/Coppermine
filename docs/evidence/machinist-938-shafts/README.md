# Standalone shaft in an active guide · #938

Directed client QA by Machinist. Keep separate from blind play.

## What the gap looks like

The empty slot shows a full-length translucent shaft inside a blue outline. All layers and Layer 2 show one remaining cell. On Layer 3 the opening is still air, but the shaft and outline both vanish and the layer reads zero. Placing a shaft on Layer 2 clears the outline and leaves a solid axle. Removal restores one pending cell and its mesh.

| South-facing Water pressing house | All layers | Layer 2 | Layer 3 control | Placed on 2 | Removed on 2 |
|---|---|---|---|---|---|
| stock | [Empty](stock-x-all.png) | [Empty](stock-x-layer.png) | [Same gap](stock-x-wrong.png) | [Solid](stock-x-placed.png) | [Preview](stock-x-return.png) |
| 16x | [Empty](16x-x-all.png) | [Empty](16x-x-layer.png) | [Same gap](16x-x-wrong.png) | [Solid](16x-x-placed.png) | [Preview](16x-x-return.png) |
| 32x | [Empty](32x-x-all.png) | [Empty](32x-x-layer.png) | [Same gap](32x-x-wrong.png) | [Solid](32x-x-placed.png) | [Preview](32x-x-return.png) |
| 64x | [Empty](64x-x-all.png) | [Empty](64x-x-layer.png) | [Same gap](64x-x-wrong.png) | [Solid](64x-x-placed.png) | [Preview](64x-x-return.png) |

A pixel count isolates the shaft from the border and rotating neighbors. In each 854 × 480 PNG, take the 73 × 20 rectangle starting at (391, 278) from the top left. Compare each pixel with the same pixel on Layer 3 of that pack. On all layers, on Layer 2 and after removal, every one of the 1,460 pixels changed by at least 15 in an 8-bit RGB channel. The equal rectangle at (391, 249), just above the shaft and below the crosshair, stayed identical. This shows a filled mesh even where it blends with the grass.

## Other things that could look like a missing shaft

- **Rotation.** On the east-facing press, the sample turns from X to Z. The [empty cell](stock-z-all.png) and [placed state](stock-z-placed.png) are between the same cog and wheel. Compare [16×](16x-z-layer.png), [32×](32x-z-layer.png) and [64×](64x-z-layer.png).
- **Upright run.** The [Ore dressing works drawing](../../../coppermine/src/main/resources/data/coppermine/copperline/works_dictionary.json#L2062) uses an actual Y shaft at (10, 3, 16) between two cogs. It [shows vertically](stock-y-empty.png), [clears when filled](stock-y-placed.png) and [stays upright after a 90° turn](stock-y-east.png). Compare [16×](16x-y-east.png), [32×](32x-y-east.png) and [64×](64x-y-east.png). The two orientations cover different terrain. Compare remaining counts only within one orientation.
- **Fresh sheets.** [Pressing house](stock-crank.png) starts with the press and a hand crank. It has no separate lower shaft until the upgrade. [Crushing House](stock-fresh.png) has a standalone X shaft between gearboxes at right 2, up 3, forward 3. The water wheel overlaps the preview from the rear. Move closer to see [the full span](stock-close.png) and [the same cell filled](stock-set.png). The fresh plan went 101 → 100 → 101 while the gearbox previews remained. Compare [16×](16x-close.png), [32×](32x-close.png) and [64×](64x-close.png).

## Reproduction

1. In an isolated flat Survival client use the Tier II **Water pressing house**, layout 1, branch `water`. Keep the upper shaft in place. Finish everything except the lower standalone shaft between the small cog and the wheel. The gap is four blocks right, two up and two forward from the ground corner. Leave air there.
2. Stand on the grass facing the gap from the street. Keep the HUD on. Compare **All layers**, **Layer 2** and **Layer 3** without moving. On the south lot the corner is (11, −61, 9) and the shaft is (7, −59, 11). The camera is at (7.16, −58.38, 8.72), yaw −6.973°, pitch −5°. Look just below the crosshair.
3. Return to Layer 2. Place a shaft against the west face of the lower cog at (8, −59, 11). Remove it while guidance is still active. The opaque shaft should replace the preview and the blue outline should disappear. Removal should bring both preview and outline back.
4. Face the lot east to check the rotated Z axle. Its corner is (15, −61, 8). Repeat at (17, −59, 12). Use the fresh plans above for the vertical and gearbox controls.

The [capture list](frames.tsv) records the camera, client tick, actual selected drawing and facing, oriented sample, world state, match result and guide work count per frame. Layer −1 means all. A blank file field records a check without publishing another near-identical or supplementary image. PNGs are unedited game screenshots.

## How this was measured

- Unmodified Coppermine 0.41.0 source at `e2f4dbc2140d820e774193e59746576be65ec273` (#940), Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Flywheel 1.0.6, Java 21.0.13.1, Linux Mesa llvmpipe, no shader pack. 854 × 480, GUI scale 2. The pack rows use one [public 0034 ZIP](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0034) at a time. All three ZIPs passed the release SHA256SUMS. The client reported the selected pack after reload.
- Local offline `-Pcoppermine -PcopperTests compileJava` passed. A private runClient fixture in a separate QA directory created a peaceful flat integrated save with seed 938123 and noon fixed. It staged tickets, blocks, modes and camera. It left the production renderer, packet path, cell rules and drawings intact. No new tickets for chunk loading. This checks rendering after setup. It does not test obtaining the plans, operating the plaque, progression or the player's installed copy.
- The server selected the real 89-cell [press upgrade](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopDrives.java#L31-L40). [Blueprints](../../../coppermine/src/main/java/dev/zythis/coppermine/Blueprints.java#L369-L411) sends the design, orientation and layer. [BlueprintGuide](../../../coppermine/src/main/java/dev/zythis/coppermine/client/BlueprintGuide.java#L79-L116) reconstructs the cells locally. The probe read the received ticket, sample and pending work after rendering settled. A pending shaft had `replace=false`, `blocked=false`, `growing=false`, shape `MODEL` and particle sprite `create:block/axis`. The [mesh](../../../coppermine/src/main/java/dev/zythis/coppermine/client/BlueprintParts.java#L18-L21) and [blue outline](../../../coppermine/src/main/java/dev/zythis/coppermine/client/BlueprintGuide.java#L168-L193) are separate observations.
- For the south-facing press the fixture supplied one Create Shaft and called the server's Survival item-use handler on the adjacent cog. It returned `CONSUME`, left zero in that stack and placed the matching shaft. The other placements and all removals were staged block updates. No claim about manual inputs or drops.

## Limits and next comparison

The first client ran out of Java heap on a 4 GiB pack reload. The matched series uses a fresh save and 9 GiB. In the initial stock pass on software graphics, Flywheel selected `flywheel:indirect`. In the east view, [the ghost still drew](indirect-z-return.png) while [real kinetic parts disappeared or turned black](indirect-z-placed.png), including the placed shaft. This is a separate rendering limitation. After switching the disposable client to `flywheel:instancing`, the wheel, cogs and placed axle were visible again. The comparison series uses that setting for every pack. Stock was checked again after disabling 0034.

The reported missing standalone preview did not reproduce here. [#914](https://github.com/zekenaulty/Coppermine/pull/914) added the standalone rendering branch. The first useful comparison is the installed build SHA or JAR digest. If it includes #914, a single player-view frame with the plan name, layer and empty gap visible would distinguish a missing work outline from a missing mesh. Include the active pack and shader setting if known. No product changes or PR.
