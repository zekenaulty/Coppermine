# Compound gearboxes and omni frame verification

Verified December 14, 2026, in a native Minecraft **1.21.1 / NeoForge 21.1.268** integrated client using the disposable **Omni Tool Review** world. Native GameTests used the `-Pdemo -PcopperTests` profile and supplied test fixtures.

## Native results

| Run | Result | Evidence |
| --- | --- | --- |
| Initial focused suite | 14 of 14 passed | [Native receipt](native-tests.json), [test selection](test-selection.json) |
| After integrating main `537ea0a8f1966b46170afa76ee2599351b5b8799` | 4 of 4 selected repeats passed | [Integration receipt](integrated-main-native-tests.json), [repeat selection](integrated-main-test-selection.json) |

These are **18 passing executions of 14 distinct tests**. Each receipt includes the actual native command, elapsed time, and the corresponding completion log excerpt.

The six compound gearbox tests cover all six stages and all six orientations; positive and negative rotation; reverse reduction; source removal; actual small and large water wheels reaching 256 RPM with unchanged capacity; overload and recovery; configured overspeed failure with both connected and unconnected HIGH ports; native wrench flips and axis rotation; paid recipes, placement, and tier-preserving drops. The unloaded-port case also checks that failure returns one gearbox and that a safe replacement works at the speed boundary.

The two hydraulic integration tests start with **three real water-driven wheels**. A 256 RPM gauge reading from that bank cannot unlock either drawing. Adding the fourth wheel preserves the actual source census and capacity, then normal inspection opens the existing Compact Water Mill plan for ordinary wheels and both plans for large wheels. The gearbox contributes no generator to the census.

The six existing shift/omni tests retain coverage of all valid source faces and planes, actual Create reference assemblies, redstone edges, recipes, vertical placement/drop behavior, and wrench use. After integrating main, the real-wheel overload/recovery case, paid recipes/drops, and both hydraulic drawing cases were repeated.

## Model verification

[The model check](model-check.txt) found **96 same-facing coplanar face overlaps** in the original omni frame at baseline `b7513f6c4851ab5bbed56a773dbcb54d81f4a973`. The revised shared frame has none in any of its four states. All six compound block and item models also have no detected overlaps of that type; their six facing variants, model parents, and texture aliases resolve.

This checks the geometry responsible for the reported flicker. It does not establish appearance on every graphics driver or resource pack.

The final renderer and assets were also inspected in the native client. The [gallery](gallery.png) shows all six horizontal tiers, two vertical placements, and both omni variants. The [compound close-up](compound-closeup.png) shows the visible gear stages and cyan HIGH bearing; the [omni close-up](omni-closeup.png) shows the repaired corner joints and the powered gearshift appearance. These are unedited Minecraft screenshots from the disposable review world, with creative motors supplying the visual fixture. They record appearance at the shown angles; the native tests above establish behavior.

## Ordinary release build

`./gradlew --offline -Pdemo -PcopperRelease build` completed successfully after integrating main. [The release receipt](release.json) records the production source hashes, confirms **42 required feature entries** in the archive, and reports **no test-source classes** in the release.

- Artifact: `mycraft-copperline-0.40.0.jar`
- Size: 4,066,388 bytes
- SHA-256: `9d33e0c7e276da5c0335905c5af55460f64a42117dcc193ec7df6eb6c251f2b0`

The test client and ordinary release use separate profiles. This evidence records a local build and native verification; it does not record installation into the player's Minecraft instance.

## Pinned runtime dependencies

The runtime uses Java **21**. All 17 provisioned mod jars matched the SHA-256 values in [the dependency lock](../../../demo/mods.lock.json); the [base lock](../../../pack.lock.json) pins Minecraft and NeoForge.

| Mod ID | Version |
| --- | --- |
| `create` | `6.0.10` |
| `jade` | `15.10.6+neoforge` |
| `ftbultimine` | `2101.1.15` |
| `ftbquests` | `2101.1.39` |
| `ftblibrary` | `2101.1.40` |
| `ftbteams` | `2101.1.12` |
| `ftbchunks` | `2101.1.24` |
| `architectury` | `13.0.12` |
| `jei` | `19.76.1.484` |
| `mezz_config` | `0.7.1` |
| `invtweaks` | `1.21.1-1.4.0` |
| `curios` | `9.6.1+1.21.1` |
| `controlling` | `19.0.7` |
| `searchables` | `1.0.2` |
| `defaultoptions` | `21.1.8` |
| `balm` | `21.0.68` |
| `lootr` | `1.21.1-1.11.38.127` |

