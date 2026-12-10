# Workshop controls

## Connected test conditions

The 0.9.0 survival client opened a copy of the prior drawer-upgrade test world. Its Project Table already had nine pages of real storage. The fixture placed identically named iron nuggets on pages two and nine, and the nine ingredients for an Integrated Kiln on pages seven and nine. It provided seven charcoal in the backpack and staged the existing witnessed-kiln advancement. The original save and the owner's game window were untouched.

The driver used Minecraft's mouse-movement, scroll, click, keyboard and character handlers on a private desktop. The scroll checks went through the input pipeline while the actual container and JEI screens were visible. Screenshots are unmodified captures from the render target.

| Tested build | Version |
|---|---|
| Minecraft / NeoForge | 1.21.1 / 21.1.268 |
| Copperline release JAR | 0.9.0, SHA-256 `7F942D41216EFFCAEEE9123B051C1AD879CA343906A1A889760E3471EA44BBD1` |

## Project Table

- Scrolling down over the drawer moved from page one to page two. Scrolling up over the drawer header returned to page one. The wheel over the backpack did not page the drawer. With a stack on the cursor, scrolling left the drawer and the held stack alone.
- With the pointer over an actual JEI ingredient, the same wheel gesture advanced JEI's own page and left the drawer unchanged. Ctrl+F outside the drawer did not open drawer Find.
- Ctrl+F over the drawer opened Find. Typing `bearing` entered every letter, including the inventory and sorting keys. The two named physical stacks were found on pages two and nine. Enter moved to the [highlighted second match](project-drawer-search.png) and Shift+Enter returned to the first. Clicking the matched slot moved its two named nuggets into the backpack. The five nuggets in the other stack remained in their original cell.
- Escape dismissed Find and kept the Project Table open. The Find button also worked. Both `minecraft:iron_ingot` and `@minecraft #c:ingots iron` found the lone ingot in the last drawer cell.
- After closing Find and returning to page one, JEI's Machine Integration category transferred three chests, three hoppers, a furnace and two copper from the two hidden pages. Taking the result produced one Integrated Kiln. The server confirmed the real ingredients had left their original storage cells.

## Integrated Kiln

The player placed that crafted kiln with its front facing south, stocked it with seven charcoal, and changed reserve pages in both directions with the wheel. On the reusable Sides panel, ordinary mouse clicks configured [front/south as Output](integrated-kiln-front-port.png) and [right/west as Off](integrated-kiln-sides.png). The other faces kept their defaults. Closing the menu and reopening the same kiln preserved those two choices. Reset restored the original ports.

Each settings check compared every physical kiln stack and its components against the preconfiguration snapshot. All seven charcoal remained in place. At 1440 × 900 and GUI scale three, the search outlines, match counter, page indicator, face buttons, compass directions, selected role and inventory labels were readable without overlapping. The private game saved and exited normally.

[Connected-client receipt](workshop-controls-receipt.txt). This test covers player input and persisted menu settings. Transport behavior with actual hoppers and Create funnels is checked separately.
