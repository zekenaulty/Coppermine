# The Diamond output-filter hint (#399)

`tools/mcbotty/scenarios/diamond_filter_hint.py`, run on `02ea78fc`, #510's head after merging main. Superflat world, seed 399, creative, Normal mode. The owner's decision kept Create's compaction and asked for this hint.

[frames.webp](frames.webp):
- **Tooltip.** The Fired Carbon Pellet's last line reads "Set the basin's output filter to Diamond. Otherwise, a running press can compact nine diamonds into a Diamond Block."
- **JEI.** The pellet has three categories: Smelting, Bulk Blasting, and Information. Information gives the pressing line and then the same hint.
- **Quest card.** On "A stone the quarry never found", opened with its prerequisite complete, the hint is the last paragraph.

The regression checks are GameTests in `IndustrialRecipeGameTests`:
- `withoutAFilterNineDiamondsCompactIntoABlock`;
- `aDiamondFilterKeepsNineDiamondsLoose`.
