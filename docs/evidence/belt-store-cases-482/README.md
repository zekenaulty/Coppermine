# The store gestures on a worn belt, with a renamed stack, next to a vanilla chest (#482)

This is `tools/mcbotty/scenarios/belt_store_cases.py` on `70bf6c5c`, which has #508 and #514. It runs in a Superflat world with seed 482, as a survival player, with the storage key on its default, Ctrl. The belt is fitted as in [belt-store-482](../belt-store-482/README.md). It is then worn in the Curios belt slot, replacing the starter belt, by copying its components into Curios' `replace` command. The player also gets a renamed stack of 4 oak logs, "Keepsake".

[frames.webp](frames.webp). The top row is the worn belt and the bottom row is the vanilla chest.

| Step | Result |
| --- | --- |
| Press E with the fitted belt worn | The belt's workbench opens, as when the belt is held and used |
| Ctrl+Shift+double-click a plain oak log stack | All 26 plain oak logs are stored; the Keepsake stack stays |
| Ctrl+Shift+double-click the Keepsake stack | Only it is stored, in its own supplies slot beside the 26 plain logs |
| Vanilla chest, nothing carried: Shift+double-click a plain oak log stack | Vanilla moves only the clicked stack (10). The 3 and 7 stay, and so does the renamed stack |
| Vanilla chest, stone carried: Shift+double-click a birch log stack | Vanilla moves both birch stacks (5 and 9). The stone stays on the cursor |
| Still carrying the stone: Shift+double-click a plain oak log stack | Vanilla moves the 3 and 7 plain stacks and leaves the renamed stack in the chest. The stone returns to the inventory on close |

So vanilla's Shift+double-click sweep only runs with a stack on the cursor, which is the gesture #482 describes. The belt's Ctrl+Shift+double-click sweeps with or without one. Neither sweep takes the renamed stack.

[report.json](report.json) holds the player's and chest's totals after each step. The bridge reports no item names, so the renamed stack is tracked by the slot it starts in. The hover frames show its name.
