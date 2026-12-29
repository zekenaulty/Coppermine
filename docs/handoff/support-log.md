# Copperline support log

Append a dated entry for a change that affects the player or a newly reproduced problem. Leave historical evidence attached to the version that produced it.

## December 10, 2026 · Upright transmission items · 0.34.1

Added `VerticalShiftGearboxItem` for both normal and inverted combined gearboxes. These items place the existing blocks in an upright plane. They align to an unambiguous adjacent horizontal shaft and otherwise follow the player's facing. `registerBlocks` intentionally does nothing, preserving each normal block's `asItem` mapping. Drop and pick behavior follows the actual plane. The one-slot conversions between horizontal and upright items are free. The existing recipes using a Create Vertical Gearbox now return the appropriate upright combined item.

All 214 required native tests passed in `.local/transmission-034/vertical-tests-final.log`. The new test performs actual player item placement in every horizontal facing, checks alignment with a real shaft, preserves normal item registration, verifies upright drops and tests both crafting conversions. The exported 0.34.1 also booted with 66 quests in `.local/transmission-034/vertical-export.log`.

Run Gradle profile builds in sequence. An overlapping packaging build removed classes still needed by the first GameTest server, producing ClassNotFoundException in unrelated menus. Rebuilding and rerunning after packaging finished restored a full pass. Keep the failure log as a build-orchestration diagnostic, not evidence of an upright gearbox defect.

## December 10, 2026 · Direction controls · 0.34.0

The owner wanted an inverted gearshift without a permanent lever, plus normal and inverted gearshift/gearbox combinations. Added `ShiftTransmissionContent`, `ShiftTransmissionBlock`, `ShiftTransmissionEntity` and `client/ShiftTransmissionClient`. The block subclasses Create's GearshiftBlock to keep its placement, redstone detach/reattach and wrench lifecycle. The entity uses Create's public SplitShaftBlockEntity modifier hook. Its gearbox modifier follows the pinned Create 6.0.10 gearbox rule. No kinetic propagation mixin was added.

Both gearbox cases connect four faces in their selected plane. Default inversion is a block type, and POWERED retains its actual redstone meaning. Only outgoing ports receive the reversal. The custom renderer displays each half-shaft with that same per-face modifier, including when Flywheel is enabled. The block models use Create case geometry with cyan marks on the default-inverted versions.

Component recipes accept either Create gearbox item and add one Redstone Torch for the inverted versions. Native tests compare every valid source face and plane against separate real Create components, across both redstone transitions. Wrench rotation, native crafting and vertical drops are covered separately. See [the usage guide](../shift-transmissions.md) and its linked receipt. The current player's save remains separate from the disposable client and test instances.

## December 10, 2026 · Precision extraction · 0.33.0

Resumed from the owner's Gemini handover after 0.32.0. Corrected AssemblyGolemRenderer's extra ModelPart scale. Added Precision Funnel and Chute, `ExtractionPolicy`, `PrecisionMenu`, a guarded JEI ghost payload, and the client ghost handler. The four modes are first match, slot round robin, item round robin and recipe ratio. Whole-batch waiting is the default for recipe mode. A paid buffer, persistent cursors, per-type target caps and four redstone modes cover the output controls.

The same precision inlet can now feed `ConduitDomain.ITEM`. Existing conduit segments support the item domain with every insertion face disabled initially. Crouch-use an empty hand on the destination face to enable it. Routes inspect loaded segments, honour wrench isolation, exclude the source and send complete reserved orders to one receiver before rotating to another. The Route button can release a removed destination. Placement of a packed extractor releases its old world address while keeping paid goods.

Use the [new guide](../precision-extraction.md) for setup and the [acceptance notes](../evidence/precision-extraction.md) for evidence boundaries. The renderer and UI were inspected in a disposable native client. JEI callbacks and screen clicks reached the real server menu and set an 8:1 order. Parts were supplied. Tests also check a real Carbon Pellet press, a real moving belt with its receiving funnel, and the case where capped coal must let the flint in its own batch pass.

Main implementation files begin with `Precision*`, `ExtractionPolicy`, and `ConduitItemRouting`. The original conduit block/entity retain heat support and save their item outlet mask. The previous 0.32.0 source is in `.local/precision-033/before.zip`. No played save was edited. The running player's client needs a relaunch to load the new Java classes.

Future enhancements can use the public policy engine in new golem or conduit extracting endpoints. Per-destination filters, recipe-aware remote arm demand, more hauling golems and a larger routing network remain future work. Avoid promising that an immediate depot cap measures a remote Basin.

## December 7, 2026 · Starting cut · 0.25.0

**Delivered.** Five mining ranks, mineral pockets, an XP shop and a draw-to-unlock Mechanical Drill. The public build includes the hand-sifting offhand placement fix. Stable save names, pack and map hashes, and source recovery are in the [handoff](../../ANTIGRAVITY-HANDOFF.md).

**First open question.** Does a player who has no operator commands discover the first rinse, notice the first pocket, file the gravel drawing, buy or craft a drill, and collect the first automatically mined stack without a coach? Watch what they try at the channel and at the Millstone. Record their first sticking point, elapsed active play time and XP spent. No end-to-end pass on 0.25 establishes this yet.

**Next consequence.** After the player leaves the drill running, can they deliver its production and tell where the shipment went? If they get stuck, check the original freight gate, chunk loading and full inventories before introducing a new routing block.

**Evidence available on this workstation**

| Check | Receipt | Scope |
| --- | --- | --- |
| Native GameTests | `.local/mining-025/tests-final.log` | 182 required tests passed, including a real four-block Ultimine vein, ordinary versus placed ore, the offhand fallback, XP spending after enchanting, and the drill gate. |
| Pack export | `.local/mining-025/export.log` | Exported 0.25.0 booted with the 11 pinned external jars, 7 chapters and 61 quests, then shut down normally. |
| Released map with released pack | `.local/handoff-025/map-rehearsal.log` | During handoff, ran `scripts/skyblock_trial.py test` on the **distributed** island ZIP and exported 0.25.0. Verified starter inventory, native wood and wheat drops, renewing cobble and intact source fluids. A normal Nether fortress was located. All world mutations were in a new disposable instance. |
| Survival and client evidence | [Skyblock run](../skyblock-trial.md), [mesh and outlet measurements](../evidence/refinery-meshes/README.md), [mining balance](../mining.md) | The earlier survival start was scripted in a separate copy. Client output tests used supplied machine parts. Mining payout percentiles are from a simulation. |

Raw logs under `.local` stay on the workstation. A short [verification receipt](verification.txt) is included in the portable source archive. Don’t use older versioned ZIPs in `.local/skyblock-trial/` when testing the published map.

## December 7, 2026 · 0.26.0 · Harvest ledger & 10-rank mining boost

**Date / build / save type.** December 7, 2026 · Copperline `0.26.0` (`dist/mycraft-demo-0.26.0.zip`, SHA-256 `854fbdf0ca0b0ee1f3183577c0b9a5d991bce57e23ea05de74fff8a00d60200e`) · Verified in isolated `runs/demo-gametest` and `runs/export-z6eiraz2` without touching the player's running `runs/demo-client` session.

**Player observation.** Requested a parallel harvesting skill for trees, grass, wheat, carrots and other crops operating like `MiningSkill` (awarding extra sticks/logs/apples + XP on trees, extra wheat + seeds + XP on wheat, and matching produce + XP on other crops), plus higher `MiningSkill` pocket/XP yields and an expanded rank cap.

**Cause and change.** Expanded `MiningSkill` from 5 to 10 ranks (`0 .. 24,576` marks, `Prospector` to `Ironmaster`), improved pocket odds (`1/16` down to `1/5`), tightened dry-streak limits, raised passive and pocket XP (`7 .. 25` XP), and added rank-scaled stone and ore pocket quantities. Added `HarvestSkill` (`Gleaner` to `Grand Steward`, 10 ranks, `/copperline harvest` and `/copperline skills`) sharing the sparse chunk placement tracker so placed timber, melons, pumpkins and tall grass cannot be recycled while saplings, seeds, right-click berry picking and FTB Ultimine single/batch right-click crop harvesting (`HarvestInteractionMixin`, `HarvestBlockResetMixin`) credit marks and award extra produce + XP. Updated Fieldwork and Quarry Works quest prose while keeping all quest slugs and save data backward-compatible.

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 42 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **186/186 required GameTests** including `MiningTradeGameTests` (10-rank diamond scaling) and `HarvestSkillGameTests` (tree timber/leaves, placed-block/double-plant rejection, ripe wheat/carrots/wild grass yields, vanilla berry right-click, and 4-crop Ultimine right-click batch); `check_demo_export.py` verified clean server boot with 7 chapters and 61 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.26.0.zip`. A running `0.25.0` client will pick up `0.26.0` on its next launch via `Play Copperline.cmd`. Next planned trades noted by owner: builder/architect/engineer (crafting, building and placing machines), followed by combat/monster-hunting and fishing.

## December 7, 2026 · 0.27.0 · Mesh-sifting mining synergy, early copper/zinc & BuilderSkill

**Date / build / save type.** December 7, 2026 · Copperline `0.27.0` (`dist/mycraft-demo-0.27.0.zip`, SHA-256 `6b3be017e4aad39dc2f18dd48a8ced264cf468e7c261e11e3b4319c0df745572`) · Verified in isolated `runs/demo-gametest` and `runs/export-_8csh5o9`.

**Player observation.** Asked for Fiber Mesh cobblestone hand-sifting to interact directly with `MiningSkill`, for copper and zinc nuggets to drop earlier alongside iron nuggets in mining pockets, and for the 10-rank crafting/building/engineering skill integrated with the Project Table, block/machine placement, and machine-unlock milestones.

**Cause and change.** Updated `MiningSkill` so Rank 1 stone pockets include Create copper and zinc nuggets alongside iron nuggets (with raw ores shifted earlier from Rank 4 to Rank 3), and linked `HandSifting` to `MiningSkill.onHandSift` (+2 mining marks per rinse, full stream-panning mineral pockets, and Rank 2+ bonus copper/zinc/flint/coal-dust flecks). Added `BuilderSkill` (`Apprentice` to `Grand Architect`, 10 ranks, `/copperline build`, `/copperline craft`, and `/copperline skills`) tracking non-reversible 2+-slot crafts (with extra marks, tighter dividend odds, +50% XP, and Rank 5+ Barrel Drawer dividends at a Project Table), net block/machine placements (with a 32-mark reclaim buffer blocking place-break loops), workshop drawer/liner upgrades, and witnessed Copperline machine milestones (with login reconciliation for existing saves). Added rank-gated `alloy` (20 XP), `drawer` (24 XP), and `saw` (48 XP) parcels to `/copperline shop`.

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 42 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **190/190 required GameTests** including `HandSiftingGameTests` (stream-panning mining marks & early copper/zinc pockets) and `BuilderSkillGameTests` (reversible-recipe rejection, Project Table unpinned/pinned bonuses, drawer fitting, net placement vs reclaim debt, safe non-hand dividend delivery, milestone idempotence, and shop rank gates); `check_demo_export.py` verified clean server boot with 7 chapters and 61 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.27.0.zip` (active client picks up changes on next relaunch). Next planned trade noted by owner: combat/monster-hunting, weapons, and fishing.

