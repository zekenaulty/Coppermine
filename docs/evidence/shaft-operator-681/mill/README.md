# Can the pump's mill do both jobs? · #681

[Question](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8142997499) · [Earlier Survival order](../README.md) · [Server readings and counts](events.json) · [Original frame hashes](frames.csv)

## Staged differences

Use the same pinned mod jar, level preset, Normal industry, Peaceful mobs, fixed daylight, empty outputs and relative coordinates as the earlier order in a new disposable client and server. Omit the burner, steam engine, boiler and all fuel. Use one ordinary Compact Water Mill driven by a real stream. No dynamo. All pump output goes to an ordinary storage tank. Preserve its auxiliary load for the entire comparison, even though the mill itself needs no running feed.

1. Put the mill on X at (−7, 0, 0) and select 32 RPM. Run a walled channel at Y = −1, Z = 0 from a water source at X = −9 flowing east to X = −7. Follow the mill east with an X clutch and X small cog. A lever at (−6, 0, 1) on a solid block starts powered to keep the clutch open.
2. On the adjacent line at Z = −1, place two vertical towers of 27 tanks at X = −7 and −3 from Y = 0. Connect the bases with the east-facing pump at X = −5 between straight pipes. Its cog meshes with the one beside it. Stage exactly 216,000 mB of water in the west tower. Keep the east tower empty.
3. Continue east from the small cog with four shafts into one horizontal gearbox (Y axis) at the old powered shaft origin (8, −57, 7). Put the two fourfold gear cases **both facing north**. North multiplies to 128 RPM, south reduces to 8 RPM. Keep the same gaps, drill, four integrated pairs, chutes, barrels and bench. Use solid aisle stops at (−2, −3, 0) and (−2, −3, 5), omitting glass.
4. Start with a book, wrench and single selector. Place the selector north. Use the lever by hand. For the rest of the order follow the original sequence through three crafted coal, then switch the clutch off. No fuel is needed or fed. Once staged, every inventory change, walk, lever click, shaft move and craft uses client controls. No ticking changes. The server records observations and zero-quantity item counts.

## What to check

At 128 RPM, [3,072 work](../../../../coppermine/src/main/java/dev/zythis/coppermine/CrucibleCore.java) takes 24 ticks per rock. At 8 RPM each [64-piece load](../../../../coppermine/src/main/java/dev/zythis/coppermine/RollCrusherEntity.java) advances by the minimum 0.25 from 250. The strict threshold below 20 is crossed on working tick 921 and products release one tick later. Four parallel full stacks give a calculated minimum of 6,144 + 922 + 922 = 7,988 ticks, before startup, handling and collection. Each branch separately needs 512 SU. The pump takes another 128. Never couple both branches.

Server timestamps mark observations. A start tick in `t0` or `before` bounds a group of reads. Tower readings are sequential, so a running sample may straddle a 16 mB transfer. Compare exact totals at rest. Frame times are client-side. The first barrel need not contain the most dust. Keep every product including odd dust. Stop if the shaft, tower or inventories fail to reconcile.

## Observed with one Survival client

**The same order succeeded using only the pump's mill.** It took between 8,602 and 8,607 ticks from throwing the lever through three coal in inventory, about 430 seconds at 20 TPS. The earlier boiler run took 3,902 ticks from first ignition. Both include operator and recording time. This test replaces the boiler with storage so that the water remains available. It demonstrates carrying a pump throughout the order. It makes no claim that a mill needs that pump.

| Server tick | Observation | Source / receiver in mB |
| ---: | --- | ---: |
| 2,448–2,453 | Engage. Initially 216,000 mB in the west tower, zero in the east. | 216,000 / 0 before start |
| 2,495 | −128 RPM on the drill, −32 RPM at the pump. Total load 640 of 1,024 SU. | 215,680 / 320 |
| 8,595–8,607 | 256 rocks ready. Wrench [recovered the shaft](03-recovered.png) by 8,598. Drill stopped with 128 work. Pump alone drew 128 SU. | 117,888 / 98,112 at pump check |
| 8,646 | [South shaft](04-rolls.png) installed. All four pairs at 8 RPM and total back at 640 SU. | 117,264 / 98,736 |
| 9,726 | [Four stacks](05-four-stacks.png) crushed, 314 grit, 59 bone meal and [256 gravel](06-gravel.png) in barrels. | 99,984 / 116,016 |
| 10,869 | All 256 gravel crushed. 256 each of iron, copper and zinc fines and clay dust, 27 flint, nine clay balls, 189 coal dust. | 81,696 / 134,304 |
| 11,055 | Took [48 dust](07-dust.png) from lane three, spent 24 at the [bench](14-three-recipes.png), [three coal carried](15-bank.png) through shutdown. | 78,720 / 137,280 |
| 11,087 | Clutch off. The water mill still turned. Driven gear, pump, drill and all rollers stopped. | 78,560 / 137,440 |

Through clean stop the pump moved 137,440 mB, equivalent to 8,590 full-flow ticks. Both tanks total 216,000 mB. The five drill samples independently place the work origin at tick 2,451 within the lever interval. This predicts rock 256 at 8,595. The end-to-end comparison uses the observed lever bracket.

Read the unlocked save at tick 11,305. Survival stats confirmed two shaft placements including setup, one wrench use and three coal crafted. North empty, south installed. No rock or gravel left. Drill, rolls and chute buffers empty. Four barrels matched the live counts, including 141 dust. Together with 24 carried and 24 spent this accounts for all 189 dust. No FE credits, fuel input or recovered heat.

The mill gives a slower route with an existing stream. The earlier fire run used a separate mill for its pump and left no stress margin on the main shaft at full crusher speed. These are two instrumented orders with different speeds, starting actions and random draws.
