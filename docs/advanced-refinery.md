# Advanced Refinery and benchhands · Coppermine

For measured recovery, heat and collection times against a Tier V metal line, see the [workshop comparison](evidence/784-workshop-progression/README.md).

For automatic diamonds, alloy priorities, shared ingredient requests and the server activity events, see [Workshop recipe preferences](workshop-planning.md). The refinery's coal and carbon route is the default diamond route.

For early gunpowder, alternate tin and gold supply, and the four source routes,
see [Gunpowder and alternate mineral lines](powder-and-washing.md).

For unified installation, inspection and lossless ejection of modules, storage expansions, cog cores, hearths, generators and engines across placed and portable workshops, see [Station and Advanced Refinery component coverage matrix](refinery-components.md).

The Advanced Refinery integrates two Cobble Crucibles, a Deepslate Core, Gearbox, Paired Roll Crusher, Quarry Refinery, Project Table, Integrated Kiln, Thermal Exchanger and Hydraulic Washing Chamber. It generates and processes both rock streams into one counted workshop drawer. The crafting grid remains available throughout production.

The shared [Transfer slot](storage-transfer.md) in Workbench and refinery
controls moves supplies to or from a packed table, refinery, belt or
storage-bearing golem. It starts on Import, moves only what fits when
clicked, and leaves the smelting tray and active processing with the plant.

For repeated conduit orders, [seat a cast bedplate on two supports](refinery-hall.md). A Refinery Hall draws 32 at a time from the same drawer. The bench, upgrades and existing jobs stay in place.

## Fabrication and installation

