# Looking at blocks with Jade

## Survival client check

A fresh 1440 × 900 Minecraft 1.21.1 client ran on a private Windows desktop. Its disposable survival world contained an ordinary furnace, a Copperline Project Table and a Create Mechanical Press. The fixture placed the blocks and moved the camera. Minecraft performed each crosshair ray trace and drew the HUD. No Jade configuration, player profile or key binding was copied into that client.

The client loaded NeoForge 21.1.268 and verified these release files before launch.

| Release | SHA-256 |
|---|---|
| Copperline 0.9.2 | `00c62f89a7246b0bdecb8dd0a91eebe2c95c721b5e0e33e6e3fa017b595758b4` |
| Jade 15.10.6 for NeoForge | `276f1f65a20d04f536989c4f311949d770b52c440c23c2b904a08860f3c93810` |

The tooltip appeared as soon as the crosshair settled on each block, with no key press, crouching or inventory screen. Jade's target matched Minecraft's ray trace in every frame. The following names and mod labels were read directly from the screenshots.

| Block name as displayed | Mod as displayed | In-game frame |
|---|---|---|
| Furnace | Minecraft | [Vanilla furnace](tooltip-furnace.png) |
| Project Table | The Copperline | [Copperline workbench](tooltip-project-table.png) |
| Mechanical Press | Create | [Create press](tooltip-press.png) |

Holding the default Ultimine key over the Project Table left all three displays readable. Ultimine occupied the upper left, Jade remained in the top center and the FTB Chunks minimap remained in the upper right. This check used GUI scale 3. Other window sizes, scales and custom overlay positions were outside the test.

![The Project Table identified at top center, with Ultimine on the left and the FTB minimap on the right](tooltip-and-ultimine.png)

[Read the runtime record of Jade visibility, target positions and bounds](block-tooltips-receipt.txt).
