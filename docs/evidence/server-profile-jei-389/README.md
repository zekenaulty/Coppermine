# #389: Expert on a dedicated server, in JEI and at the crafting grid

McBotty ran one client against a disposable, loopback, dedicated QA server, built from main at `a41dec02`. The scenario is `tools/mcbotty/scenarios/server_profile_jei.py`. The whole run was repeated with the server's heap capped at 3G and then at 2G; both passed every check.

| Phase | What happened | Result |
| --- | --- | --- |
| normal | First start on Normal; the client joins | Normal inputs craft, Expert inputs don't; JEI shows Normal recipes |
| expert | The client leaves, the console runs `coppermine difficulty set expert`, the server restarts, and the same client process rejoins | Expert inputs craft, Normal inputs don't; JEI shows only the Expert recipes |
| fresh | The client process restarts and logs in on Expert | Same as expert |
| back | The client leaves, the console queues Normal, the server restarts, the client rejoins | Same as normal; nothing of Expert is left in JEI |

Each phase covered the three controls the issue names: the Mill Gear Stage, Create's Mechanical Pump and the Solar Heat Receiver. For each, the player:
- read `/coppermine difficulty`;
- pressed U over the Expert part (Mill Bushing, Ceramic Seal, Pressure Frame, Thermal Regulator) and R over the product;
- crafted the product with both modes' inputs, in the inventory's 2x2 grid or at a crafting table.

The server fills the result slot, so an empty slot means the server refused the recipe. `report.json` has every reading for both heaps.

- [`crafting.webp`](crafting.webp): rows are phases. Columns are each product with Normal's inputs, then Expert's. The result slot is filled only for the active mode.
- [`jei.webp`](jei.webp): rows are phases, columns are the key presses. On Normal, U over the Mill Bushing leaves the inventory open, because nothing uses it. Its tooltip says so: "Craftable for stock; machine recipes use it on expert and extreme." On Expert, the bushing's page shows the four-part Mill Gear Stage, and each R page shows one recipe, the Expert one.

## What the issue saw

Neither recipes nor sync were at fault. **R over an inventory slot was Coppermine's "Sort hovered" key.** It sorted the inventory and cancelled the key, so JEI's Show Recipe never ran, and nothing appeared ([`r-over-slot-before.webp`](r-over-slot-before.webp), from the first Normal pass). JEI kept R only over its own ingredient list. The runs above unbind that key in the test client (the scenario's `unbind` phase).

At the owner's request, the pack now leaves Sort hovered unbound by default, in the code and in the shipped `config/defaultoptions/keybindings.txt`. R over a slot is JEI's again, and middle-click (Inventory Tweaks' sort key) still sorts every inventory, belt and storage view.

U over an Expert part on Normal shows no uses by design. The part's tooltip names the modes that use it.

## Server memory

Readings came from the running server process: Windows working set, and NeoForge's `neoforge tps`.

| Heap cap | Working set | Peak | TPS |
| --- | --- | --- | --- |
| 3G (after the back phase) | 1.67 GB | 1.69 GB | 20.0 |
| 2G (after the expert phase) | 1.94 GB | 1.97 GB | 20.0 |
| 2G (after the back phase) | 1.59 GB | 1.60 GB | 20.0 |

No server log has an `OutOfMemoryError` or a "Can't keep up" warning. This is one player in a flat world, so it doesn't measure a busy base.
