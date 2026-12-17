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
| **Copper Fluid Tanks** (`create:fluid_tank`) | Storage | Planned (#172) | Yes | Planned (#172) | Yes | Yes | Up to 32 tanks (+8,000 mB shared pool & +1 distinct fluid type per tank), requires Toolmaking Module | Supported in **Equipment** (`ToolmakingMenu`), **Fluids**, and **Components**. Refused when stored aggregate volume or distinct fluid-type count exceeds reduced capacity (or when ejecting the last tank with >1,000 mB Water, >4,000 mB Lava, or non-reservoir fluid). Blocks `Toolmaking Module` removal while fitted. |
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

- **#149 — Expandable fluid storage** (shipped): `RefineryFluidPool` registers Create Copper `Fluid Tank` upgrades under `Category.STORAGE`, gated on `StationModule.TOOLMAKING`, enforcing aggregate fluid volume and distinct fluid-type counts in `ejectBlockReason`. Golems draw recipe fluid only from an expanded pool and never the 1,000 mB operating charge of Water or Lava. #172 extends the same pool to plain Project Tables.
- **#161 — Normalized energy racks**: extends `Category.DRIVE_POWER` with Forge Energy battery racks, multi-generator racks and Insulated Thermal Cell (`ThermoCell`) racks, preserving stored FE/joules across install and eject.
- **#162 — Redstone signal control**: registers physical signal control modules under `Category.MODULES` with preserved control configuration.
