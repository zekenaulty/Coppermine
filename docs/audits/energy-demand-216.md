# Where does the power go?

Discovery for [#216](https://github.com/zekenaulty/Coppermine/issues/216). Baseline [77588aa](https://github.com/zekenaulty/Coppermine/tree/77588aa4de83a607f0c9b416a8b8cec015a6dd25). Numbers below use 20 game ticks/s. Candidate values are for review. No recipe or balance changes ship with this audit.

## Finding

A first 60 FE/t glowstone generator can keep seven big lamps and one lantern on indefinitely. Even the cheapest water dynamo covers four big lamps while also powering machinery. There is little reason to pay for larger batteries until we add sustained optional loads. **Build the demand first.** A controllable under-kiln heater is the best fit because it reuses the existing bulk pipeline. A coal generator would be a dispatchable bridge during outages. Neither should replace mechanical production.

## Measured definitions in the source

| Source | FE/t or capacity | Limits and competing value |
| --- | --- | --- |
| [PV and glowstone](../../demo/src/main/java/dev/mycraft/copperline/PowerContent.java#L35) | Sky 20 / 80 / 320 / 1,280. Sealed 60 / 240 / 960 / 3,840 | Each step packs four. [Placed generation](../../demo/src/main/java/dev/mycraft/copperline/PowerGeneratorEntity.java#L22) adds a 32 RPM shaft with 32 SU per nominal FE/t, solar rounded to eighths for rotation. FE and SU are simultaneous products. Generator buffers hold max(1,000, rated FE/t × 20). |
| [Water dynamos](../../demo/src/main/java/dev/mycraft/copperline/CompactWaterMillEntity.java#L26) | 32 / 64 / 128 / 256 / 512 / 1,024 | Rated SU divided by 32 while generating. A [mill, electron tube and two wires](../../demo/src/main/resources/data/mycraft/recipe/compact_water_dynamo.json) retain a mechanical route. Refinery [engine racks](../../demo/src/main/java/dev/mycraft/copperline/RefineryEngines.java#L31) reject dynamos. |
| [Battery](../../demo/src/main/java/dev/mycraft/copperline/PowerBatteryBlock.java) and [port](../../demo/src/main/java/dev/mycraft/copperline/PowerBatteryEntity.java#L40) | 200,000 / 1M / 5M / 25M FE. 400 / 2,000 / 10,000 / 50,000 FE/t | Fivefold tiers. Charge persists on mining. Redstone prevents discharge. The step cap applies per call, so multiple external callers must not be assumed to share a tick budget. |
| [Refinery generators](../../demo/src/main/java/dev/mycraft/copperline/RefineryGenerator.java#L44) and [batteries](../../demo/src/main/java/dev/mycraft/copperline/RefineryBatteries.java#L45) | 16 generators and 16 batteries. Maximum 61,440 FE/t sealed generation and 400M FE storage | Placed host, LIFO removable components, no rack shaft. Local batteries get residual FE. Generator rack currently trims surplus on removal. Paid fuel needs per-item accounting. |
| [Electric lights](../../demo/src/main/java/dev/mycraft/copperline/ElectricLightBlock.java#L35) | Lamp 8, lantern 4, simple lamp 2, torch 1 FE/t | [Actual deduction](../../demo/src/main/java/dev/mycraft/copperline/ElectricLightEntity.java#L83) while switched on. Full first battery runs 8 lamps for 3,125 ticks or 156 s. |
| [Transport](../../demo/src/main/java/dev/mycraft/copperline/FeNetwork.java#L21) | Five-tick push interval. [Pull settings](../../demo/src/main/java/dev/mycraft/copperline/ConduitPort.java#L29) 64 to 65,536 FE/t | 2,048-carrier bound. Wires and conduits, remote peers, loaded chunks, per-face insertion. Consumers first, batteries last. Battery discharge excludes storage. [Red alloy wire](../../demo/src/main/java/dev/mycraft/copperline/RedAlloyWireEntity.java#L69) accepts external FE as pass-through. |
| [Worker springs](../mobile-golem-power.md) | 24k / 96k / 384k drive units | Separate meter. No FE sink at the mobile golem. A charger requires an explicit bounded conversion. |
| [Thermal network](../../demo/src/main/java/dev/mycraft/copperline/SolarThermalNetwork.java#L25) | 3 / 9 / 24 kW emitter thresholds. Panel 1 / 4 / 16 / 64 kW. Sealed hearth 10 / 40 / 160 / 640 kW | One 10-tick step = 0.5 s. Each base cell accepts 24 kW and supplies 12 kW with 1.8 MJ capacity. A steady Master Hearth already supplies 26 Seething loads. No canonical FE/J exchange rate. Keep reactor heat distinct. |

Audit method: traced energy capabilities, producers, storage and consumers through the source above. [Progression recipes and compression materials](../fe-power.md) include the solar-array lesson. Four diamonds and a lapis block sit on the master generator step. Battery compression uses two diamonds and two obsidian at the top. [Thermal progression](../solar-tiers.md) already has a powerful fuel-free night path. One full battery covers a 128 FE/t heater for 78 seconds at continuous peak, compared with a Master battery's 2.71 hours.

## Three distinct bulk paths

1. In pinned [Create 6.0.10](../../demo/mods.lock.json), inspect `com.simibubi.create.content.kinetics.fan.processing.FanProcessing` with javap -c -p against the pinned demo jar. The ItemEntity timer and TransportedItemStack path used by belts/depots both scale their countdown by ceil(stack count / 16). At the local config value of 150, 64 items incur 600 countdown units. Multiple stacks can process in parallel. `AllFanProcessingTypes$BlastingType` resolves block/fluid catalyst tags, smelting, blasting and smoking exceptions, including destructive results. Preserve all open fan setups and catalyst tags, including pack-added magma behavior.
2. The [Integrated Kiln](../../demo/src/main/java/dev/mycraft/copperline/IntegratedKilnEntity.java#L222) snapshots the compatible intake stacks together, including any furnace charge. It rechecks fit before committing outputs, preserving blocked items. [Recipe selection](../../demo/src/main/java/dev/mycraft/copperline/KilnFanHeat.java) checks automation eligibility and vanilla serialisers, prefers smelting and rejects packed storage. A [Thermal Exchanger](../../demo/src/main/java/dev/mycraft/copperline/ThermalExchangeEntity.java) below needs rotational drive and a full [1,000 mB](../../demo/src/main/java/dev/mycraft/copperline/FanModuleEntity.java) lava reservoir. It retains that medium. [Existing recipe](../../demo/src/main/resources/data/mycraft/recipe/integration/thermal_exchanger.json) requires kiln and fan-blast lessons. The furnace lane pauses while batching.
3. The [Advanced Refinery](../../demo/src/main/java/dev/mycraft/copperline/AdvancedRefineryEntity.java) has its own 32-slot bay and heat work scaled by speed. A new heater should target just the standalone kiln first. Feeding generic free heat or a Blaze Burner state to a whole network would bypass the FE debit.

## Proposed follow-up issues for owner review

### A. Electric kiln heater under the Integrated Kiln

Reuse the existing exchanger in a Project Table plan with a battery, two electron tubes, four red alloy wires and a brass casing. Return or preserve charge from the ingredient. Place directly below the kiln with exclusive access to its heat-provider slot. Side/back FE inputs, 16,384 FE buffer, redstone inhibit and comparator fill. Never power a Create basin. Use the existing heat modes. Advance the same batch twice per paid tick, clipped to remaining work. Charge **64 FE per unit of progress** (typically 128 FE/t). Compute a pending one- or two-unit advance, verify output fit, reserve charge locally and debit once on the server before advancing. No charge on inspection, no idle cost. Atomic commit or zero movement. No paid fuel consumption while externally heated. Losing power freezes progress in mechanical-only mode. In Auto, clear external progress only if fuel actually takes over. Keep the existing serialized batch and blocked-output rules. Do not treat the boolean supply probe or repeated render/status reads as transactions.

| One cycle, 150 configured fan ticks + 3 | Fan | Electric | FE/item at 9,792 FE/batch |
| --- | ---: | ---: | ---: |
| 1 item | 153 ticks | 77 ticks | 9,792 |
| 64 items | 8.37 items/s | 16.62 items/s | 153 |
| 256 items | 33.46 items/s | 66.49 items/s | 38.25 |
| 32 full base stacks | 267.71 items/s | 531.95 items/s | 4.78 |
| 59 full lined stacks | 493.59 items/s | 980.78 items/s | 2.59 |

Upper bounds assume simultaneous compatible feeds, 1:1 results, immediate output clearance, no reload and no refill delay. Flat cycle cost rewards batch staging. One Advanced Compact Water Dynamo covers peak. Two base glowstone generators leave an 8 FE/t peak deficit. The original exchanger offers free ongoing operation at its normal speed. Measure 256-item, lined, full-output, reload, extraction-mid-cycle, swapped heater, paired automation and redstone interruption cases against [existing tests](../../demo/src/testmod/java/dev/mycraft/copperline/KilnBatchGameTests.java).

### B. Dispatchable fuel generator after verifying demand

A small furnace + copper coil, electron tube and wire plan, before the permanent sealed line. Allow coal and charcoal for 1,600 ticks and coal blocks for 16,000. One base lane offers 40 FE/t for 64,000 FE per coal or 640,000 per block. Four parallel lanes under successive 4× compression give 40 / 160 / 640 / 2,560 FE/t and 1 / 4 / 16 / 64 coal per 80 seconds at full load. One piece buys six complete reference heater cycles plus 5,248 FE. A first glowstone generator overtakes a first burner indefinitely. Sealed and solar generators retain shaft output. Coal emits FE only. No FE-to-fuel path.

Store remaining entitlement in FE, debit only into finite buffer space, pause on redstone or backpressure. Cap internal buffer at one rated second. A spent unit cannot be recovered as fuel. Insert fuel at top, return unburned stock from bottom, export FE on sides. Keep per-generator fuel, credit, charge and names through break, compression, installation and ejection. Refuse incompatible compaction if components cannot be preserved. Extend placed generator racks with independent records, never a lossy shared trim. Test simulated capabilities, concurrent insert/pull, save/load at partial burn and full buffer, redstone pauses and 16-component racks. Audit automation throughput and reserve behavior before adding custom fuels.

### C. Optional precision and mobility loads

Trial a dock service charger at 32 FE/t for 8 drive units/t, with one-way conversion, no external shaft and a return-trip reserve. An empty small spring takes 150 seconds and 96,000 FE. A second candidate is an optional sorting pulse costing 8 FE per successful stack, with zero idle cost. Keep basic controls free. Coordinate with [#214](https://github.com/zekenaulty/Coppermine/issues/214) before introducing switched loads. Defer broad generation buffs, mirrored electric processing chains and any direct reactor-to-FE rate until telemetry demonstrates demand.
