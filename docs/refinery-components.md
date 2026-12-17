# Station and Advanced Refinery Component Coverage Matrix

Copperline workshops share one authoritative component management contract (`RefineryComponents`, `StationComponentsMenu` and `StationComponentsScreen`) across placed Project Tables, Project Tables upgraded in place to Advanced Refineries, placed Advanced Refineries, Work Belt workshops and Companion workshops.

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
| **Solar Hearths** (4 tiers) | Drive & Power | No | Yes | No | Yes | Yes | 1 socket | Restores `StoredJoules` and `Cap` on install and writes live `StoredJoules` and `Cap` back onto the ejected stack. Separate from Power Generator. |
| **Power Generators** (Solar / Glowstone, 4 tiers) | Drive & Power | No | Yes | No | Planned (#161) | Planned (#161) | 1 socket (expanding in #161) | Dedicated row independent of Solar Hearth; refreshes `FeNetwork` on install and eject. |
| **Sealed Water Mills** (4 tiers) | Drive & Power | No | Yes | No | Yes | Yes | 16 per tier | Supported in both **Engines** and **Components**; preserves carried gearbox RPM and direction settings. |

## Extension hooks for upcoming refinery subsystems

- **#149 — Expandable fluid storage** (shipped): `RefineryFluidPool` registers Create Copper `Fluid Tank` upgrades under `Category.STORAGE`, gated on `StationModule.TOOLMAKING`, enforcing aggregate fluid volume and distinct fluid-type counts in `ejectBlockReason`. Golems draw recipe fluid only from an expanded pool and never the 1,000 mB operating charge of Water or Lava.
- **#172 — Project Table fluid storage** (shipped): a Project Table owns a `RefineryFluidPool.forStation` pool, the same class without the intrinsic reservoirs (0 mB and 0 types until a tank is fitted). See [Project Table fluids](#project-table-fluids-172) below.
- **#161 — Normalized energy racks**: extends `Category.DRIVE_POWER` with Forge Energy battery racks, multi-generator racks and Insulated Thermal Cell (`ThermoCell`) racks, preserving stored FE/joules across install and eject.
- **#162 — Redstone signal control**: registers physical signal control modules under `Category.MODULES` with preserved control configuration.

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
