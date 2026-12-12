# Advanced Refinery and benchhands · Copperline 0.36.1

The Advanced Refinery integrates two Cobble Crucibles, a Deepslate Core, Gearbox, Paired Roll Crusher, Quarry Refinery, Project Table, Integrated Kiln, Thermal Exchanger and Hydraulic Washing Chamber. It generates and processes both rock streams into one counted workshop drawer. The crafting grid remains available throughout production.

## Fabrication and installation

1. In JEI, find **Twin-source Refinery Works**. Fabricate it at a Project Table from **two empty Cobble Crucibles**, a **Deepslate Crucible Core**, **Gearbox**, **Paired Roll Crusher** and **Quarry Refinery**. It requires the existing milling and crushing lessons.
2. Combine the works with a **Project Table**, **Integrated Kiln**, **Thermal Exchanger** and **Hydraulic Washing Chamber** in the second Project Table fabrication plan. It requires the washing and fan-heat lessons. A packed Project Table or Integrated Kiln is accepted: their items, and the table's fitted Barrel Drawers, move into the new refinery's drawer, and their settings reset. Any other part that still holds something (fluid, crucible stock) is refused, so nothing can silently disappear.

**Upgrade a table where it stands.** Crouch-use an empty Advanced Refinery on a placed Project Table. The refinery takes the table's place and facing, keeps its grid, drawer stock and fitted Barrel Drawers, and resets its pinned pattern, side outputs and name. You get the empty Project Table back. Golems in front of it switch to the refinery on their own.
3. Place the refinery and connect rotational power to a side bearing. Fill its **1,000 mB water** and **1,000 mB lava** reservoirs using buckets or fluid pipes. Both fluids remain operational media. Removing either stops the integrated line.
4. Ordinary use opens the crafting grid and drawer. **Plant**, beside that screen, opens the machine controls. Crouch-use also opens Plant. Install **Fiber**, **Copper**, **Brass** and **Iron Meshes** in their individually labeled slots, or use each mesh on the block. There is a slot for every kind of mesh, and each charge uses the next fitted one.
5. The default settings run both sources and refining. Plant lets you switch **Cobble**, **Deep** and **Refine** separately. A redstone signal pauses the entire refinery. It leaves golems under their own power and redstone controls.

**The refinery is still a kiln.** Plant has three tabs: **Plant**, **Kiln** and **Smelt**. Smelt has nine input and nine output slots for your own smelting, the way a furnace works. Its stacks take empty bay slots alongside the refinery's work and come back to the Smelt outputs, never to the drawer. It runs even with Refine switched off. The table's **Smelt** button opens this tab directly.

The full part cost is split across two recipes because the constituent machines and core exceed a normal crafting grid. No hidden prerequisite machine needs to remain in the world.

## Processing and storage

The cobble side follows the existing milling-to-sand, milling-to-gravel and gravel-crushing recipes. Each completed charge uses one installed weave, cycling between occupied mesh slots. The base crushing outputs remain available. Meshes are reusable and provide the existing quartz-chip, luminous-grit/gold, lapis/amethyst and tin/coal-dust recipes. With all four fitted, each specialty receives one in four cobble charges; remove unneeded weaves to concentrate that specialty. The deepslate side follows the existing deepslate-crushing recipe for redstone grit.

The shared drawer automatically consolidates the line's materials using their existing packing recipes. It washes metal-fines piles, then smelts the washed piles into ingots. **Nine metal fines make one pile; washing yields two washed piles, which produce two ingots.** Washing provides the metal doubling. Quartz chips, luminous grit, redstone grit, lapis concentrate and clay dust follow their existing consolidation recipes. Remaining coal dust, flint and other byproducts stay in the drawer.

