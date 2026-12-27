# One ingot, two clocks

[Boiler guide and limits](../../steam-audit.md) · [#681](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8111552284) · [Replay](../../../tools/mcbotty/scenarios/native_boiler.py) · [Fluid registry](registry.txt)

![A stamped sheet on the depot, powered shaft, engine, four tanks, receiver, reactor and water feed](kindled-working.png)

The first installation spent 22,500 J while its press stood still. The meter stored 64 RPM. The only change needed to get a sheet was to let the game clock run.

## What was controlled

* [5893985f](https://github.com/zekenaulty/Coppermine/commit/5893985fb1bad7d5b60f5539783f07bb0684bb6e) on both sides, Coppermine QA JAR SHA-256 `ecea2b3c9451faca7ea605a03768866e7e89b607fc2b531f501896149d99a917`. Create 6.0.10, NeoForge 21.1.268, Minecraft 1.21.1. Loopback server, one English survival QA client, Normal industrial profile, Peaceful, clear noon, flat seed 681. GUI scale 2 at 1296 × 960. The photo comes from the repeat with Flywheel instancing. On the software renderer the first run could omit the moving linkage. Use the server to check work.
* The operator supplied machines, one new cartridge and 8,000 mB per rig, one ingot on each depot, the settings, player positions and time controls. No Creative Motor, injected shaft speed, forced boiler output or replenishment. A separate hand placement on a dry depot checked that a player could start the same job. This is a directed test. Travel, part acquisition, unaided discovery and sustained production are outside it.
* Read both sides of each transfer on the server. Compare the source water level with the boiler's supply reading and empty tank, the consumed cartridge with one spent shell and remaining credit, each shaft's meter with the press and its depot. Commands ran alone. Each snapshot starts and ends at the same frozen game time. `start` and `end` in the table files bracket the **running or stepped interval** before that snapshot.

| Server run | Four tanks at Kindled | Four tanks at Seething | Eight tanks, two engines |
| --- | --- | --- | --- |
| Z = 25 | [ledger](kindled.json) | [ledger](seething.json) | [ledger](twin.json) |
| Z = 41 | [repeat](repeat/kindled.json) | [repeat](repeat/seething.json) | [repeat](repeat/twin.json) |

1. Start dry. There is heat but no motion. Start the conduit. With `tick freeze` then `tick step 50`, each feed lost exactly 1,250 mB. Each controller spent 22,500 J at Kindled or 60,000 J at Seething. Every press timer stayed at zero and each depot kept its ingot.
2. Keep those parts and supplies in place. Unfreeze. At Z = 25 the small rigs each ran 70 ticks, drew 1,750 mB and stamped one sheet. Kindled spent 31,500 J and Seething 84,000 J. Each press drew 512 of 16,384 SU at 64 RPM. The twin rig stamped two sheets in the 73-tick window at 48 RPM per side, 384 of 8,192 SU each. Raising the limit brought both to 64 RPM in the subsequent 44-tick window. **No second pair was loaded** there. The hosted two-press test loads fresh ingots at the higher setting.
3. Stop water. After at least 110 ticks, both supply and speed were zero. Fuel was still being spent. Stop heat too. The off interval cost zero. The [hosted tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/NativeBoilerGameTests.java) also interrupt heat while feeding water, hold an ingot across each outage and require a stamped sheet on recovery.

Use absolute RPM for comparisons. The opposite ends of the larger rig turn in opposite directions. The conduit transfers 125 mB every five ticks at this setting. Count multiples of five in `(start + offset, end + offset]` with the pipe's packed position as the offset. Count multiples of ten in `(start, end]` for heat, at 4,500 or 12,000 J per step. An ordinary run may overshoot a timer between two remote commands. Check the ledger against the actual boundaries. A single preloaded ingot measures completed work within a window. Its completion time and continuous items per minute need a separate experiment.

## Why stepping missed the job

Inspect the locked dependency with `javap -p -c -classpath "$CREATE_JAR" com.simibubi.create.content.kinetics.base.KineticBlockEntity`. In `getSpeed()`, a frozen level returns zero even though the recorded shaft speed and network capacity survive. The timer and held item distinguish that case from useful work. Repeat both clocks after changing Create, the loader, the tick manager or the bridge.

## Follow the recipe through a restart

In the Work Belt inventory, each hotbar item opened its crafting grid with **R**. These are directed lookups with supplied items. The three X positions from the repeat (4, 11 and 18) kept their individual credits of 11,878,500 J, 11,676,000 J and 11,736,000 J, a spent shell apiece, no unopened cartridge and the local switch off after each change from Normal to Easy to Expert to Extreme.

| Active profile | Steam Engine, one per craft | Fluid Tank, one per craft |
| --- | --- | --- |
| Normal | [Gold sheet, Andesite Alloy, copper block](normal-jei-steam_engine.png) | [Two copper sheets around a wooden barrel](normal-jei-fluid_tank.png) |
| Easy | [Same vertical column](easy-jei-steam_engine.png) | [Same tank](easy-jei-fluid_tank.png) |
| Expert | [Add Pressure Frame and Ceramic Seal](expert-jei-steam_engine.png) | [Same tank](expert-jei-fluid_tank.png) |
| Extreme | [Add Frame Bank and Thermal Regulator](extreme-jei-steam_engine.png) | [Same tank](extreme-jei-fluid_tank.png) |

The profile changes check displayed recipes and persistence. Actual press work was measured on Normal. The receiver cost comparison in the guide comes from the recipe data. No claim about crafting from raw materials or independent player discovery.
