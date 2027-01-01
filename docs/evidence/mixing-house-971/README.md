# Mixing House commissioning and load comparison

[Assignment](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8278108124) · [Upgrade comparison](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8279077674) · [Prior staged version](../mixing-house-784/README.md)

Directed local checks on the #971 Mixing branch from #978 (`9de1deb2f168`), refreshed on #979 (`270b359f3b4b`). Test and player evidence have different limits. The tests place blocks, simulate local owners, stage knowledge, drives and ingredients, and issue server menu actions. Create recipes, rotating parts, local transport, paid crafts and delivery observations tick in the world. No island progression, blind discovery, human play time or installation on a player's machine was measured.

## Compare the bill before building

The personal print retests a cold upgrade against another lot and counts physical installed parts, including the starting tile and one water source. The ordinary crank returns on upgrade. The builder in the even-tier checks places paid floors and cannot place machinery. Remaining fittings are staged. The shelf counts a floor at the Basin as its minimum. Read the **drawing** separately.

| Tier | Net installed pieces | New work on a matching previous tier |
| --- | ---: | --- |
| I | 48 | Fit a crank, small cog, Mixer and Basin in the 16-floor, 12-post, 16-slab shell. Press five iron sheets for the Whisk first. |
| II | 68 | Recover one crank. Place 21 parts including the wheel train, water, two barrels and two conduits. Teach two ports once. Add heat separately if needed. |
| III | 120 | Keep a valid floor or heater. Add 4 glass, 18 prismarine, 12 prismarine stairs, 2 shroomlights, 2 stone bricks, 6 stripped spruce, 2 waxed grates, 2 waxed cut copper and 4 matching stairs. A fresh drawing replaces one plain floor with one Solar Hearth. |
| IV | 159 | Add a Project Table, Mixer Golem, Advanced Compact drive, 12 stripped spruce, two glass, 18 prismarine and four waxed cut copper. Supply separate heat for a hot rear job. |
| V | 168 | Add a Press Golem, Advanced Compact drive, one shroomlight, two waxed grates and four waxed cut copper. Keep the same table. |

The [earlier design](../mixing-house-784/README.md) needed two Precision Funnels and two barrels at III. The commissioned line moves the barrels up to II, replaces the funnels with two ordinary conduits and needs no extra internal connections at III. Neither print includes the separate consumer, external line or its settings. An already heated and connected II needs no extra labor to do the same front job at III. The extra 52 placements do not buy speed or an additional job.

### Which costs can wait

One Solar Hearth calls for six Solar Thermal Panels, one Glowstone Core, one Solar Heat Receiver and one Insulated Thermal Cell. A cold II avoids all four subassemblies. The two panel crafts and one receiver together use three Pressure Frames and three Thermal Regulators on Expert. Extreme replaces those three frames with three Reinforced Frame Banks. The direct III drawing can still use a valid ordinary floor until heat is needed.

The following are modeled **raw input units / operations** for separate orders from empty stock. A craft can leave extras. Do not add rows as a shopping list. They exclude the gear proving run, labor at the site, travel, fuel and the parts already installed. They count recipe operations. Player time was unmeasured.

| Order | Easy | Normal | Expert | Extreme |
| --- | ---: | ---: | ---: | ---: |
| One Mixer | 13 / 18 | 13 / 18 | 13 / 18 | 13 / 18 |
| Eight conduits | 11 / 12 | 13 / 14 | 18 / 18 | 40 / 44 |
| One Solar Hearth | 54 / 35 | 61 / 48 | 85 / 75 | 142 / 138 |
| One Advanced Compact Water Mill | 108 / 256 | 115 / 266 | 124 / 281 | 130 / 291 |
| One Advanced Heavy Water Mill | 139 / 305 | 146 / 315 | 155 / 330 | 164 / 345 |

Reproduce the estimate with [the cost audit](../../../scripts/profile_costs.py) at this revision. For each profile, build `producers(recipes(root, mode))`. For the Heavy route add the locked Create 6.0.10 crafting/kinetics/large_water_wheel recipe through `step` and the heavy_water_mill and advanced_heavy_water_mill integration assembly patterns as shaped recipes. Run `expand` for one unit of each named product in its own order. Count `materials.total()` and `runs.total()`. One ordinary conduit craft already makes eight.

