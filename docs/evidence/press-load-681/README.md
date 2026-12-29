# Four ingots, one free space

[Stationary press under load · #681](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8168938974) · [Server readings](measurements.txt) · [Two GameTests](fixture/PressLoad.java)

**A sheet arrived at zero RPM.** The press had stamped it at tick 58, then held it on the Depot until the collector had space. Opening the hopper released that sheet at tick 131. The next ingot waited for heat. Counting deliveries alone would have credited the stopped press with a new stroke.

## Same four ingots, same blocked collector

Each line ran a four-tank Kindled boiler, one engine and a Mechanical Press at 64 RPM with 512 of 16,384 SU in use. A hopper fed the Depot. The hopper below had 63 copper sheets and four full stacks of stone. Only one more sheet fit. Both lines started with four copper ingots at tick zero. Each finished with four new sheets, empty input and Depot, and one spent shell.

| Measured from loading | Steady heat | Heat off after tick 80, enabled after 180 |
| --- | ---: | ---: |
| Four stamp ticks | 25, 58, 156, 189 | 25, 58, 200, 233 |
| Four delivery ticks | 25, 131, 156, 189 | 25, 131, 200, 233 |
| Through fourth delivery | 1,890 mB · 85,500 J | 2,330 mB · 58,500 J |
| Through tick 320 including idle | 3,200 mB · 144,000 J | 3,200 mB · 99,000 J |
| Credit left at tick 320 | 11,847,000 J | 11,892,000 J |

The heat cut saved **27,000 J through delivery** at a cost of 44 more ticks and 440 mB. Over equal 320-tick windows the difference was **45,000 J**, exactly ten missed heat payments. Leaving the steady line hot after delivery costs fuel. These figures apply to this order and switch timing.

- **Full.** The first sheet filled the collector at tick 25. From tick 58 through 130 both lines had one delivered sheet, one finished sheet on the Depot and two ingots queued. The interrupted shaft stopped at tick 85.
- **Open.** After the tick 130 reading the fixture removed three sheets from each hopper and kept them in the count. At tick 132 each Depot had an ingot with another queued. The steady line stamped at 156. The stopped line still held those two ingots at 180. In the 100 ticks with heat disabled it took 1,000 mB and held 11,955,000 J.
- **Restart.** The next 4,500 J debit and 64 RPM returned at tick 185. The first fresh sheet followed at 200. Neither line received more ingots or a second cartridge. Both stayed under observation through tick 320 with the collector full again.

## Read the meters

The [native rig](../../../coppermine/src/testmod/java/dev/zythis/coppermine/NativeBoilerGameTests.java) supplies a real Compact Reactor, receiver, boiler, shaft and Stressometer. Start each rig with one 12,000,000 J cartridge and an 8,000 mB test tank. Warm-up used 9,000 J and 150 mB here. The order begins between thermal steps with 11,991,000 J and 7,850 mB remaining. Compare balances from each line's own tick zero.

Every live tick the fixture withdraws 10 mB and checks acceptance at the top boiler port against the source loss. It compares actual reactor credit against one 4,500 J charge per enabled ten-tick step at 9 kW. It checks all Depot slots, the two hoppers, removed sheets and nearby loose items. Each new stamp requires a preceding ingot, paid heat since enabling and a working shaft under load.

- Delivered = collector sheets (`bin`) + withdrawn sheets (`out`) − 63.
- Made = delivered + sheets still on the Depot (`held`).
- Queued ingots + Depot ingots (`raw`) + made = 4 on every tick.

[Single strokes and independent supply cuts](../native-boiler-681/README.md), [the conduit sequence in #766](../../steam-audit.md#run-a-copper-press), [the three-coal quarry](../burner-quarry-681/README.md) and [unloaded reactor reads in #732](https://github.com/zekenaulty/Coppermine/pull/732) cover different conditions. Here both plots stay loaded. Water enters directly at a steady rate. Restart means re-enabling the reactor while the server runs. The trial covers a finished sheet trapped at discharge. It leaves mid-stroke power loss and world reload untested.

## Repeat in isolation

Measured on `925ce05f` plus this fixture with Normal, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10 and Java 21. Follow the [verification prerequisites and local test policy](../../../.agents/skills/copperline-verify/SKILL.md). Use a fresh disposable checkout with the locked dependencies cached and no prior GameTest world. The [init script](measure.gradle) adds this pair only for the selected test profile. The shared suite and shipping game omit it.

```sh
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests -PgameTests=press_load \
  -I docs/evidence/press-load-681/measure.gradle \
  compileJava runGameTestServer --console=plain
```

Require `press_load:0` with two tests and `All 2 required tests passed`. The [excerpt](measurements.txt) retains the batch, every `PRESS_LOAD` row and the result without logger prefixes. Read by line name and elapsed tick. Rows appear every ten ticks and on changes in speed, feed queue, production or delivery. A second fresh world matched all 42 steady and 43 restart readings. Compare inventory and payments again after a dependency change. Event timing can change.
