# The Ceramic Seal's loading hint in every mode (#399, #414)

`tools/mcbotty/scenarios/seal_hint.py`, run on main at `c39ec252` in a Superflat world (seed 399). The world started on Normal. For each of Easy, Expert and Extreme, the scenario ran `/coppermine difficulty set MODE`, then Save and Quit and rejoin, and read `/coppermine difficulty` back ([report.json](report.json)). In each mode it hovered a Ceramic Seal in the creative hotbar, then pressed R over it for JEI.

**Tooltip** ([tooltip.webp](tooltip.webp)): in all four modes, the hint is the last line: "Load 2 quartz chips per clay dust before cranking. Filter for Ceramic Seals when quantities are uneven or feeding a running press." It is the third line after the name. The creative inventory also adds the item's tab, "Ingredients", under the name.
- The mode line above it names the active mode.
- On Easy and Normal it is gray: "Not required by machines; craftable into regulators and frame banks".
- On Expert and Extreme it is aqua and lists what the seal is used in.
- Every tooltip fits on a 1280×720 screen at GUI scale 2.

**JEI** ([jei.webp](jei.webp)): every mode has two categories. Compacting shows 2 quartz chips + 1 clay dust for one seal and 4 + 2 for two, with no heating needed. Information shows the same loading advice as the tooltip.

This covers #414's "Seal hint" line. The basin results it should be compared with are in [basin-seals-399](../basin-seals-399/README.md).