## Loaded deliveries

Each loaded front received eight copper and eight zinc twice. Delivery times count server ticks from stocking, with both fronts running in the same fixture. Times vary with the run.

On the #978-based Normal run with the same machines as the Ledger table below, the wheel and Advanced Heavy drive started at 8 RPM. Only the faster train added a 2× Compound Gearbox with LOW toward that drive. The V crew received its own stock and power.

| Installed front | Mixer speed and load | Ticks to 16 brass | Parallel rear output |
| --- | --- | ---: | --- |
| II wheel | 32 RPM, 128 SU | 545 | None |
| III Heavy | 64 RPM, 256 SU | 429 | None |
| II wheel again | 32 RPM, 128 SU | 539 | None |
| V Heavy | 64 RPM, 256 SU | 423 | 4 Whisks by 357 |

The first crank made two Dirt by tick 83. A separate hand-fed II kept the two metals in the cold Basin for 100 ticks. Adding heat underneath let that same portion pay. With the commissioned line, a wrong Clay block and a short charge waited. Restocking started the idle line. Drive loss, heat loss and a full barrel each held the job for correction.

At IV, a rear order for two Dirt finished while the front supplied two brass. The front heater cannot heat that table. At V, one Whisk costs five iron and two alloy. At 256 RPM a stocked four-Whisk order took 105 ticks in the linked workshop against 189 in a fully staffed refinery. The control had two Whisks when the shop finished. The shop used 3,072 SU in the crew and 128 in the front. The control's 475,136 SU includes the entire refinery, so do not assign that load to its two workers. At 64 RPM the same shop order ran alongside the loaded front. The rear Press performed 20 batches and the Mixer four. The front uses real Basin mixing. Only the linked crew gets the work bonus.

For the optional Precision Funnel order, a player-built covered return sent three brass to the rear drawer and held one in the street barrel. A further two arrived while the crew made two funnels. The older fitting and crafting comparisons are separate component controls. They still stage material handoffs. The Mixer has no fitting jig.

## What reached a player

In the first two fresh Normal superflat clients, seed 971421, 854×480 at GUI scale 2, McBotty inspected staged south-facing V shops. The fixture supplied the initial plan and camera positions. On the first site, registration preceded Survival. [Locate](locate.png) marked the rear feed. An individual paste followed by Save and Quit and rejoining left [one connection outstanding](afterreload.png). The remaining paste filed the plan. The second site registered in Survival. The [street approach](elevation-b.png) and [Basin](inside-b.png) show the backed plaque, solid posts and aisle. Using the plaque empty-handed opened the matching workshop. Both sites consumed the held plan at 2/2.

Those first two runs predate the plaque entry. The [original rear confirmation](portb.png) printed unused recipe slots. In the [menu test](../../../coppermine/src/testmod/java/dev/zythis/coppermine/MixingLedgerGameTests.java), both linked builds now enter through the owner's plaque menu for the job switch.

### Check the revised controls

Use a fresh south-facing V drawing with the shown heat, rear drives set to 64 RPM, empty barrels, an empty Basin and two bare conduits. The later two local clients staged those parts, a Survival owner and a camera facing the plaque. The following actions used real controls. McBotty supplied the clicks. The world hook injected only the stated faults and metal stock after setup. The player did not gather the inputs.

1. Use the plaque empty-handed. Open Service and select the first outstanding connection. The [Dirt preview](coldS0.png) lists each ingredient, the wait rule and the recipe change on the last paste. Confirm only that connection. Saving and rejoining on the first of these clients led straight to [the second connection](returnC.png) at 1/2. Teaching both left 2/2 and Dirt selected.
2. Choose Brass Ingots in Jobs. Check the [portion, heat and output](switchW0.png). Cancel left the ready Dirt job. Reopen, read through the last page and confirm. Both connections and the Basin changed together.
3. Stage just **Stream parts** on the rear Take face. Open [Repair face](priorS0.png). Cancel left it streaming. Confirm restored **Wait for all**. Next stage three zinc, one copper, cap 16 and Stream parts. Preview [Restore workshop defaults](customW0.png). Cancel preserved all three differences. Confirm returned both quantities to one, cap to zero and Wait for all to on.
4. Give the rear barrel exactly one copper and one zinc. Refresh Status. The [powered line](outW.png) had an empty output in the Basin and two brass at the street. A shortage on the next portion is consistent with a successful delivery.

