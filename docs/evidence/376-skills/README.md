# Skill menu play check

Two native NeoForge client launches used a disposable copy of the seeded Station Inventory Review world. The first exercised purchases, server menu synchronization and toggles. Reopening showed High Step, Gather and Familiar still enabled. The second pass used the integrated build at `0046804c`, with a fixture wallet and fresh ranks for the captures. Client clicks used the actual menu, including its network packets. The test world and capture driver are excluded from the release.

| Action | Observed result |
| --- | --- |
| Navigate with arrows at 1440×900, GUI scale 2 | All five branches opened. [Endurance](endurance.png) and [Awareness](awareness.png) use the same navigation. |
| Buy [High Step](step.png) for 1,024 XP | Wallet changed from 11,248 to 10,224. [Disable](step-disabled.png) kept the rank and XP. Re-enabling was free. |
| Learn Gather I and [Familiar](familiar.png) | Cost 192 + 384. The wallet reached 9,648. |
| Resize the window to 640×480 at scale 2 and press Page Down | Awareness wrapped to [Aquatics](small-water.png). The [field controls](small-field.png) retained ranks and balance. [Harvesting](small-harvest.png) showed both options and the discovery levels. |

Try **K → General** in Survival. Walk against a full block with High Step, then crouch. Try Gather on your own recent drops with the belt magnet off. Check the [price model](../../skill-economy.md) against your actual play. Try Cartridge Care with a physical round and then a solar charge. The [skill guide](../../skill-trees.md) lists prerequisites.

These checks cover the interface and persistence. The activity rates are projections. They do not measure a full campaign, controller hardware, remote multiplayer latency or every mod's pickup behavior.
