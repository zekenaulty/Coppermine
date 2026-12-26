# Electric kiln field measurements

The heater pays for speed on a busy line. **Keep the shaft-driven exchanger for low demand or a single 60 FE/t feed.** Its 153-tick cycle beat the single generator and consumed no FE or lava. A dedicated Advanced Compact Water Dynamo kept up with a 77-tick cycle. Adding one large lamp made that line behave much like two 60 FE/t cores.

## Observed in Minecraft

[Candidate e3784607](https://github.com/zekenaulty/Coppermine/commit/e378460790b0f5ebc7200a9ff3eca00b4ee031e5), Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Normal industrial profile. Create's 150-tick fan setting required 153 progress units. No other custom balance settings. Each lane used Mech only and started with no fuel. Results are production ceilings with immediate clearance and a staged refill, except where indicated.

### Disposable dedicated server

A flat McBotty world ran 18 parallel lines. A temporary world function counted actual glass stacks, required the expected count in each occupied output slot and replaced the contents with the next load of sand. It ran before the next block tick. Times below count completed world ticks, with one final read after tick 6,000. The rig itself is outside the mod. The [committed demand suite](../../coppermine/src/testmod/java/dev/zythis/coppermine/ElectricKilnDemandGameTests.java) independently uses the actual top and side handlers instead of commands.

The following run used world ticks 34–6,033 with 20 TPS targeted, in four stepped intervals. The last interval reported 15.8 ms per tick, median 13.7 ms and p95 28.7 ms. All product count checks passed. Each row starts empty unless marked full (16,384 FE). One cycle here means one delivered stack of 64 glass. The last column includes energy already paid toward **unfinished** work.

| Source and route | First / 20th tick | Cycles | Ticks heating | Final FE | Unfinished units | Mean draw FE/t |
|---|---:|---:|---:|---:|---:|---:|
| 60 direct | 166 / 3,266 | 36 | 3,229 | 192 | 114 | 59.97 |
| 60 direct, full | 77 / 2,994 | 38 | 3,341 | 68 | 65 | 62.71 |
| 120 direct | 85 / 1,635 | 73 | 5,997 | 264 | 75 | 119.94 |
| 120 direct, full | 77 / 1,540 | 75 | 6,000 | 24 | 25 | 122.67 |
| 128 direct | 81 / 1,544 | 77 | 5,996 | 5,312 | 134 | 127.09 |
| 128 direct, full | 77 / 1,540 | 77 | 6,000 | 16,256 | 142 | 127.18 |
| 128 via floor wire | 81 / 1,544 | 77 | 5,996 | 5,056 | 134 | 127.09 |
| 128 via conduit | 81 / 1,544 | 77 | 5,996 | 5,440 | 134 | 127.09 |
| 128 via conduit with an 8 FE/t lamp | 88 / 1,639 | 73 | 5,994 | 232 | 69 | 119.87 |
| 128 shared, each of two kilns | 156 / 3,062 | 39 | 3,598 | 192 | 30 | 63.97 |
| 128 with 40 ticks between refills | 81 / 2,304 | 51 | 3,956 | 16,256 | 58 | 83.85 |
| One full base Battery via conduit | 81 / 1,544 | 20 | 1,573 | 0 | 65 | 33.33 |

The 120 FE/t cold line produced 720,000 FE. Its two generators retained 120 and 0, its heater retained 264, and 64 × (73 × 153 + 75) = 719,616 FE went to work. The base Battery ran dry after 20 cycles and another 65 units, accounting for all 200,000 FE. A lit tick may buy only one unit. A 100% duty reading can hide a deficit.

### Repeat at normal game speed

The shaft control was idle under the frozen clock even with a full tank and a recorded shaft speed. Unfreezing resumed work. I repeated all lanes with the clock running normally, starting after world tick 6,155 and counting the first 6,000 production ticks. Every electric lane delivered the same number of complete cycles. The exchanger completed its first stack on tick 153, its twentieth on 3,060 and 39 stacks in all. The heater on the dedicated dynamo delivered 77. This repeat included a client joining and competing CPU load. The server reported 65.9 ms per tick at the end, so per-minute figures below are normalized to 20 TPS.

With a survival client inspecting a separate kiln, a powered strip of Red Alloy Wire held 9,728 FE unchanged while the menu explained the pause. Removing the signal spent exactly that charge and stopped at 152 of 153 units. The menu showed the 76-item batch at 99% with zero FE left. Before work begins the menu now quotes only the cycle price to avoid confusing a zero-size snapshot with the contents of the intake.

### Independent GameTests and controls

[GitHub Actions run 51892776415](https://github.com/zekenaulty/Coppermine/actions/runs/51892776415) passed 1,731 required tests. The test meter checked source output, storage changes and progress every tick. Search the run log for `ELECTRIC_KILN_DEMAND`, `ELECTRIC_KILN_MIXED` and `ELECTRIC_KILN_CONTROL`. Different positions shift five-tick dispatch timing.

- The exchanger finished 21 stacks in 3,213 ticks. A single glowstone core via wire took 3,431 ticks including 1,586 idle ticks.
- Two cores started full at the heater, had 5,104 FE after 20 cycles, first slowed on tick **2,217** and delivered 33 stacks in 2,561 ticks. Starting empty took 2,697 ticks. Both paid 323,136 FE. The cold dynamo and conduit took 2,546 ticks, including five idle ticks. All three hit 128 FE in one tick and 640 over five.
- A mixed batch yielded 192 glass and 64 dried kelp. Ten late cobblestone became stone in the next cycle. Two cycles cost 19,584 FE.
- A charged Battery across a paired route paid exactly 205,632 FE for each 21-cycle trial. Fuel and furnace XP were unchanged. The nearly full output kept 104 sand each time.

| Products per cycle | Delivered in 21 cycles | FE per product | Products/min at 20 TPS including startup |
|---:|---:|---:|---:|
| 1 | 21 | 9,792 | 15.6 |
| 24 | 504 | 408 | 373.1 |
| 64 | 1,344 | 153 | 994.3 |
| 256 | 5,376 | 38.25 | 3,987.1 |
| 2,048 | 43,008 | 4.78 | 31,857.8 |
| 3,776 | 79,296 | 2.59 | 58,665.4 |

The dedicated dynamo also completed 77 cycles each for single-item, four-stack, base and lined loads. They yielded 77, 19,712, 157,696 and 290,752 glass respectively. One item per cycle represents the costliest trickle case. A moving belt can stage several items while the current batch cooks.

## Decisions and projections

**Keep the flat cost and existing redstone hold for now.** Mech only plus a signal lets an operator stage a batch while the heater fills. Clear a side outlet before releasing it. A minimum count would also need a way to flush the last few items, and an input threshold alone cannot guarantee space for their products. The delayed line spent about a third of its time waiting for stock. More generation cannot shorten that delay.

**Price speed separately from fuel savings.** The heater adds a Battery, brass casing, two tubes and half an eight-wire craft to a drained exchanger. The same kiln and fan lessons apply. The exchanger already scales from removing two sheets on Easy through the Normal plan to a regulator substitution on Expert and banks on Extreme. Keep the incremental heater price constant. Only Normal throughput was measured. A dedicated dynamo also costs an Advanced Compact Water Mill, one tube and two wires. A player with an existing powered exchanger saves no fuel by upgrading. The return there is 76 ticks per uninterrupted batch, or 76 seconds over 20 batches at 20 TPS.

**Size #312 for the deficit.** Continuous steady demand was 9,792 / 77 = 127.17 FE/t. Two cores leave 552 FE to replace each cycle. One trial 40 FE/t burner covers the peak gap of 8 with 32 left for an optional charger. Four lanes cover a full kiln plus 32 FE/t with no margin for a large lamp. One 60 FE/t core with a single burner still falls short. Preserve the reason to build the permanent line.

At 64,000 FE per coal, a 1,600-tick outage at the steady rate needs about 203,470 FE before reserves, or four physical coal with unused credit retained. A charged base Battery with no reserve reduces that to one. With both 60 FE/t cores running, the projected difference is about 11,470 FE, below a full heater's stored charge. These are energy budgets. Four 40 FE/t lanes or sufficient stored power must still cover instantaneous draw.

A conventional 200-tick sand smelt yields eight glass per coal. The proposed generator would spend 0.153 coal-equivalents per full cycle, so a single glass costs more than furnace fuel (0.125), while a staged stack saves about 7.85 coal. For a player valuing extra hardware at C coal, break-even against that furnace is C / 7.847 full stacks, excluding the value of time. The [dedicated burner trial](../fuel-generators.md#what-the-trial-measured) later verified the one-coal yield at both batch sizes.
