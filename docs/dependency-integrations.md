# Dependency Integrations

> **Policy (#393 owner decision):** Retain the full curated dependency stack — including Create, Curios, the FTB mods, JEI, Inventory Tweaks ReFoxed, Jade, and Lootr. The research and minimal server boots recorded here are **diagnostic evidence only**. No dependency removal, standalone conversion, belt replacement, or no-Create implementation is authorized. **JourneyMap** (#394) is approved as an addition alongside FTB Chunks and FTB Teams, not as a replacement.

This document is the maintained integration reference for **Create: Coppermine 0.41.0** (Minecraft Java **1.21.1**, NeoForge **21.1.268**). It records what connects where, which integrations are required or optional by side, which risks apply to saves and progression, and how to verify dependency changes. For the player-facing mod list, see [installed-mods.md](installed-mods.md).

## Audited Revision & Provenance

- **Issue & research origin**: [#393](https://github.com/zekenaulty/Coppermine/issues/393), transferring the [original research report](https://github.com/zekenaulty/Coppermine/issues/393#issuecomment-7951964644) (originally audited and probed on `35e413dd`).
- **Owner clarification**: [#393 comment 7952830303](https://github.com/zekenaulty/Coppermine/issues/393#issuecomment-7952830303) (retain existing dependencies, document integration points, add maintenance rule).
- **Audited `main` revision**: `84795d0a57ec44e25f33356a6c459a7036d130b4` (`84795d0`, immediately after PR #403 merged).
- **Locked sources**: [pack.lock.json](../pack.lock.json), [coppermine/pack.json](../coppermine/pack.json), [coppermine/mods.lock.json](../coppermine/mods.lock.json) (17 external JARs plus 4 embedded JarInJar libraries).

### Deltas reconciled since `35e413dd`

- **Mixins**: `coppermine.mixins.json` grew from 32 to **35 common** + 3 client (**38 total**) with `#379`'s `CompressedFuelMixin`, `CompressedFuelMenuMixin`, and `CompressedFuelSpillMixin` (vanilla furnace targets). `coppermine.gametest.mixins.json` (test-only, excluded from release JAR) added `BenchmarkRulesMixin` (`#395`).
- **Code & integration counts**: Main Java sources moved from 679 to **686** files; `SolarThermalContent.java` added a guarded `ftbteams` check (`ModList.get().isLoaded("ftbteams")`); JEI plugin count is verified as **13** `@JeiPlugin` classes (16 main Java files referencing `mezz.jei.` including `ProjectTableInventoryClient` and 2 `@Pseudo` mixins).
- **Recipes, profiles & quests**: Base `coppermine` recipes moved from 378 to **379** (**169** referencing `create:`), industrial profile files stand at **60** (**56** referencing `create:`), `#268` moved Compound Gearboxes into `coppermine:integration/compound_gearbox*` with the `hydraulics/gear_train` lesson (`GearTrain.java`), `#399` added `recipe/industry/ceramic_seal_bulk.json`, and `#403` switched `CopperlineJEI.shelf()` to lazy `Supplier<List<Component>>` evaluation with active-mode tooltips (`14` chapters, `98` native journal entries, `154` generated quest files).
- **Diagnostic probes**: The isolated server probes below were executed on `35e413dd` and have **not** been re-run on `84795d0`.

## Loader Metadata, Mixins & Build Wiring

- **Declared loader dependencies** (`coppermine/src/main/resources/META-INF/neoforge.mods.toml`):
  - `required` BOTH: `neoforge [21.1.268,21.2)`, `minecraft [1.21.1]`, `create [6.0.10,6.1)`, `ftbchunks [2101.1.24,2102)` (`ordering="AFTER"`).
  - `required` CLIENT: `invtweaks [1.21.1-1.4.0]` (`ordering="AFTER"`).
  - `optional` BOTH: `curios [9.6.1,10)` (`ordering="AFTER"`).
- **Enum extension**: `coppermine/src/main/resources/META-INF/flintlock-enum-extensions.json` (`HumanoidModel$ArmPose` -> `COPPERMINE_FLINTLOCK`).
- **Mixin configs**:
  - `coppermine/src/main/resources/coppermine.mixins.json` (`required: true`): 35 common + 3 client = 38 mixins — **12 non-`@Pseudo` Create mixins**, **5 `@Pseudo` optional mixins** (`RefoxedTableSortGuard`, `CountedDrawerJeiRollback`, `QuestRewardBeltMixin`, `QuestItemBeltMixin`, `QuestInventoryBeltMixin`), and **21 vanilla/NeoForge mixins**.
  - `coppermine/src/main/resources/coppermine.sorting.mixins.json` (`required: true`): 3 client mixins — **2 non-`@Pseudo` ReFoxed mixins** (`RefoxedSortAccess`, `ProjectTableRefoxedScreenMixin`) + **1 `@Pseudo` JEI mixin** (`CountedDrawerJeiAvailability`).
  - `coppermine/src/testmod/resources/coppermine.gametest.mixins.json` (test-only, excluded from release JAR): `GameTestServerMixin`, `BenchmarkRulesMixin`.
- **Gradle & packaging**:
  - `gradle/guidance.gradle` unpacks Create's JarInJar APIs (`unpackCopperlineCompileApis`), puts `create`, `ftbchunks`, `ftblibrary`, `ftbteams`, `invtweaks`, `jade`, `jei`, and `curios` on main `compileOnly`, adds `ftbquests`, `architectury`, and `ftbultimine` only under `-PcopperTests`, supports `-PcopperNoCurios` on `runtimeOnly`, and stages `coppermine/overrides/config/defaultoptions/` and `coppermine/overrides/config/invtweaks-client.toml` (client-only).
  - `scripts/guidance.py` (`verify_runtime`) requires the `create` dependency in the built JAR metadata.
  - `scripts/check_demo_export.py` verifies `config/ftbquests/quests/`, `config/invtweaks-client.toml`, and `config/defaultoptions/{keybindings,options}.txt` in the exported pack archive.
- **Networking**: All **15** `RegisterPayloadHandlersEvent` registries in `coppermine/src/main/java` use pure NeoForge payloads (`BeltContent.java`, `ChopperContent.java`, `CompanionMenu.java`, `ConduitContent.java`, `CoordinatorContent.java`, `FlightHarness.java`, `FlintlockContent.java`, `GardenContent.java`, `GolemContent.java`, `IndustrialProfile.java`, `OmniAttachments.java`, `PrecisionContent.java`, `ProjectTableContent.java`, `SurveyContent.java`, and `worldedit/common/network/WorldEditNetwork.java`). Zero Architectury, FTB, or JEI networking dependencies.

## Dependency Integration Matrix

All 17 locked JARs from `coppermine/mods.lock.json`, plus 4 embedded JarInJar libraries and the approved-but-not-yet-locked JourneyMap addition (`#394`):

| Mod / Library | Pinned Version | Purpose | Relationship | Status by Side (Declared / Effective) | Key Integration Points |
| --- | --- | --- | --- | --- | --- |
| `create` | `6.0.10` | Mechanical power, kinetics, processing recipes, wrenching, casings | Direct | Required `BOTH` (`neoforge.mods.toml`, `scripts/guidance.py`) | 120 `com.simibubi.create` Java files (121 incl. Catnip/Flywheel/Ponder), 12 non-`@Pseudo` mixins, 169/379 base recipes, 6 `data/create/recipe/*` overrides, 2 `data/create/tags/block/*` tags, 56/60 profile files, 47/119 `.nbt` structures |
| `flywheel` | `1.0.6` | Instanced kinetic/machine rendering | Embedded (JarInJar in `create`) | Required `CLIENT` (via Create) | 4 client Java files (`CompoundGearboxClient`, `MachineDetailClient`, `PowerClient`, `WaterMillClient`) |
| `ponder` | `1.0.82+mc1.21.1` | Interactive Create demonstrations | Embedded (JarInJar in `create`) | Required `BOTH` (via Create; client usage) | `client/VillagePonder.java` (`@EventBusSubscriber` `Dist.CLIENT`) |
| `Registrate` | `1.3.0+67` | Create registration library | Embedded (JarInJar in `create`) | Build / transitive `BOTH` | Unpacked by `unpackCopperlineCompileApis` in `gradle/guidance.gradle` |
| `ftbchunks` | `2101.1.24` | Chunk claiming, protection, map, force-loading | Direct | Required `BOTH` (`neoforge.mods.toml`) | 11 Java files (`Copperline.canUse`, `IntegrationContent.mayModify`, `StationEndpoint.canAccess`, `DungeonContent`, `ServerClaims`, `HomeClaimTransfer`, `HomeClone`, `NearbyVillages`, `NearbyWildsHomes`, `VillageLandfall`, `WildsHomestead`) |
| `ftbteams` | `2101.1.12` | Team membership for claims, homes, quests, solar access | Direct / transitive of `ftbchunks` | Effective required `BOTH` (via `ftbchunks`) | 8 Java files (`HomeClaimTransfer`, `HomeRelocation`, `HubContent`, `NearbyVillages`, `NearbyWildsHomes`, `OfflineHomeRespawns`, `ServerClaims`, `SolarThermalContent`) |
| `ftblibrary` | `2101.1.40` | Shared FTB math, colors, sidebar UI | Direct / transitive of FTB mods | Effective required `BOTH` (via FTB mods) | 9 server files (`ChunkDimPos`, `Color4I`) + 3 client string class-name checks (`SidebarGroupGuiButton` in `CompanionScreen`, `ConduitScreen`, `StationNavigation`) |
| `architectury` | `13.0.12` | Shared API required by FTB mods | Transitive of FTB mods | Effective required `BOTH` (via FTB mods) | 0 imports in `src/main`; `compileOnly` in `testmod` (`-PcopperTests`, 14 GameTests) |
| `invtweaks` (ReFoxed) | `1.21.1-1.4.0` | Inventory sorting & JEI key focus helper | Direct | Required `CLIENT` (`neoforge.mods.toml`); server `@Pseudo` | 2 non-`@Pseudo` client mixins in `coppermine.sorting.mixins.json`, 1 server `@Pseudo` (`RefoxedTableSortGuard`), 6 client Java files, `coppermine/overrides/config/invtweaks-client.toml` |
| `curios` | `9.6.1+1.21.1` | Accessory slots (back, belt, charm, feet) | Direct | Optional `BOTH` (`neoforge.mods.toml`, `-PcopperNoCurios`) | 5 Java files (`EquipmentCurios`, `PlaytestEquipment`, `ProjectTableInventoryReturn`, `StationPlayerCurios`, `client/ProjectTableInventoryClient`), 4 tags under `coppermine/src/main/resources/data/curios/tags/item/` |
| `jei` | `19.76.1.484` | Recipe lookup, Supply Shelf, counted-drawer transfer | Direct | Optional `BOTH` (server-verified absent in Probe 2) | 13 `@JeiPlugin` classes, `client/ProjectTableInventoryClient`, 2 `@Pseudo` mixins (`CountedDrawerJeiRollback`, `CountedDrawerJeiAvailability`) |
| `mezz_config` | `0.7.1` | Configuration backend for JEI | Transitive of `jei` | Optional `BOTH` (with JEI) | 0 imports; `ExplorationSites.java:57` only checks path `mezz_config/server-id.txt` as a legacy archive marker |
| `ftbquests` | `2101.1.39` | Guided quest book & claimable rewards | Direct | Optional `BOTH` (server-verified absent in Probe 2) | 0 imports in `src/main`; 3 `@Pseudo` mixins (`QuestRewardBeltMixin`, `QuestItemBeltMixin`, `QuestInventoryBeltMixin`); `scripts/quests.py` compiles `coppermine/content/chapters/` into `coppermine/overrides/config/ftbquests/quests/` (outside JAR) and `journal.json` (inside JAR) |
| `jade` | `15.10.6+neoforge` | Block/entity crosshair tooltip plugin | Direct | Optional `CLIENT`/`BOTH` (server-verified absent in Probe 2) | 1 `@WailaPlugin` (`compat/CopperlineJade.java`), `jade.coppermine.*` lang keys, default keybind in `coppermine/overrides/config/defaultoptions/keybindings.txt` |
| `lootr` | `1.21.1-1.11.38.127` | Per-player vault loot containers | Direct | Optional `BOTH` (server-verified absent in Probe 2) | 0 imports; `SurveyVault.java:166` checks `ModList.get().isLoaded("lootr")` (rolls vanilla chest loot if absent); `ProvingGroundTemplates.java:246-248` maps `lootr:*` strings to vanilla blocks |
| `ftbultimine` | `2101.1.15` | Multi-block mining with preview | Direct | Optional `BOTH` (server-verified absent in Probe 2) | 0 imports in `src/main` (`compileOnly` in `testmod`, 4 GameTests); 1 optional tag `coppermine/src/main/resources/data/ftbultimine/tags/block/excluded_blocks.json` |
| `controlling` | `19.0.7` | Key-binding search & conflict UI | Direct (pack convenience) | Optional `CLIENT` | 0 code, data, or config references |
| `searchables` | `1.0.2` | Search support for Controlling | Transitive of `controlling` | Optional `CLIENT` | 0 references |
| `defaultoptions` | `21.1.8` | Seeds initial client options & keybindings | Direct (pack convenience) | Optional `BOTH` | `coppermine/overrides/config/defaultoptions/keybindings.txt` and `options.txt`; 0 Java references (`gradle/guidance.gradle`, `scripts/check_demo_export.py`) |
| `balm` | `21.0.68` | Shared library for Default Options | Transitive of `defaultoptions` | Optional `BOTH` | 0 references |
| `kuma_api` | `21.0.8+1.21` | Input bindings for Balm | Embedded (JarInJar in `balm`) | Optional `BOTH` (with Balm) | 0 references |
| *`journeymap` (planned, #394)* | *TBD (not yet locked)* | *Player navigation & underground cave map* | *Planned direct addition* | *Not yet installed* | *Approved alongside FTB Chunks/Teams (#394); update lock, matrix, and client checks in the implementation PR* |

### Per-Integration Notes

- **Create ecosystem (`create`, `flywheel`, `ponder`, `Registrate`)**: Deeply integrated across kinetic subclasses, `12` non-`@Pseudo` Create mixins (`CasingMasteryMixin`, `CobbleforgeDrillMixin`, `CobbleforgeMovingDrillMixin`, `FanDepotMixin`, `HandCrankSkillMixin`, `HydraulicBatchMixin`, `KineticNetworkAccess`, `MiningBasinProofMixin`, `QuarryCrusherMixin`, `QuarryMillMixin`, `WorksSawMixin`, `WorksMillMixin`), `8` Catnip-using files (incl. `AbstractMechanicalGolemBlock.java`, `HydraulicCommission.java`, and renderers), `6` `data/create/recipe/*` overrides (`crushing/{gravel,netherrack}.json`, `milling/{cobblestone,gravel}.json`, `splashing/{gravel,sand}.json`), `2` `data/create/tags/block/*` tags (`non_movable.json`, `wrench_pickup.json`), and `60` industrial-profile JSONs (`easy`: 16 [14 ref `create:`, 0 `create/*` overrides]; `expert`: 22 [21 ref `create:`, 4 `create/*` overrides]; `extreme`: 22 [21 ref `create:`, 4 `create/*` overrides]).
- **FTB Chunks, Teams, Library & Architectury**: `Copperline.canUse` (`L204`), `IntegrationContent.mayModify` (`L56`), and `StationEndpoint.canAccess` (`L37`) call FTB Chunks directly. `HubContent` (`L257, L272`), `NearbyVillages`, `NearbyWildsHomes`, `ServerClaims`, and `SolarThermalContent` (`L263-264`) guard `ftbteams` calls with `ModList.get().isLoaded("ftbteams")`, while `ServerClaims`, `OfflineHomeRespawns`, `NearbyVillages`, and `NearbyWildsHomes` also retain direct imports (including `@EventBusSubscriber` classes). `Journal.java:53` instructs players to use the FTB map (`M`, then `C`) to claim and force-load far station chunks.
- **Inventory Tweaks ReFoxed (`invtweaks`)**: `coppermine.sorting.mixins.json` targets `invtweaks.events.ClientEvents` without `@Pseudo`. Client sorting screens (`SortShortcut`, `ProjectTableInventoryClient`, `StationInventoryScreen`, `StationPlayerInventoryUi`, `CompanionScreen`, `ConduitScreen`, `TieredStorageScreen`) route drawer, Work Belt and tiered chest/barrel sorting natively while suppressing/repositioning ReFoxed buttons (the tiered storage screen hides ReFoxed's container button because it would sort only the scrolled-in rows); `ProjectTableInventoryClient` also reads `ClientEvents.isJEIKeyboardActive()`.
- **Curios API (`curios`)**: `BeltContent`, `EquipmentContent`, `EquippedWorkpiece`, `PlaytestEquipment`, `ProjectTableInventoryReturn`, `StationPlayerInventory`, and `client/ProjectTableInventoryClient` guard runtime calls with `ModList.get().isLoaded("curios")`. Item tags live in `coppermine/src/main/resources/data/curios/tags/item/{back,belt,charm,feet}.json`.
- **JEI & MezzConfig (`jei`, `mezz_config`)**: 13 `@JeiPlugin` classes (`AssemblyGolemJEI`, `ConduitJEI`, `CoordinatorJEI`, `CopperlineJEI`, `CrucibleDrillingJEI`, `IntegrationJEI`, `LegacyFieldBagJEI`, `MobileGolemJEI`, `PrecisionJEI`, `ProcessGolemJEI`, `ProjectTableJEI`, `SiftingJEI`, `ToolmakingJEI`) expose custom machines, sifting, integration plans, and Ada's Supply Shelf (lazily synced from `IndustrialProfile.client()` since `#403`). Two `@Pseudo` mixins protect counted-drawer transfer rollback and availability.
- **FTB Quests (`ftbquests`)**: No Java imports in `src/main`. Three `@Pseudo` mixins route quest rewards and item detection through the equipped Work Belt. Build-time compiler `scripts/quests.py` compiles approved chapter JSONs (`coppermine/content/chapters/`) into `coppermine/overrides/config/ftbquests/quests/` (outside the JAR) and `coppermine/src/main/resources/data/coppermine/copperline/journal.json` (inside the JAR). `Journal.java:67-68` and `Copperline.java:522` reference the quest book in player-facing text.
- **Jade, Lootr, FTB Ultimine & Pack-Convenience Mods**: All optional at runtime. `CopperlineJade` adds crosshair info; `SurveyVault.java:166` falls back to vanilla chest loot without Lootr; `StorageUpgrade` (#392) refuses any container still holding a loot table and accepts only plain vanilla chests and barrels, so Lootr containers are never upgraded; `ftbultimine` has only `excluded_blocks.json` in `src/main` resources (`testmod` tests real connected harvests); `controlling`, `searchables`, `defaultoptions`, `balm`, and `kuma_api` carry zero Java coupling.
- **Planned JourneyMap (`#394`)**: Owner approved adding JourneyMap alongside FTB Chunks and FTB Teams (keeping claiming, protection, and force-loading on FTB). When `#394` lands, lock its exact NeoForge 1.21.1 version in `coppermine/mods.lock.json`, add it here and to [installed-mods.md](installed-mods.md), and verify single minimap, non-conflicting keybinds, cave-layer elevation tracking across dimension travel/reconnects, and claim/force-load behavior in a real client.

## Native Progression Gates vs. Quest Book Layer

Essential progression triggers and unlocks live natively in Java and vanilla advancements inside the mod JAR, independent of FTB Quests:

| Subsystem | Gameplay Event (Java) | Native Advancement(s) | Consumers |
| --- | --- | --- | --- |
| Project Table | `ProjectTableMenu` pin | `field/project_table` | `Journal`, `MiningShop` |
| Kiln & Age II | `Copperline.armKiln`/`tickKiln`, `register` | `field/kiln`, `field/origin`, `field/survey` -> `field/age_two` | `IntegrationPlan.Mastery.KILN`, `SURVEY`, `MiningShop` |
| Copperline Freight | `Copperline.press`, `tune`, `dispatch` | `resonance/{pressed,tuned,delivery,return_freight,interworld_freight}`, `assay/{sample_delivered,quarry_postage}` | `Mastery.PRESS`/`RETURN`, `PassengerService`, `StationEntry`, `MiningShop` |
| Hydraulics & Gear Train | `HydraulicCommission.inspect`, `GearTrain` | `hydraulics/{first_turn,field_work,gear_train,geared_line,heavy_line}` | `Mastery.GEARED`/`HEAVY`, Compound Gearbox plans (`#268`), `MiningShop` |
| Fanworks | `FanCommission.read` | `fanworks/{water_trial,lava_trial}` | `Mastery.WASH`/`BLAST`, `MiningShop` |
| Quarry & Works | `RefinerCommission.read`, `WorksCommission.complete` | `quarry/{mill_trial,roll_trial,crusher_grit,quarry_fines}` | `Mastery.MILL`/`ROLLS`/`CRUSHER_GRIT`/`QUARRY_FINES`, `WorksCommission.qualified` |
| Solar & Golems | `SolarHeatReceiverEntity`, `SolarHearthEntity`, `SolarThermalPanelBlock`, `IntegrationPlan` receipts | `quarry/solar_kindled`, `quarry/made_*` | `Mastery.SOLAR`, `Mastery.GOLEMWORK`, `MiningShop` |
| Skills / Villages / Underworks / End | `HandSifting`, `StoneCrucibleEntity`, `MiningProof`, `ShopDiscovery`, `VillageCommissions`, `VillageIndustry`, `DungeonProgress`, `EndJourney`, `PowerQuests` | `assay/*`, `shop/discovered/*`, `village/*`, `village_industry/*`, `underworks/*`, `journey/*`, `power/*` | `SkillTrees`, `MiningShop`, `Journal`, `Postmark` |

FTB Quests supplies the guided UI and `22` distinct reward items defined in `coppermine/schema/rewards.json`: `19` are ordinary vanilla/Create/Coppermine parts; `coppermine:survey_compass` has a native recipe (`coppermine/src/main/resources/data/coppermine/recipe/integration/survey_compass.json`); the remaining critical rewards are `2 × create:crushing_wheel` (`assay.wheel_commission`) and `minecraft:redstone` (`resonance.first_fares`, `quarryworks.lamp_sample`), described in the conditional risk below.

## Progression, Save & Protection Risks

1. **Existing-save registry loss (CRITICAL — Create & conditional kinetic registrations)**: Never remove Create from an existing Coppermine save. Dropping Create or any Create-extending Coppermine block/item registration permanently deletes those blocks and items from chunk palettes, inventories, counted drawers, packed workshops, and Work Belts.
2. **Claim protection, arena/hold refusal & team ownership (`ftbchunks`, `ftbteams`)**:
   - `Copperline.canUse`, `IntegrationContent.mayModify`, and `StationEndpoint.canAccess` call FTB Chunks directly; `ServerClaims` protects Hub and Monster Arena.
   - `MonsterArena.java:153` refuses entry (`protection_unavailable`) whenever `ServerClaims.protect(...)` returns `false`; `DungeonContent.java:119-121` refuses Underworks Hold entry without FTB claim data.
   - Without `ftbteams`, `HubContent` falls back from team UUID to `player.getUUID()` (`HubContent.java:257, 272`), and `SolarThermalContent.java:263-264` falls back to owner-only access. Adding or removing FTB Teams on an existing world shifts ownership keys and must be treated as a migration risk.
   - Hub already enforces `HubContent.guarded(player, level)` (`HubContent.java:404`) independently of FTB Chunks.
   - Losing FTB Chunks also removes player chunk force-loading (`M` -> `C`) for distant stations and unattended automation.
3. **Client sorting & JEI keyboard focus (`invtweaks`, `jei`)**: Because `coppermine.sorting.mixins.json` is `required: true` with non-`@Pseudo` `ClientEvents` mixins (and `ProjectTableInventoryClient` calls `ClientEvents.isJEIKeyboardActive()`), launching a **client** without `invtweaks` fails even if `ftbchunks` is present.
4. **Curios optionality & `Work Belt` gap (`curios`)**: `ProjectTableInventoryReturn.java:68` guards `instanceof ICuriosMenu` with `ModList.get().isLoaded("curios")`, but retains the `ICuriosMenu` import (`L19`) inside an `@EventBusSubscriber` class. Separately, `EquipmentContent.java:99` maps only `Rotor Harness` to `EquipmentSlot.CHEST`, and `BeltContent.worn(player)` (`BeltContent.java:86-89`) explicitly excludes `player.getOffhandItem()`, so holding a `Work Belt` in offhand without Curios leaves it unworn for belt hotkeys, rendering (`L93`), and the station belt tab.
5. **Conditional risk — Quest-free Extreme Redstone / Crushing Wheel bootstrap deadlock (`ftbquests` absent)**:
   - *Applies **only** when*: `ftbquests` is absent (or `assay.wheel_commission` / `resonance.first_fares` rewards are skipped) **AND** the world is a standalone **Sky Island / Ocean World / Stone Block** start **AND** industrial difficulty is **Extreme**. Does **not** affect the curated pack with FTB Quests, Overworld/Hub starts (Wilds Gate lets players mine redstone ore), or Easy/Normal/Expert (where `MiningPockets` yields redstone at Mining Rank 6/7).
   - *Root cause chain*: `ProgressionConfig.defaults(EXTREME)` (`ProgressionConfig.java:28`) sets `mineralRank = 0` (Cobbleforge drops 0 redstone); `WorldStarts.peacefulDimension()` (`WorldStarts.java:96`) suppresses natural Witch spawns; `coppermine/src/main/resources/data/coppermine/copperline/shop.json` does not sell redstone and marks `create:crushing_wheel` factory-only on Extreme; `coppermine/src/main/resources/data/coppermine/recipe/wild_gate.json` requires a compass (redstone) and `coppermine/src/main/resources/data/coppermine/recipe/dungeon_gate.json` requires amethyst; `coppermine/src/main/resources/data/coppermine/recipe/quarry_redstone.json` needs `redstone_grit` from Crushing Wheels on cobbled deepslate, while crafting Crushing Wheels requires 21 Mechanical Crafters -> Electron Tubes -> Rose Quartz (redstone). The only remaining escape hatch without FTB Quests is a village Cleric (or cured villager + Nether-crafted Brewing Stand) or village/Nether Fortress loot chests.
6. **No-Create feasibility boundary (contingency note only)**: Disabling Create would require isolating `121/686` Java files, `12` non-`@Pseudo` Create mixins, `24+` Create-extending Block/BlockEntity classes, `HubBuilder`, `47/119` `.nbt` structures, `169/379` base recipes, `56/60` profile JSONs, and `IndustrialRecipePack.verify` (`IndustrialRecipePack.java:73,116,136,141` throws `IllegalStateException` if an override lacks its base recipe). A no-Create mode could only ever apply to fresh worlds created without Create and is **not** scheduled work.

## Diagnostic Probes: Server Boot vs. Playable Progression

Two headless dedicated-server smoke probes were run on `35e413dd` using the shipped `coppermine-0.41.0.jar` (`runServer -PcopperExportRun=...`, Linux, Java 21; see [#393 report](https://github.com/zekenaulty/Coppermine/issues/393#issuecomment-7951964644)):

| Probe | Installed JARs | Observed Result (`35e413dd`) |
| --- | --- | --- |
| **Probe 1 (`create-only`)** | `coppermine-0.41.0.jar` + `create-1.21.1-6.0.10.jar` (JarInJar: `flywheel`, `ponder`) | **Aborted in FML `ModSorter`:** missing required `ftbchunks [2101.1.24,2102)`. |
| **Probe 2 (`minimal-today`)** | `coppermine-0.41.0.jar` + `create`, `ftbchunks`, `ftbteams`, `ftblibrary`, `architectury` (5 of 17 mods) | **Booted cleanly** (`Done (9.028s)!`), loaded `4,760` recipes and `2,973` advancements, created 7 dimensions; 5 server `@Pseudo` mixins skipped with expected `WARN`. |

**A clean server boot does NOT prove playable progression.** Probe 2 omits client-only mods and gameplay-layer conveniences: without `invtweaks` a client fails to load; without `ftbquests` players lose guided cards, rewards, and hit the conditional Extreme deadlock above; without `jei` players lose custom machine, sifting, integration, and Supply Shelf lookup; without `curios` the offhand `Work Belt` fails `BeltContent.worn(player)`; and without `jade`, `lootr`, `ftbultimine`, and `defaultoptions` players lose crosshair readouts, per-player vault loot, vein-mining, and seeded keybindings.

## Verification & Untested Areas

### Checks when changing dependencies, versions, mixins, or integrations

1. Update `coppermine/mods.lock.json`, `coppermine/src/main/resources/META-INF/neoforge.mods.toml`, [installed-mods.md](installed-mods.md), and this document in the same PR.
2. Run authoring & skill checks: `python3 scripts/profile_costs.py --check`, `python3 scripts/quests.py check`, `python3 scripts/agent_skills.py check`, the CI Python suite (`profile_costs_test`, `shop_pricing_test`, `materials_shop_test`, `quests_test`, `coppermine_release_test`, `publish_builds_test`, `production_benchmark_test`, `agent_skills_test`), and `art-and-assets/convert_pack_test.py`.
3. Compile main + testmod sources locally (`-Pcoppermine -PcopperTests compileJava processResources`). Run `-PcopperNoCurios` as well when changing Curios integration points.
4. Run full `Coppermine GameTests` in GitHub Actions on the PR and compare required-test counts against current `main`.
5. Run `python3 scripts/check_demo_export.py --eula-file <path>` when changing lockfiles, overrides, or pack export layout.
6. Verify client UI, rendering, keybinds, and side-specific optionality in a real Minecraft client when changing client integrations (`invtweaks`, `jei`, `curios`, `ftblibrary` sidebars, `jade`, `flywheel`, `ponder`, or future `journeymap`).

### What remains untested

- **Headless VM limits**: No graphical client probes have been run for reduced mod sets (`invtweaks`, `jei`, `curios`, `ftblibrary` `SidebarGroupGuiButton`, `jade`, `flywheel`, `ponder`).
- **Probe currency**: Probes 1 and 2 have not been re-run after `35e413dd` (no lockfile or `neoforge.mods.toml` changes occurred between `35e413dd` and `84795d0`, though `CompressedFuel*Mixin`, `#268`, `#399`, and `#403` landed).
- **Multiplayer FTB toggling**: Live save behavior when adding or removing `ftbteams` / `ftbchunks` on an existing multiplayer world has not been exercised.
- **JourneyMap (`#394`)**: Not yet added, locked, or client-tested alongside FTB Chunks and FTB Teams.
