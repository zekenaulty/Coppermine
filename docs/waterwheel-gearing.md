# Build a waterwheel doubling train

This drive folds back and forth across **two rows**. It takes five pairs of cogwheels to reach 256 RPM from four ordinary Water Wheels, or six pairs from four Large Water Wheels. You can use this layout as drawn or rotate the gear train to suit a flat wheel or an existing workshop.

![The first three gear layers, viewed looking east. Each large cog drives a small cog one block higher and diagonally across. The large cog in the next layer sits directly east of that small cog, on its axle.](diagrams/waterwheel-gears.svg)

1. **Start at the wheel hubs.** The tested build lines up four upright wheels on an east–west Shaft. Water flows south underneath all four rims, one block below ordinary hubs or two below large hubs. Put the first **large cog** directly east of the last hub, on the same axle.
2. **Place the first small cog.** From the large cog, count **one block up and one south**, staying at the same east–west position. Place the **small cog** there with its shaft pointing east–west. The two gear faces share a plane, and their teeth mesh diagonally. The small cog should already be spinning twice as fast.
3. **Carry that speed into the next pair.** Attach the next **large cog directly to the east face of the spinning small cog**, like adding a shaft. Those two share a Shaft and turn at the same speed. From the new large cog, go **one up and one north** for the next small cog. Repeat, changing south to north and back each layer. All axles stay parallel.
4. **Finish on the small cog.** After the fifth pair for ordinary wheels, or the sixth for large wheels, put your Speedometer or Stressometer directly east of the last small cog with its axle aligned. Crouch-use copper on the turning gauge.

| Where to check | Wheel Shaft | Pair 1 | Pair 2 | Pair 3 | Pair 4 | Pair 5 | Pair 6 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Four ordinary wheels, RPM | 8 | 16 | 32 | 64 | 128 | **256** | — |
| Four large wheels, RPM | 4 | 8 | 16 | 32 | 64 | 128 | **256** |

**If it stalls**, disconnect the work machines and check the first wheel. If it turns, follow the small cogs until one is still. Check its diagonal position and Shaft direction. A spinning cog at half the expected speed usually means a doubling was missed. If the whole train stops only when you reconnect a machine, check the Stressometer and slow that machine’s branch or supply more wheel capacity.

**If you want the parts back**, take your copper reading before dismantling. The Project Table plan uses four wheels of its tier. Each Mill Gear Stage takes one large cog, one small cog and one shaft, so the pairs from this demonstration can go straight into the compact build. You can also keep the original bank running and use a second set.

**Choose the same steps inside a compact mill.** Right-click its case with an empty hand while standing upright. The RPM buttons follow the table above. The first setting is direct wheel drive and each later column adds one doubling. A new mill, or one from before gear selection, begins in top gear. The chosen gear survives a world reload and ordinary mining and replacement.

If the shaft is shared, set each mill separately and align the direction of rotation. Check actual RPM after changing gears. A faster connected drive may keep the shaft above your selection. Once the shaft slows, its machines draw less stress while the water-driven mills keep their four-wheel capacity. A standard mill can run a Mechanical Press at 128 RPM.

The [server readings](evidence/hydraulics.md) include this [reference rig](../coppermine/src/testmod/java/dev/zythis/coppermine/HydraulicRigGameTests.java) and a separate flat-wheel test. A flat wheel needs a current passing along its rim. Water straight underneath its hub did not turn it.

## Seal the water in: Advanced and Industrial mills

Once you can build both compact mills, you can pack them further. Each compressed mill holds **four mills of the tier below** and a sealed reservoir. It needs no flume and no pump. Place it anywhere, including in the air, and it turns.

| Mill | Project Table plan | Rated SU | Water |
| --- | --- | ---: | --- |
| Compact Water Mill | 4 water wheels, Five-Stage Gear Train | 1,024 | Current underneath |
| Heavy Water Mill | 4 large water wheels, Six-Stage Gear Train | 2,048 | Current underneath |
| Advanced Compact Water Mill | 4 Compact Mills, 4 Gearboxes, 1 Water Bucket | 4,096 | Sealed |
| Advanced Heavy Water Mill | 4 Heavy Mills, 2 Gearboxes, 3 Water Buckets | 8,192 | Sealed |
| Industrial Compact Water Mill | 4 Advanced Compact Mills, 4 Gearboxes, 1 Water Bucket | 16,384 | Sealed |
| Industrial Heavy Water Mill | 4 Advanced Heavy Mills, 2 Gearboxes, 3 Water Buckets | 32,768 | Sealed |

The table returns your empty buckets. The compact line needs the Compact Water Mill drawing. The heavy line needs the Heavy Water Mill drawing.

A stronger mill counts as the mill it replaces. Fabricating a Heavy Water Mill also records a Compact Water Mill, so its quest and shop offer open. Each sealed tier also records the tier it packs, down the same line. The heavy line never records the sealed compact mills. Saves that skipped a tier catch up the next time the player logs in.

Sealed mills use the same gear screen. They keep their full capacity in every gear, just like the originals. Because there is no current to set the direction, use the **Reverse** button in the screen's title bar. The direction is kept when you mine and replace the mill. Sealed and water-driven mills link on one shaft like any two compact mills, so make sure they all turn the same way.

**Sizing a works.** Multiply a machine's stress per RPM by the shaft speed. An Advanced Refinery uses 58 SU per RPM, or 14,848 SU at 256 RPM. One Advanced Heavy Mill stalls it at that speed, while two carry it. Golems use 4 (mixer), 8 (press) or 12 (assembly) SU per RPM. A refinery with four Assembly Golems at 256 RPM needs 27,136 SU, which one Industrial Heavy Mill covers.
