# Glass pane item check for [#520](https://github.com/zekenaulty/Coppermine/issues/520)

With Connected-Glass selected, Fusion reported a missing particle on the original pane item. The candidate points the particle at the same layer the item draws. Removing that one key gives the exact parsed vanilla 1.21.1 item model.

| Check | Original | Patched |
| --- | --- | --- |
| Selected pane, held pane and adjacent glass stack | [Item](original-item.png) | [Item](patched-item.png) |
| 3×3 panes on the left and full glass on the right | [Wall](original-wall.png) | [Wall](patched-wall.png) |
| Center of each removed | [Gap](original-gap.png) | [Gap](patched-gap.png) |
| Both centers replaced | [Restored](original-restored.png) | [Restored](patched-restored.png) |
| Manual resource reload | Startup only in this control | [F3+T in world](patched-reload.png) |

The HUD-free wall, gap and restored PNGs each match their counterpart byte for byte. Both restored images also match the initial wall. The full glass joins across both axes. The pane window has a horizontal line below its upper row in **both** builds. Investigate pane block connections separately before expanding the art.

The held pane and slot retained their silhouettes, borders and highlights. At x=246, y=440 from the upper left, the selected 38×37 pixel area differed by at most 1 per 8-bit RGB channel. The full HUD captures differ, including minimap fill. See [frame hashes, action IDs and game ticks](frames.json).

## Model loading

The original startup logged the following with the optional pack active.

```text
[22:58:56] [Worker-Main-2/WARN] [fusion/]: Warnings for block model 'minecraft:item/glass_pane':
 └-> Could not resolve 'particle' material for model stack ('minecraft:item/glass_pane'@'fusion:cuboid' -> 'minecraft:item/generated'@'fusion:cuboid' -> 'minecraft:builtin/generated'@'fusion:item_model_generator')!
```

The patched client logged zero occurrences of `minecraft:item/glass_pane` across startup and F3+T. Selected log excerpts with the intervening pack list omitted follow.

```text
[23:01:34] Reloading ResourceManager: … file/Connected-Glass
[23:02:41] Loaded 130 shader sources in 36.384 ms
[23:03:23] Reloading ResourceManager: … file/Connected-Glass
[23:04:28] Loaded 130 shader sources in 27.566 ms
```

The first frame request timed out during reload. The subsequent capture shows the game rendered again and the reload confirmation. Both worlds saved and closed. This checks the model warning and visible item, without measuring particles in motion or frame rate.

## Build and replay

Run `python3 scripts/guidance.py build` on each revision. Stage the export with `check_demo_export.stage` and verify all 22 mods and two shader archives against their pinned SHA-256 values. The candidate adds only the Connected-Glass item JSON. All 78 previous ZIP entries have unchanged contents.

| Revision | Export SHA-256 |
| --- | --- |
| `afa2c09d744bc1d80faaef91a55385541c3fcc5f` | `c5a02eb82569dfbb1dd164260533cecc57f52ad525308e79643c2d9822f25be8` |
| `8bd65c2ca995433a78c40e156502c76f6f19dd2b` | `60660094ad9090f5462751d5f85d2f81b181a028f2cb097fd8a774c92ae9cc6a` |

Both use Coppermine 0.41.0 runtime SHA-256 `13f56cb4b615a86ebecdc3bcfd7319765a7baaafd2be6bd55db10ca9f55ea113`. Minecraft 1.21.1, NeoForge 21.1.268, Java 21, Fusion 1.3.18.1, no active Iris shader. Mesa llvmpipe 25.0.7, OpenGL 4.5. 854×480, GUI scale 2, render distance 6. Only the disposable clients included MineClient Bridge 1.1.8+drag1 for McBotty. A port conflict required restarting one QA client on its own loopback port before world creation.

Select the optional pack and create a fresh Creative Superflat world per export with seed 520521. Run these commands in order.

```text
tp @s 0.5 -60 0.5 0 0
gamerule sendCommandFeedback false
gamerule doDaylightCycle false
gamerule doWeatherCycle false
gamerule doMobSpawning false
time set 3500
weather clear
fill -6 -60 2 6 -55 8 air
fill -5 -60 5 5 -56 5 stone_bricks
fill -3 -59 5 -1 -57 5 glass
fill 1 -59 5 3 -57 5 glass_pane
item replace entity @s hotbar.0 with glass_pane 16
item replace entity @s hotbar.1 with glass 16
tp @s 0.5 -60 0.5 0 0
```

Select slot 1, hide the HUD and capture the wall. Use `setblock` to replace the two centers at `-2 -58 5` and `2 -58 5` with air. Capture the gap. Restore glass and glass_pane respectively and capture again. Allow 15 ticks for each wall view. Show the HUD and capture the item after 12 ticks. Reload with F3+T on the candidate.

This manual export import complements the [earlier shader and placement checks](https://github.com/zekenaulty/Coppermine/issues/520#issuecomment-8169742782). The CurseForge application, hardware GPU, new shader comparisons and a 64× brass frame remain outside this check.
