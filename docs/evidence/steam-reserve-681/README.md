# Can one reserve finish the fifth order?

An uncommissioned Hall on a full drive can run out just before payout. **Leave a refill available or commission first.** This is a test of a possible drive. There is no steam item, fluid, recipe or new machine in a played world.

[Experiment and boundaries](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8113109405) · [Normal Hall](https://github.com/zekenaulty/Coppermine/blob/88bf0925/docs/evidence/refinery-hall-673/README.md) · [Native controls](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8112615208)

## The paid shift

The test mod supplies a fixed 64 RPM Create shaft rated for 16,384 SU. Each live tick with the valve open costs 20 mB, including idle time and stalls. Less than one tick stays in the drive. Each test starts with a bare refinery per Hall and pays for each Normal draw from the drawer. Five bills consume 70 copper sheets, 40 andesite alloy and 20 each of redstone dust, shafts and fluid pipes. The two presses bring measured load to 4,736 SU. A separate 10 kW Solar Hearth capped at Kindled below the controller supplies **process heat**. It does not heat the trial water.

[Server log excerpt](hall-88bf0925.txt) from the isolated [Hall revision](https://github.com/zekenaulty/Coppermine/commit/88bf0925bcb9c0c51f0ff3ac1045338e0c234349) plus the pre-integration fixtures. The integrated comparison also reads the two row totals, held jobs and actual steam debit directly from the machines at the checkpoints below. Java 21, Normal. The logged `cold_ticks` count from arming the drive. The hearth can already be hot. Run the integrated cases in GameTest CI under `steam_reserve:0` and `steam_reserve_hall:0`. See the [verification procedure](../../../.agents/skills/copperline-verify/SKILL.md) for exceptional focused runs.

| Run | Measured result |
| --- | --- |
| Arm for commissioning | The four single-Hall short starts took 19 to 22 ticks, 380 to 440 mB. Heat settlement phase affects the delay. |
| Refill to 8,000 mB after commissioning | Submit Draw, then Repeat. Output reached 32, 64, 96, 128, 160 at ticks 75, 151, 227, 303, 379 from the first paid draw. 7,580 mB spent plus 420 mB of idle rotation through tick 400. |
| 8,000 mB total, warm hearth, no prior turn | 19 ticks commissioning plus 5 ticks of operator delay. At 400 ticks, 128 delivered and the fifth order paid, 4,608 of 4,800 travel. Held 20 ticks. Three paid ticks finished the job. |
| Stop at 19 mB | 32 ticks bought 2,048 travel. After 20 stopped ticks, 841 mB plus the residue paid for the remaining 43. The spare bill survived. |
| Only 31 spaces for 32 | No split. Freeing one space with the power off preserved the lot. First powered retry delivered it once. |
| Fit a Precision Cog Core after 12 ticks | Actual demand 19,584 SU, speed zero. Travel stayed at 768 while the open valve consumed 400 mB over 20 ticks. Removing the same core restored motion. The order took 95 ticks with the stall and left 2,100 of 4,000 mB when disarmed. |

The delayed run buys the initial reserve from 20 batches of 400 mB on an isolated, precharged reinforced cell. The last order needs one more batch. **8,400 mB water in, 8,060 mB spent, 340 mB still banked.** The 300,000 J initial charge covered 252,000 J of conversion and 7,750 J of standby loss, leaving 40,250 J at the refill. For comparison, the separate Kindled service requires 9 kW, or 180,000 J per 400 ticks at continuous delivery. That figure is calculated and excludes warm-up.

## One shaft and three Halls

[Six-station comparison](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8113263650). Two rows in `works_lot`. Each has three horizontal gearboxes, twelve X shafts, three Normal Halls and three separately heated processes. The middle gearbox receives the Z drive. One row uses a sealed Industrial Compact and the other uses the trial drive. Both turn at 64 RPM with 14,208 SU applied against 16,384 available. Commission first, then preload two bills at each end and one in the middle. Start all three draws and repeat at the ends. Leave the center drawer one space short **after** it pays. Count only new deliveries. The 224 conduits left to fill space are excluded.

| Ticks since Draw | Continuously powered mill | Metered drive |
| --- | --- | --- |
| 107 | 64 delivered, center held, both ends at 1,984 travel on order two | Same. The 2,140 mB working balance ran out. |
| 127 | Free the last drawer space on both rows | Still 64 and all three jobs paid. |
| 151 | 160 delivered, all clear | 64 delivered, center still held, both ends still at 1,984. Refill 880 mB. |
| 195 | 160 | 160 and zero steam. |
| 215 | 160 and turning | 160 and stopped. |

The test provided 440 mB of commissioning work in this run and 3,020 mB of working steam, equivalent to 90,600 J in the draw phase. Each open tick costs the same on this meter regardless of load. Three Halls spread the charge across simultaneous jobs but require three sets of equipment and up to 27 kW of separate Kindled service. A sealed mill already handles this load without a refill. No transport, operator time, automated takeoff or upgraded compact production rate is included. This experiment measures the consequences of a 44-tick outage on three paid jobs.

## What the meter proves

The private meter prices each mB at 30 J and one mB plain water. Every ten ticks it can settle one whole batch of 50, 150 or 400 mB at Smouldering, Kindled or Seething. The shaft spends 200 mB in the same interval. On paper a continuous Kindled feed falls short by 50 mB every ten ticks. Charging a full reserve takes at least 20 Seething steps. Only the buyer’s returned receipt is deducted. There is no exhaust recovery or FE payout.

A separate test starts with one real Verdant Cartridge. The first 12,000 J delivery leaves 11,988,000 J in the core. Once disconnected, the ordinary cell can pay a 4,500 J batch. The resulting 150 mB buys seven ticks and holds 10 mB. The other cases exercise a one-unit shortfall, redstone hold, probes, a replaced cell, full outlet, late refusal, partial receipts and reentrancy.

**Do not install this meter on a live network.** One fixture owns one disconnected cell. The trial drive lasts one placement and discards its trial balance on load. It has a single source, with no other generator. Shared solver settlement, back-driving, migration, save and reload, construction, disassembly, claims and fluid transport are outside this proof. A live exchanger needs one allocation by the heat solver, storage that survives recovery and an outlet that can refuse without losing stock.

## Does steam earn the floor space?

Two independent [sets of three plants](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8112615208) ran on a disposable Normal client and server at [03d22901](https://github.com/zekenaulty/Coppermine/commit/03d2290128d5b26d930005f5bfff2ab57a46ff55), JAR SHA-256 `335291dfbcbfc2d77d4890aa0f0060469c780f91027648b4cf8c9615e89cb5d0`. This comparison uses a **native boiler** and two existing mills. All three drive bare Advanced Refineries, a different job from the Hall.

| Evidence | Stopped then running | Boiler / Industrial Compact / Advanced Heavy completed rolls | Boiler heat and feed including startup | After both feeds stop |
| --- | --- | --- | --- | --- |
| [Z 73](refinery-73.json) | 42 then 226 ticks | 9 / 9 / 0 | 121,500 J and 6,625 mB | 65 ticks later 9 / 12 / 0 |
| [Z 89](refinery-89.json) | 41 then 251 ticks | 10 / 10 / 0 | 135,000 J and 7,250 mB | 107 ticks later 10 / 15 / 0 |

To repeat, use the [native boiler layout](https://github.com/zekenaulty/Coppermine/blob/c88d2dd7/tools/mcbotty/scenarios/native_boiler.py) at X = 4 without the press or depot. At X = 13 and 22 substitute the two sealed X-axis mills at 64 RPM in place of the entire boiler and engine. From each source shaft at (X, −58, Z−3), put an X-axis stressometer one east. In order, use large, small, large, small X-axis cogs at relative offsets (2,0,0), (2,1,1), (3,1,1), (3,2,0). Place a north-facing Advanced Refinery at (4,2,0) and a redstone block one farther east. Use gravel crushing, Diamond Mesh and Overflow Stop, 1,000 mB each of water and lava, no deepslate, auto-refining or andesite. Supply Kindled heat and 25 mB/t to the boiler. Start the plants by removing redstone together. Stop both feeds together. Run the clocks live and freeze only for coordinated actions and reads. Editing the connected block data to start the line can detach the refinery from its shaft.

Read completed charges and drawer products together. Each run yielded one each of copper, iron, tin and zinc fines, quartz chips and luminous grit per completed charge. No flecks were observed in these short runs. Stored RPM alone misleads. The 8,192 SU control produced nothing against 14,848 SU of demand even with nominal 256 RPM at the plant. Both 16,384 SU drives kept up. A sealed mill already wins continuous service here. These results do not establish a throughput advantage over an upgraded, automated factory.
