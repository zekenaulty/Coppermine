# #389: every industrial mode on a server built from the exported pack

`scripts/guidance.py build` made `create-coppermine-0.41.0.zip` from main at `c22734fe`. `scripts/check_demo_export.py` unpacked it, started a server from it on the plain MDK, loaded 15 chapters and 286 quests, and stopped it cleanly. The mod jar in the ZIP is byte for byte the one the client ran (`7fe8cf8f…`).

The same unpacked files, with a fresh flat world and a QA server's loopback settings, then went through every mode with one McBotty client. Each mode was queued from the console and the server restarted. The scenario is `tools/mcbotty/scenarios/exported_pack_modes.py`.

| Phase | Crafts right, of 12 | Mill Gear Stage | Mechanical Pump | Solar Heat Receiver |
| --- | --- | --- | --- | --- |
| Normal | 12 | Normal's inputs only | Normal's (Easy's are the same) | Normal's only |
| Expert | 12 | Expert's only | Expert's only | Expert's only |
| Easy | 12 | Easy's only | Easy's (Normal's are the same) | Easy's only |
| Extreme | 12 | Extreme's only | Extreme's only | Extreme's only |
| Back to Normal | 12 | Normal's only | Normal's (Easy's are the same) | Normal's only |

In each phase the player tried all four modes' inputs for the three products. [crafting.webp](crafting.webp) shows the grids and [jei.webp](jei.webp) what JEI showed: only the active mode's recipes, with nothing left over after switching back. Where a part has no use in the active mode, JEI stays closed.

The five server logs have no `OutOfMemoryError`, `Can't keep up` or parse failure. [report.json](report.json) has every reading.

The client was the dev client with the packed jar, not a launcher import of the ZIP.
