# Storing every matching stack from the belt's workbench (#482)

`tools/mcbotty/scenarios/belt_store_all.py`, run on `f4f990ac`, #508's head after merging main. Superflat world, seed 482, survival. A Work Belt fitted with a Project Table and a Barrel Drawer was swapped to the main hand and used, which opens the belt's workbench. That's the same menu E opens when the belt is worn.

[frames.webp](frames.webp), in order:

| Step | Player inventory before → after |
| --- | --- |
| Ctrl+Shift-click one oak log stack | oak log 26 → 16: just that stack, into Supplies |
| Ctrl+Shift+double-click another oak log stack | oak log 16 → 0; 16 birch and 20 stone untouched |
| Pick up the 20 stone, then Ctrl+Shift+double-click a birch log stack | birch log 16 → 0; the stone stays on the cursor |
| Close the screen | 20 stone back in the inventory |

Supplies end with 26 oak logs and 16 birch logs. [report.json](report.json) holds the player's slots after each step.

Not covered here:
- a vanilla chest side by side;
- a same-item variant with different components;
- the worn (E) path itself;

Rebinding the storage key is in [belt-store-binding-482](../belt-store-binding-482/README.md).
