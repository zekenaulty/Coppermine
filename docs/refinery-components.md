# Station and Advanced Refinery Component Coverage Matrix

Coppermine workshops share one authoritative component management contract (`RefineryComponents`, `StationComponentsMenu` and `StationComponentsScreen`) across placed Project Tables, Project Tables upgraded in place to Advanced Refineries, placed Advanced Refineries, Work Belt workshops and Companion workshops.

Open **Components** from any station's rail (**Station → More… → Components**) or directly from the Advanced Refinery's **Refine → Components** button.

## Interaction contract

1. **Select a compatible component** by picking it up on the cursor (or Shift-clicking it from player or Work Belt inventory).
2. **Install**: click **Install** (hold **Shift** to fit an entire stack for multi-socket components) or click the matching component row.
3. **Inspect**: each row reports installed count, socket/page capacity and live contribution (slots, stack depth, heat wattage/stored kJ, FE output, SU capacity, drive multiplier or grid dimensions).
4. **Configure**: dedicated subsystem tabs (**Fluids**, **Engines**, **Craft grid**, **Reserves**, **Production**) expose operational controls.
5. **Eject**: click **Eject** to return one component with its item identity, custom components and stored energy/settings intact. Capacity-reducing or dependent removals are validated server-side and safely refused with an actionable reason whenever stored items, reserves or active work would otherwise be lost.

## Component coverage matrix

