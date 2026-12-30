# Workshop production

Use a **stock target** when you want a golem to replace parts other machines use. Use a **reserve** when you want to keep materials for yourself. For example, a Press can keep 32 iron sheets in the drawer while leaving one stack of iron ingots for your own crafting.

On the Press, select Iron Sheet, open **Order**, choose **Maintain stock**, enter **32** and click **Apply**. On its Project Table or Advanced Refinery, open **Reserves**, select Iron Ingot, enter **1** and click **Apply**. Both controls work before you craft the coordinator. New manufacturing orders default to **Craft 1**. The Gardener and companion default to **Continuous**. Existing personal orders keep their saved policy.

## Give the station an order

1. Craft a **Workshop Coordinator** from a Precision Mechanism, two Redstone Links, a Brass Casing and an Electron Tube. Crouch-use the module on a Project Table or Advanced Refinery. It travels with the station when you pack it or upgrade the table to a refinery.
2. Attach and power your workers as usual. Leave their personal recipe target empty to make them available for station jobs. A regular Project Table and an Advanced Refinery each have four worker leases.
3. Select **Production** in the top row. Drag a product from JEI into the outlined target square, or click the square with a hotbar sample. The arrows beside the recipe select the variant. Hover over its name to see the complete recipe ID.
4. Choose **Keep in stock** and enter a quantity in items, or select **Continuous**. Click **Add order**. A Coordinator holds 16 orders; [Order Ledgers](#order-book-capacity) raise that to 64 on an Advanced Refinery. Type part of an output name into Find output, then scroll over the rows or use the arrows. Filtering only changes your view. Your selected draft stays open and hidden jobs continue running. Select a row to see its status, edit the recipe or quantity, pause, resume or remove it. **New** starts another draft.
5. Open **Crew** to see which workers are attached, their locations and their current jobs. A stopped shaft, a protected ingredient and a missing specialist call for different fixes. Hover over a shortened status to read it in full.

![Workshop production showing four of four iron sheets in stock and zero pending](evidence/workshop-production.webp)

### Keep one Order Ledger in stock

Use the [connected Mixing and Pressing Houses](workshop-tiers.md#supply-the-press-from-a-mixing-house). Keep the powered Artisan diagonally in front of the press’s collection barrel. If you used **Craft 1**, click **Clear** on the Artisan to free it for station work.

1. Fit a Workshop Coordinator to the Project Table. Leave one Order Ledger in the drawer with one Precision Mechanism, one Book and one Electron Tube.
2. In **Production**, choose **Order Ledger**, set **Keep in stock** to **1** and click **Add order** once. Feed the mixer one copper ingot and one zinc ingot with Kindled heat.
3. Check the press’s front barrel. Both Brass Sheets wait there while Orders says **Stock satisfied** and Crew says **Ready**.
4. Shift-click the ledger out of the drawer. The Artisan takes both sheets and replaces the ledger. **Crew** may briefly show **Collected ingredients** before crafting starts. **Paid 1** and **Short 0** in **Trip** mean the replacement is underway. Leave the order running.

**Save two Brass Sheets for [the next pair of funnels](workshop-tiers.md#fit-the-next-pair).** If you’ve taken the ledger and the Artisan needs both sheets, pause **before feeding the mixer**. In **Production → Orders**, select the Order Ledger row and click **Pause**. Wait for **Paused** on its own with **0 pending**. Run one batch and shift-click both sheets out of the press’s front barrel. Run another batch, then click **Resume** on the same row to refill the ledger.

If you pause with **1 pending** in this single-order setup, the Artisan has already spent that pair. The ledger still finishes. Leave the order paused to take the next two sheets.

Hover over a row or its pending count. All orders for the same item show the same station total. **Paused · finishing paid work** applies to this order, even with **0 pending** if a worker is still making parts.

## Before a trip

Open **Production → Trip** at a placed Project Table with a Workshop Coordinator. Select a **Keep in stock** row in Orders first. With no selection, Trip prefers Stone Bricks. Switching between 30, 60 and 90 minutes keeps the same orders and stock. The clock shows the ticks each trip would take at 20 TPS. No time estimate is available for the work. The crew needs loaded chunks and a builder needs you online, in the same dimension and less than 128 blocks from the plan anchor.

**Read one drawer.** A target of 2,048 counts 2,044 on hand plus four paid as covered. Those four are still with a worker. They can belong to a different job. They become usable when deposited. Hover over a line for the reserve floor, variants and the crew's reason for waiting. With 64 protected plain bricks and four named bricks you can meet 68 while having zero plain bricks free.

### One load for the landing

[See both outcomes in the workshop](evidence/trip-818/README.md) · [Follow two batches through the crew](evidence/machinist-818/README.md)

1. Keep **68 Stone Bricks** with the four-stone crafting recipe. Protect one stack and start with 64 plain bricks. Leave the order running and wait to add stone. Attach a powered producer and a separate powered Artisan.
2. Anchor a personal **Footpath lanterns** print near the builder. Leave four paving cells open. Use plain paper on the idle Artisan with a clay brick in your offhand. Release its redstone brake. If the Artisan took an unpaid production order, pause that order first, assign the builder, then resume.
3. Charge a separate courier. Register one local input face on an empty barrel or another Project Table with the Omni-Tool. Set **Order → Power and routes → Deliver**, give it a plain Stone Bricks sample and leave Deliver **off**. Unlock the receiver for the worker even if you have a key. Clear and relink a replaced or unverified port.
4. Open **Trip**. Read who goes first above the two **If** buttons. Those buttons only compare alternatives. The action below the preview changes the next pickup. **Repeat off** means the courier can make one requested trip without taking the next load too.

| Before supplying four stone | First four | Four more stone without changing controls |
| --- | --- | --- |
| Leave the builder working | Path paved | Four spare at home |
| **Queue 4 once** | Receiver gets four, path waits | Path paved, receiver still has four |
| **Undo send** before pickup | Path paved | Four spare at home |

**When the choice takes effect.** If four plain bricks are already free, **Send 4 now** tries immediately. Otherwise the courier gets one chance at the builder’s next funded turn. Keep the builder running. There is no extra reserve. Other consumers can still spend free stock. Undo leaves paid crafting intact. Pausing the order cancels its unpaid instruction. A builder can still craft and pave while the order is paused. Use its redstone brake to stop it.

**Check the trip.** If the path, stock, rights or destination no longer qualify at pickup, normal building continues. Check the path and the receiving inventory. After pickup use **Recall** at the courier. Keep the original sending table accessible until it docks. If someone supplies two plain bricks en route, the courier tops the receiver up to four and brings two back for the path. Named bricks do not meet that need. [Follow a changed receiver and returning cargo](evidence/archivist-818/README.md).

**Ordinary Deliver repeats.** [Manual controls](evidence/expedition-811/README.md) still work. Brake the builder and enable Deliver for repeated loads of up to 16. It can take four for two spaces, leave two and bring two back. Recall alone allows another trip. Turn Deliver off before the next pickup and release the brake to favor paving. Both jobs enabled together can race.

### Leaving the workshop

**Before pickup**, stay less than 128 blocks from the plan anchor. Height counts. The builder needs you nearby to give the courier its turn. Wait for **OUTBOUND · cargo 4** if you want to see the load leave. **Paid 4** means a worker is producing four. You can see both at once when the worker has started a refill.

**After pickup**, a courier can reach the port while you’re farther away. The route needs to keep ticking. At delivery you must be online in that dimension and the courier must still have access. Cargo can come back. Paving needs you near the plan again.

**On return**, let Trip refresh. Check the path and the port before adding stone or sending again. **4 here** counts the plain bricks there now. Work can resume as you approach, so the count cannot tell you when they arrived. With the path paved, four at the port and 64 at home, **Short 4** is the gap to Keep 68. [Compare three returns to the same workshop](evidence/trip-825/README.md).

An unloaded receiver is unknown. Last seen shows a count and game tick from this visit. It cannot fund a job. The [Sky mill travel replay](evidence/examiner-811/README.md) recorded both deliveries and stalls while away.

## Request items from the workbench

Fit a **Workshop Coordinator** to an **Advanced Refinery** and attach or dock at least one golem. Open **Station → Workbench** and close **Filters** or **Item sides**. [**Request** replaces **Supplies** above the drawer](evidence/376-transfer/request-crew.png). A plain Project Table keeps **Supplies** at every level, even with a Coordinator.

This works on placed and belt-mounted refineries. With an empty cursor, click **Request** or drag an item from JEI onto the button to choose it immediately. To try [three Iron Sheets](evidence/376-transfer/request-ready.png), power a Press Golem facing the refinery, clear its personal recipe and put three unreserved Iron Ingots in the drawer.

1. Choose the item. Drag it from JEI into the outlined square, or click the square while holding a sample. The sample stays on your cursor and nothing is stored. Right-click the square to clear it.
2. Enter a quantity from 1 to 999, or click **1** or **Stack**.
3. Check the plan. Each row shows an item, what it needs and what is on hand:
   - **Green** rows are covered by the supplies. Reserved stacks don't count.
   - **Cream** rows are made by a golem, with the step and the number of runs.
   - **Amber** rows are missing. The row says how many to supply, mentions a protected reserve if one holds them back, and explains why nothing here can make them.
   - **Red** means this crew cannot produce the item at all, for example a crafting recipe with only a Press attached.

   Scroll over the plan to see more rows and hover over a row for details. The line under the plan gives the verdict.
4. Click **Request**. The station checks the plan again with the current stock and crew. If it is still ready, it adds an ordinary **Make once** order to **Production**. That order leaves the book once its items are delivered. A short or blocked request adds nothing, and the reason appears beside the title.

The plan only explains what the order would take. It never spends, reserves or queues anything, and it refreshes about once a second. Production fulfils the order exactly like one you add yourself, and you can pause, edit or remove it there. Changing a placed refinery's request to **Keep in stock** or **Continuous** makes it a standing order; finite orders can only be started from **Request** or from a belt.

## Order book capacity

The order book and the crew are separate limits. The book is how many orders the station remembers. The crew is how many are worked at once: each attached worker carries one job at a time, and a station leases up to four. The title of **Production** shows both, for example **Orders 12/32 · 2 running**. Hover over it for the details.

| Station | Orders |
| --- | ---: |
| No Workshop Coordinator | 1 |
| Workshop Coordinator | 16 |
| Advanced Refinery with 1, 2 or 3 Order Ledgers | 32, 48 or 64 |

Craft an **Order Ledger** from a Precision Mechanism, a Book, two Brass Sheets and an Electron Tube. Open **Components** on a placed, upgraded or belt-mounted Advanced Refinery that already has a Coordinator, pick up the ledger and click **Install**. Ledgers stay with the station when you pack it or carry it on a belt. A Project Table keeps the 16-order book. Fit ledgers after upgrading it to a refinery.

To send both sheets from the press to the Project Table, follow [From Presswright to Order Ledger](village-workshop-houses.md#from-presswright-to-order-ledger). This uses a personal **Craft 1** order.

Ejecting a ledger never deletes an order. If the book now holds more orders than it can take, every order keeps running and **Add order** stays unavailable until finished or removed orders bring it back under the limit. Editing, pausing and removing still work. The Coordinator can be ejected only after its ledgers and its orders are gone.

## What gets counted

A target counts physical items of that type in the shared drawer, including items kept in reserve. The station also accounts for output already paid for by its workers. The player's grid, local golem buffers and neighboring chests are outside that count. Whole recipes may produce a little more than a target. Chance recipes keep their original odds and can take several attempts.

For example, a target of **four sheets** with a reserve of **one stack of iron ingots** can run from 70 ingots. The crew delivers four sheets and leaves 66 ingots. Take three sheets away and the crew can replace two before the reserve stops it. Add one more ingot to let it replace the third.

## How a crew shares the work

The coordinator rotates through enabled orders after successful assignments. It gives a job to a qualified, available worker. A Press can make a sheet, an Artisan can make its cogwheel, and an Assembly Golem can finish the sequence. Each uses its normal recipe, shafts, materials and equipment and earns its own practice. A personally configured golem keeps its own order. Pausing or editing a station order lets already-paid work finish.

The Precision Mechanism and Redstone Links put the module within reach of a brass workshop that has already built its first control components. A station with one worker can use the same order book before the player is ready to build a four-worker line.

## Extending the station

Add producers through the recipe and worker APIs that already execute the operation. `WorkshopCoordinator` chooses a recipe and an attached worker. The worker checks the recipe again, pays from the available drawer stock, carries the paid output and awards practice on completion. A worker can finish a paid assignment even after the player deletes the order.

Station identity, order ID and revision link an assignment to its issuer. Editing the recipe invalidates unpaid assignments for the old revision. Keep these identities when carrying a station through packing or an upgrade. When adding a new processing operation, exercise it with a second worker targeting the same product, a protected ingredient and a full output drawer. Each case affects when the worker can take materials or deliver its result.

### Recipe practice

Each worker remembers its own completed runs per recipe ID. At 1, 4, 9 and subsequent square numbers of runs it adds one percentage point of speed for that recipe, up to 10 points at 100 runs. The server's total golem skill speed cap still applies. An easy recipe cannot speed up a precision mechanism. Practice never grants free inputs or extra outputs.

Paid batches remember their original recipe even if you change the next order. Credit arrives when output is delivered. Ingredient preparation counts only successfully paid runs. Assembly earns one recipe run per finished product alongside existing step training. Hover the worker's learning display for its current or latest recipe. Docking and packing carry this progress. An Artisan inherits the best count for each recipe from its constituent workers.

## Train a Project Table or Advanced Refinery

The artwork plate under the workbench's left rail shows the station's level and a bar toward the next level (#140). Hover the plate, or **Lv** beside the crafting title, for the detail:

- **Station practice.** XP by trade and the XP left to the next level, in gold.
- **Bonus.** The refinery diamond bonus with its chance, or what still unlocks it.
- **Your skills here.** Your Mining, Harvest and Building ranks and the practice each of your crafts adds. These are your own progress, listed separately from the station's.
- **Fabrication knowledge.** How many integration plans you have learned.

Golem screens show the worker's current discipline on the same plate, in teal, and their learning detail on hover. The values come from data the menu already syncs and are rebuilt on the screen's tick, not every frame or grid change.

Stations start at level 1, earn one level per 128 total XP and stop leveling at 20. Packing the station, fitting it into a belt and upgrading it to a refinery preserve XP. A factory reset clears it.

Each paid recipe run earns 1 XP, including automated Project Table crafting and refinery mechanical crafting. A player crafting manually adds 1 XP for every 10 ranks in the matching skill, up to 4 extra XP. Turning one log into four planks counts once. Previews, simulated pulls and collecting the rest of an already paid batch earn nothing.

Data packs can classify modded outputs with the item tags `coppermine:station/mining`, `coppermine:station/harvest` and `coppermine:station/building`, in that priority order. Untagged food counts toward Harvest. Other untagged items count toward Building.

At **level 5 with 128 Mining XP**, each mineral fines pile consumed by the refinery wash line has a **0.01%** chance to add one diamond by default. Set `advancedRefinery.masteryDiamondChance` between 0 and 1 to change the probability or use 0 to disable it. If the drawer lacks space, the whole wash batch waits for room, including any diamond. Reloading or retrying delivery keeps the original roll. Washing gives no crafting XP.
