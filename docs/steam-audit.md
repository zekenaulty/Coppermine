# Steam in Coppermine

[Working controls for #681](https://github.com/zekenaulty/Coppermine/issues/681) · [historical #157 design](https://github.com/zekenaulty/Coppermine/blob/9213d5e6dc25e58bff397bd25c4fdd138aa6dc68/docs/steam-audit.md)

Create’s boiler consumes a water supply and drives a shaft. The engine changes what the tank’s fluid capability does. A receiver under the tank keeps drawing heat even when the shaft has no work. Pause that receiver to save its share of the fuel.

## Run a copper press

For one press, **start at Kindled**. Four tank blocks and one Steam Engine drove the press at 64 RPM on either setting. In equal 70-tick windows the Kindled line used **62.5% less heat**. Each pressed one ingot. A second engine on a larger tank gives the extra heat somewhere to go.

![Working single-engine press](evidence/native-boiler-681/kindled-working.png)

1. Place a [Compact Reactor](compact-reactor.md) beside a Solar Heat Receiver. Wrench the receiver once from its default Seething setting to Kindled. Stack **four Create Fluid Tanks** vertically on the receiver. You can reuse an existing heat network. Nine unshaded base solar panels can supply 9 kW at full sun with no other demand. A buffer or backup buys time through cloud and night.
2. One block above the reactor put a [Coppermine Conduit](conduits.md). On its other side, level with the lowest boiler block, place a separate water tank. In the Omni Tool’s **Fluids** tab, turn on **To block** on the conduit face toward the boiler. Select the face toward the supply tank. Leave **From block** off while you cycle the extraction rate to **25 mB/t**.
3. On the **second** boiler block from the bottom, attach an engine facing out. Leave one space clear, then place a perpendicular Shaft. Check that the piston finds it. Extend the shaft sideways through a Stressometer into a Mechanical Press. Place the Depot two blocks below the press with an air gap. Put a copper ingot on the Depot.
4. For reactor heat, put a Verdant Cartridge in **Fuel** and click **Enable**. On the conduit’s supply face, turn on **From block**. Check the shaft, the load on the meter and the sheet on the Depot. At a steady 25 mB/t and 20 ticks/s, 8,000 mB lasts just 16 seconds. Refill the supply for continuous work.
5. When done, turn **From block** off to stop pumping water. Power the receiver with redstone to pause its heat demand or click **Disable** on a dedicated reactor. A cold boiler can still take water, and a dry boiler or empty Depot still costs heat. With no other loads or refills, check that the supply level and the reactor’s **Fuel** reading hold steady.

```text
Looking west. North is right. The shaft points towards you.
tank
tank
tank       engine   gap   shaft    ← meter and press extend towards you
tank                               ← conduit and water tank behind this block
receiver                           ← reactor behind this block
```

### Find the limiting part

| Installation | Receiver | Water into boiler | Each shaft | One press on each shaft |
| --- | --- | ---: | ---: | ---: |
| 1 × 1 × 4, one engine | Kindled, 9 kW | 10 mB/t | 64 RPM | 512 / 16,384 SU |
| Same | Seething, 24 kW | 20 mB/t | 64 RPM | 512 / 16,384 SU |
| 2 × 2 × 2, two engines | Kindled | 20 mB/t | 48 RPM | 384 / 8,192 SU |
| Same | Seething | 10 mB/t | 48 RPM | 384 / 8,192 SU |
| Same | Seething | 20 mB/t | 64 RPM | 512 / 16,384 SU |

These are tested steady feeds. The [hosted controls](../coppermine/src/testmod/java/dev/zythis/coppermine/NativeBoilerGameTests.java) supply measured water directly. The [dedicated server](evidence/native-boiler-681/README.md) uses the lowest conduit rate, 125 mB every five ticks, and reads the actual source loss. Ten and twenty are useful targets for steady supply. Create samples the last five ticks and holds a peak across ten samples, recomputing on wrap. In the hosted test a single 25 mB fill at each of two ports registered 10 mB/t. The press made a sheet over the next 40 ticks, spending 18,000 J and taking no more water. **Do not multiply the gauge by elapsed time to count water.**

* **One engine at 64 RPM.** Heating this small boiler harder gave the same sheet and shaft capacity. In the hosted 40-tick comparison at 20 mB/t, both used 800 mB. Heat cost 18,000 J versus 48,000 J. The equal 70-tick client comparison used 1,750 mB and 31,500 J versus 84,000 J. These are costs for a timed interval with one ingot ready. Continuous throughput needs repeated feeding and collection.
* **Two engines at 48 RPM.** Build the larger tank over the same single receiver and mount an engine on each opposite face. Keep the shafts independent. Check heat and water before adding a third engine. Reducing either input to the lower tested tier in the full two-engine test cut capacity in half. Both lines could already stamp a sheet at the lower speed.
* **A stopped shaft.** Look for a gap blocked by another part, too much stress, a cold receiver or an empty water source. Give the supply reading time to clear. The test waits 110 ticks and sees zero RPM, yet loses 49,500 J at Kindled. With heat disabled it loses zero. In each interruption control, restoring the missing input finishes the waiting ingot.

## What to build twice

A Fluid Tank takes two copper sheets around a wooden barrel. A Steam Engine uses a gold sheet over Andesite Alloy over a copper block. In **Expert** put a Pressure Frame on the left of the alloy and a Ceramic Seal on the right. In **Extreme** use a Frame Bank and Thermal Regulator there. **Easy and Normal** keep the center column. Check the active profile with `/coppermine difficulty`, then hover each part in inventory and press **R** for JEI. The source water tank is extra.

Price the [second receiver](industrial-recipes.md) too. All four use glass and a furnace or Stone Crucible. Easy adds one iron ingot, one copper ingot and two stone. Normal adds two iron ingots, three copper sheets and two smooth stone or bricks. Expert and Extreme replace two of those sheets with a Thermal Regulator and either a Pressure Frame or a Frame Bank, respectively.

* **One little workshop.** Four ordinary [water wheels and three doubling pairs](waterwheel-gearing.md) reach 64 RPM with 1,024 SU. The press needs 512. Keep the flume if it fits. There is no cartridge cost, and the parts can go into a compact mill later.
* **Two independent lines.** Two small boilers use the same eight tank blocks and two engines as the larger build. Budget a second receiver and a feed to each tank. With steady supply, two Kindled receivers cost 18 kW against 24 kW for one Seething receiver. Either arrangement offers two 16,384 SU shafts. If you only have one receiver, the larger build lets you share it. Check demand before paying for the higher tier.
* **Fuel planning.** At constant load, a new 12 MJ cartridge with no bonuses, storage or free heat gives about 22 min 13 s at 9 kW, 11 min 7 s at 18 kW or 8 min 20 s at 24 kW. These are estimates from heat demand, before step rounding. Solar and hearth contributions reduce the bill. The controller pays for heat offered to the receiver, including unused time.

## Check the installed pack first

On [5893985f](https://github.com/zekenaulty/Coppermine/commit/5893985fb1bad7d5b60f5539783f07bb0684bb6e), Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10, the Normal server returned 15 IDs. The registry contains the empty sentinel, water, lava, milk, honey, tea, chocolate and potion plus their flowing variants. There is no steam ID. The enabled data packs were vanilla, mod data and Create dynamic data. Recheck other packs separately.

1. In an operator console on a disposable server run `datapack list enabled` and `neoforge dump registry minecraft:fluid true false`. Read `dumps/registry/minecraft/fluid.txt` in the server directory. Check again after a loader or content upgrade.
2. Match files to the SHA-256 values in the [mod lock](../coppermine/mods.lock.json). Scan ZIP entries recursively, including bundled JARs. Search both paths and body text for `steam` under `data/*/recipe/` and `data/*/tags/fluid/`. The 18 common dependencies and their bundled libraries contain 1,897 matching JSON paths. The four client-only dependencies add none. Only the Steam Engine and Steam Whistle item recipes mention steam.
3. Search the pack’s own data. None of 417 ordinary recipe files mention steam. Of 62 industrial profile files, [Expert](../coppermine/src/main/resources/data/coppermine/industrial_profiles/expert/create/crafting/kinetics/steam_engine.json) and [Extreme](../coppermine/src/main/resources/data/coppermine/industrial_profiles/extreme/create/crafting/kinetics/steam_engine.json) override the engine. Text search alone cannot detect programmatic recipes or new aliases. Inspect JEI and the live fluid capability too.
4. Run the [native boiler controls](../coppermine/src/testmod/java/dev/zythis/coppermine/NativeBoilerGameTests.java) through the full hosted suite. Search for batch `native_boiler:0` and the measurement lines starting with `Native boiler`. Check both ends of the multiblock before, during and after attachment. The upstream development link below can change. Use the locked classes as the reference.

## Repeat the server trial

Use an isolated [McBotty pair](../tools/mcbotty/README.md), the QA bridge, an already accepted EULA file and matching built digest. Pick unused names and ports. Preparing a name replaces its previous marked test directory. Run each launch in its own terminal. Use the `--offline` flag with populated caches.

```bash
mc=tools/mcbotty/coppermine_client.py
python3 "$mc" prepare-server boiler --eula-file "$EULA" --seed 681 --level-type minecraft:flat --port 25681 --rcon-port 25691
python3 "$mc" prepare boiler --bridge-jar "$BRIDGE" --user QA_Boiler --port 38181
python3 "$mc" launch-server boiler "$DIGEST" --offline
python3 "$mc" launch boiler "$DIGEST" --offline --window 1296x960
```

Join `127.0.0.1:25681` with just that client. Use English, survival, the Normal industrial profile and a clear HUD with no screen open. In the server console set `difficulty peaceful`, `time set noon`, `gamerule doDaylightCycle false` and `gamerule doMobSpawning false`. Choose empty grass at Y = −61 on the fresh flat world. The scenario builds around X = 5, 12 and 19, moves the player and controls server time. Keep the server exclusive. From the repository root run once with a **new** evidence directory.

```bash
python3 tools/mcbotty/scenarios/native_boiler.py --game-dir runs/qa-client-boiler \
  --server runs/qa-server-boiler --z 25 --evidence .local/boiler-25
```

Expect three ledgers and frames. [Read the numbers](evidence/native-boiler-681/README.md) before comparing. On success all three lines have the switch off, water closed and credit left. Use a separate clear row such as `--z 41` and another new directory to repeat. If interrupted, check `tick query`, unfreeze if needed and inspect or retire only that disposable instance. Keep the original screenshots and ledger files separate from raw control logs.

For the recipe check, put `create:steam_engine` and `create:fluid_tank` in the QA player's hotbar. Open inventory, hover each part and press **R**. Record the grid and yield. Disconnect before changing profiles. Use `coppermine difficulty set easy` at the server, stop cleanly, restart the same world, reconnect, verify the active profile and repeat for Expert and Extreme. Check credit, Spent and the disabled switch at X = 4, 11 and 18, Y = −60 on the chosen row after every restart. Return the disposable server to Normal if reusing it.

## Integration boundaries

| Boundary | Finding and consequence |
| --- | --- |
| Create | [BoilerData](https://github.com/Creators-of-Create/Create/blob/mc1.21.1/dev/src/main/java/com/simibubi/create/content/fluids/tank/BoilerData.java) calculates boiler performance from size, heat, water supply and engines. The [existing quest](../coppermine/content/chapters/07-quarryworks.json) already teaches solar heat. Feed water and take shaft power. There is no tankful of steam here to drain. The upstream link tracks the development branch. |
| Heat | [SolarThermalContent](../coppermine/src/main/java/dev/zythis/coppermine/SolarThermalContent.java) registers receivers and hearths with Create's BoilerHeater. [SolarThermalNetwork](../coppermine/src/main/java/dev/zythis/coppermine/SolarThermalNetwork.java) budgets watts and stored joules every ten ticks. A displayed heat tier or summary is not permission to spend the same heat again. |
| Storage | [AdvancedWorksContent](../coppermine/src/main/java/dev/zythis/coppermine/AdvancedWorksContent.java) exposes [two restricted tanks](../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java) through [WorkshopFluidPort](../coppermine/src/main/java/dev/zythis/coppermine/WorkshopFluidPort.java). The dedicated water and lava slots coexist with the installed [shared fluid pool](../coppermine/src/main/java/dev/zythis/coppermine/RefineryFluidPool.java). Distinct components matter. A working-fluid store still needs its own permissions and removal rules. |
| Transfer | [ConduitTransfer](../coppermine/src/main/java/dev/zythis/coppermine/ConduitTransfer.java) queries NeoForge FluidHandler.BLOCK on configured faces, simulates, moves accepted volume and attempts to return excess. A compatible registered FluidStack can use this path. An outlet that cannot accept the remainder of a refused delivery needs [source-owned settlement](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8110837270). A simulated fill can overstate actual acceptance. |
| Output | [FeNetwork](../coppermine/src/main/java/dev/zythis/coppermine/FeNetwork.java) distributes accepted FE. [Existing dynamos](fe-power.md) produce FE alongside rotation from their own source. Their SU per FE/t rating does not give a general conversion from an incoming shaft. |

## Original #157 proposal and next checks

1. **Prove transport before adding generation.** Choose one canonical fluid at pack assembly. Prefer a compatible existing steam identity if one becomes available. Otherwise register one non-placeable fluid with a visible still sprite, tint and JEI entry. A tag can identify candidate inputs but cannot establish equivalent energy. Require explicit adapters for different units, temperatures or gas APIs. Reject unknown grades. Persist the original registry key and components and quarantine missing IDs on load. No silent remapping or second steam currency.
2. **Build a separate heat exchanger.** Give it a water inlet, a single-grade steam outlet and a redstone stop. Reserve output space before accepting a heat allocation. Debit water and allocated joules together into internal buffers on the server. A full outlet pauses production. Start with a small local buffer and external tanks so #149 is optional. If a refinery pool is used, give it a separate filter and prove the same return and removal behavior. Refuse removal while occupied unless contents can be returned intact.
3. **Give #148 a visible load.** A turbine controller owns one bounded steam intake and exhaust buffer. Render rotor speed from synchronized load with interpolation. Validate rotor sections on assembly or structural change. Only the controller consumes fuel. Start with Create shaft output. Verify the input of any proposed generator separately. A later direct FE mode must be exclusive, with its own measured loss and backpressure. The reactor can supply the same metered exchanger once the non-reactor line is balanced.
4. **Offer a water-return choice.** Initially vent spent steam with no refund. A condenser can later trade footprint and cooling for recovered water, never more than the original input. Condensate has no remaining steam energy. A jacketed process heater is a useful second consumer for remote heating. Defer bespoke recipes and steam drives until they offer something a shaft or local hearth cannot already do.

## Balance and failure tests

The following checks are for future equipment. Use one internal energy basis. For each batch, transferable energy must be bounded by paid heat. Reserve rounding remainders in fixed-point units. Measure delivered FE and shaft work over equal loaded time against a direct generator. Test the best conversion chain in reverse through any electric heater. Require a strict net loss even with upgrades. A free-running hearth still has a finite output per interval. Never mint steam from a Create boiler that is already powering engines. Recipes, losses, capacities and rates remain open.

Run one controlled batch through water, steam, turbine and condenser. Compare aggregate volumes, stored work and exported energy before and after. Repeat with a full exhaust, partial receiver, blocked conduit, simulated call, redstone pause, concurrent extraction, chunk unload, restart and packed machine. Require no duplicate batch, stale capability access or offline catch-up. Keep unaccepted output in the controller. Bound work per loaded controller per thermal step. Cache topology, invalidate on changes and update clients only when visible state changes.
