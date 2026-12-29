# Seven workshops on one street

[Field guide and recipes](../../workshop-tiers.md) · [Roadmap](https://github.com/zekenaulty/Coppermine/issues/784) · [PR 800](https://github.com/zekenaulty/Coppermine/pull/800)

![From the smeltery past the wash house toward both mill towers](shops.png)

## What happens when the neighbors are running?

On an outdoor test street I staged all six finished families, with both versions of the mill. Their starting corners are nine blocks apart. These are working machines placed with commands to study the layouts. The separate registered settlement below tests the actual upgrade process. The paving, garden, lamps and trees are scenery.

| West to east | What went into the supply barrel | What arrived at the other end |
| --- | --- | --- |
| Forestry hall | One oak log | One stripped oak log |
| Ore foundry | One wheat | Two flour |
| Clockworks | One copper ingot | One copper sheet |
| Whisk works | One each of sand, gravel and clay ball | Two dirt |
| Roll foundry | One wheat | Two flour |
| Assay works | One iron fines item | Two washed iron grains |
| Smeltery | One sand | One glass |

Both towers also delivered nine iron nuggets each by the first reading. The original flour mills were still working.

![From the saw end at dusk, with the ore mill on the right](dusk.png)

I removed the mixer's drive shaft at (151, 304, 19). Its speed dropped from 32 RPM to zero. All six other machines stayed at 8 RPM in their original directions. I fed the mixer and both immediate neighbors. The press delivered another sheet and the mill another flour. The mixer's barrel stayed at two dirt until I put the same shaft type back. It returned to 32 RPM and delivered two more dirt without touching either neighbor.

![Clockworks, Whisk works and the roll foundry along the test street](alley.png)

## Three mills in one Stone village

The disposable save from the first water mill test had eight registered workshops. Three south-facing mills stood on adjacent nine-block plots. Only the center mill had a water drive. I used an ordinary book in Survival to select the center mill and add automatic flour delivery. Then I took the eastern mill from a hand crank to a roll foundry.

| Building | Before → after | Observed at the second save |
| --- | --- | --- |
| West mill `1418298a` | I → I | Hand crank, 0 RPM, both original flour still in the stone |
| Center mill `a756e3f3` | II → III | 8 RPM and one flour delivered from one wheat |
| East mill `0027a989` | I → V | 8 RPM, one flour delivered, then 32 iron nuggets collected in the foundry |
| Blast house `ea913c51` | I → V | Three glass in the front barrel and three iron nuggets in the rear |

An occupied barrel blocked the east tower access aisle. The book identified its location and disabled the test. I explicitly moved the barrel with its two diamonds and checked the three diamonds in the neighboring barrel. A low stone ceiling also required excavation. The guide broke no blocks.

![The obstruction tooltip identifies the barrel in the service passage](blocked.png)

The crusher produced iron, copper and zinc fines. I added the filtered chute, washer and kiln below the working line and ran a new test. I saved during the trial. A second client build added the canopy supports, recovered the trial and let me run a second full test before finishing.

![The foundry passes the production test after a restart](roll-pass.png)

I compared the two saved commission registries after closing the client. Only Stage and Branch changed on those three selected buildings. The other five records were unchanged. The village retained all six paid plots and 450 XP.

## Sealed blast house

I kept the grate, hood, stone stop and original fan. The first wheel-driven sand batch turned into glass. Two funnels and a filter then delivered glass to the front barrel. A new kiln fired one washed grain at IV. At V I added the washer above it, fed one iron fines item and put two more sand through the original line. Both lines ran. The bottom barrel eventually held all three nuggets.

![Smeltery with fresh production verified](smeltery-proven.png)

With fire spread enabled and random tick speed 3, the existing fire observer advanced from tick 2,940 to 3,721 during the last upgrade. Both fire and lava counters stayed at zero. Its local sampling box covers x 155–163, y 86–92, z −2–6, including the fan and kiln. The GameTests also inspect the full nine-block cube at the higher tiers. Keep the guards in place. A hot fan can still hurt a creature in its path.

## How to read this evidence

This was a disposable McBotty client with Create 6.0.10. Commands staged blocks, inventory, filter settings, terrain and camera positions. The actual book, wheels, production, delivery, upgrade checks and saved records ran in game. No command granted production credit or wrote building progress. These trials do not measure resource gathering time or establish that every build can be placed comfortably by hand.

| Source | Local release JAR SHA-256 | Scope |
| --- | --- | --- |
| `d2f2f4b7` | `3c037d4d596725b17b850a5746b2bea84a007a2c54b18eb18707787a841701bd` | Original mills, fork, obstruction and first foundry trial |
| `261b36fb` | `ebc331e68f14778a900bbc6610641beaf145a07897600dc807b497b84062be07` | Restart, repeat foundry, blast tiers and registry comparison |
| `2e74eabc` | `048ade21d4a401611480aa720684faa17042addc65601fd98065f73ca21a8386` | Roof options and the street study |
