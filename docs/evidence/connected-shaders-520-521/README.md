# Connected textures and shaders: first cloud check (#520, #521)

The first run was a compatibility check. The second ran the integrated pack.

# First run: compatibility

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
- **Shadows:** Complementary seemed to cast none here. That was the overhead noon sun; the second run shows them at a lower sun (`complementary-low-sun`).

# Second run: the integrated pack

The client was prepared fresh, so the mods, shader ZIPs, keys and glass pack all came from the lock and overrides. Only McBotty's bridge was added by hand. Colorwheel 1.3.3 joined the set.

- **Complementary with Colorwheel keeps Flywheel running.** The fallback to `flywheel:off` is gone, and machines cast shadows (`colorwheel-machines`). With shaders off, `colorwheel:indirect` hands over to `flywheel:indirect`, as intended.
- **MakeUp with Colorwheel** also keeps Flywheel running and the cogs turning (`makeup-colorwheel`). That client was started with MakeUp already selected, and loaded it.
- **Connected-Glass** joins a 3 x 3 of plain glass into one pane, frames a missing block, and does the same under Complementary (`connected-glass`, `connected-glass-gap`, `connected-glass-complementary`).
- **Keys:** K opens the skill trees (`skills-key`), F8 toggles shaders, O opens the shader menu. Iris's own defaults put the toggle on K and reload on R, the golem link's key.
- **The export archive** passes `check_demo_export.py`'s staging checks. Its server boot was not run: this container has no accepted EULA file.

# Not shown

- Frame rates and memory: a software renderer says nothing about a player's graphics card.
- An import by the CurseForge app itself, which decides where the shader ZIPs land.
- The #504 workshop and 64x artwork under shaders.
