# Build a waterwheel doubling train

This drive folds back and forth across **two rows**. It takes five pairs of cogwheels to reach 256 RPM from four ordinary Water Wheels, or six pairs from four Large Water Wheels. You can use this layout as drawn or rotate the gear train to suit a flat wheel or an existing workshop.

![The first three gear layers, viewed looking east. Each large cog drives a small cog one block higher and diagonally across. The large cog in the next layer sits directly east of that small cog, on its axle.](diagrams/waterwheel-gears.svg)

1. **Start at the wheel hubs.** The tested build lines up four upright wheels on an east–west axle. Water flows south underneath all four rims, one block below ordinary hubs or two below large hubs. Put the first **large cog** directly east of the last hub, on the same axle.
2. **Place the first small cog.** From the large cog, count **one block up and one south**, staying at the same east–west position. Place the **small cog** there with its shaft pointing east–west. The two gear faces share a plane, and their teeth mesh diagonally. The small cog should already be spinning twice as fast.
3. **Carry that speed into the next pair.** Attach the next **large cog directly to the east face of the spinning small cog**, like adding a shaft. Those two share an axle and turn at the same speed. From the new large cog, go **one up and one north** for the next small cog. Repeat, changing south to north and back each layer. All axles stay parallel.
4. **Finish on the small cog.** After the fifth pair for ordinary wheels, or the sixth for large wheels, put your Speedometer or Stressometer directly east of the last small cog with its axle aligned. Crouch-use copper on the turning gauge.

| Where to check | Wheel axle | Pair 1 | Pair 2 | Pair 3 | Pair 4 | Pair 5 | Pair 6 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Four ordinary wheels, RPM | 8 | 16 | 32 | 64 | 128 | **256** | — |
| Four large wheels, RPM | 4 | 8 | 16 | 32 | 64 | 128 | **256** |

**If it stalls**, disconnect the work machines and check the first wheel. If it turns, follow the small cogs until one is still. Check its diagonal position and axle direction. A spinning cog at half the expected speed usually means a doubling was missed. If the whole train stops only when you reconnect a machine, check the Stressometer and slow that machine’s branch or supply more wheel capacity.

**If you want the parts back**, take your copper reading before dismantling. The Project Table plan uses four wheels of its tier. Each Mill Gear Stage takes one large cog, one small cog and one shaft, so the pairs from this demonstration can go straight into the compact build. You can also keep the original bank running and use a second set.

**Choose the same steps inside a compact mill.** Right-click its case with an empty hand while standing upright. The RPM buttons follow the table above. The first setting is direct wheel drive and each later column adds one doubling. A new mill, or one from before gear selection, begins in top gear. The chosen gear survives a world reload and ordinary mining and replacement.

If the shaft is shared, set each mill separately and align the direction of rotation. Check actual RPM after changing gears. A faster connected drive may keep the shaft above your selection. Once the shaft slows, its machines draw less stress while the water-driven mills keep their four-wheel capacity. A standard mill can run a Mechanical Press at 128 RPM.

The [server readings](evidence/hydraulics.md) include this [reference rig](../demo/src/testmod/java/dev/mycraft/copperline/HydraulicRigGameTests.java) and a separate flat-wheel test. A flat wheel needs a current passing along its rim. Water straight underneath its hub did not turn it.