## December 8, 2026 · 0.28.0 · Three-shelf XP shop, bulk sinks & mastered machines

**Date / build / save type.** December 8, 2026 · Copperline `0.28.0` (`dist/mycraft-demo-0.28.0.zip`, SHA-256 `424fbab4944e17a22f6c792c5d84b655b896fa415229c39e920dcce123074ddb`) · Verified in isolated `runs/demo-gametest` and `runs/export-wz_jvich`.

**Player observation.** Requested bulk/junk XP-sink shop items (`cobble`, `deepslate`, `cogwheel`, `large_cogwheel`, `shaft`, `casing`) anchored so breaking cobble for an hour and spending all earned XP on cobble is a fair deal under `MiningSkill`'s XP math, plus higher-cost fair offers for `water_wheel`, `large_water_wheel`, `crushing_wheels`, and Copperline's unlocked compact machines.

**Cause and change.** Reworked `MiningShop` into three clickable chat shelves (`supplies`, `tools`, `machines`, plus `/copperline shop all`) across 26 offers anchored to `16 × Cobblestone = 24 XP` (`1.5 XP / cobble` — matching `MiningSkill`'s `1.26` early to `~2.44 XP/cobble` 1-hour average while staying safely above `HandSifting`'s cooldown-throttled XP return so bought cobble cannot loop into net-positive XP). Gated kinetic parts behind Building ranks 2–3, `deepslate` behind Mining 3, `water_wheel` (20 XP) & `large_water_wheel` (32 XP) behind `hydraulics/first_turn`, `crushing_wheels` (2 for 160 XP) behind `quarry/roll_trial`, and all 9 compact Copperline machines (64–256 XP) strictly behind their respective Project Table fabrication advancements (`made_*`, `compact_mill`, `heavy_mill`) so first builds are still earned by hand. Updated `docs/mining.md`, `docs/installed-mods.md`, `README.md`, `demo/pack.json`, and `neoforge.mods.toml`.

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 42 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **191/191 required GameTests** including `MiningShopGameTests.bulkSinksKineticPartsWheelsAndMasteredMachinesObeyGates` (verifying immediate cobble purchase, Mining/Building rank gates, hydraulics/crushing quest gates, and all mastered-machine advancement gates); `check_demo_export.py` verified clean server boot with 7 chapters and 61 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.28.0.zip`. Next planned trade noted by owner: combat/monster-hunting, weapons, and fishing to expand mid/late-game XP income alongside the new machine sinks.

## December 9, 2026 · 0.29.0 · Cobble Crucible compact cobblestone generator

**Date / build / save type.** December 9, 2026 · Copperline `0.29.0` (`dist/mycraft-demo-0.29.0.zip`, SHA-256 `cdbc892f7b8bb97e21c1606b85023d297b4fd2216e29da356003a0d90fd94557`) · Verified in isolated `runs/demo-gametest` and `runs/export-5g9fj5i5`.

**Player observation.** Requested a compact cobble generation block visually similar to the Stone Crucible, built from a Mechanical Drill, Lava Bucket, Water Bucket, Hopper or Chute, and Barrel.

**Cause and change.** Added **Cobble Crucible** (`mycraft:cobble_crucible`: `CobbleCrucibleBlock`, `CobbleCrucibleEntity`, `CobbleCrucibleMenu`, registered in `FirstLavaContent`) using a Stone Crucible-styled 3D stone body with split lava and water pockets, an overhead drill gantry (animating when active), side Create shaft bearings, a front wooden barrel hatch, and a bottom chute throat. Shaped recipe `mycraft:cobble_crucible` (`" D "`, `"WHL"`, `" B "`) accepts either a `Hopper` or a `Chute` in either horizontal fluid orientation (`W H L` or `L H W`) and returns both empty iron buckets (`Items.BUCKET`) while sealing the fluids inside. Driven from either side shaft at native Create Mechanical Drill stress (`4 SU/RPM`, e.g. `128 SU` at `32 RPM`, fitting alongside a `768 SU` Quarry Refinery on a single `1,024 SU` Compact Water Mill), it drills cobblestone into a 27-slot output-only barrel view (`MenuType.GENERIC_9x3`), automatically gravity-feeds machines or containers placed directly below every 8 ticks, exposes output-only `IItemHandler` ports on non-shaft faces plus comparator fullness, pauses drilling and discharge on redstone, and packs stored cobblestone cleanly into `mycraft:fan_module_contents` when mined. Wired optional Quarry Works quest `"A spring in a stone pot"` (`quarryworks.made_cobble_crucible`), `BuilderSkill` milestone (`quarry/made_cobble_crucible`, +16 marks), and a 96 XP repeat-copy shop offer on `/copperline shop machines`.

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 43 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **193/193 required GameTests** including `CobbleCrucibleGameTests` (verifying `Hopper`/`Chute` & mirrored recipes, 2-bucket remainder return, Project Table milestone & shop gate, 4 SU/RPM drill stress, 27-slot output-only menu Shift-Click vs foreign item rejection, redstone pause, automatic downward barrel feed, and packed cargo relocation); `check_demo_export.py` verified clean server boot with 7 chapters and 62 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.29.0.zip` (picked up on next client launch). Next planned trade noted by owner: combat/monster-hunting, weapons, and fishing.

## December 9, 2026 · 0.30.0 · Concentrated solar thermal brass & multi-domain conduit bus

**Date / build / save type.** December 9, 2026 · Copperline `0.30.0` (`dist/mycraft-demo-0.30.0.zip`, SHA-256 `7492ff83577918b4c71d4a52d10c08bf7e21a5a309b8609c7c68ab5ee575ec59`) · Verified in isolated `runs/demo-gametest` and `runs/export-otgv8aug`.

**Player observation.** Requested pre-brass concentrated solar thermal heating to replace the Blaze Burner mob gate on Sky Island with an engineering challenge, plus a graph-pooled multi-domain conduit foundation (`HEAT` active now; extensible to `ITEM`, `ENERGY`, and `ROTATION`) where touching solar panels share heat laterally so the entire array connects through a single conduit port with cumulative, zero-bottleneck throughput.

