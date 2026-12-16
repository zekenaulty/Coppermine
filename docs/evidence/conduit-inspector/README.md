# Conduit port map

[Player guide](../../conduits.md) · [Wide screen](wide.png) · [Compact map](compact.png) · [Compact inventory](samples.png)

![Selecting the furnace and hopper and enabling insertion into each](ports.gif)

Recorded from Minecraft 1.21.1 with NeoForge 21.1.268 in the integrated client. The temporary test world placed a hopper above the conduit, furnace below, barrel west, second conduit east, crafting table south and air north.

To repeat the check, enable extraction on the barrel side, then click the furnace and turn on **To block**. Repeat for the hopper. Watch the arms appear, then click the barrel again. Its **From block** setting should still be on.

At 320 × 240 GUI units, select each of the six positions, including air. Click **Samples**, click the diamond, and return to **Map**. The first filter slot should show one diamond, the inventory stack should still contain seven and the cursor should stay empty.

## Extraction cog

![A barrel empties, the cog stops, and extraction resumes after a refill](cog.gif)

The integrated client recorded a west-facing item extractor with copper casing. Emptying the barrel left extraction enabled. The cog finished its batch and held the same angle until the barrel was refilled.
