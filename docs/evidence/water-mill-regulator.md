# Matching the mill to its load

A real Create Mechanical Press, depot and Stressometer were connected to one standard Compact Water Mill. The same vanilla stream drove the mill throughout. Each row below was measured on the connected stress network in a dedicated NeoForge GameTest.

| Selected speed | Press demand | Mill capacity | What happened |
|---|---:|---:|---|
| 256 RPM | 2,048 SU | 1,024 SU | The shaft stopped, and the copper ingot remained on the depot. |
| 128 RPM | 1,024 SU | 1,024 SU | The existing shaft restarted and the press stamped that ingot into one copper sheet. |
| 64 RPM | 512 SU | 1,024 SU | The press stamped a second ingot into a second sheet with 512 SU still free. |

A separate Heavy Water Mill over a westward current kept its rotation direction when changed from −256 to −64 RPM. Its Stressometer read 2,048 SU at both settings. Draining the stream stopped the shaft and removed all capacity. Choosing 32 RPM while it was dry stored the setting. Releasing water restarted the mill at −32 RPM and 2,048 SU.

[Both regulator tests](../../demo/src/testmod/java/dev/mycraft/copperline/HydraulicRegulatorGameTests.java) · [Server observations](water-mill-regulator-server.txt)

## Selecting a gear in survival

A disposable commands-off client ran the final Copperline 0.17.0 JAR, SHA-256 `2eea98c6f712a400b8aa096d80f57c0ffc35f61f6e62d129f35022d6418e7dda`. The fixture supplied one Compact Water Mill item, a water channel, and a connected testing rig with one copper ingot on the depot. The player placed the mill and opened its selector with an ordinary empty-hand right-click.

The [initial panel](water-mill-regulator-stalled.png) showed an aligned current, an overloaded shaft stopped at zero, and 2,048 SU of demand against 1,024 SU of capacity. Clicking [128 RPM](water-mill-regulator-running.png) restarted the press. The on-screen readings agreed with the server's Stressometer, and the depot held one copper sheet. Reopening the panel preserved 128 RPM. Clicking [64 RPM](water-mill-regulator-headroom.png) changed the shaft to 64 RPM and the load bar to half full. The copper sheet remained on the depot. The network status and the complete shared-shaft explanation were visible at all three settings.

The first preliminary client encountered an FTB Library initialization exception before world load. We set NeoForge's loading thread count to one in the private test configuration and ran the final client there. The owner's settings and saves were untouched. [Client readings and interactions](water-mill-regulator-client.txt)
