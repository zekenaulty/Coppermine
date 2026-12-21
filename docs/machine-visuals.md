# Machine visual refresh · 0.35.0

Precision Funnels now use Create's thin horizontal funnel geometry. Precision Chutes use the native Smart Chute body. A small cyan index tab distinguishes our configurable fittings. The six chute display orientations follow their existing ports. Their extraction policy, menus, collision shapes and inventories are unchanged.

![Precision fittings alongside their Create counterparts](evidence/precision-fittings-035.png)

## Mechanical details

| Machine family | Added detail |
| --- | --- |
| Milling Column | Two rotating inspection gears, bearing bridges and backing plate |
| Quarry Refinery | Mill and roll transmission gears, backplates and fasteners |
| Integrated and legacy Roll Crushers | Counterrotating front inspection gears and a braced cover |
| Hydraulic Washing Chamber | Four rotating fans inside the rear service guard |
| Thermal Exchanger | Rear circulation fan and small drive gear |
| Cobble Crucible | Top gantry gears, water sight tube and gantry fasteners |
| Compact and Heavy Water Mills | Side inspection gears with copper trim, retaining the original shaft rendering |
| Gearshift family | Small inspection gears on the closed cover, including upright gearbox orientations |
| Project Table | Small corner vise and drawing clip, leaving the central workpiece area clear |
| Integrated Kiln | Door hinge, latch, flue collar and intake louvers |
| Stone Crucible | Reinforcing hoop, pouring lip and carry handle across fill states |
| Freight Station | Manifest clip, relay hinge and dispatch latch |
| Solar Panel, Heat Receiver and Thermal Cell | Absorber clamps, heat fins and gauge guards |
| Coppermine Conduit | Junction seam on the core |
| Assembly Golem | Pedestal maker plate and fasteners, preserving its articulated craftsman |

The decorative moving parts read the machine's actual shaft speed. They reverse with the drive and stop at zero RPM. Shaft motion does not necessarily mean material is currently being processed. Active casing textures continue to show that distinction. Unpowered equipment receives static fittings rather than an imaginary motor.

These renderers reuse cached Create partial models. They add no server ticks, inventory operations, stress, generation or transmission behavior. Generic machine-detail rendering is limited to 32 blocks. The water mill retains its Flywheel shaft visual and draws the new details separately. Existing shaft connections, input/output faces, block bounds and machine settings are unchanged.

![Crusher inspection gears](evidence/crusher-gears-035.png)

![Four-fan washing chamber](evidence/washer-fans-035.png)

## Kiln fan-heat correction

An enclosed kiln now accepts ordinary furnace and blasting recipes under fan heat, including kelp, food and Coppermine carbon pellets. The old eligibility helper excluded smoking-compatible foods and pack items outside a narrow assay list. That was why kelp and carbon pellets stalled despite having furnace recipes.

The correction keeps the existing fan interval, drive requirements, fuel fallback and fan-work XP rules. Filled or packed containers, specialized cooking serializers, nonrecipes and invalid output quantities remain excluded. An exposed Create lava fan retains Create's own processing rules.

## Verification

- All **215 required GameTests passed**, including fan-driven kelp and carbon pellets, drive-loss pause/resume, blocked outputs, and retained fuel and lava. Log: `.local/visuals-035/tests-final.log`.
- All **17 Python authoring tests passed**. Quest validation reports seven chapters and 47 journal entries.
- The exported ZIP passed resource-byte checks and a clean dedicated-server boot with seven chapters and 66 quests in `runs/export-j1iyx21w`. No test classes are included in the shipped JAR.
- A separate native Minecraft client loaded the shipped JAR in a disposable copy of the Sky Island template. Parts and creative motors were supplied for inspection, not earned through survival progression. No player save was edited.
- Native kiln output was **1 dried kelp + 1 fired carbon pellet**, with the backup **1 coal** unchanged. The live client recorded decorative motion at **64 RPM** with changing angles, followed by **0 RPM** and a fixed angle when the drive was removed. See the [client receipt](evidence/machine-visuals-035-client.txt).
- Native screenshots inspected fitting profiles against Create counterparts, the crusher and refinery gears, the four washer fans, the thermal retrofit, the workbench/golem, solar fittings and gearbox cover. The original water-mill shaft remained visible with Flywheel enabled. See [workbench](evidence/workbench-details-035.png), [refinery](evidence/refinery-details-035.png), [thermal retrofit](evidence/kiln-exchanger-035.png), [solar fittings](evidence/solar-details-035.png) and [gearbox](evidence/transmission-gears-035.png).
- A [409-file hash comparison](evidence/machine-visuals-035-behavior.json) covers existing common Java, recipes, tags, quests and overrides. Only `KilnFanHeat.java` changed among those files. The visual work is confined to client rendering and assets. Runtime version metadata is now 0.35.0.

This check used `dist/mycraft-demo-0.35.0.zip`, SHA-256 `d6337cbde01fa0f7a0f4cdd89a391d5ca2fc2f803c5e03263585ec5c51c53a6d`. The visual change preserved existing machines within that release. For 0.41.0, [start a fresh world](coppermine-migration.md).

## Notes for later visual work

Create's fan partial has a one-sided blade face. A rear-mounted fan must face outward, and its spindle needs enough depth clearance to avoid the casting. Inspect both active and idle casings, as several older models duplicate geometry instead of inheriting it. Keep validation builds sequential when they share a Gradle output directory. Starting a release cleanup while GameTests are running can remove classes still needed by that JVM.