| Component | Category | Placed Table | Placed / Upgraded Refinery | Belt Table | Belt Refinery | Companion Refinery | Capacity / Gate | Lossless Ejection Policy |
| --- | --- | :---: | :---: | :---: | :---: | :---: | --- | --- |
| **Barrel Drawer** | Storage | Yes | Yes | Yes | Yes | Yes | +1 page (+27 slots) up to `maxPages()` | Allowed when occupied item groups fit in reduced slots; high-page groups compact losslessly into free lower slots. Refused when occupied groups exceed reduced slot count. |
| **Packed Barrel Drawer** | Storage | Yes | Yes | Yes | Yes | Yes | +4 pages (+108 slots) up to `maxPages()` | Allowed when occupied item groups fit in `slots - 108` (`>= 27`); compacts high-page groups without loss. Refused when occupied groups exceed reduced slot count. |
| **Storage Matrices** (Grades I–IX) | Storage | Yes | Yes | Yes | Yes | Yes | 9 sequential grades (4 sockets for I–IV, 2 sockets for V–IX) | Ejects highest installed grade only when every stored group quantity and every protected `DrawerReserves` floor fits within the reduced per-slot stack depth. |
| **Copper Fluid Tanks** (`create:fluid_tank`) | Storage | Yes (#172) | Yes | Yes (#172) | Yes | Yes | Up to 32 tanks (+8,000 mB shared pool & +1 distinct fluid type per tank), requires Toolmaking Module | Supported in **Equipment** (`ToolmakingMenu`), **Fluids**, and **Components**. Refused when stored aggregate volume or distinct fluid-type count exceeds reduced capacity (or, on a refinery, when ejecting the last tank with >1,000 mB Water, >4,000 mB Lava, or non-reservoir fluid; on a Project Table, while anything is stored behind the last tank). Blocks `Toolmaking Module` removal while fitted. |
| **Toolmaking Module** | Modules | Yes | Yes | Yes | Yes | Yes | 1 socket | Returns fitted module stack and updates refinery stress (+4 SU/RPM). Dependent expansions (#149 fluid tanks) block removal until ejected. |
| **Workshop Coordinator** | Modules | Yes | Yes | Yes | Yes | No (no crew docks) | 1 socket, 16 orders | Refused while Order Ledgers are fitted or active Production work orders or stock targets are configured; otherwise returns fitted module stack. |
| **Order Ledger** | Modules | No | Yes | No | Yes | No (no crew docks) | 3 sockets, +16 orders each (up to 64), requires Workshop Coordinator | Always allowed. Orders above the reduced capacity are kept and keep running; only new orders are refused until the book is back under its limit (#169). |
| **Survey Receiver** | Modules | Yes | Yes | Yes | Yes | Yes | 1 socket | Clears ephemeral survey observations and returns fitted module stack. |
| **Transit Node** | Modules | Yes | Yes | No | No | No | 1 socket (placed stations only) | Returns fitted Transit Node stack cleanly. |
| **Mechanical Crafting Module** | Modules | No | Yes | No | Yes | Yes | 1 socket (refinery only) | Refused while Mechanical Crafters are fitted, items remain in `craftGrid`/`craftOut` or a batch is running. |
| **Mechanical Crafters** | Modules | No | Yes | No | Yes | Yes | Up to `crafterCap()` (81 for 9×9), requires Mechanical Crafting Module | Supported in both **Components** and **Craft grid** (`Fit` / `Eject`). Refused if outer row/column cells removed by shrinking hold items. |
| **Overflow Reclamation Unit** | Modules | No | No | No | Yes | No | 1 socket (belt refinery only) | Preserves custom item components and returns unit cleanly without resetting player reclamation progress. |
| **Refinery Meshes** (6 weaves) | Modules | No | Yes | No | Yes | Yes | 1 per weave (Fiber, Iron, Copper, Brass, Gold, Diamond) | Supported in both **Refine** mesh slots and **Components**; returns exact mesh item stack. |
| **Cog Cores** (`1×`, `2×`, `4×`, `8×`) | Drive & Power | No | Yes | No | Yes | Yes | `{1, 1, 1, 3}` sockets (up to `32×` drive) | Per-tier Install/Eject preserves item components and updates stress impact immediately. |
| **Solar Hearths** (4 tiers) | Drive & Power | No | Yes | No | Yes | Yes | 1 socket | Restores `StoredJoules` and `Cap` on install and writes live `StoredJoules` and `Cap` back onto the ejected stack. Refused while ThermoCells are fitted. Separate from Power Generator. |
| **Power Generators** (Solar / Glowstone, 4 tiers) | Drive & Power | No | Yes | No | No | No | 16, any mix (#161) | Returns the last fitted generator; the buffer keeps what fits the smaller rack. Refreshes `FeNetwork` and the FE capability on install and eject. |
| **Batteries** (4 tiers) | Drive & Power | No | Yes | No | No | No | 16, any mix (#161) | Restores `StoredEnergy` on install and writes the live charge back onto the ejected stack, as breaking a placed battery does. |
| **ThermoCells** (Insulated Thermal Cells, 4 tiers) | Drive & Power | No | Yes | No | Yes | Yes | 16, any mix, requires a Solar Hearth (#161) | Restores `StoredJoules` on install and writes the live heat back onto the ejected stack, as breaking a placed cell does. |
| **Sealed Water Mills** (4 tiers) | Drive & Power | No | Yes | No | Yes | Yes | 16 per tier | Supported in both **Engines** and **Components**; preserves carried gearbox RPM and direction settings. |
| **Channel Switches** | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 levers (#212) | A panel item installs one lever per socket and keeps each one's colour and position. Each eject returns one single-switch item with its colour and position. Plain white switches that are off come back plain and stack. Bound and operated in **Channels**. |
| **Channel Buttons** | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 buttons (#212) | As Channel Switches. A button always comes back released. |
| **Pulse Timers** (`create:pulse_timer`) | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 timers (#212) | One timer per item, returned as a plain Pulse Timer, as a broken one drops. Its period and bindings stay with the station until it is ejected. |
| **Powered Latches** (`create:powered_latch`) | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 latches (#212) | As Pulse Timers. A latch has set and reset inputs and keeps its state. |
| **Powered Toggle Latches** (`create:powered_toggle_latch`) | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 toggles (#212) | As Pulse Timers. One input; keeps its state. |
| **Pulse Extenders** (`create:pulse_extender`) | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 extenders (#212) | As Pulse Timers. One input and a period. |
| **Pulse Repeaters** (`create:pulse_repeater`) | Controls | Yes | Yes | Yes (inert) | Yes (inert) | Yes (inert) | 16 repeaters (#212) | As Pulse Timers. One input and a delay. |

## Extension hooks for upcoming refinery subsystems

- **#149 — Expandable fluid storage** (shipped): `RefineryFluidPool` registers Create Copper `Fluid Tank` upgrades under `Category.STORAGE`, gated on `StationModule.TOOLMAKING`, enforcing aggregate fluid volume and distinct fluid-type counts in `ejectBlockReason`. Golems draw recipe fluid only from an expanded pool and never the 1,000 mB operating charge of Water or Lava.
- **#172 — Project Table fluid storage** (shipped): a Project Table owns a `RefineryFluidPool.forStation` pool, the same class without the intrinsic reservoirs (0 mB and 0 types until a tank is fitted). See [Project Table fluids](#project-table-fluids-172) below.
- **#161 — Normalized energy racks** (shipped): see [Energy racks](#energy-racks-161) below.
- **#162 — Redstone signal control** (shipped): built-in station signals need no component. See [built-in signals](conduits.md#built-in-signals).
- **#212 — Installable redstone controls**: Channel Switches, Channel Buttons and Create Pulse Timers install under `Category.CONTROLS` through `StationControls`. The other logic parts of docs/station-logic.md follow, using Create's latches, extender and repeater where they fit.

## Project Table fluids (#172)

A plain Project Table, a Work Belt table and a Companion table can store fluids without any refinery progression.

- **Unlock.** Fit a **Toolmaking Module**, then install empty Create **Copper Fluid Tanks** from **Components** (or the Equipment bench for a belt or companion). The first tank unlocks the **Fluids** tab on the station rail.
- **Toolmaking gate, reconciled.** Tanks need the Toolmaking Module on every station, table and refinery alike. The module is an andesite-age fitting that already goes on plain tables, so the gate does not require refinery progression. While tanks are fitted the module cannot be removed.
- **Capacity.** Each tank adds 8,000 mB of shared volume and one fluid type, up to 32 tanks (256,000 mB, 32 types). A table has no reservoirs, so it starts at 0 mB and 0 types.
- **Fluids tab.** It lists the stored fluids. Hold a bucket or any fluid container and press **Fill/Empty**: a full container empties into the pool, and an empty one draws the selected fluid (click a row to select it). **Install** and **Eject** fit or remove tanks from the same screen.
- **Conduits and pipes.** A placed table with at least one tank exposes the pool as a fluid handler on every face, so fluid conduits and Create pipes can import and export. The port closes again when the last tank is ejected.
- **Golems.** Docked crews draw recipe fluid from the whole table pool. A table has no plant to keep running, so nothing is held back.
- **Safe ejection.** A tank comes out only when the remaining tanks still hold every stored mB and fluid type. The last tank comes out only when the pool is empty. A table holding fluid cannot be reset or packed back to factory default.
- **Upgrade migration.** When a table becomes an Advanced Refinery (crouch-use in place, a fabricated refinery carrying a packed table, or a refinery fitted over a belt or companion table), its tanks and fluids join the refinery's pool, which keeps one fluid inventory per workshop. Each tank brings its own volume and type slot, so everything fits. A belt or companion refit that would pass 32 tanks is refused, and on load anything past 32 stays in the embedded table's data, never deleted.

## Energy racks (#161)

Generators, batteries and ThermoCells fit the Advanced Refinery the same way as its water-engine racks. Use **Components** (Install, Eject, Shift for a whole stack) or crouch-use the item on a placed refinery. Each rack takes up to 16 of any mix of tiers. Eject returns the most recently fitted one. Stored energy travels with the item, and packing, upgrading and resetting the refinery keep or refund every rack.

| Rack | Classes | Where | What it does |
| --- | --- | --- | --- |
| Power Generators | `RefineryGenerator` | Placed refinery | Sums every generator's output. Solar generators need sky above the refinery. Pushes FE to consumers, then storage on the line, then the refinery's own batteries. Saves with one `InstalledGenerator.Item` load into the rack. |
| Batteries | `RefineryBatteries` | Placed refinery | Each battery keeps its own charge and moves at most its own rate per network step. Conduits and other sources fill the rack after the machines on the line, because the refinery's FE port is an `FeNetwork.Storage`. The rack discharges to consumers only, never into another storage. |
| ThermoCells | `RefineryThermalCells` | Placed, belt and companion refinery | Each cell is a `ThermalStore` with a placed cell's capacity, rates and standby loss. On a placed refinery the cells join the hearth's heat node. On a belt or companion the hearth's own loop charges and draws them. The hearth's redstone hold covers its cells. |

The refinery has an FE port (capability and energy conduit link) only while a generator or battery is fitted. A pull draws the generator buffer first, then the batteries.

### Audit of energy blocks

| Block | In the refinery | Notes |
| --- | --- | --- |
| Solar and Glowstone Core Generators | Generator rack | Placed refineries only: there is no FE line around a belt or companion. |
| Batteries | Battery rack | Placed refineries only, for the same reason. |
| Insulated Thermal Cells | ThermoCell rack | Needs a Solar Hearth, whose heat node the cells share. |
| Solar Hearths | 1 socket | Unchanged. Higher tiers already scale 4× each, and the heat network treats a hearth as one receiver. |
| Sealed Water Mills | Engine racks | Unchanged: 16 per tier, rotation and stress, with the Engines controls. |
| Water Dynamos | Not fitted | A dynamo makes FE from water turning its own wheel. Place one beside the refinery and connect it with a conduit. |
| Solar panels, receivers, thermal conduits | Not fitted | Network blocks: connect them to the hearth's node. |