The final client used 1280×720 and 854×480 at scale 2 for the same previews. Resizing and paging before confirmation kept the same job. This checks the English display and the server state. Independent discovery, other locales and unaided Survival remain open.

### Check a larger street barrel

In the [outlet regression](../../../coppermine/src/testmod/java/dev/zythis/coppermine/MixingOrderGameTests.java), stage a west-facing III with a Solar Hearth. Upgrade the street barrel to copper, fill all 45 slots with 64 stone each and supply a single brass portion. Before the correction, Service asked for another copper and showed no counts. Afterward the menu leads with **Free space in the street barrel** and shows two brass in the Basin and zero at the street. Inspection leaves the barrel’s saved data intact. Take out one stack of stone. Two brass arrive, 44 stacks of stone remain and the Basin clears.

The separate fitted-storage check adds one matrix and **stages** another 64 brass after production. The readout counts all 66, with the same stock revision and saved contents. Applying a lock hides the count. A separate unopened rear loot table stayed unopened during inspection. These are server checks. The client frames above use ordinary barrels.

## One paid Order Ledger, same press and external link

Build the [two lots](../../mixing-house.md#make-one-order-ledger). The comparison stages a Hearth under the II Basin or uses III as drawn. Both Mixer jobs, the Press job and the ten covered conduit line start with no intermediate stock. Use two pastes for the Mixer, seven for the Press, then select Brass Ingots and Brass Sheets. The four external arm settings come from the server conduit menu. The test supplies one copper and one zinc, a book, a tube and a mechanism. It orders one Ledger directly on the worker. Two ingots reach the Press and two sheets reach the drawer. Both shipment probes finish. The paid craft settles once with empty work surfaces, no loose items, no direct pickup and no second craft through 120 more ticks. A receipt proves the observed sequence, with no identity guarantee against intervening manual substitution.

| Industry | Heated II, Ledger tick | III, Ledger tick |
| --- | ---: | ---: |
| Easy | 601 | 600 |
| Normal | 605 | 603 |
| Expert | 603 | 597 |
| Extreme | 605 | 603 |

Separate disposable worlds. No repeatable speed or labor gain from the tier at equal equipment. In the Normal load pair the ordinary water wheel at 8 RPM spun the Mixer at 32 RPM for 128 SU. It delivered 16 brass in 545 and 539 ticks. The separately supplied Advanced Heavy at 8 RPM and 2× Compound Gearbox reached 64 RPM for 256 SU. III delivered 16 in 429 ticks. V delivered another 16 in 423 while the rear pair made four Whisks in 357.

Run `-PgameTests=mixing_orders,mixing_ledger,mixing_house` in the disposable GameTest environment. Diagnostic observers are bounded. Running both Ledger comparisons in the same batch as the load and neighboring-lot tests exhausted the observation pool. Both neighbors actually made two Dirt but one could not start its observation. The Ledger tests have their own batch. No production limit or retry changed. In a separate control the first paste correctly refused a dropped Hand Crank in the Basin. Pick it up after dismantling. The direct fixture checks the recovered crank in the owner’s inventory.

The refit assertion starts after II has paid and settled. Stage one new copper at the rear. Open the upgrade with a book, start III, count the 52 additions and stage just the new parts. Finish. The same heater, first external conduit and both barrels remained installed, along with the copper and a learned, ready brass job. No new plan was issued. The fresh III copy check separately counts one fewer plain floor and one actual Solar Hearth.

The Easy, Expert and Extreme selections used a new world each, with the requested profile selected before first server start. Add `directworkshopmix,private_mix_house` to the selector to include the direct and private Mixer checks. The staged profile file was `world/coppermine-industrial.json` with `{"schema":1,"active":"expert","history":[]}` or its Easy or Extreme equivalent. Use only a new disposable test directory. The registered Whisk and Mixer patterns were checked by crafting against the recipe manager. The first iron sheet was checked by recipe and yield. The player did not gather the ingredients. The paid linked jobs used real presses.