**Cause and change.** Added four pre-brass blocks (`SolarThermalContent`, `SolarThermalNetwork`, `ConduitDomain`, `ConduitConnectable`):
1. **Solar Thermal Panel** (`mycraft:solar_thermal_panel`, crafted 3 at a time from Glass, Copper Sheets, Zinc Ingot, Andesite Alloy, and Iron Ingot): `1.0 kW` clear-sky mirror trough (`lit` when catching sun; zero ticking `BlockEntity`) that pools heat laterally across touching panels into any single edge or bottom conduit port, attenuated by sun angle, sky obstruction, rain (`35%`), and thunder (`15%`).
2. **Copperline Conduit** (`mycraft:copperline_conduit`, crafted 8 at a time from Andesite Alloy, Copper Sheets, and Copper Ingot): non-ticking 6-way multipart conduit with modular `ConduitDomain` tracking (`HEAT` active), Create Wrench per-arm face isolation, and Engineer's Goggle / empty-hand network telemetry.
3. **Solar Heat Receiver** (`mycraft:solar_heat_receiver`, crafted from Iron Ingots, Glass, Copper Sheets, Stone Crucible or Furnace, and Smooth Stone or Bricks): focal burner exposing Create's native `BlazeBurnerBlock.HEAT_LEVEL` (`3+` panels / `3 kW` = `SMOULDERING`, `9+` panels / `9 kW` = `KINDLED` for Brass mixing & Diamond pressing, `24+` panels / `24 kW` = `SEETHING` Superheated), registered in `BoilerHeater.REGISTRY` for Create Steam Boilers, and implementing `KilnHeatProvider` for fuel-free `Integrated Kiln` smelting (pausable via redstone).
4. **Insulated Thermal Cell** (`mycraft:insulated_thermal_cell`, crafted from Copper Block, Copper Sheets, Andesite Alloy, and Smooth Stone or Bricks): `1,800 kJ` thermal mass battery (`200s` solo `KINDLED` discharge per cell, `12 kW` discharge / `24 kW` charge rate) with comparator output, redstone Hold Reserve lock, and packed heat preservation (`mycraft:fan_module_contents`) when mined.
Added optional Quarry Works quests `"Skyfire in the basin"` (`quarryworks.solar_foundry`) and `"Heat after sundown"` (`quarryworks.solar_reserve`), `BuilderSkill` milestones (`quarry/solar_kindled` +20 marks, `quarry/made_thermal_cell` +16 marks), and post-unlock `/copperline shop` offers.

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 45 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **196/196 required GameTests** including `SolarThermalGameTests` (verifying all 4 pre-brass recipes, `3`-panel `SMOULDERING` vs `9`-panel `KINDLED` single-port array pooling, live Create `Mechanical Mixer` + `Basin` alloying `Copper + Zinc -> 2 Brass Ingots` without a Blaze Burner, `BoilerHeater` passive/active/superheated levels, Wrench arm isolation, `Integrated Kiln` solar smelting, `24`-panel `SEETHING`, and `Insulated Thermal Cell` daytime surplus charging, midnight `KINDLED` sustain, redstone reserve lock, and packed heat relocation); `check_demo_export.py` verified clean server boot with 7 chapters and 64 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.30.0.zip`. Future conduit milestones can activate `ITEM`, `ENERGY`, and `ROTATION` domains on `CopperlineConduitEntity`; combat/monster-hunting and fishing trade skill also remains queued on the roadmap.

## December 9, 2026 · 0.31.0 · Obsidian, Netherrack, Nether resource synthesis & swappable Crucible Cores

**Date / build / save type.** December 9, 2026 · Copperline `0.31.0` (`dist/mycraft-demo-0.31.0.zip`, SHA-256 `2a6ee342f6478369163539e8124529c43c9890451329c67e9d400e126f8260d4`) · Verified in isolated `runs/demo-gametest` and `runs/export-c4grl42y`.

**Player observation.** Noted that Copperline already had a Basin compacting recipe for Cobbled Deepslate (`compacting/cobbled_deepslate.json`), and requested synthesis recipes for **Obsidian** and **Netherrack**, **crushing and milling outputs for Netherrack** yielding **Nether Quartz** plus other Nether resources needed for Create unlocks on a Sky Island, and swappable upgrades to change what stone the **Cobble Crucible** forms and breaks.

**Cause and change.** Added full Nether rock & Create unlock synthesis plus three physical **Crucible Core** upgrades (`CrucibleCore`, `CobbleCrucibleBlock`, `CobbleCrucibleEntity`, `FirstLavaContent`, `CrucibleDrillingJEI`):
1. **Obsidian & Magma Block (`compacting/obsidian`, `compacting/magma_block`, `milling/obsidian`):** Unheated Create Basin compacting of `1,000 mB Lava + 1,000 mB Water -> 1 Obsidian`, plus zero-lava Kindled Basin compacting of `4 Cobblestone + #mycraft:carbon_flux (Coal Dust or Cinder Flour) -> 1 Magma Block` (which fan-washes into `1 Obsidian` via Create's native `splashing/magma_block`), and early Millstone/Milling Column `milling/obsidian -> 1 Powdered Obsidian + 25% Powdered Obsidian` for Sturdy Sheets.
2. **Netherrack & Quartz Grinding (`compacting/netherrack_from_lava`, `compacting/netherrack`, `milling/netherrack`, `create:crushing/netherrack`):** Unheated Basin compacting (`4 Cobblestone + #mycraft:redstone_catalysts + 250 mB Lava -> 4 Netherrack`) and zero-lava Kindled Basin compacting (`2 Cobblestone + #mycraft:redstone_catalysts + Coal Dust -> 2 Netherrack`). Milling Netherrack yields `1 Cinder Flour + 50% Quartz Chips + 15% Gold Fines`; crushing Netherrack in Crushing Wheels or a Paired Roll Crusher yields `1 Cinder Flour + 50% Cinder Flour + 2 Quartz Chips + 25% Nether Quartz + 35% Gold Fines + 20% Luminous Grit`.
3. **Create Nether Unlock Chain (`mixing/soul_sand`, `mixing/blaze_powder`, `compacting/blaze_rod`, `mixing/nether_wart`):** Kindled Basin recipes for `Soul Sand` (`2 Sand + 2 Cinder Flour + 1 Coal Dust -> 2 Soul Sand`, breaking the circular dependency on Soul Fire so Sky Island players can craft a `Soul Campfire` for Create Bulk Haunting), `Blaze Powder` (`2 Cinder Flour + #mycraft:luminous_catalysts + 1 Coal Dust`), `Blaze Rod` (`4 Blaze Powder + 1 Cinder Flour`), and `Nether Wart` (`1 Soul Sand + 2 Cinder Flour + #mycraft:wart_spores`).
4. **Swappable Crucible Cores (`deepslate_crucible_core`, `nether_crucible_core`, `obsidian_crucible_core`):** Right-clicking a `Cobble Crucible` fits or swaps the core (`core=none|deepslate|nether|obsidian`, updating the 3D stone bed texture, draining older off-grade stone first, packing inside `mycraft:fan_module_contents` when mined, and returning on empty-hand front crouch-use). Registered JEI category `mycraft:crucible_drilling`, optional Quarry Works quest `"Stone from the under-line"` (`quarryworks.nether_crucibles`), `BuilderSkill` milestone (`quarry/fitted_crucible_core`, +18 marks + 8 upgrade marks), and post-unlock `/copperline shop` offers.

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 46 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **199/199 required GameTests** including `NetherCrucibleGameTests` (verifying all 3 core crafting recipes, core fitting/swapping/off-grade draining/packing/front-crouch removal, `BuilderSkill` & shop unlocks, live Create Press & Mixer Basin runs for `Obsidian`, `Magma Block`, `Netherrack` [lava & heated], `Soul Sand`, `Blaze Powder`, `Blaze Rod`, and `Nether Wart`, and live `Millstone` & `Paired Roll Crusher` grinding of `Netherrack` and `Obsidian`); `check_demo_export.py` verified clean server boot with 7 chapters and 65 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.31.0.zip`. Combat/monster-hunting, weapons, and fishing trade skill remains queued next on the roadmap.

## December 9, 2026 · 0.32.0 · Mechanical Assembly Golem & extensible Project Table workstation architecture

**Date / build / save type.** December 9, 2026 · Copperline `0.32.0` (`dist/mycraft-demo-0.32.0.zip`, SHA-256 `f3d2ff452f3910a2731742781382373aba248de4fec8648292960c9a8c6df401`) · Verified in isolated `runs/demo-gametest` and `runs/export-xhvtmsm7`.

**Player observation.** Requested the Precision-Age **Mechanical Assembly Golem**: a directional, shaft-powered 1-block brass craftsman standing on a pedestal one block behind a separate **Project Table** (connecting rotational power at the rear or underneath, resolving horizontal direction + vertical offset `dy ∈ {0, -1, +1}`, enforcing 1 active golem lease per Project Table across chunk unloads/power loss while keeping future multi-golem reservation & universal upgrade hooks open), with a JEI-draggable ghost target slot, multi-recipe selection, live stock/progress/idle telemetry, atomic Project Table supply-drawer withdrawals & deposits, full Create `SequencedAssemblyRecipe` execution (`deploying`, `pressing`, `cutting`, `filling`) preserving probabilities and intermediate workpieces, and RPM-scaled 3D workbench assembly animations.

**Cause and change.** Added extensible Mechanical Golem & workstation classes (`GolemWorkstation`, `AbstractMechanicalGolemBlock`, `AbstractMechanicalGolemEntity`, `SequencedAssemblyHelper`, `AssemblyGolemBlock`, `AssemblyGolemEntity`, `AssemblyGolemMenu`, `SelectGolemTargetPayload`, `GolemContent`, `AssemblyGolemScreen`, `AssemblyGolemRenderer`, `GolemClient`, `AssemblyGolemJEI`):
1. **Workstation Lease & Atomic Drawer Operations (`GolemWorkstation`, `ProjectTableEntity`, `ProjectTableBlock`):** Added persisted `GolemLeases` (`maxActiveWorkers() == 1` now; role-tagged `Lease` list extensible for cooperative multi-golem reservations) that never drop on power loss or chunk unloading, automatically release when the owning golem is broken, relocated, or rotated away, and clear cleanly when a Project Table is packed. Added clone-validated atomic supply-drawer item consumption (`tryConsumeSupplyIngredient`), fluid-container draining (`tryConsumeSupplyFluid` returning empty buckets to the drawer), mid-sequence Create transitional item resumption (`tryWithdrawMatching`), and atomic multi-output deposits (`tryDepositOutputsAtomically`), leaving the Project Table's 3×3 crafting grid, pinned pattern, and Barrel Drawer upgrades completely undisturbed.
2. **Create `SequencedAssemblyRecipe` Engine (`SequencedAssemblyHelper`, `AssemblyGolemEntity`):** Crafted in the Precision Age (`2 Brass Sheets + Electron Tube + 2 Cogwheels + Mechanical Arm + Deployer + Brass Casing + Shaft`, `12.0 SU/RPM`, `2,048` work/step, rear + bottom shaft couplings). Resolves any stock, modpack, or addon `SequencedAssemblyRecipe` directly from `RecipeManager`, supports multi-recipe cycling (`<`/`>`), buffers drained bucket fluids across batches (`1 Lava Bucket -> 2 Sturdy Sheets`), stamps Create's native `AllDataComponents.SEQUENCED_ASSEMBLY` on transitional workpieces, rolls Create's exact `resultPool` weights, and pauses/resumes without loss on missing base/step ingredients, power loss, redstone, or a full Project Table drawer.
3. **UI, JEI Ghost Dragging & Articulated 3D Renderer (`AssemblyGolemScreen`, `AssemblyGolemJEI`, `AssemblyGolemRenderer`):** Registered `IGhostIngredientHandler` so any item can be dragged straight from JEI into the brass ghost slot without owning a sample, registered the golem as a `create:sequenced_assembly` catalyst, and built an articulated 3D renderer (`assembly_golem.png`) where the brass craftsman leans toward the Project Table (`dy = -1, 0, +1`), spins its rear drive gear, animates `DEPLOYING`/`PRESSING`/`CUTTING`/`FILLING` strokes at shaft RPM, and renders the live workpiece on the tabletop. Added Quarry Works quest `"The benchside clockmaker"` (`quarryworks.assembly_golem`), `BuilderSkill` milestone (`quarry/made_assembly_golem`, +24 marks), and `/copperline shop machines` offer (`assembly_golem`, 240 XP).

**Evidence.** `py -3 scripts/quests.py check` (7 chapters, 47 journal entries, 17/17 Python authoring tests passed); `runGameTestServer` passed **202/202 required GameTests** including `AssemblyGolemGameTests` (verifying Precision-Age recipe, Project Table craft milestone, `12.0 SU/RPM` stress, shop gate, sample-free `Precision Mechanism` 15-step execution, mid-sequence shortage & power-loss/NBT-save persistence, undisturbed 3×3 grid, `OUTPUT_FULL` pause + Barrel Drawer upgrade recovery on `Train Track`, `dy = -1` pedestal + bottom-shaft drive, `1 Lava Bucket -> 2 Sturdy Sheets + 1 Empty Bucket` atomic fluid handling, exclusive 1-golem lease blocking a competing golem with `WORKSTATION_OCCUPIED`, and automatic lease handoff when the owning golem is mined); `check_demo_export.py` verified clean dedicated server boot with 7 chapters and 66 quests.

**Delivery and follow-up.** Staged in workspace sources and packaged in `dist/mycraft-demo-0.32.0.zip`. Future mechanical golems (e.g. sorting, enchanting, carpentry) can extend `AbstractMechanicalGolemBlock`/`Entity` against `GolemWorkstation`, and universal upgrades can populate `AbstractMechanicalGolemEntity.upgrades`; combat/monster-hunting and fishing trade skill remains queued next.

## December 10, 2026 · 0.35.0 · Machine visuals and kiln fan-heat recipes

**Date / build / save type.** Copperline `0.35.0`, `dist/mycraft-demo-0.35.0.zip`, SHA-256 `d6337cbde01fa0f7a0f4cdd89a391d5ca2fc2f803c5e03263585ec5c51c53a6d`. Isolated native client in `.local/visuals-035/client/run`, supplied parts in a disposable copy of the Sky Island template. Player worlds were untouched.

**Player observation.** Requested discreet Precision Funnel/Chute models similar to Create, mechanical visual detail across the machine family, and no rotation-source or transfer changes. Also reported kelp and carbon pellets failing to smelt under kiln fan heat.

**Cause and change.** Native Create fitting geometry now replaces the bulky precision fitting visuals. Added cached, actual-RPM inspection cogs and fan rotors to powered machines and small functional fittings to static equipment. `KilnFanHeat` no longer excludes smoking-compatible food or ordinary mod furnace outputs outside the assay allowlist. Its existing container, recipe serializer, automation and output checks remain. Details and model inventory are in [the visual guide](../machine-visuals.md).

**Evidence.** All 215 required GameTests passed, including live thermal-exchanger kelp/carbon cooking and power-loss recovery. All 17 authoring tests passed. The final release passed imported resource checks and clean dedicated-server startup with seven chapters and 66 quests in `runs/export-j1iyx21w`. In the native client, the shipped JAR produced one dried kelp and one fired carbon pellet without using its backup coal. Changing decorative angles at 64 RPM and fixed angles at zero were recorded. See [native receipts](../evidence/machine-visuals-035-client.txt), [screenshots and verification](../machine-visuals.md#verification), and the [409-file common-code/data comparison](../evidence/machine-visuals-035-behavior.json). Only the requested kiln eligibility fix changed a recorded common runtime file.

**Delivery and follow-up.** Source and release ZIP are ready. Restart the development client to load 0.35.0. Existing placed machines need no replacement. Client-only decorations add no kinetic or inventory behavior. Collision shapes and item-routing rules retain their earlier behavior.

**Implementation lesson.** Native Create fan blades render one face, so rear-mounted instances need outward orientation and spindle depth clearance. Active models with duplicated element arrays must receive casing details too. Run release/GameTest Gradle tasks sequentially when they share output directories, otherwise cleanup can remove classes under a running test JVM.

## December 10, 2026 · 0.36.0 · Advanced Refinery, shared workshops and two benchhands

**Player request.** Integrate two crucibles (cobble/deepslate), gearbox, roll crusher, quarry refinery, Project Table, kiln/exchanger and washer in one block. Retain counted storage, drawer upgrades and crafting; provide all mesh slots, automatic packing/washing/smelting, RPM-scaled heat, and golem compatibility. Add Mixer and Press Golems and distinguish precision-fitting colors.

**Delivered.** `AdvancedRefineryEntity` composes the existing `ProjectTableEntity` behind a kinetic owner. Both source streams use current processing recipes; installed meshes cycle one per cobble charge. Piles wash for two metal yields and smelt at RPM-scaled intervals. Configurable sources/refining, retained fluids, packed work, and empty reset are exposed in Plant. Four golems can share this workshop, while ordinary tables retain one lease. Mixer/Press Golems run native mixing/pressing/compacting recipes with JEI ghost targeting, complete-batch item payment, retained paid output and native basin heat requirements. Their basin is one 2,000 mB fluid compartment. Precision fittings have green trim on their existing geometry. Two-stage guarded fabrication preserves the full part cost; packed components cannot be consumed. Three optional quests and journal entries include a useful Packed Barrel Drawer reward. See [usage and architecture](../advanced-refinery.md).

**Evidence.** All 225 required GameTests passed, including the old table/golem suite, real survival break/replacement and reset returns, backpressure, two simultaneous golems, exact 8:1 recipe orders, higher-RPM heat, and packed paid work. All 17 authoring tests passed; seven chapters and 50 journal entries. The shipped ZIP passed byte checks and dedicated-server boot with 69 quests. A separate native client used supplied parts and creative motors in a disposable world. JEI target messages led to brass and sheet production beside the running refinery; the receipt recorded 68 brass, 34 iron sheets, six gold, two leases and an intact pinned log. The initial metals were supplied, so this is processing evidence rather than a survival throughput benchmark. All player saves remained untouched. [Receipts, hashes and paths](../evidence/advanced-036-verification.json).

**Build.** `dist/mycraft-demo-0.36.0.zip`, SHA-256 `513d0a650e375990b2593389a6e6d58724b6302e5d96450dba88d81e6370ffe4`. Restart the development client to load compiled changes and the quest book. Existing tables, kilns, water mills, transmissions and conduits retain their mechanics. Final client polish separates the two benchhands' visible workpieces along their respective table edges.

**Lessons.** Embedded block entities still require a valid state for their registered type; use a table state and an explicit host lifetime/menu validity adapter. Append menu data to preserve existing indices. Keep exact ingredient reservation atomic across overlapping filters. Full outputs and packed work must retain already-rolled results. Native campfire drops may be picked up by a nearby test actor, so move that actor outside pickup range when checking ground entities.

## Format for the next entry

**Date / build / save type.** Which dev build or ZIP? Live report, imported preset, clean generated world, or disposable copy?

**Player observation.** What were they trying to do? Record hands, position, input or output face, setting, and old stock when relevant.

**Cause and change.** Which file or recipe actually owned the behavior? What is different after the fix? Was old stock or progress preserved?

**Evidence.** Add the test or screenshot path, measured output, and whether parts were earned, supplied, or modeled.

**Delivery and follow-up.** Say which artifact or process has the change. Leave the first unfinished action and its success condition for the next person.


## December 10, 2026 · 0.36.1 · Requested heat and durable fabrication knowledge

**Player report.** Three golems shared an Advanced Refinery for carbon pellets, brass and diamonds, but Heated Carbon Pellets still needed manual cooking. The owner preferred recipe demand over blanket smelting so clay remains available. They also reported Advanced Refinery fabrication relocking on washing/blasting, and golem fabrication asking for an already-completed press demonstration.

**Implemented.** `GolemWorkstation` accepts optional bounded ingredient-preparation requests. Powered Process and Assembly Golems renew requests for their current missing recipe inputs. The Advanced Refinery pays exact real inputs through its existing heat lane, scales its heat time by RPM, and returns durable outputs to the shared drawer. Requests expire, clear on order change/release and validate live workers, power and redstone. Fair worker rotation shares the lane. A maximum ingredient matching score accepts only transformations that improve the current complete order, protecting raw ingredients needed alongside cooked ones. Dry metal fines still follow washing for doubling; ordinary tables do not gain free heat. Native heated Basin requirements remain intact.

**Unlock recovery.** Fabrication previously queried live advancement flags each time. It now ORs earned knowledge into permanent persisted player data, captures completed lesson grants immediately, and migrates on login/from actual fabrication receipts. Existing refinery and golem makers recover the knowledge their receipts prove. Fresh players still require lessons and packed machines remain invalid crafting parts. The player's disk advancements were all complete during read-only diagnosis, so the precise transient trigger was not reproduced; do not claim a specific quest consumed their flags. No player NBT or quest file was edited.

**Evidence.** All **231 required GameTests** and **17 authoring tests** passed. The exported release booted and shut down cleanly with seven chapters and 69 quests. An isolated native client used the release JAR, real golem menu target messages and three workers to produce exactly one diamond and two brass, leaving 32 clay and no bricks or carbon intermediates; the pinned grid remained intact. A separate native Project Table transaction fabricated an Advanced Refinery from prior-receipt knowledge with fan-trial flags missing and paid every part. Inputs were supplied, so this is not a survival throughput benchmark. [Evidence](../evidence/demand-0361-verification.json).

**Learning.** Earned engineering knowledge is monotonic; volatile quest/display flags are an observation, not its sole authority. Ingredient preparation must improve a whole recipe assignment, rather than cooking every matching source and stealing another required raw ingredient. Keep this domain rule local to Copperline. Paid in-flight outputs persist; unpaid intent expires.

**Build.** `dist/mycraft-demo-0.36.1.zip`, SHA-256 `6aece2d7f4f39db56b62b753a22897d4d5179dfbac7e0d921eef28d69a8218da`. Restart the development client to load the fixes; existing saves migrate on login. The disposable QA client is separate from the owner's session.

## December 12, 2026 · Progression, stations and clockwork refinement

**Owner request.** Audit what is actually available around the refinery and first solar milestones, diagram crafting and quest dependencies, estimate acquisition rates, reduce Project Table clutter with reusable UI components, refine the existing golem bodies, and let workers and their equipped Omni-Tools learn through actual work.

**Source and delivery.** Reviewed public `zekenaulty/Coppermine` at `4f52bac6aaa4cbddd823b8a57274d4a3a60bab33`; implemented on `lumina/copperline-refinement-20261212`. The package label remains 0.36.1. See the [main refinement report](../audits/copperline-refinement-2026-12-12.md) and [machine-readable validation receipt](../audits/refinement-validation-2026-12-12.json). This is source-branch work, not an update applied to the player's running instance.

**Implemented.** Shared frames across all 14 custom container screens, reusable buttons/slots/status/learning controls, and a capability rail for the table/refinery/tooling family. A guarded Tooling-to-Workbench action returns original inputs through normal menu cleanup. Golem bodies retain their tracked/binocular silhouette and add shafts, rods, gears and distinct role fittings. Nine independent worker disciplines award only completed work; real equipped tools train their corresponding function, with pending Artisan XP tied to the tool UUID and successful delivery. Skills and pending work persist through saving and packing. Ordinary solar receivers now expose a persistent heat cap; network inspection reports actual capped heat and aggregate demand.

**Progression corrections.** Removed the Advanced Refinery card's unrelated lapis/brass prerequisite in favor of its actual constituent path. All 347 published IDs remain intact. Corrected current guides for mesh duty/output behavior, current coal/gold/lapis/redstone probabilities, drawer capacity and kiln-liner knowledge. The pinned audit inventories 108 quests, 202 pack recipes, 30 integration plans and 40 shop offers; source-derived rates identify the Advanced Refinery's serial source-throughput tradeoff. No broad balance changes were made.

**Evidence.** All **373 required NeoForge GameTests** passed, including seven new golem-learning cases, three receiver-control cases and the real Tooling menu lifecycle case. **18 Python authoring tests** passed. Quest compilation/check is clean: nine chapters, 57 native journal entries, 49 generated files. Table geometry checks cover 12 states and four viewport widths. All five actual Minecraft-baked golem models were exported and visually inspected. The ordinary release-profile build passed and contains no GameTest classes; its JAR SHA-256 is recorded in the validation receipt.

**Visual limits.** The UI reconstruction and model plate are labelled diagnostic previews. All 28 checked fixed English labels fit the actual bundled Minecraft font metrics. An isolated native client display was attempted using installed Xorg/Mesa; the environment rejected UNIX socket creation before display initialization. There is no live-client screenshot or JEI interaction claim. No player world was accessed or changed. Native GUI-scale/dynamic-text/tooltips/JEI checks and a timed survival path remain playtest work.

**First follow-up.** Load this source revision in a disposable client, open the Table/refinery/Tooling rail with JEI visible, and run a worker through a level-up plus pickup/replacement. Time the actual first refinery and Kindled-heat milestones. Before rebalancing the advanced source, decide whether integration should preserve constituent throughput; measure supplied versus self-fed lines at matching RPM, including full output/backlog states. See the [audit's prioritized findings](../audits/progression-2026-12-12.md#10-prioritized-findings-and-decisions).

## December 12, 2026 · Plant choices belong to pots

Zythis reported that pots and gardeners fought over the crop. The old ghost slot controlled which seed could enter, while an already planted seed could keep producing a different crop indefinitely. Keep the requested species with its pot and return the physical seed and ripe produce together when the request changes. This lets a replacement gardener service an established planting plan.

In a disposable survival client, a player selected carrots from inventory in one pot and potatoes from JEI in the next. The first pot returned its wheat seed, the player kept the five-carrot sample, and the powered gardener planted both requests while a third pot stayed empty. See the [gardening guide](../garden.md) for the controls and full-tray behavior.

## December 12, 2026 · Trace a stalled order from the selected product

Zythis reported that Copperline block orders appeared to need a tool. The Artisan picker omitted fabrication plans and could fall through to Tooling after an unsuccessful lookup. Reproduce a reported equipment blocker by selecting the player's actual output before changing tool requirements. Test the selection, missing intermediate, payment, and finished product on a powered worker. A kiln order now exercises both the player’s fabrication lesson and ingredients split between the two inventories. The advanced mill case exercises a Mixer making its fourth compact mill before spending the complete set.

For drawer filtering, test taking an item from the compacted results. In the client with JEI open, the one visible match came from a different drawer page. All four compasses reached the player's inventory while the eight dirt stayed in place. The same client checked both sets of grid buttons and a Press waiting for one Copper Ingot. The full server suite passed all 390 required GameTests.

## December 12, 2026 · Keep metal reserves intact when planning workshop orders

Zythis saw a golem unpack a metal block while making ingots. Checking direct recipe selection alone missed a second issue. The Press considered six unavailable ways to produce iron before reaching a nine-nugget craft it could already afford. The powered regression starts with one iron block, asks for a sheet, checks the shortage shown to the player, then supplies nine nuggets. The Press finishes one sheet and leaves the block in storage. Keep this recovery case when changing the planner's search budget.

For speed upgrades, measure finished resources as well as source charges. A dedicated Brass Mesh at full drive completed 1,760 cobble charges and delivered 390 iron ingots in each of two 55-second trials. Amethyst varied from 430 to 470 shards. The [progression audit](../audits/progression-2026-12-12.md) records the setup and rates. The [engine controls](../advanced-refinery.md#water-engines) were also exercised in a disposable survival client, including the 16th and 17th mill and the reported network load.

## December 12, 2026 · Separate the production target from the supply reserve

In the disposable survival client, a JEI order for four iron sheets consumed four of 70 iron ingots while preserving a stack of 64. A separate personal Press order started with two sheets, made one more and stopped at three. In the reserve editor, two stacks of iron protected 128 of 170 ingots. The shared payment API accepted a withdrawal of 42 and declined the next ingot.

When investigating overproduction, record the contents of the drawer and the paid output travelling with each worker. A target of four sheets can be satisfied while its inputs are scarce. If a packed machine appears to forget an order, exercise its loot drop and normal item placement. Copying implicit data components alone skips the block entity data carried by a real workshop item.

The 424-test server run included a specialist assignment regression. A Press supplied the sheet, an Artisan supplied the cogwheel and an Assembly Golem finished the sequence. That test requires three successful runs. An Artisan once took over final assembly while the Assembly Golem waited for its materials. Worker selection now recognizes an unpaid assignment to the same recipe when comparing qualified specialists.

## December 12, 2026 · An Artisan crashed during a paid mill order

Selecting an Industrial Heavy Water Mill through JEI reached the payment call in `GolemFabrication.run`. The crash report named the boolean-returning `GolemSupplies.commit` method. The running development client had loaded its older, void-returning definition. The saved Artisan still held the industrial mill order and its paid shaft intermediate. Editing the island or granting replacement stock would have risked duplicating work.

Use **Play Copperline.cmd** for a world that stays open during development. It builds the release jar first, stages it by SHA-256, then opens the usual save directory with that jar. A later compile can change the development classes while the running game keeps using the same build. When checking a similar crash, record the exact method signature, the mod location reported by the live loader and any paid output in the saved worker.

At the Toolmaking bench, a worn Omni-Tool and its own metal qualify for two operations. An ingot could repair wear when the player intended to invest it. The preview now names the operation and its cost, and the player can switch to investment. A fully prepaid reforge can be completed after gaining the required Mining level by presenting one sample of the new metal. The sample returns to the player.

The survival client test selected the Industrial Heavy Water Mill through JEI, supplied three advanced mills, and watched the Artisan fabricate the fourth and finish the order with all six buckets returned. The Tooling screen spent one of eight copper on the selected investment, kept the same worn tool, then fitted a Steel Impact Head. A shaft underneath the Lava Well drove it at 128 RPM and produced lava. The server suite passed all 430 GameTests, including paid work reloaded from disk and a broken Saw Arbor tool retrieved from adjacent storage.

## December 12, 2026 · Survey sites and the play launcher

An exact-seed prediction alone can point a player to terrain that was explored before surveys existed. A disposable hub created with the older play jar had a gold block where the new generator predicted its nearest sky village. After the update the gold remained, Ada skipped that address, and travelling to the new bearing generated a village. Keep this migration check when changing placement salts, spacing or the compass.

The dungeon restart check used a generated ocean ruin. One of two guards was defeated before shutdown. After restart, a second surveyor found the survivor, finished the encounter and emptied its barrel. A third boot found the barrel empty and the guard roster still defeated. A single in-memory encounter check would miss both a duplicated survivor and refilled loot.

For simultaneous visual QA during a play session, give the test client its own working directory **and** Gradle build output. A different Gradle project cache alone still lets NeoForge try to replace a transformed file held open by the other client. Use the same staged play jar in both profiles when checking that a release contains a rendering change.

Verify client defaults in a profile with no saved options, then change a binding and a display setting and restart. A fresh Jade config also validates provider labels when the first screen opens, so every registered Copperline provider needs a matching English config translation.

## December 12, 2026 · Recipe preferences and shared material work

An ingot order could fund its missing nuggets from an ingot already in stock and then craft the same ingot back. Protect the final requested product as well as intermediate products during recursive search, and recheck that guard when an unpaid preparatory step commits. A stock-conversion ban also concealed useful explicit choices and did not cover the diamond route. Preferences now live in the item data map described in [Workshop recipe preferences](../workshop-planning.md).

Copperline's four metal-specific ingot tags also needed inclusion in the common ingot tag. Without that tag closure the Artisan's native process mode preferred mixing while the station recipe menu sorted conversion recipes first. The regression compares both entry points.

An ordinary table now admits four worker leases. Shared unpaid requests are recreated after loading. Each golem still owns its fluid basin. The concurrent Assembly fixture therefore supplies each worker with a legal one-item lava bucket and checks that its remaining half-bucket can complete later work. A stack containing two lava buckets violates the transfer contract.

The native client completed one whisk from five press-made sheets with both golems attached to one ordinary table. Rendered shoulder and elbow gear angles changed between samples and held the expected 8:6 ratio. The server suite passed 445 tests, including the carbon-to-diamond route with a diamond block present, loop rejection, explicit unpacking, shared helpers and workstation activity notifications.


## December 12, 2026 · Equipped flight and native accessory state

Curios caches its general first-match lookup. A flight test removed the real Back slot and immediately found the cached harness still active. Ability validation now reads the live designated slot directly. Keep the removal check when adding an accessory that owns an active controller.

The charging bench calls slotsChanged while broadcasting an updated stack. Anchor charge to the world tick before notifying inventory listeners so that opening or recalculating a preview cannot recursively wind a battery. The regression repeats broadcasts within the same tick and removes the physical drive.

Vanilla flying input added acceleration to the harness course even though the server charged the correct amount. Suppressing that input while retaining the harness key mappings produced zero observed hover drift in the native client. Check sustained motion as well as charge and activation. The flight trial repeated across all three home dimensions, with armor and Create goggles equipped together.

## December 12, 2026 · Mobile workers and village support

An unspawned GameTest player does not retain ordinary player chunk tickets. Mobile navigation fixtures must retain their own bounded test area, then release only the tickets they acquired. Merely calling `getChunk` made navigation vary with unload timing in the full suite. Production workers still refuse to plan through unloaded chunks and never force them. The 474-test run and a separate native client both completed obstacle trips with one worker identity and one returned load.

A menu can arrive before the client receives the dock block entity. Resolve the late entity for labels and slot eligibility while retaining server-owned inventory synchronization. Checking only server transfers can miss a client-side slot that refuses a normal click. The native power-page trial checks battery placement eligibility as well as its inventory packet.

For mobile save recovery, freeze native navigation after collection rather than replacing the worker or injecting cargo. Save and stop the real client, restart it and compare both worker and entity UUIDs before resuming the route. The native trial retained 16 ingots through that restart and delivered them once. This complements the block-entity serialization regression by exercising the entity/chunk save lifecycle.

Review caught a mismatch between one-item admission and a sixteen-item arrival trial: a nearly full drawer could cause repeated empty trips. Bound the actual extraction to the simulated free space after protected-stock limits. The regression leaves one space, fetches one item and then observes no further charge use. Tie transient automatic ingredient demand to order invalidation as well; clearing an order must recall its unpaid outbound fetch and prevent further supply withdrawals.

Rigid village templates can place bottom air padding after the island terrain. New Sky village starts now append a saved, chunk-clipped soil support piece last. It replaces air only within the four deck-support layers and preserves structures and fluids. Keep repair out of world-load ticks so old builds remain untouched. The native seed-672941 sample found 345 floor blocks with no unsupported floor; see [the evidence](../evidence/mobile-golems/README.md).

## December 12, 2026 · The End journey and native return paths

The first credits completion and a repeat End exit reach different native hooks. NeoForge fires its respawn-position event from `PlayerList.respawn`; a later portal calls `ServerPlayer.findRespawnPositionAndUseSpawnBlock` directly. Verify both call paths in the installed game before choosing a hook. The narrow repeat-exit mixin leaves removed credits/death players to the event and shares one home resolver. The actual client completed its WinScreen callback and later returned through the normal portal.

GameTestServer bakes only vanilla dimensions, even when the pack defines custom dimensions. Keep bounded resolver regressions there, then boot actual presets and Hub homes for dimension/arrival acceptance. A real client restart retained the player's owned Ocean entry receipt; clearing the native forced respawn then exiting still reached that recorded Ocean address. Separate native FTB parties kept Sky and Ocean destinations when an A-party teammate selected Stone.

During the crystal trial the fixture player stood on the central exit and left the End, so an unloaded arena reported no crystals or dragon. Inspect dimension, loaded entities and fight state before changing product code. A clean four-item native placement from outside the portal footprint completed the ordinary ritual and earned the summon fact. Extinguish fire left by discarded test crystals before reusing their bedrock. Materials and dragon damage in these lifecycle trials were supplied fixtures; they do not establish an earned raw-start playthrough.

## Companion surveys

For portable machines, drive the same paid processing pipeline as the placed refinery while keeping the entity out of Create's shaft network and world capability caches. Check power and heat independently. A transport test should cover the pin, counted drawer, cargo, and a completed tray job after restoring the entity.

Read the survey entry kind before reading an optional block ID. Minecraft can parse an empty resource path, so treating a missing ID as a block turned named waypoints into block entries after a table-to-refinery round trip. The regression now checks the printed waypoint after the in-place upgrade. Keep observations timestamped from the overworld clock. Retrying delivery preserves the original sighting time, while a genuine revisit refreshes it.

Native navigation can reach an item's block before the worker reaches the item at its far edge. Check pickup from the actual item position and aim the visibility ray at its bounding-box center. A landing search should also exclude the arriving companion from occupancy. Otherwise the companion can invalidate its own touchdown as it approaches. The native trial recovered the same airborne companion from its saved stalled landing and checked actual ground contact.

## December 14, 2026 · Return from inventory to the Work Belt

The ordinary player inventory now offers **Belt** beside **Skills** while a belt is equipped. It reuses the existing belt-opening request and the Skills control's recipe-book placement and cursor protections. Mouse hit detection selects either shortcut, so a disabled Belt button cannot turn a carried-item click into an outside-inventory drop.

On the branch based on `20e67bc`, `-Pdemo -PcopperTests compileJava` passed. A disposable native client completed **E → Belt → Inventory → Belt**, removed and replaced the Curios belt, verified that an offhand-only belt hides the button, and opened Skills afterward. Left/right clicks and drags across the shortcuts preserved one carried book on both client and server, with no dropped item; ordinary slot placement still worked. The controls followed the wide recipe book and hid behind the compact overlay. See the [inventory screenshot](../evidence/inventory-belt-button/inventory.png) and [recorded observations](../evidence/inventory-belt-button/receipt.json).

The session used supplied QA equipment and earnings. It exercised the unfitted belt; the fitted-workbench server route remains unchanged. Same-screen equipment visibility refresh was source-reviewed; native equip/unequip used the Curios pane and returned to inventory. The broader [post-companion playtest plan](https://github.com/zekenaulty/Coppermine/issues/76), [water-following behavior](https://github.com/zekenaulty/Coppermine/issues/74), and [dimension-travel verification](https://github.com/zekenaulty/Coppermine/issues/75) are separate follow-ups.

## December 14, 2026 · Reward masteries, damage practice, and Project Table return

Quarry and Woodland mastery now improve the materials earned from their skill finds; Quarry also improves the guaranteed mesh-sifting minerals and optional stream flecks. Add finite and mastery bonuses before one fractional-item roll per stack. The Woodland ceiling is 40%, so its finite 60% path does not erase later mastery gains at the shared yield clamp. Wayfarer's mastery combines all four exploration benefits and shares Field Survey's saved fractional XP calculation. Stable IDs, purchased ranks, costs, prerequisites, and refund accounting are retained.

Defense now trains at two XP per actual health-damage point from any source, with saved fractions and a sixteen-XP first-qualifying-event cap per tick. Capture health immediately before native health loss, then bound the Post event by observed loss to exclude absorption and lethal overkill. Armor still receives the player's whole award only on the exact usable stacks worn for that injury, including a final hit that wears a piece out. Defense's mastery and hostile-only mitigation are unchanged. The rate doubles for ordinary whole-damage injuries; removing per-hit rounding also removes inflated awards for tiny fractional hits.

Project Table → Inventory establishes a one-visit return ticket to the original table. Back and Backspace request a server-validated return, with cursor, access, dimension, identity and reach checks before closing inventory. Backspace runs after ordinary screen handling and respects JEI and recipe-book text editing. A fresh inventory visit has no old table context.

All 58 selected native GameTests passed, including actual reward delivery, damage events, armor wear, fractional saves, discovery revisits, and invalid or cursor-blocked table returns. Native client clicks verified purchases, persistence through a restart, compact/normal exploration readouts, table returns, and cursor/search behavior. The final release build and quest check passed. See [evidence and scope](../evidence/mastery-and-navigation/README.md). QA used a disposable world and supplied progress; progression pacing remains a playtest question.

The native review caught a duplicate English translation key that made Back render as Drawer. Give contextual navigation labels distinct keys and reject duplicate JSON keys when verifying the resource. Compound mastery tooltips also need a compact viewport check: omit satisfied requirements, keep unmet ones once, and preserve precise next-rank gains when rounded totals look equal.

## December 14, 2026 · Preserve the return visit through accessories and belt detours

A table return now follows the logical inventory visit rather than one InventoryScreen instance. Curios replaces that screen when toggled; both the client and server must retain the original destination through that supported detour. Accessories exposes Back directly, and opening the belt workbench or refinery does not replace the original physical table target. The server still checks the source identity, access, reach, dimension and both cursor stacks before closing a menu. Missing or locked fitted-belt destinations leave the source screen intact.

Native Minecraft does not emit ScreenEvent.Opening for setScreen(null). The client therefore retires a visit on a real world-screen tick and on a later open originating from the world. Explicit station-to-inventory hops remain synchronous, and linked station menu providers suppress only the redundant client-close packet while retaining native server cleanup. This keeps legitimate menu changes from briefly looking like a world exit without adding a timed grace period.

All twelve selected native GameTests passed. The final native client repeated Project Table → Inventory → Curios → Inventory → fitted belt workbench → refinery → belt supplies → Inventory, then Backspace returned to the physical source. Closing Curios to the world and opening a fresh inventory showed no stale Back. Earlier focused interaction checks also covered JEI text editing, direct accessory return and carried-item conservation. The final release build passed and excludes test fixtures. [Evidence](../evidence/inventory-return-detours/README.md) distinguishes the final-revision route from the earlier interaction receipts and limits the claim to focused QA.

## December 14, 2026 · Equipped bench work and independent mastery investments

Work for [#85](https://github.com/zekenaulty/Coppermine/issues/85) and
[#86](https://github.com/zekenaulty/Coppermine/issues/86) adds an Equipped item choice to Equipment.
Select the actual slot, supply the material, review the preview and cost, then choose Apply. The item
stays equipped, and a Work Belt can upgrade through its own table while retaining its stock and modules.
The server owns payment and rechecks the live target and station capability. Placed-item work remains
available, including automatic winding at a powered Advanced Refinery.

Six disciplines now have three independently ranked masteries, separating material quantities,
eligible reward frequency and specialized benefits. Mining and Harvesting have optional reward
discoveries at trade levels 5, 15, 25 and 40; no mastery requires them. Their extra rewards preserve
material introductions, activity restrictions and the original payout. Successful fishing catches
train Harvesting, and Combat has an optional bounded critical-hit technique. Existing allocations,
lifetime practice and refunds remain intact; Marksmanship and Defense mastery effects are unchanged.

The Toolmaking Module now uses two iron sheets, with its remaining ingredients and counts unchanged.
Its live quest branches directly from the early Omni-Tool quest, alongside Bronze. The metallurgy
generator and quest build/check passed, with 14 chapters, 96 journal entries and 115 generated files.

Selected native QA passed **42 distinct GameTests** across the
[initial 40-test pass](../evidence/equipped-bench-masteries/native-tests.json),
[11 quote-focused reruns](../evidence/equipped-bench-masteries/quote-tests.json), and
[nine final synchronization reruns](../evidence/equipped-bench-masteries/sync-tests.json).
The latter passes include the added stale/replayed-quote regression and six-slot equipment-packet
regression. Each receipt identifies its tested revision; the
[final source record](../evidence/equipped-bench-masteries/final-source.json) pins the completed source.

The [client receipt](../evidence/equipped-bench-masteries/client-receipt.json) records normal and
320×240 logical skill screens, Mining's three masteries and four discovery milestones, a Harvesting
refund, and paid equipped-belt module/refinery upgrades with retained stock. The final native armor
repair paid exactly three ingots and updated the owner's client and server equipment while the bench
remained open. Review included two full client restarts. After saving and reopening the final world,
the equipment, inventory, skill budgets and purchased ranks agreed across disk and live-state comparisons.

The release build completed successfully with exit code zero. See the
[evidence overview](../evidence/equipped-bench-masteries/README.md) and receipts for artifact identity
and the exact source and validation boundaries. These are disposable checks with supplied QA materials
and progress, not a full repository-suite run, installation into the player's instance, or a timed
Survival progression trial.


## December 14, 2026 · Cumulative meshes and hand-sifting feeds · local mesh branch

**Player observation.** Higher meshes could not perform the Fiber Mesh's hand assay, upgraded refinery weaves replaced earlier specialty products, and the icons did not clearly read as the same mesh. The owner requested cobblestone, sand, and gravel hand feeds, cumulative tiers, consistent material accents, and complete machine integration for any new meshes.

**Change.** Added the Fiber → Iron → Copper → Brass → Gold → Diamond ladder with eighteen shared feed/mesh recipes. A rinse spends four matching blocks from the offhand and equipped belt, with a shared 40-tick cooldown. Fiber/cobble retains the first andesite and iron nugget. Later tiers retain all previous products and chances; Gold guarantees a gold fine and Diamond guarantees an amethyst shard. Gold requires a Brass Mesh and Diamond requires four earned diamonds; no mesh produces diamonds.

The quarry uses the cumulative gravel recipe. The Advanced Refinery, including belt and companion hosts, uses its highest fitted tier with a matching recipe. Existing bay identities stay stable while Gold and Diamond are appended. Updated item and mounted-screen art, JEI batch displays, active-tier controls, crafting discoveries, quest guidance, and the progression audit. Alternate sand/washing machine routes retain their existing processing recipes.

**Evidence.** Source checkpoint `1b5d8342c011f2510387e90cdab6f5d6a41fa595`; see the [complete bounded receipt](../evidence/cumulative-meshes/README.md). All 31 distinct selected native cases passed across two pinned client builds, including all eighteen hand feed/tier combinations, exact crafting costs, legacy four-to-six-bay migration, portable hosts, blocked output, packing/reload, and completed-product export. Four cases were intentionally repeated. The first saved-bay run failed because its synthetic player had no network channel; the fixture correction retained the real interaction and assertions, and all five new machine cases then passed. The original failure remains in the receipt.

Authoring, cumulative-data, asset regeneration, and quest checks passed. The final native UI shows six labeled bays with Diamond active, and both Diamond JEI pages show all eleven result entries and chances without clipping. The clean release build succeeded; all 1,952 packaged demo resources match source, test code/structure is excluded, and all 1,033 production classes match the final test build byte for byte. `release.json` records the local 0.40.0 JAR and SHA-256 `17f16eb1b0aa5a8976fc70c93ecc8416d34f8ab6c359ac8a3b27b791cb9df0d5`. The baseline version string was retained; this is not a separately published release.

**Delivery and remaining scope.** Implemented and tested locally on `lumina/cumulative-meshes-20261214`; the owner subsequently authorized publication, approval, and merging through a pull request on December 14. The PR records its delivery outcome. The source/build and archive checks do not claim a full-suite run, a continuous survival playthrough, launch of the packaged JAR, or installation in the owner's client. Longer playtesting should assess the feel of the new cumulative resource rates.

## December 14, 2026 · Keep the removed belt on the inventory cursor

Hotfix [#96](https://github.com/zekenaulty/Coppermine/issues/96) allows a valid pickup of the worn belt.
A belt-hosted screen transitions to ordinary Minecraft inventory with that belt on the cursor. An
independent placed station stays open, rebuilds its controls, returns the lower pane to player inventory,
and hides Belt when unequipped. Native pickup restrictions and the belt's contents and upgrades remain
part of the operation; delayed actions revalidate the original owner, menu and cursor.

Defer portable cleanup until the native click finishes. Flush the workshop, preserve the extracted
cursor through native server cleanup, synchronize the ordinary inventory, then bundle client Close and
reopen so no world-screen tick interrupts the visit. Widget rebuilding at a placed station does not
remove its menu. Vanilla already guards the first release on a newly constructed container screen.

All **19 selected native GameTests passed**: six new transition cases and thirteen existing embedded
cases. The [native receipt](../evidence/belt-cursor-inventory/native-tests.json) records every method and
outcome against the [tested source](../evidence/belt-cursor-inventory/source.json).

The [client receipt](../evidence/belt-cursor-inventory/client-receipt.json) records ten captures from
native input at a placed table and an E-opened belt-hosted table. Both preserve the removed belt on the
client and server cursors through mouse press and release, without nearby drops. The placed table keeps
the same menu and stock; its lower Belt button disappears and returns after re-equipping. The portable
case opens ordinary inventory, then preserves the exact belt through storage, Save and Quit, and
reopening the same world. Its full serialized item, all player inventory and accessories match before
and after reload, including 75,000 iron ingots, 91 diamonds, 128 planks, nine crafters, Toolmaking and
Mechanical Crafting modules, and refinery state. The evidence overview includes lossless screenshots.

The [release build](../evidence/belt-cursor-inventory/release-build.json) passed with the tested source
hashes intact and testmod classes excluded from the ordinary JAR. See the
[evidence overview](../evidence/belt-cursor-inventory/README.md) for exact qualification boundaries.
These are focused integrated-client checks, not a full repository suite, extended multiplayer
qualification, launch of the packaged JAR or installation in the player's instance.

## December 14, 2026 · Consolidate station inventory and navigation

[PR97](https://github.com/zekenaulty/Coppermine/pull/97) fixes freshly crafted furnaces and empty Project
Tables being rejected from belt stock or intercepted by Transfer. Empty native container components
are distinguished from actual cargo. Empty supported carriers enter supplies on shift-click and can
still be deliberately docked for export; loaded cargo and protected identities retain their restrictions.
Fresh or cosmetic-only golems remain ordinary supplies.

One server-owned navigation model now supplies the same destinations and order across each host's
Workbench, Equipment, Reserves and machine views. Fitted belts open directly into Workbench. Duplicate
lower Belt storage is suppressed when that exact stock is already visible above; ordinary inventory
and worn gear remain available. Filters, Equipment and refinery views retain the lower Belt tab.
The passive Upgrades card and redundant Omni Open Work Belt action are removed. Belt controls expose
their real magnet, power and fluid functions, while Smelt groups Trays and Kiln bay. The rail clears
FTB's live sidebar and the normal mechanical grid now fits its entire hotbar.

Concurrent [PR98](https://github.com/zekenaulty/Coppermine/pull/98) was integrated before final native
verification. Its exact removed-belt cursor handoff, placed-station widget rebuild, native equipment
checks and held-host protections remain intact. The user's apparent JEI grid-size report was withdrawn
after identifying the wrong station; no crafting-grid detection or recipe-transfer fix is attributed
to this pass.

The [evidence overview](../evidence/station-ui-consolidation/README.md) records **17 distinct native
scenarios with passing runs**, including **nine merge-affected cases on the final combined source**.
One initial test expectation was corrected from a lower-cell single withdrawal to the upper drawer's
existing half-stack behavior; its failed receipt and successful rerun are both preserved. Eleven final
client assertions cover actual press/release across the portable inventory transition, placed-table
removal and re-equipping, exact belt serialization, cursor conservation and the corrected layouts.

The ordinary clean release build passed in 33 seconds with no testmod classes or resources packaged.
Source and artifact identities are in the release receipt. The full mechanical-grid view still needs
more than a 320×240 logical viewport; 427×267 was visually and interactively verified. These are focused
native checks in a disposable supplied world, not a complete suite or installation in the player's client.

## December 14, 2026 · Each living pistol remembers its opponents

[PR #101](https://github.com/zekenaulty/Coppermine/pull/101), for
[issue #100](https://github.com/zekenaulty/Coppermine/issues/100), adds independent
[slaying mastery](../pistol-slaying.md) to each persistent flintlock. Confirmed direct
kills develop separate mob-type records: ten ranks at triangular kill thresholds,
with 2% damage per rank and a 20% cap. Tooltip summaries, Shift detail, rank notices
and `/copperline pistol` expose progress. General pistol rank and the player's
Combat/Marksmanship continue under their existing rules.

The feature uses two new production classes and its own item/projectile data. It
preserves the firing pistol's identity and component history, including native
repair, investment and fittings. Existing firearm, projectile, metal, ammunition,
model and recipe implementation files remain available for concurrent weapon work;
new ammunition participates through the documented firing-provenance contract.
Enderman targeting, headshots and the Omni-Tool are outside this change.

[Verification](../evidence/pistol-slaying/README.md): **30 focused native GameTests
passed** (12 new mastery cases and 18 existing pistol/skill regressions). Actual
native loading/firing earned one Husk rank, retained after a clean save/reopen with
the same gun UUID. The fully fitted, nine-species inspection tooltip and clickable
ledger pagination were checked at 427×267 logical resolution. The ordinary release
build passed; all 1,075 production classes match the final tested compilation, with
no testmod classes/resources packaged. These checks use a disposable supplied QA
world and do not establish long-term Survival balance or install the build for the player.

## December 14, 2026 · Personal endless monster arenas

[Issue #103](https://github.com/zekenaulty/Coppermine/issues/103) adds
`/copperline monster arena` and `/copperline home arena`: a permanent personal
battle hall, independent of team homes, with endless escalating waves. The first
wave begins after ten seconds; completed waves have a five-second rest. Counts
grow from four to a bounded 24 monsters, while health, direct damage and the enemy
pool increase. Creepers, terrain-changing enemies and untracked summoners are
excluded. A wave HUD and best-completed-wave record expose progress.

Lethal defeat preserves the actual player and current inventory, XP, skills and
equipment progression, then returns to the exact departure dimension, position
and facing. Ammunition and durability spent remain spent; progress earned remains
earned. Native menu cleanup captures only actual overflow into persistent recovery,
including full-inventory cursor/input cases, without copying synthetic previews.
Interrupted saves and reconnects return safely; the same arena home remains for
the next attempt. [The player guide](../monster-arena.md) documents commands,
initial balance values and fallback behavior.

The concurrent Underworks/Proving Ground changes were merged from main before
final verification. All **24 focused native GameTests passed** again on the
combined source: 18 new arena/inventory cases and six existing travel, Proving
Ground and pistol regressions. The [native client record](../evidence/monster-arena/arena-native-review.json)
also verifies one actual belt-paid projectile kill, newly earned Zombie mastery,
exact defeat return, active-run save/quit/reopen, the same personal home and
voluntary return. Inventory/accessory hashes, all three vanilla XP fields and
earned pistol/skill data match across the returns. Supplied/admin setup is
explicit in the evidence; the remaining wave-one kills and lethal event were
command-assisted.

The ordinary release build passed in 28 seconds. All 1,102 production classes
match the final native compilation and the JAR; testmod content is excluded.
[Evidence and screenshots](../evidence/monster-arena/README.md) record exact
source/artifact identities and scope. This is focused native verification and
bounded client review, not long Survival balance testing or installation in the
player's instance. Existing firearm, ammunition, armor, recipe and skill
implementation files are unchanged.

## December 14, 2026 · Server-owned arena and Hub claims

[Issue #105](https://github.com/zekenaulty/Coppermine/issues/105) adds automatic
FTB protection through one genuine server team named **Copperline Server**.
The public Hub's 36 chunks are claimed at server startup, including existing
saves. Each personal arena's 16 chunks are claimed before construction and on
later entries. Personal arena identity, ordinary team membership, claim
allowances and force-loading remain independent of the protected land owner.

Private block/entity permissions, explosion terrain protection and mob-griefing
settings supplement the Hub's existing native guards. Narrow public Hub actions
retain gates, manual reading, assay information and copper/Omni hydraulic
inspection without opening unrelated private claims. Arena combat, item use,
loot/XP and the existing defeat return remain usable. Foreign claims are
preserved, and interrupted partial claims roll back their new ownership and
client map updates. [The guide](../server-claims.md) documents persistence,
repair cadence and administrative controls.

The [verification record](../evidence/server-claims/README.md) contains **19
distinct focused native checks with passing results**, including two final
affected reruns after integrating the new Underworks stairs/caverns. The full
flintlock metal/ammunition/fitting work was also integrated before verification.
One initial melee fixture omitted normal equipment/cooldown ticking; its failed
receipt and corrected passing run are preserved. No protection production
change was needed for that fixture.

Actual Survival input confirmed that protected arena masonry resists mining
and placement while an aimed pistol still reloads and fires for one paid round.
A clean same-world save/reopen retained all 52 Hub/arena claim coordinates,
original timestamps and the same server-team file. The ordinary release build
passed in 23 seconds; all 1,111 production classes and 2,096 processed resources
match the final native build and JAR, with testmod content excluded. These are
bounded native checks and client observations in disposable saves, not long
Survival balance testing or an installation into the player's instance.

## December 17, 2026 · Custom dimensions and focused runs in the headless GameTest server

Vanilla `GameTestServer` bakes its flat world against an empty dimension registry, so the monster arena, Proving Ground, dungeon and Wilds dimensions never loaded there. The 21 arena lifecycle and protection tests failed headless and only passed through `/test run` in a client. A test-only mixin ([GameTestServerMixin](../../demo/src/testmixin/java/dev/mycraft/copperline/testmixin/GameTestServerMixin.java)) now bakes against the datapack dimensions, as a dedicated server does. `-PcopperTests` builds list it in `neoforge.mods.toml`; release builds never contain it. World presets and Hub homes are still not datapack dimensions, so their arrivals still need the exported-server trial.

Two arena fixtures needed adjusting once the whole batch ran together rather than one `/test run` at a time:
- A real login makes FTB Chunks sync every player in the level. Fixture players from other concurrent tests never joined an FTB team, so the login test now runs in its own batch.
- The headless server has no simulation distance around fixture players, so the protection tests force-load the two arena chunks they wait on and release them on close.

`-PgameTests=word,word` runs only the tests whose name or batch contains one of the words, which turns a three-minute suite into a run of under a minute. For example: `gradlew.bat --offline --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests -PgameTests=arena,hydraulicplans runGameTestServer`.

Tests that drive a menu directly must set `player.containerMenu = menu`. Since December 14 the Project Table ignores clicks from a player who does not have it open. An open Project Table relearns its viewer's fabrication knowledge once per server tick. A test that records a lesson and crafts in the same tick sees the old plan, so wait one tick between them.

## December 28, 2026 · Ocean World seabed

Ocean World and the Hub’s ocean home already had the Deep Ocean biome. New chunks now get rolling sand, gravel and stone beds with kelp and seagrass. The original preset layers still identify the world, and the general feature switch stays off so the home world keeps its existing ore and structure rules.

On Coppermine 0.41.0, the first village checks the entire construction area for changed blocks. The ocean generator leaves the required water clear, including room for kelp to grow. Home previews compare each destination chunk against the original flat layers or the seeded seabed. A changed block can still prevent a preview. The [world guide](../world-starts.md) explains where to find the new terrain.
