# The belt workbench's storage key, rebound in Controls (#482)

This checks #514 on `70bf6c5c`, a Superflat world with seed 482 and a survival player. The belt is fitted and its workbench opened as in [belt-store-482](../belt-store-482/README.md). The player's inventory starts with 26 oak logs, 16 birch logs and 20 stone.

Each binding was set in the client's `options.txt` before launch, by `tools/mcbotty/scenarios/belt_store_binding.py bind`. That gives the same result as choosing the key under Controls, Coppermine Equipment, "Belt storage". Removing the line is the same as Reset.

[frames.webp](frames.webp). Top row: the tooltip with Shift held, for each binding. Bottom row: the Left Alt run.

| Binding | Hint | Ctrl+Shift-click | Key+Shift-click | Key+Shift+double-click |
| --- | --- | --- | --- | --- |
| Left Alt | "Alt+Shift-click: store in supplies" | nothing stored (oak 26) | one stack stored (26 → 23) | every oak log stored (23 → 0); birch and stone untouched |
| Left Shift | "Set Belt storage in Controls to a key other than Shift…" | nothing stored | Shift-click moves the stack as usual, nothing stored | nothing stored |
| Reset to default | "Ctrl+Shift-click: store in supplies", as before #514 | [belt_store_all.py](../belt-store-482/README.md) again: one stack (26 → 16) | | a double-click (16 → 0); with stone on the cursor, birch stored and stone back on close |

[report.json](report.json) has the player's totals after each step of each run.

Not shown: the Controls screen marking a conflict when another screen key, such as R for sort, shares the binding. That marking is NeoForge's own.