1. In JEI, find **Twin-source Refinery Works**. Fabricate it at a Project Table from **two empty Cobble Crucibles**, a **Deepslate Crucible Core**, **Gearbox**, **Paired Roll Crusher** and **Quarry Refinery**. Those are the Normal parts. Check the active drawing in JEI for your world. Bring the existing milling and crushing lessons. On Normal, Expert and Extreme, [commission both production lines](quarry-compaction.md#commission-the-twin-source-works) before packing them up.
2. Combine the works with a **Project Table**, **Integrated Kiln**, **Thermal Exchanger** and **Hydraulic Washing Chamber** in the second Project Table fabrication plan. It requires the washing and fan-heat lessons. A packed Project Table or Integrated Kiln is accepted: their items, and the table's fitted Barrel Drawers, move into the new refinery's drawer, and their settings reset. Any other part that still holds something (fluid, crucible stock) is refused, so nothing can silently disappear.

**Upgrade a table where it stands.** Crouch-use an empty Advanced Refinery on a placed Project Table. The refinery takes the table's place and facing, keeps its grid, drawer stock and fitted Barrel Drawers, and resets its pinned pattern, side outputs and name. You get the empty Project Table back. Golems in front of it switch to the refinery on their own.
3. Place the refinery and connect a shaft to a side bearing, or fit a self-contained water mill. Open **Fluids** from the Workbench. Pick up a water bucket and click **Fill** on its row, put the empty bucket down, then repeat with lava. An empty bucket and **Drain** remove one bucket from the chosen tank. Pipes still work. The base reservoirs hold **1,000 mB water** and **4,000 mB lava**; production needs at least **1,000 mB of each**. Once a **Toolmaking Module** is installed, you can expand fluid storage with up to **32 Create Copper Fluid Tanks** through **Equipment** (`This refinery`, a belt-mounted refinery, or a packed refinery), **Fluids** (`+Tank` / `-Tank`), or **Components**. Each installed Copper Fluid Tank adds **+8,000 mB** to a dynamically shared fluid pool and **+1 distinct fluid-type slot** (from 5,000 mB / 2 types up to 261,000 mB / 34 distinct fluid types), allowing Water, Lava, Tea, Honey, Chocolate, Potions, Steam and other fluids to share total volume dynamically without fixed partitions. A Project Table can carry copper tanks before it becomes a refinery (#172); upgrading it moves those tanks and their fluids into this pool.
4. Ordinary use opens the crafting grid and drawer. **Refine** on the station sidebar opens the plant controls. Crouch-use also opens these controls. Install **Fiber**, **Iron**, **Copper**, **Brass**, **Gold**, **Diamond** or **Netherite Meshes** in their individually labeled slots, or use each mesh on the block. There is a slot for every kind; each Gravel crush charge uses the highest-tier fitted mesh with a matching recipe. The screen identifies the active tier. Older meshes can stay fitted without diluting its cumulative results.
5. The default settings run both sources and refining. Plant lets you switch **Cobble**, **Deep** and **Refine** separately. A redstone signal pauses the entire refinery. It leaves golems under their own power and redstone controls. Each face is also a conduit channel endpoint with its own 16 channels; see [station channels](conduits.md#station-channels). From the Channels view you can move the pause onto one channel and send the plant's status (Running, Output held, Needs fluids, No drive, Kiln cold and more) out on others. See [built-in signals](conduits.md#built-in-signals).

**Adding fluid storage.** Use an empty Copper Fluid Tank. If the workshop cannot tell whether a tank is empty, it leaves the item with you. Use a fresh empty tank instead. The same check applies to equipment, Work Belts and companions.

**Recovering an older fitting.** Open **Fluids** and use **−Tank** with an empty cursor. The last fitted tank comes back first. If the remaining storage is too small, drain the indicated fluid and try again. A previously fitted tank keeps its name and saved contents. Those contents stay separate from the shared pool. [See the recovery checks](evidence/tank-admission-692/README.md).

**The refinery is still a kiln.** Open **Kiln bay** to see the current charge. **Smelt** has nine input and nine output slots for your own smelting, the way a furnace works. Its stacks take empty bay slots alongside the refinery's work and come back to the Smelt outputs, never to the drawer. It runs even with Refine switched off. The table's **Smelt** button opens this tab directly.

The full part cost is split across two recipes because the constituent machines and core exceed a normal crafting grid. No hidden prerequisite machine needs to remain in the world.

## Heat below, or a hearth inside

The kiln bay, personal smelting tray and golem-requested ingredient smelting require **Kindled or hotter heat**. For a placed refinery, put a Solar Hearth, a working Solar Heat Receiver, lava, or a suitably heated Create burner directly below the block. Removing heat pauses the batch without consuming another charge. Rock generation, washing and crafting can continue without kiln heat. A [refinery fitted to a Work Belt](belt-workshop.md#start-the-belts-internal-kiln) can use its own powered lava fan instead.

Use a **Solar Hearth of any tier** on the refinery to install one. Crouch-use also works. The installed hearth retains its paid item, thermal store and heat cap. It takes priority over external sources for **both the kiln and processing golems** using that station. A capped or paused internal hearth cannot be bypassed by putting a hotter block below a worker. With no hearth installed, heat under the station or worker works as before.

The installed hearth is a source, store and receiver in the existing heat graph. Connect Coppermine Conduits at its sides or bottom to share heat with panels, receivers and thermal cells. The graph divides the real watt budget across receivers; installing the hearth does not duplicate heat for every connection. Redstone pauses delivery and holds the stored reserve while allowing it to charge.

**Refine** reports the heat level and whether it comes from inside or below. The **Hearth** button returns the installed hearth, including its heat and cap, so another tier can be fitted. Packing the refinery preserves it too; resetting an otherwise empty refinery returns it with the other fittings. Freeing the bottom makes room for a shaft, hopper or precision extraction connection.

Insulated Thermal Cells (ThermoCells) fit under the installed hearth, up to 16 of any tier. Each keeps its stored heat and charges and discharges at its own rates on the hearth's node, so a small hearth with charged cells can run Seething until they run down. This also works on a Work Belt or companion. Eject the cells from **Components** before the hearth.

Solar and glowstone core generators fit the same way, up to 16, and make the refinery a power plant that sends FE out of its sides and bottom. Up to 16 batteries store that power for the line. See [Turn the refinery into a power plant](fe-power.md#turn-the-refinery-into-a-power-plant) and [Energy racks](refinery-components.md#energy-racks-161).

## Protect supplies for the player

Open **Reserves** on the workbench sidebar of a Project Table or Advanced Refinery. Select an item, enter a whole number of ordinary stacks and click **Apply**. Use zero to clear it. **In drawer** and **Available** count individual items. Setting two stacks of iron aside leaves 42 available when the drawer holds 170. Two stacks of ender pearls protect 32.

The list includes drawer contents, existing rules and items in your inventory when you open it. A named or upgraded tool has its own rule. Rules follow their items through sorting, even when a drawer group empties. Matrices raise the maximum you can set. If capacity falls on an older save, its original rule survives until you edit it. Packing and converting a table carry its rules. Resetting an empty station clears them.

Golems, automated crafting and the refinery's drawer-fed processes spend surplus stock. The reserve covers ingredients, fluid containers and repair materials. A keep-in-stock production target measures the whole physical drawer. A reserve controls how much of that stock other work may spend. You can still take items or craft by hand. Storage-side hoppers and pipes move physical items according to the configured side. Golem buffers, nearby chests, the crafting grid and the private smelting trays hold supplies separately.

## Processing and storage

### Refinery drive

A bare Advanced Refinery retains 85% of the steady output of the slowest constituent stage. On the default **Gravel crush** route, two mills and the rolls can work on successive rocks once the first rock has crossed the line. At 256 RPM this works out to **60 cobble charges per minute**, compared with **70.59** for a continuously supplied Quarry Refinery. At 32 RPM those rates are **8.10** and **9.52**. The independent deepslate lane runs at **78.46** and **10.63** charges/minute respectively. The speed setting in server configuration is `advancedRefinery.sourceEfficiency`. Other cobble routes use their own recipe stages and processing costs.

Use a **Drive**, **Compound**, **Precision**, or **Industrial Cog Core** on the refinery to add 1, 2, 4, or 8 times the baseline production. Each of the first three tiers has one socket and the industrial tier has three. You can install them in any order. **Eject core** on the Plant tab returns one of the highest fitted grade. Breaking and placing the refinery carries the installed cores and the current charge with it. **Unpack** returns every fitted core.

The first core takes two Industrial Heavy Water Mills plus its gearing. One core brings the 256 RPM refinery up to **120 cobble charges/minute**, with the same outputs per charge. A full drive processes **32 charges/second** at that speed. An active Brass Mesh averages **8 amethyst shards/second**, while Copper and Brass average **9.6 gold fines/second**. Gold and Diamond guarantee one gold fine and keep the 30% bonus, averaging **41.6 gold fines/second**. Diamond also guarantees one amethyst and keeps the 25% bonus, averaging **40 shards/second**. These are ideal rates with clear output; chance rolls vary, and downstream finishing can limit sustained ingot output. The highest fitted tier handles every charge. Packing, washing, the kiln and the optional andesite line gain speed with the drive. External workers and Mechanical Crafters run at their own rated speeds. The Plant screen shows the installed multiplier.

Budget **14,848 SU per multiple of base production** at 256 RPM with default Create stress values. A full drive takes **475,136 SU**, plus any fitted Mechanical Crafters. Operating water and lava are still required. Check the storage drawer as well as the shaft if production stalls. Each source can hold one finished charge until it can deliver its complete payout.

The **Line** selector on the Plant tab chooses the generated cobble stream's final process: **Gravel crush**, **Gravel wash**, **Sand crush**, or **Sand wash**. Gravel routes run both mills before their final stage; sand routes run the first mill. Gravel washing provides an alternate tin-fines supply. Sand washing and the existing sand-crushing recipe provide gold fines. Each washing result is an independent probability roll, so a charge can yield nothing. Already-paid products survive a route change; unpaid source progress restarts.

Only **Gravel crush** uses installed weaves. Its base crushing outputs remain available, and the highest-tier fitted mesh with a matching recipe adds its complete cumulative roll. Progression is **Fiber → Iron → Copper → Brass → Gold → Diamond → Netherite**: quartz/flint, then tin/coal, luminous grit/gold, lapis/amethyst, guaranteed gold, guaranteed amethyst, and a 1% Netherite Fleck. Each tier retains all earlier products and chances. Gold and Diamond require already-earned brass and diamonds respectively; no mesh creates diamonds. Fitted meshes remain installed on other routes, which use their own processing recipes. The new cobble and sand sifting recipes are manual choices; they do not change these machine routes. See [mesh feeds and upgrade costs](refinery-meshes.md). The deepslate side follows the existing deepslate-crushing recipe for redstone grit.

The shared drawer automatically consolidates the line's materials using their existing packing recipes. It washes metal-fines piles, then smelts the washed piles into ingots. **Nine metal fines make one pile; washing yields two washed piles, which produce two ingots.** Washing provides the metal doubling. Zinc washing also has a gunpowder byproduct; loose and packed zinc have the same expected powder yield per original fine. Quartz chips, luminous grit, redstone grit, lapis concentrate and clay dust follow their existing consolidation recipes. Nine Netherite Flecks pack into one Ancient Debris. Remaining coal dust, flint and other byproducts stay in the drawer until collected or exported.

The refinery uses the same Project Table implementation for counted stacks, the nine-slot grid, pinned patterns, Find, sorting, scrolling, extraction crafting and side settings. It starts with 27 drawer groups and accepts the same Barrel Drawer and Packed Barrel Drawer upgrades, up to 243 groups. Each group holds four stacks of its item until you feed the refinery [Storage Matrices](#storage-matrices). Crouch-use an upgrade on the block to install it. Production and golems use the drawer while leaving the player's crafting grid untouched.

The installed kiln has its own 32-slot bay, separate from the drawer. Open **Kiln** in the Plant screen to watch it. Each heat charge loads full stacks of washed piles and Ancient Debris from the drawer (and any golem's requested ingredient first), cooks the whole bay together and returns the results to the drawer. Higher RPM speeds up this advanced washing and fan-heat installation. The fan heat charge is `ceil(configured single-fan kiln interval × 32 / RPM)` ticks, plus admission and output handling. At the current defaults, 32 RPM takes 153 heat ticks and 128 RPM takes 39. The standalone kiln's timing is unchanged. Stress scales with the configured impacts of the paid drills, millstones, crushing wheels and five fans. An unfitted refinery draws 58 SU per RPM at default impacts, or 14,848 SU at 256 RPM. Installed engines can carry that load and drive neighboring machines. Two Advanced Heavy Water Mills or one Industrial Heavy Water Mill will run it at full speed without water; see [sealed water mills](waterwheel-gearing.md#seal-the-water-in-advanced-and-industrial-mills).

Finished results return to the shared drawer. A full drawer holds the actual finished products, stops further source charges, and resumes when space is available. Mining packs the drawer, grid, pinned recipe, fitted drawers, meshes, fluids, controls and in-flight work into one unstackable item. Empty and drain the machine, finish pending work, then use **Reset** in Plant to return fitted parts and restore a stackable factory-default machine.

### Export completed products

In the workbench's **Sides** controls, assign a face to **Products** and attach
an extracting hopper, funnel or item conduit. Products exposes finished drawer
stock, completed personal-smelting and mechanical-crafting outputs, and
completed byproducts still waiting behind a full drawer. A filtered funnel can
take gunpowder even if a different completed product precedes it. Partial
extraction leaves the rest of the paid batch intact.

With **Refine** enabled, consolidation ingredients, metal fines and washed
grains remain inside for finishing. Pausing Refine allows those intermediates
to be collected too; already-paid washes still finish. Timed work, kiln inputs,
the crafting grids and fitted parts are never product slots. The route and
unfinished work survive packing and reloading.

**Storage** continues to expose all shared drawer stock, and **Output** still
means the pinned crafting result. Like Storage, Products performs physical
extraction without applying crafting reserves. Those reserves protect
automated ingredient spending, not configured item transport. Ordinary
Project Tables retain their four existing face roles.

To skip the hopper, turn on **To block** for the Products face in the Item
sides view. The refinery then pushes into the block beside that face by itself.
Because this is the refinery's own automated work, it leaves drawer reserves in
place. See [station item sides](station-item-sides.md).

## Water Engines

Crouch-right-click the refinery with a self-contained water mill to install one. It has a rack for each Advanced and Industrial mill, standard and heavy, with room for **16 of each type**. Open **Engines** to see what is fitted, eject a mill, start or stop the bank, reverse it, or select its gearbox speed. Removing a mill returns its original item, including its own speed setting. The first mill supplies the initial setting for the bank.

The engines pay the refinery’s own stress load and send spare capacity to the horizontal and bottom shafts. They can run the shafts before you fill the process reservoirs. Use a lower gear for a high-stress installation or fit more engines. The bank keeps its total SU across gear changes. A 4 RPM gear is available to an all-heavy bank; standard mills start at 8 RPM. An opposing external drive leaves the internal clutch open until the drives agree or the external source goes away. The engine switch controls generation separately from the plant’s redstone processing pause.

![Engine controls showing a full industrial heavy rack, a shaft at −128 RPM and the network stress load](evidence/refinery-engine-racks.webp)

## Feeding a refinery with golems on every side

Four golems take the four sides, and heat or power often sits below. Items still get in three ways:

* **Drop them on top.** The refinery catches item entities that land on its top face and puts them in the drawer. Throw items on it, run a belt off its end above it, or eject from a funnel or chute over it. Rotation never goes through the top, so nothing there needs to turn.
* **Feed a golem.** Every golem is an intake port for the station it faces. A belt, funnel, chute or hopper that inserts into a golem puts the items straight into the drawer. Nothing can be pulled out of a golem this way.
* **Let golems fetch.** Golems take what a job is short of from chests, barrels and vaults in reach, and also from a **Depot** or **belt** beside them. They take from those but never put anything on them. See [Golem reach](golem-reach.md).

## Station modules

A module adds a capability to a table. Crouch-use it on a Project Table or Advanced Refinery to fit it. Modules stay through packing and through the in-place upgrade from table to refinery, and **Reset** gives them back. The **Toolmaking Module** adds the **Tools** bench, where an Omni-Tool is mended, upgraded and given new functions, and lets an Artisan mend tools there; see [Metallurgy and the Omni-Tool](metallurgy-and-tooling.md). The **Mechanical Crafting Module** adds a [crafting grid](#crafting-grid) to an Advanced Refinery.

## Crafting grid

Craft one **Mechanical Crafting Module** with four brass plates (such as Create’s Brass Sheets), one Mechanical Crafter, two crafting tables, one brass casing and one electron tube. The crafter in the recipe becomes part of the module. A full 9×9 grid needs **81 more Mechanical Crafters**, or **82 in total**.

1. Crouch-use the module on a placed Advanced Refinery. Crouch-use a stack of Mechanical Crafters on it to fit as many as it can take.
2. With an empty cursor, choose **Craft grid** under **Station**. You can also add crafters here. Pick them up and click **Fit** for one or Shift-click **Fit** for as many as fit.
3. Check the lit cells. The grid opens the largest square the fitted crafters fill. Nine give 3×3, 16 give 4×4 and 25 give 5×5. At the default server limit, 80 still give 8×8. The 81st opens 9×9. Each fitted crafter adds the stress of a placed one, even before the grid grows.

**Work Belt.** With an [Advanced Refinery fitted to the belt](belt-workshop.md#fit-a-refinery-through-toolmaking), use **Equipment** at a station with a **Toolmaking Module** to add the Mechanical Crafting Module, then the crafters. If a packed refinery still holds a paid [Refinery Hall draw](refinery-hall.md#repair-or-move), place it and finish delivering that order before fitting the refinery to a belt or golem.

The grid works Create's own **mechanical crafting** recipes that fit it, such as Crushing Wheels at 5×5, and ordinary crafting-table recipes. JEI's Mechanical Crafting page lists the refinery as a place to make them. Place the items in the grid's lit cells, then press **Craft** for one, or **Craft all** (or shift-click Craft) for as many as the grid holds, up to a stack of the result. The ingredients are paid when crafting starts. The crafters then work at the refinery's speed: one craft takes 256 work per filled cell (at least one crafting-table craft), and each extra craft in a batch adds a quarter of that. Results come out in four output slots. Items left in the grid stay there, as on Create's crafters. To take one crafter back, clear any cells the grid would lose, empty your cursor and click **Eject**. **Reset** on an empty refinery returns the fitted crafters and the module.

Golems at the refinery use the grid too. An Artisan in Crafting mode, or a Mixer Golem, can be set to a mechanical crafting recipe. A golem that needs such a part as an ingredient also plans it. Golems pay from the drawer, not the grid, and only while the refinery turns. A recipe larger than the grid waits, with a status that says what size it needs.

New large recipes use Create's `create:mechanical_crafting` format (`pattern`, `key`, `result`, up to 9×9), so a recipe needing a 7×7 grid is simply a 7×7 pattern. Create's own Mechanical Crafters can make them too, with an array of that size. The largest grid is a server setting, `craftingGrid.maxSize` in `coppermine-server.toml` (3 to 9, default 9).

## Storage Matrices

A Project Table or Advanced Refinery starts with four ordinary stacks per drawer slot. Crouch-use a stack of matrices on the station. It takes as many as fit, leaves the rest in your hand and tells you which grade comes next. Fit four of each of the first four grades in order, then two of each remaining grade. Installed matrices stay in their sockets while you craft the next grade from **spare** matrices.

| Matrix | Parts in addition to four of the previous matrix | Fit | Extra stacks per matrix | Cobblestone per slot after filling grade |
| --- | --- | ---: | ---: | ---: |
| Storage | 4 barrels, 4 planks and 1 log make the first grade | 4 | 4 | 1,280 |
| Andesite | 4 andesite alloy, 1 andesite casing | 4 | 24 | 7,424 |
| Brass | 4 brass ingots, 1 brass casing | 4 | 144 | 44,288 |
| Precision | 4 diamonds, 1 precision mechanism | 4 | 864 | 265,472 |
| Steel | 4 steel ingots, 1 Drive Cog Core | 2 | 5,184 | 929,024 |
| Rose Gold | 4 rose gold ingots, 1 Compound Cog Core | 2 | 31,104 | 4,910,336 |
| Resonant | 4 amethyst blocks, 1 Precision Cog Core | 2 | 186,624 | 28,798,208 |
| Crystalline | 4 diamond blocks, 1 Industrial Cog Core | 2 | 1,119,744 | 172,125,440 |
| Industrial | 4 steel blocks, 1 Industrial Cog Core | 2 | 6,718,464 | 1,032,088,832 |

At full depth, a slot holds 16,126,388 normal stacks of its item, up to 1,032,088,832 items. Barrel Drawers add addresses for more item types. Hover over the slot to see its capacity. Matrices travel with a packed station and with a Project Table converted to an Advanced Refinery. Reset an empty station to recover the fitted grades.

Tables from before the tier limits get credit for the depth they had already purchased. Older saves recorded only that combined depth, so resetting one refunds its historic credit using the original four grades. Very large legacy refunds come back over successive resets. New fittings always refund their actual grades. Stock already above a slot limit stays available to withdraw. The slot starts accepting more after its count falls below capacity.

## Andesite from the line's own gravel

Turn on **Andes.** in the Plant screen. Each charge mills three cobblestone down to gravel, mills two of those for flint (their iron fines go to the drawer), and compacts two flint and one gravel with 100 mB of lava, using Create's own recipe. The lava reservoir now holds 4,000 mB. The first 1,000 mB is the operating charge, and andesite only uses what is above it, so it can never stop the plant. Pump in lava, or leave lava buckets in the drawer: the refinery empties them into the reservoir and keeps the buckets.

## Artisan Golem

Used Assembly, Mixer and Press Golems can become an Artisan. Their earned XP adds up by discipline, including partial points. Carried items keep their names, tool identities and experience. The Artisan fits up to four donor upgrades and stows the rest in its buffer. It can collect up to 4,000 mB of one fluid. Finish or cancel outstanding work first. If the donors use conflicting paints or names, sponge the paints or match the names before combining them. Select a new order on the finished Artisan.

Fabricate it at a Project Table from a **Mechanical Assembly Golem**, a **Mixer Golem**, a **Press Golem**, a **Stone Crucible** and a **Barrel Drawer**. Drag a target from JEI as with the other golems; it picks the first mode that can make it, and **Mode** switches between:

* **Process**: mixing, pressing and compacting, plus Create's item application and deploying (the andesite casing is item application). With a **Mechanical Saw** or an Omni-Tool fitted with a **Saw Arbor**, it also runs Create's cutting recipes, such as eight Mill Bushings from a Pressure Frame.
* **Crafting**: any ordinary crafting-table recipe.
* **Assembly**: a whole Sequenced Assembly recipe as one batch, every step's parts paid up front.

Fit an **axe**, an **Omni-Tool** or a **Mechanical Saw** in its tool slot (or use one on it) to strip logs, and a saw to cut. An axe or Omni-Tool loses one durability per log; the saw does not wear. You don't have to fit tools by hand. When a step needs a tool it doesn't have fitted, the Artisan takes one from its buffer or the drawer. For stripping it prefers an Omni-Tool, including one in nearby storage, even when already holding an axe or saw. A cutting recipe uses a Mechanical Saw or a Saw Arbor Omni-Tool. The arbor loses one durability per cut. The tool it takes off goes into its buffer for next time. If there is no such tool, it crafts one when the stock can: a wooden axe from planks and sticks, or a saw. It never crafts an Omni-Tool for itself. For a stripped log it chooses stripping before Create's saw cutting, because stripping works with either tool.

**Batches.** Each Artisan batch makes as many of the target as the stock allows, up to one stack of the product: sixteen logs become a stack of planks in one batch. Every craft in the batch is still paid whole, one at a time. A batch takes one craft's time plus a quarter of that for each extra craft.

An **Omni-Tool** in its slot learns woodcutting from the logs it strips and speeds the Artisan up as it levels (no player earns skill from golem work). The Artisan keeps it mended with the tool's core material from its stock. When it wears out, the Artisan fetches that material from storage in reach, or makes it, and mends the same tool. If the core metal runs out and an ordinary tool can do the job, the Artisan can put the worn tool away and return to it when repair stock arrives. With a **Toolmaking Module** on its station, the Artisan has a fourth mode, **Tooling**, in which it mends worn Omni-Tools left in the drawer. Its 4,000 mB basin takes buckets or pipes, and its built-in **Stone Crucible** fires a lava bucket from eight cobblestone, four burnable logs and an empty bucket, so it can supply its own lava for andesite or the refinery's reservoir.

It makes missing parts the same careful way as the other golems, and keeps those parts in its own **Buffer** (open it from its screen). Only finished targets go into the table or refinery, so spare shafts from an alloy pair stay in the buffer for the next order. From logs, andesite and iron nuggets it makes andesite alloy, shafts, cogwheels, large cogwheels and andesite casings.

### Let a sawmill supply Andesite Casings

1. On a [Tier III Sawmill](workshop-tiers.md#iii--ship-a-batch), set the output Precision Funnel to **Stripped Oak Log** alone. Keep both funnels pointing along the line. Leave the wheel driving the saw.
2. Put one item conduit directly behind the collection barrel and a Project Table one block farther back at the same height. With the Omni-Tool, set **From block** toward the barrel and **To block** toward the table. Leave both item channels white and the conduit filters empty. Give this line just one destination.
3. Face a powered Artisan toward the table. Put one Andesite Alloy in the drawer. Choose **Andesite Casing** in **Process** using the stripped log recipe. Set the Artisan’s **Order** to **Craft 1**. Put one Oak Log in the feed barrel.

Angus waits even before the first cut. If you see **Feed funnel paused**, check its redstone setting. Once the stripped log reaches the drawer, Angus uses it and the alloy for one casing. A stopped line never times out.

**Want Angus to strip a spare instead?** For this personal order, fit an axe and put an unreserved Oak Log in **Buffer → Supplies**. Reopen the Artisan and choose **Make here**. The sawmill keeps running independently. If its log arrives before Angus uses the spare, you keep the spare. A later cut stays in stock.

### Make Brass Casings with a sawmill and mixer

Put a [Tier III Mixing House](workshop-tiers.md#supply-the-press-from-a-mixing-house) **nine blocks behind** a Tier III Sawmill, measured from starting corner to starting corner. Face both the same way. Finish both upgrades, clear the lines and keep the water drives. Leave the inlets unfiltered. Set the saw’s output funnel to **Stripped Oak Log** and the mixer’s to **Brass Ingot**.

1. Facing from the saw toward the mixer, find the three spaces between the collection barrels. Stand in the middle space. Turn left and place the Artisan facing you. Put an [Advanced Compact Water Mill](waterwheel-gearing.md#seal-the-water-in-advanced-and-industrial-mills) behind the Artisan with its shaft toward the worker. Set **64 RPM**.
2. Put a **Project Table** where you stood and a **Coppermine Conduit** in each remaining space. On each conduit open [Items](conduits.md#opening-a-face) with the Omni-Tool. Set **From block** on the barrel face and **To block** on the table face. Leave both channels White and both filters empty.
3. Right-click the Artisan’s base. Drag **Brass Casing** from JEI into the target slot. Check **Process**, then choose **Order → Craft 1 → Apply**. Put one Oak Log in the saw’s front barrel and one Copper Ingot and one Zinc Ingot in the mixer’s rear barrel. Fit a Blaze Burner with a captured blaze under the Basin. Feed it one charcoal from below.
4. Look for one casing and one spare Brass Ingot in the drawer. Apply **Craft 1** again and feed another Oak Log for the second casing.

**Waiting for brass?** Metals still in the Basin need Kindled heat. If the brass is already in the collection barrel, check extraction on that conduit. **Feed funnel paused** beside Stripped Oak Log means to check the saw inlet’s redstone setting. Choose **Always** to resume.

### Split a sawmill batch between two orders

Use the [same barrel, conduit and table](#let-a-sawmill-supply-andesite-casings) after the Tier III trial. Change the output funnel to **Oak Planks** alone. Leave the inlet filter empty, both funnels on **Always** and the conduit filters empty. Start with no spare planks.

1. Face two powered Artisans toward opposite sides of the table. Set one to **Chest** and the other to **Oak Slab**. Check **Mode** on each. If Oak Slab starts in **Process** and asks for a saw, click **Mode** to switch to **Crafting**. Set both personal orders to **Craft 1**.
2. Put two **Stripped Oak Logs** in the supply barrel. Each cut sends six planks to the drawer. One chest uses eight and one craft of six slabs uses three. You’ll have one plank left.

The workers can spend only delivered, unreserved planks. The slab order can spend three from the first cut while the chest waits for five more.

**Barrel keeps 2** means the conduit’s extract filter holds two back. Clear its **Stock** limit to send those, too. A spare raw log won’t trigger a shortcut. **Make here** doesn’t apply to plank batches.

## Mixer and Press Golems

Fabricate both at a Project Table. The **Mixer Golem** includes a real Mechanical Mixer and Basin. The **Press Golem** includes a Mechanical Press, Depot and Basin. Their plans also require brass sheets, cogwheels, a shaft and an electron tube. Both plans, and the Artisan Golem's, open with golemwork, which you learn by fabricating your first Gardener Golem. The golem quests are in The Toolmaker's Bench.

Place a golem facing the workshop, at the same height or one block above/below it. Connect a shaft to the rear, bottom or top of its personal dock. A drive underneath can power another machine directly above the worker. A Mixer Golem needs at least 32 RPM. A Project Table and an Advanced Refinery can each serve four active workers.

**The refinery is a gearbox.** Rotation goes in or out of the four sides and the bottom (never the top, which catches dropped items), so one drive powers the plant and everything around it. For four golems, put a gearbox under the refinery and a vertical gearbox under each golem. The refinery feeds the gearbox below it, that gearbox feeds the four beneath the golems, and each of those turns its golem from underneath. Power the refinery from any side or from below. As with any Create gearbox, two drives at different speeds will break.

Open the golem and drag an output directly from JEI into its target square. Alternatively, pick up an inventory sample and click the target square. Selecting a target never consumes that sample. Use the arrows to choose a recipe variant. Mixer Golems run native Create mixing recipes. Press Golems run native pressing and compacting recipes, including sheets and Carbon Pellets.

An order withdraws a complete ingredient batch atomically. An `8 Coal Dust + 1 Flint` order waits for all nine ingredients, then spends exactly that ratio. Paid outputs and progress survive full storage, redstone pause, power loss and packing. The golem deposits completed items in the workshop drawer.

Each new golem has a **2,000 mB, single-fluid basin compartment**, filled/drained with buckets or pipes. Recipes needing different fluid types simultaneously wait rather than consuming a partial order. Fluid results remain in that reservoir for extraction. Native heat requirements still apply. Put a fueled Blaze Burner or Solar Heat Receiver beneath the golem or workshop for heated recipes; the refinery's ordinary fan-kiln heat does not replace Kindled or Seething basin heat.

Three optional Quarry Works quests explain the new machines and add journal entries. **Advanced Refinery to Refinery Hall** rewards one Packed Barrel Drawer after fabrication, giving the new production line useful storage immediately.

## Golems make their own parts

Choose a target as before by dragging it from JEI onto the golem. The **Mixer Golem** now also accepts any ordinary crafting-table recipe, after its mixing recipes; use the arrows to pick one.

When an ingredient is missing, a golem makes it from the workshop's own stock instead of waiting. It works down the chain as far as it needs to: crafting-table recipes for any golem, its own Create recipes (mixing for the Mixer, pressing and compacting for the Press), and firing in a refinery's kiln. A Press Golem set to **Diamond** compacts its own carbon pellets from coal dust and flint, has the kiln fire them, then presses the diamond. Each sub-craft costs its crafting time, one assembly step (2,048 work) or the native recipe's time, and nothing is taken until it finishes.

Sub-crafts run in batches too. The golem makes as many as it takes to finish the most complete orders the stock allows, and no more: four logs for a chest-making Artisan become sixteen planks in one go, for two chests. If the rest of the order is still missing, it makes one at a time as before. Both rates are server settings in `coppermine-server.toml`: `golems.batchMax` (most crafts in one batch, 64) and `golems.batchExtraWork` (time for each extra craft as a share of one, 0.25).

The golem never trades away a part the order is already counting on. With two planks and an iron ingot, a Mixer making Tripwire Hooks will not turn the planks into sticks; give it a log and it makes planks first. The search stops at six levels and a fixed number of recipes, refuses recipes that loop (ingot to block to ingot), and only uses guaranteed outputs.

## Requested ingredient heating

An Advanced Refinery accepts live preparation requests from its powered golems, whether or not **Refine** is on. When a selected recipe needs a smelted ingredient that is missing, the refinery can cook a matching input from its drawer and return the result there. A diamond Press Golem therefore requests Heated Carbon Pellets while another Press Golem makes the ordinary Carbon Pellets. The Mixer Golem can continue making brass at the same workshop.

Any ordinary furnace or blast-furnace recipe works, including chains: an Artisan asked for Smooth Stone Slabs fires cobblestone into stone, then stone into smooth stone, then crafts the slabs.

This is demand-driven, rather than general auto-smelting. Spare clay stays clay until an active recipe needs bricks. Requests are limited to the current recipe batch, renewed by an active worker and canceled when its order changes, it pauses, loses power or leaves the workstation. Once an input is paid, its actual pending output remains durable through interruption or packing.

A kiln batch takes the same time for one item as for a full bay, so each request is fired in bulk. The refinery sizes each charge for as many complete crafts as the drawer's stock allows. With 64 raw iron and a Mixer making iron blocks, one batch fires 63, enough for seven blocks. When an order needs several smelted things, such as glass and iron ingots, they go into the same batch in their own bay slots. Each is sized to what the other ingredients can pair with: 16 sand alongside 40 raw iron fires 16 of each. Every waiting golem's request joins the same batch. A request arriving while a batch is in its first half joins that batch instead of waiting a full cycle; the charge timer restarts. Items already in the bay count as on their way, so nothing is fired twice. While the rest of an order is still being made elsewhere, the refinery fires at most one stack ahead. An Artisan Golem moves up to four stacks of the raw input from its buffer for the kiln.

Preparation must increase the number of satisfied ingredients in the whole recipe. If an order needs both raw clay and a brick, the refinery preserves its required raw clay and cooks only the additional clay. It also preserves the existing washing path for dry metal-fines piles, keeping the two-ingot yield. The player's grid and pinned pattern are never ingredient sources for this work.

The refinery still needs rotation, water and lava. Higher RPM accelerates its heat lane. Recipes requiring a Kindled or Seething Basin still need the appropriate external heat; ordinary fan heat does not supply that recipe condition. An ordinary Project Table has no built-in heater and cannot honor a smelting request.

## Permanent fabrication knowledge

Completed engineering lessons now grant permanent fabrication knowledge. Making or completing another quest cannot remove that knowledge by changing a live advancement flag. On login and when checking a plan, existing saves also recover required knowledge from prior fabrication receipts. A player who already fabricated an Advanced Refinery or a Press Golem can use its earned drawings without repeating fan demonstrations or making a Gardener Golem.

Fresh players still need the lessons. Fabrication still requires the Project Table, the correct parts and empty constituent machines; a machine containing inventory or settings is not a valid sacrificial crafting part.

## Precision fitting colors

The Precision Funnel and Precision Chute retain their Create geometry. Selected frame faces now have oxidized green accents. Their ports, extraction policies and recipes are unchanged.

## Current 0.36.1 verification

- **231 required GameTests passed**. New cases cover a real three-golem diamond/brass line; clay preserved until demanded; raw-plus-cooked ingredient reservations; canceled and unpowered orders; overlapping ingredients; retained washing doubling; and old-receipt recovery for both refinery and golem drawings. Existing packed-machine, payment and persistence regressions remain green.
- **17 authoring tests passed**. The exported ZIP booted a dedicated server with seven chapters and 69 quests, then shut down cleanly. The test-only raw-clay/brick recipe and native test helper are absent from the shipped JAR.
- The native client, running the release JAR and pinned dependencies in a disposable world, selected Carbon Pellet, Diamond and Brass targets through real golem screens and network messages. Three workers produced **one diamond and two brass ingots**, left **32 clay balls and zero bricks**, and preserved the pinned oak-log grid. All carbon intermediates were consumed by the diamond order. Inputs and creative motors were supplied; this establishes integration, not a survival-rate estimate.
- A second native menu check simulated a pre-upgrade player with real fabrication receipts and missing fan-trial flags, then crafted the Advanced Refinery through the actual client/server Project Table transaction. The output arrived and the constituent parts were paid.

See [drawer](evidence/demand-drawer-0361.png), [workshop](evidence/demand-workshop-0361.png), [recovered drawing](evidence/restored-blueprint-0361.png), [crafted result](evidence/restored-fabrication-0361.png), [native receipt](evidence/demand-0361-client.txt) and [verification record](evidence/demand-0361-verification.json). Local logs and the reproducible disposable client live under `.local/demand-0361/`.

The 0.36.1 test used `dist/mycraft-demo-0.36.1.zip`, SHA-256 `6aece2d7f4f39db56b62b753a22897d4d5179dfbac7e0d921eef28d69a8218da`. No player save was edited.

## Earlier 0.36.0 verification

- **225 required GameTests passed**, including the existing table/golem regressions, both source streams, all mesh slots, finished resource acquisition, exact metal doubling, faster high-RPM processing, shared golem leases, native heated brass and pressing recipes, and the exact 8:1 carbon charge.
- Tests exercised full-drawer backpressure, retained fluid handles after destruction, packed in-flight work, an actual survival break and block-item replacement, and empty reset with fitted-part returns. A separate paid golem charge survived full storage, packing and power loss before depositing exactly once.
- **17 authoring tests passed**. Quest validation reports seven chapters and 50 journal entries. The release contains three additional quests, bringing the book to 69 quests.
- Native client inspection used supplied parts and creative motors in a disposable copy of the Sky Island template. It exercised the real drawer and Plant screens and sent JEI target selections through the golem screen and network payload. With both golems sharing the refinery, a receipt recorded **68 brass ingots, 34 iron sheets and six gold ingots**, two worker leases, and the original pinned oak-log grid intact. Initial metal stock was supplied, so these numbers demonstrate processing and integration, not a survival production-rate benchmark.
- Native screenshots show the model, shared drawer, three-mesh control screen, golem target screen and changed fitting colors. Player saves were untouched. See [client receipt](evidence/advanced-036-client.txt), [workshop](evidence/advanced-refinery-036.png), [shared drawer](evidence/advanced-drawer-036.png), [Plant](evidence/advanced-plant-036.png), [Mixer](evidence/mixer-golem-036.png) and [fitting colors](evidence/precision-colors-036.png).

Logs and the disposable harness are under `.local/advanced-036/`. The launcher import is `dist/mycraft-demo-0.36.0.zip`, SHA-256 `513d0a650e375990b2593389a6e6d58724b6302e5d96450dba88d81e6370ffe4`. The [verification record](evidence/advanced-036-verification.json) identifies the imported-server rehearsal and logs.

## Implementation notes

The kinetic refinery composes a Project Table storage object rather than replacing or duplicating its grid/drawer logic. That embedded object needs a valid Project Table block state; its owner supplies lifetime, menu-distance checks and dirty notifications. Golems resolve the real refinery through the existing `GolemWorkstation` contract, with four leases on this workstation. Item-order payment uses a cloned drawer and complete matching, including overlapping ingredients and crafting remainders.

New menu data was appended after the existing Project Table data positions. Keep those indices stable when extending the screen. Cached fluid-port handles check that their host is still present. Release and GameTest builds run sequentially. Source, GameTest success, packaged boot and native visual inspection remain separate evidence.
