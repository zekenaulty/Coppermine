# Connected textures and shaders: first cloud check (#520, #521)

A compatibility check, not an integration. No mod, lock or pack file changed.

- **Build:** `6499ccc`, play jar `5882c84a…d5d3b`, NeoForge 21.1.268, Create 6.0.10, Flywheel 1.0.6.
- **Client:** McBotty in a Linux cloud container, on Xvfb with Mesa's software renderer (llvmpipe, OpenGL 4.5), 854x480.
- **Bridge:** MineClient Bridge source `d825eb5`, built with ModDevGradle 2.0.141 against NeoForge 21.1.268, because Maven Central was rate-limiting the cloud address. Its Java source is unchanged.
- **Scenario:** `tools/mcbotty/scenarios/connected_shaders.py`.

## Versions tried together

| File | SHA-256 starts |
| --- | --- |
| `iris-neoforge-1.8.14-beta.1+mc1.21.1.jar` | `60d5f8bf52f2` |
| `sodium-neoforge-0.8.13+mc1.21.1.jar` | `575d187b1532` |
| `fusion-1.3.18.1-neoforge-mc1.21.1.jar` | `1fca5d1fd9c7` |
| `ComplementaryReimagined_r5.10.1.zip` | `f40440916515` |
| `MakeUp-UltraFast-9.6b.zip` | `c5c864c7865e` |

This Iris release names Sodium 0.8.13 as its required version on Modrinth. Newer Sodium (0.8.14, 0.8.15) was not tried.

## Seen

- **Without Fusion, Create already connects** its industrial iron window and its copper, andesite and brass casings. Removing the middle block brings the frame back around the hole (`baseline-gap`). Plain glass does not connect.
- **The combined client launches and joins a world** with the full pack. Windows, casings, glass and cogs draw with shaders off, with Complementary and with MakeUp. The cogs turn in all three.
- **Iris's menu lists both shader packs** (`shader-menu`). Each was chosen there and applied in the running world. K turned shaders off and on.
- **Flywheel turns itself off under either shader pack:** `Flywheel backend fell back from 'flywheel:indirect' to 'flywheel:off'`. Machines still draw, without Flywheel's instancing, so a large factory may run slower. Colorwheel is a candidate fix and was not tried.
- **Complementary showed no cast shadows** here; MakeUp did. The cause was not investigated.

## Not shown

- Frame rates: a software renderer says nothing about a player's graphics card.
- Fusion doing anything: it only loaded. No connected artwork was made for it.
- A clean pack import, a restart with shaders selected, the #504 workshop and 64x artwork, or a dedicated server.
