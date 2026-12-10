# What the wheels actually drive

Five dedicated GameTests measured working Create 6.0.10 machines on Minecraft 1.21.1 with the pack's default stress and speed settings. The reference rigs drew all their power from flowing vanilla water. The outputs below were read from real Stressometers after the shafts had settled.

| Rig | Shaft speed | Available capacity |
|---|---:|---:|
| Four standard Water Wheels, each at 8 RPM, through five large-to-small cogwheel stages | 256 RPM | 1,024 SU |
| Four Large Water Wheels, each at 4 RPM, through six large-to-small cogwheel stages | 256 RPM in the opposite direction | 2,048 SU |
| One Compact Water Mill and one Heavy Water Mill on the same shaft | 256 RPM | 3,072 SU |

Holding copper and inspecting the spinning wheel and the output gauge earned the standard plan on the standard rig. The large rig earned both tiers. Extra cog stages raised shaft speed while leaving the capacity supplied by those four wheels intact.

**Flat wheels can work.** We placed both sizes of native Create wheel flat, with the axle pointing up. A straight stream directly beneath each hub gave zero RPM. A narrow water channel at the wheel's own height blowing tangentially past its rim started the standard wheel at 8 RPM and the large wheel at 4 RPM. The compact mills use a different intake, with their axle horizontal and flowing water immediately below.

On the mixed compact shaft, one native Mechanical Press at 256 RPM used 2,048 SU and ran. Adding a second press stalled the network. Removing the loads restored 256 RPM. Cutting off the water reduced both generation and capacity to zero. Refilling the channel restored 3,072 SU without replacing either machine.

A standard compact mill ignored both a perpendicular current and a still source immediately below it. Reversing the water to run west produced −256 RPM with 1,024 SU. When dry, that same mill transmitted an external 32 RPM drive through its shaft while contributing zero generation of its own.

Two Heavy Water Mills on separate lines drove a real pair of opposing Crushing Wheels at 256 RPM. Each gauge showed 2,048 SU in use out of 2,048 available. One cobbled deepslate went through the pair and yielded one grit and one gravel. Repeating with a custom 100 RPM cap and lower native wheel capacity gave 64 RPM, 512 SU in use and 1,536 SU available on each line. The drops were the same. A diagonal stream and a source feeding a channel each supplied zero rotation. [Flume and crusher GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/HydraulicFlumeGameTests.java).

The Project Table retained all parts on an unearned plan, closed the heavy plan to a standard-only millwright and consumed the full bill on successful fabrication. A millstone powered by the compact drive recorded real cobblestone-to-sand production even when the sand was extracted before inspection. A motor-powered batch and manually planted output each failed to sign. The gauge can still read a bank with unloaded passive shafts. It refuses to certify a network with unloaded generating capacity. [Commissioning and workshop GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/HydraulicQuestGameTests.java).

[Physical GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/HydraulicRigGameTests.java) · [Dedicated gauge readings](hydraulic-gauge-readings.txt)

## Inspecting the drive in survival

A separate commands-off survival world ran the packaged Copperline 0.16.0 JAR, SHA-256 `fc2de7679dc98f533db3b4c77ea9c539053524f15480b1e86724d1f62b55f5f7`. The fixture supplied a working native four-large-wheel drive and six gearing stages, a flume, gauges, one copper ingot and both compact mill items. The player started without any hydraulic inspection credit. The approved hydraulic chapter and its English text were staged and verified by SHA-256 before this final run.

Crouch-using copper on the live wheel earned [Chalk on the rim](hydraulic-gauges.png). Claiming the two FTB reward buttons gave one Speedometer and one Stressometer. Inspecting the actual high-speed gauge awarded both plans at −256 RPM and 2,048 SU. The player then placed both supplied compact mill items end to end over the stream. Both items left the player's inventory. The Stressometer at the end of the compact pair read 256 RPM and 3,072 SU.

The [unmodified in-game view](hydraulic-waterworks.png) shows the teal compact mill and copper-trimmed heavy mill in the foreground, with the Stressometer to their right and the native wheel bank behind. [Client observations](hydraulics-client-receipt.txt).