The refinery uses the same Project Table implementation for counted stacks, the nine-slot grid, pinned patterns, Find, sorting, scrolling, extraction crafting and side settings. It starts with 27 drawer groups and accepts the same Barrel Drawer and Packed Barrel Drawer upgrades, up to 243 groups. Each group holds four stacks of its item until you feed the refinery [Storage Matrices](#storage-matrices). Crouch-use an upgrade on the block to install it. Production and golems use the drawer while leaving the player's crafting grid untouched.

The installed kiln has its own 32-slot bay, separate from the drawer. Open **Kiln** in the Plant screen to watch it. Each heat charge loads full stacks of washed piles from the drawer (and any golem's requested ingredient first), cooks the whole bay together and returns the results to the drawer. Higher RPM speeds up this advanced washing and fan-heat installation. The fan heat charge is `ceil(configured single-fan kiln interval × 32 / RPM)` ticks, plus admission and output handling. At the current defaults, 32 RPM takes 153 heat ticks and 128 RPM takes 39. The standalone kiln's timing is unchanged. Stress scales with the configured impacts of the paid drills, millstones, crushing wheels and five fans. The refinery generates no rotational power. At default impacts that is 58 SU per RPM, or 14,848 SU at 256 RPM. Two Advanced Heavy Water Mills or one Industrial Heavy Water Mill will run it at full speed without water; see [sealed water mills](waterwheel-gearing.md#seal-the-water-in-advanced-and-industrial-mills).

Finished results return to the shared drawer. A full drawer holds the actual finished products, stops further source charges, and resumes when space is available. Mining packs the drawer, grid, pinned recipe, fitted drawers, meshes, fluids, controls and in-flight work into one unstackable item. Empty and drain the machine, finish pending work, then use **Reset** in Plant to return fitted parts and restore a stackable factory-default machine.

## Feeding a refinery with golems on every side

Four golems take the four sides, and heat or power often sits below. Items still get in three ways:

* **Drop them on top.** The refinery catches item entities that land on its top face and puts them in the drawer. Throw items on it, run a belt off its end above it, or eject from a funnel or chute over it. Rotation never goes through the top, so nothing there needs to turn.
* **Feed a golem.** Every golem is an intake port for the station it faces. A belt, funnel, chute or hopper that inserts into a golem puts the items straight into the drawer. Nothing can be pulled out of a golem this way.
* **Let golems fetch.** Golems take what a job is short of from chests, barrels and vaults in reach, and also from a **Depot** or **belt** beside them. They take from those but never put anything on them. See [Golem reach](golem-reach.md).

## Station modules

A module adds a capability to a table. Crouch-use it on a Project Table or Advanced Refinery to fit it. Modules stay through packing and through the in-place upgrade from table to refinery, and **Reset** gives them back. The **Toolmaking Module** adds the **Tools** bench, where an Omni-Tool is mended, upgraded and given new functions, and lets an Artisan mend tools there; see [Metallurgy and the Omni-Tool](metallurgy-and-tooling.md). The **Mechanical Crafting Module**, for the refinery only, adds a [crafting grid](#crafting-grid).

## Crafting grid

The **Mechanical Crafting Module** gives the refinery a crafting grid as large as the Mechanical Crafters fed into it. Craft the module from two brass sheets, two Mechanical Crafters, two crafting tables, a brass casing and an electron tube. It fits an Advanced Refinery only, because crafters need rotation.

1. Crouch-use the module on the refinery to fit it.
2. Crouch-use stacks of **Mechanical Crafters** on the refinery to feed them in. The grid is the largest square the crafters fill: 9 make 3×3, 16 make 4×4, 25 make 5×5, up to 81 for 9×9. Each crafter adds the stress of a placed one.
3. Open the grid from the **Craft** tab of the Plant screen, or the **Grid** button beside the table.

The grid works Create's own **mechanical crafting** recipes that fit it, such as Crushing Wheels at 5×5, and ordinary crafting-table recipes. JEI's Mechanical Crafting page lists the refinery as a place to make them. Place the items in the grid's lit cells, then press **Craft** for one, or **Craft all** (or shift-click Craft) for as many as the grid holds, up to a stack of the result. The ingredients are paid when crafting starts. The crafters then work at the refinery's speed: one craft takes 256 work per filled cell (at least one crafting-table craft), and each extra craft in a batch adds a quarter of that. Results come out in four output slots. Items left in the grid stay there, as on Create's crafters. **− Crafter** takes one crafter back, once the cells it would remove are empty. **Reset** returns every crafter and the module.

Golems at the refinery use the grid too. An Artisan in Crafting mode, or a Mixer Golem, can be set to a mechanical crafting recipe. A golem that needs such a part as an ingredient also plans it. Golems pay from the drawer, not the grid, and only while the refinery turns. A recipe larger than the grid waits, with a status that says what size it needs.

New large recipes use Create's `create:mechanical_crafting` format (`pattern`, `key`, `result`, up to 9×9), so a recipe needing a 7×7 grid is simply a 7×7 pattern. Create's own Mechanical Crafters can make them too, with an array of that size. The largest grid is a server setting, `craftingGrid.maxSize` in `mycraft-server.toml` (3 to 9, default 9).

## Storage Matrices

Every drawer slot of a Project Table, Advanced Refinery or Artisan buffer holds **four stacks** of its item: 256 cobblestone, 64 ender pearls, or 4 buckets. Feed a table **Storage Matrices** to make every slot deeper. Crouch-use a stack of them on the table or refinery to feed the whole stack. Matrices are consumed, and there is no limit to how many one table takes. Hover a drawer slot to see its count, its capacity and the table's stacks per slot.

| Matrix | Recipe | Adds to every slot |
| --- | --- | --- |
| **Storage Matrix** | 4 barrels, 4 planks, 1 log | +4 stacks |
| **Andesite Storage Matrix** | 4 Storage Matrices, 4 andesite alloy, 1 andesite casing | +24 stacks |
| **Brass Storage Matrix** | 4 Andesite Matrices, 4 brass ingots, 1 brass casing | +144 stacks |
| **Precision Storage Matrix** | 4 Brass Matrices, 4 diamonds, 1 precision mechanism | +864 stacks |

Each tier adds six times the one below it, so crafting four into the next tier is worth 1.5 times feeding them separately. Barrel Drawers still add more slots; matrices make each slot deeper.

Matrices stay with the table when it is packed or upgraded into a refinery. Resetting an empty table gives them back as the fewest matrix items that add up to its depth.

A slot already holding more than its capacity keeps everything; this happens in a table from before matrices existed. You can take items out, but nothing more goes in until it is back under capacity or you feed more matrices. Its tooltip says so. The refinery's own production stops adding a product whose slot is full, so feed a busy refinery matrices early.

## Andesite from the line's own gravel

Turn on **Andes.** in the Plant screen. Each charge mills three cobblestone down to gravel, mills two of those for flint (their iron fines go to the drawer), and compacts two flint and one gravel with 100 mB of lava, using Create's own recipe. The lava reservoir now holds 4,000 mB. The first 1,000 mB is the operating charge, and andesite only uses what is above it, so it can never stop the plant. Pump in lava, or leave lava buckets in the drawer: the refinery empties them into the reservoir and keeps the buckets.

## Artisan Golem

Fabricate it at a Project Table from a **Mechanical Assembly Golem**, a **Mixer Golem**, a **Press Golem**, a **Stone Crucible** and a **Barrel Drawer**. Drag a target from JEI as with the other golems; it picks the first mode that can make it, and **Mode** switches between:

* **Process**: mixing, pressing and compacting, plus Create's item application and deploying (the andesite casing is item application). With a **Mechanical Saw** fitted, it also runs Create's cutting recipes.
* **Crafting**: any ordinary crafting-table recipe.
* **Assembly**: a whole Sequenced Assembly recipe as one batch, every step's parts paid up front.

Fit an **axe**, an **Omni-Tool** or a **Mechanical Saw** in its tool slot (or use one on it) to strip logs, and a saw to cut. An axe or Omni-Tool loses one durability per log; the saw does not wear. You don't have to fit tools by hand. When a step needs a tool it doesn't have fitted, the Artisan takes one from its buffer or the drawer. It prefers a saw, then the axe with the most uses left. The tool it takes off goes into its buffer for next time. If there is no such tool, it crafts one when the stock can: a wooden axe from planks and sticks, or a saw. It never crafts an Omni-Tool for itself. For a stripped log it chooses stripping before Create's saw cutting, because stripping works with either tool.

**Batches.** Each Artisan batch makes as many of the target as the stock allows, up to one stack of the product: sixteen logs become a stack of planks in one batch. Every craft in the batch is still paid whole, one at a time. A batch takes one craft's time plus a quarter of that for each extra craft.

An **Omni-Tool** in its slot learns woodcutting from the logs it strips and speeds the Artisan up as it levels (no player earns skill from golem work). The Artisan keeps it mended with the tool's core material from its stock. When it wears out, the Artisan fetches that material from storage in reach, or makes it, and mends the same tool. It never swaps a worn-out Omni-Tool for another tool. With a **Toolmaking Module** on its station, the Artisan has a fourth mode, **Tooling**, in which it mends worn Omni-Tools left in the drawer. Its 4,000 mB basin takes buckets or pipes, and its built-in **Stone Crucible** fires a lava bucket from eight cobblestone, four burnable logs and an empty bucket, so it can supply its own lava for andesite or the refinery's reservoir.

It makes missing parts the same careful way as the other golems, and keeps those parts in its own **Buffer** (open it from its screen). Only finished targets go into the table or refinery, so spare shafts from an alloy pair stay in the buffer for the next order. From logs, andesite and iron nuggets it makes andesite alloy, shafts, cogwheels, large cogwheels and andesite casings.

## Mixer and Press Golems

Fabricate both at a Project Table. The **Mixer Golem** includes a real Mechanical Mixer and Basin. The **Press Golem** includes a Mechanical Press, Depot and Basin. Their plans also require brass sheets, cogwheels, a shaft and an electron tube. Both plans, and the Artisan Golem's, open with golemwork, which you learn by fabricating your first Gardener Golem. The golem quests are in The Toolmaker's Bench.

Place a golem facing the workshop, at the same height or one block above/below it. Connect a shaft to the rear, bottom or top of its personal dock. A drive underneath can power another machine directly above the worker. A Mixer Golem needs at least 32 RPM. An ordinary Project Table admits one golem; an Advanced Refinery admits four.

**The refinery is a gearbox.** Rotation goes in or out of the four sides and the bottom (never the top, which catches dropped items), so one drive powers the plant and everything around it. For four golems, put a gearbox under the refinery and a vertical gearbox under each golem. The refinery feeds the gearbox below it, that gearbox feeds the four beneath the golems, and each of those turns its golem from underneath. Power the refinery from any side or from below. As with any Create gearbox, two drives at different speeds will break.

Open the golem and drag an output directly from JEI into its target square. Alternatively, pick up an inventory sample and click the target square. Selecting a target never consumes that sample. Use the arrows to choose a recipe variant. Mixer Golems run native Create mixing recipes. Press Golems run native pressing and compacting recipes, including sheets and Carbon Pellets.

An order withdraws a complete ingredient batch atomically. An `8 Coal Dust + 1 Flint` order waits for all nine ingredients, then spends exactly that ratio. Paid outputs and progress survive full storage, redstone pause, power loss and packing. The golem deposits completed items in the workshop drawer.

Each new golem has a **2,000 mB, single-fluid basin compartment**, filled/drained with buckets or pipes. Recipes needing different fluid types simultaneously wait rather than consuming a partial order. Fluid results remain in that reservoir for extraction. Native heat requirements still apply. Put a fueled Blaze Burner or Solar Heat Receiver beneath the golem or workshop for heated recipes; the refinery's ordinary fan-kiln heat does not replace Kindled or Seething basin heat.

Three optional Quarry Works quests explain the new machines and add journal entries. **A works beneath one bench** rewards one Packed Barrel Drawer after fabrication, giving the new production line useful storage immediately.

## Golems make their own parts

Choose a target as before by dragging it from JEI onto the golem. The **Mixer Golem** now also accepts any ordinary crafting-table recipe, after its mixing recipes; use the arrows to pick one.

When an ingredient is missing, a golem makes it from the workshop's own stock instead of waiting. It works down the chain as far as it needs to: crafting-table recipes for any golem, its own Create recipes (mixing for the Mixer, pressing and compacting for the Press), and firing in a refinery's kiln. A Press Golem set to **Diamond** compacts its own carbon pellets from coal dust and flint, has the kiln fire them, then presses the diamond. Each sub-craft costs its crafting time, one assembly step (2,048 work) or the native recipe's time, and nothing is taken until it finishes.

Sub-crafts run in batches too. The golem makes as many as it takes to finish the most complete orders the stock allows, and no more: four logs for a chest-making Artisan become sixteen planks in one go, for two chests. If the rest of the order is still missing, it makes one at a time as before. Both rates are server settings in `mycraft-server.toml`: `golems.batchMax` (most crafts in one batch, 64) and `golems.batchExtraWork` (time for each extra craft as a share of one, 0.25).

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

Current import: `dist/mycraft-demo-0.36.1.zip`, SHA-256 `6aece2d7f4f39db56b62b753a22897d4d5179dfbac7e0d921eef28d69a8218da`. Restart the development client to load it. No player save was edited.

## Earlier 0.36.0 verification

- **225 required GameTests passed**, including the existing table/golem regressions, both source streams, all mesh slots, finished resource acquisition, exact metal doubling, faster high-RPM processing, shared golem leases, native heated brass and pressing recipes, and the exact 8:1 carbon charge.
- Tests exercised full-drawer backpressure, retained fluid handles after destruction, packed in-flight work, an actual survival break and block-item replacement, and empty reset with fitted-part returns. A separate paid golem charge survived full storage, packing and power loss before depositing exactly once.
- **17 authoring tests passed**. Quest validation reports seven chapters and 50 journal entries. The release contains three additional quests, bringing the book to 69 quests.
- Native client inspection used supplied parts and creative motors in a disposable copy of the Sky Island template. It exercised the real drawer and Plant screens and sent JEI target selections through the golem screen and network payload. With both golems sharing the refinery, a receipt recorded **68 brass ingots, 34 iron sheets and six gold ingots**, two worker leases, and the original pinned oak-log grid intact. Initial metal stock was supplied, so these numbers demonstrate processing and integration, not a survival production-rate benchmark.
- Native screenshots show the model, shared drawer, three-mesh control screen, golem target screen and changed fitting colors. Player saves were untouched. See [client receipt](evidence/advanced-036-client.txt), [workshop](evidence/advanced-refinery-036.png), [shared drawer](evidence/advanced-drawer-036.png), [Plant](evidence/advanced-plant-036.png), [Mixer](evidence/mixer-golem-036.png) and [fitting colors](evidence/precision-colors-036.png).

Logs and the disposable harness are under `.local/advanced-036/`. The launcher import is `dist/mycraft-demo-0.36.0.zip`, SHA-256 `513d0a650e375990b2593389a6e6d58724b6302e5d96450dba88d81e6370ffe4`. The [verification record](evidence/advanced-036-verification.json) identifies the imported-server rehearsal and logs. Restart the development client to load the new blocks and generated quest book.

## Implementation notes

The kinetic refinery composes a Project Table storage object rather than replacing or duplicating its grid/drawer logic. That embedded object needs a valid Project Table block state; its owner supplies lifetime, menu-distance checks and dirty notifications. Golems resolve the real refinery through the existing `GolemWorkstation` contract, with four leases on this workstation. Item-order payment uses a cloned drawer and complete matching, including overlapping ingredients and crafting remainders.

New menu data was appended after the existing Project Table data positions. Keep those indices stable when extending the screen. Cached fluid-port handles check that their host is still present. Release and GameTest builds run sequentially. Source, GameTest success, packaged boot and native visual inspection remain separate evidence.
