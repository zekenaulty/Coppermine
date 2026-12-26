# #389: all four modes on a dedicated server, in JEI and at the crafting grid

McBotty ran one client against a disposable, loopback, dedicated server with a 2G heap, both built from main at `b50563fc`, in a cloud container with software rendering. This adds Easy and Extreme to [the first run](../server-profile-jei-389/README.md). The scenario is `tools/mcbotty/scenarios/server_profile_jei.py`.

The phases ran in this order, with the same client process throughout: Normal, Easy, Expert, Extreme, back to Normal. Between phases the client left, the console queued the next mode and the server restarted.

In each phase the player tried **every** mode's inputs for three products. The server fills the result slot, so an empty slot means the server refused the recipe.

| Active mode | Mill Gear Stage | Mechanical Pump | Solar Heat Receiver |
| --- | --- | --- | --- |
| Normal | Only Normal's inputs craft | Only Normal's, which Easy shares | Only Normal's |
| Easy | Only Easy's | Only Easy's, which Normal shares | Only Easy's |
| Expert | Only Expert's | Only Expert's | Only Expert's |
| Extreme | Only Extreme's | Only Extreme's | Only Extreme's |
| Normal again | Same as the first Normal phase | Same | Same |

- [`crafting.webp`](crafting.webp): rows are phases. Columns are each product with each mode's inputs.
- [`jei.webp`](jei.webp): rows are phases, columns are the key presses. R over each product shows one recipe, the active mode's. U over the Mill Bushing opens JEI only on Expert and Extreme, and U over the Frame Bank only on Extreme. Those are the only modes whose recipes use them, and their tooltips say so.
- [`report.json`](report.json) has every reading.

No server log has an `OutOfMemoryError` or a "Can't keep up" warning.

**Not covered:** a server built from an exported pack, and a fresh client login on Easy or Extreme. The first run covered a fresh login on Expert.
