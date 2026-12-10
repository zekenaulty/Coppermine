# Commissioning the compact quarry, 0.20.0

## From cobble to a receiving barrel

A dedicated NeoForge 21.1.268 server ran the [quarry integration tests](../../demo/src/testmod/java/dev/mycraft/copperline/QuarryWorksGameTests.java) with Create 6.0.10. Two standard compact water mills sat over flowing flumes and drove separate networks through shafts, meshed cogs and encased chain drives. Both mills were set to 64 RPM. The column drew 768 SU and the rolls together drew 1,024 SU. Two empty-hand shifts set the new column to two passes. Four cobble fed through an ordinary hopper reached a second hopper as gravel. After crushing, a hopper beneath the other head delivered four each of iron fines, copper fines, zinc fines and Clay Dust to a barrel.

In a separate run, an existing native Millstone turned sand into gravel and native Crushing Wheels processed that same gravel. Paper read the marks after collection. The player took both finished machines from a Project Table and claimed two chutes and one gearbox from FTB Quests. Paper on the unused machines earned neither drawing.

## Native timing comparison

The [column tests](../../demo/src/testmod/java/dev/mycraft/copperline/MillingColumnGameTests.java) compared a three-pass order against three native Millstones. The [roll tests](../../demo/src/testmod/java/dev/mycraft/copperline/RollCrusherGameTests.java) compared a cobbled-deepslate batch against ordinary Crushing Wheels. Durations below are game ticks. Each compact result matched its native counterpart.

| Drive | First three-pass cobble | 64 three-pass cobble | 1 cobbled deepslate | 64 cobbled deepslate |
| --- | --- | --- | --- | --- |
| 32 RPM | 378 | 8,316 | 13 | 541 |
| 64 RPM | 192 | 4,224 | 13 | 271 |
| 128 RPM | 99 | 2,178 | 13 | 136 |

The full column batch returned 64 iron fines and 64 flint, with independent chance rolls for Coal Dust. The full crusher batch returned 64 gravel and 64 Redstone Grit. A shared standard water mill overloaded at 128 RPM on the rolls, kept its feed, and finished once after shifting back to 64. Other cases checked missing, reversed and unequal drives, loaded and unloaded chunk borders, and moving machines with unpaid work and already-rolled byproducts.

## First lava

The [crucible tests](../../demo/src/testmod/java/dev/mycraft/copperline/StoneCrucibleGameTests.java) exercised the two-stick crafting recipe, rejected an incomplete charge, recovered unlit materials, fired the full batch, and relocated the still-firing pot by mining it empty-handed and placing its single packed drop. The collector drew one vanilla lava bucket and earned the personal advancement. There was no prior lava source or Create power in that process.

## Release checks

The fresh dedicated world passed 140 required GameTests. Seventeen quest-authoring tests passed. The export booted a separate world with seven chapters and 55 quests, saved and shut down cleanly. Compared with 0.19.0, all 50 prior FTB quest records, all 160 existing Copperline recipe and advancement files, and all eleven external mod pins remained unchanged. The final mining tests also recovered a loaded column and a firing pot when broken empty-handed. A creative-mode sneak-wrench left stock in place and normal creative mining recovered the packed column once. [Private survival client screenshots](compact-quarry-client.md) show the new machines and a player drawing the lava bucket. These checks used disposable worlds, separate from the player's save.
