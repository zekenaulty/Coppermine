# A workshop on your Work Belt

Wear a Work Belt in its Curios belt slot and press **E** to open it. You can also use a held belt or its separate terminal. Opening the belt does not require a Belt Terminal fitting. The Omni-Tool’s **Shift + middle-click** selector shows belt status and maintenance controls.

The selector shows the held tool, its selected mode and condition, and its available functions. Choosing a mode retains the existing sneak-use alternate. The selector key remains rebindable in Minecraft's Coppermine Equipment controls.

## Open the belt with the inventory key

While a Work Belt is worn in its Curios belt slot, the inventory key (**E**) opens the belt instead of the player inventory. If a Project Table is fitted to the belt, **E** opens its **Workbench**. Otherwise it opens the belt's **Supplies**. A belt held only offhand, for fitting, leaves **E** alone. Creative mode keeps its item tabs.

The lower **Inventory / Belt** tabs and **Worn gear** card keep carried items, armor, offhand equipment and Curios available directly on the storage, crafting and refinery screens. The hotbar stays visible. When a worn belt's own supplies are already displayed above, the lower section stays on player inventory and says **Belt ↑** instead of showing the same storage twice. Equipment, refinery controls and other views without those upper supplies retain the lower Belt tab. A separate worn belt remains available when the open workshop belongs to a held belt or placed station.

Belt cells answer clicks the same way on every screen (#536). With an empty cursor, left-click takes a stack and right-click takes half of one, rounded up. With a stack on the cursor, right-click stores one. **Shift-click** sends a stack to the other storage you can see. From belt supplies shown above, that is your inventory. From the lower **Belt** tab, it is the station, because your inventory is hidden behind the tab. If the station can't use the item, nothing moves.

Closing the screen returns belt items still on your cursor to the belt they came from (#542). Anything the belt has no room for goes to your inventory. Items you picked up anywhere else go to your inventory, as in Minecraft.

Most other screens have a small **Bag / Belt** switch above your inventory while you wear a belt with storage (#955): vanilla furnaces, crafting tables, chests and workstations, the kiln, Coppermine chests, your companion's and most golems' own pages, and Create and other mods' screens that show your 27 main slots. **Belt** shows your belt's cells in place of the bag, with the same clicks as above. Scroll over them to turn pages. Shift-clicking an item in the machine or your hotbar sends what would reach your bag to the belt, even when the bag is full. Double-clicking doesn't collect matching items while **Belt** is showing. The machine still decides what it accepts. Every screen opens on **Bag**. See it in a [furnace](evidence/belt-switch/furnace.png), a [scrolling chest](evidence/belt-switch/scrolling-chest.png) and [your companion](evidence/belt-switch/companion.png).

These screens have no switch:

- Orders, Production and Reserves don't show your main inventory.
- The Precision Funnel, conduits, Assembly Golem and milling outlet only use it to pick samples.
- Your own inventory keeps its **Belt** button, and the Curios page has neither.
- A belt in your hand doesn't count. Wear it.

On crafting tables, furnaces and other screens where JEI itself provides the **+** button, it uses your bag first, then any page of the worn belt, whichever side is showing. Shift-click it to fill as many sets as both hold. Mods that handle **+** themselves still use only the bag, and so does the 2×2 grid in your own inventory. A belt opened from your hand can't show its own supplies on Engines or Fluids, and the lower **Belt** tab has no Find or filters.

With an empty cursor, choose **To Belt** beside **Sort** on the lower **Inventory** tab. It puts what fits from the 27 main inventory slots into your **worn** Work Belt, even when a different belt or a placed machine is open. Matching stacks fill first across all pages. A search filter only changes the view. Items that don't fit stay in their original slots. Packed workers need an individual deposit. The nine hotbar slots, selected item, gear and crafting grid stay put.

Pick up a stack and click **+ Belt** beside the offhand slot. It searches every page, merges matching items first and leaves any excess on the cursor. The target is the open belt, or your worn belt at a placed station. If you open a held belt and select the lower **Belt** tab, the target switches to your worn belt.

The top tabs are **Station**, **Reserves**, **Fluids**, **Engines** and **Production**. In short windows, hover over the initials **S R F E P** for the full names. Unavailable features stay dimmed. From the other four tabs, **Station** reopens the task you last used (#546). Inside Station, the left column shows the fitted controls in order — **Workbench** (or **Supplies** on a base belt), **Belt**, **Refine**, **Smelt**, **Craft grid** and **Golems**. **More** opens Equipment, Item sides or Companion where available. **Belt** controls the magnet and portable refinery.

See the [full belt tabs](evidence/station-tabs/belt.png) and [compact workbench](evidence/station-tabs/workbench-compact.png) in Minecraft.

Ordinary Minecraft inventory still has a **Belt** button beside Skills when a belt is equipped. Existing inventory-return visits and their Back control remain supported. Put down a carried item before using station-navigation shortcuts.

You can pick up the worn belt from the embedded equipment card with an empty cursor. In the belt's own
screen or fitted workshop, this opens ordinary Minecraft inventory with that belt still on the cursor.
At an independent placed Project Table or refinery, the station stays open: its controls rebuild, the
personal section switches to ordinary inventory, and unavailable belt controls disappear. The removed
belt keeps its stored supplies, fittings and saved workshop state. You can place it in inventory or equip
it again. Click the worn belt while holding another belt to swap them. The old belt stays on the cursor
(#544). Removing a worn host belt uses a normal pickup; its shift-transfer, drop and hotbar-swap guards
remain, as do the protections for a host belt held in a hand.

## Carry a packed golem

Place a packed Companion, Press, Mixer, Assembly, Artisan or Gardener Golem in **Supplies**, in the **Workbench** drawer of a fitted belt, or in the lower **Belt** tab. Shift-clicking into belt storage keeps the golem intact, including its cargo, equipment and saved work. Take it out to deploy it again. Stored workers stay inactive. Use **Golems** to put mechanical workers to work.

A bonded companion needs its owner and a current recovery ticket. A worker with a registered operator must be stored by that operator. First remove anything the belt normally refuses, such as another Work Belt or a loaded container, from the golem’s cargo and workshop. To move supplies separately, place a Companion or Artisan directly in **Transfer**.

## Sort the belt

**Sort** in the belt header packs every group from the first page in the order the Project Table uses. Shift-click it to switch between item ID, name, and quantity (largest first). With the pointer over the supplies, middle-click (Inventory Tweaks' sort key) does the same. **R** over a slot belongs to JEI and shows that item's recipes.

## Transfer supplies in bulk

A belt with an installed storage page has the shared **Transfer** slot.
Insert a packed table, refinery, belt or storage-bearing golem, keep
**Import** selected to empty its supplies into the belt, or choose
**Export** to fill it from the belt. Click **Transfer** to move only what
fits. This needs no extra module. Its Workbench and refinery views use the
same stock. See [the transfer guide](storage-transfer.md) for the complete
controls and supported storage.

## Craft at a placed station with belt supplies

Wear the belt while using a placed Project Table or a refinery's Workbench. JEI recipe autofill can draw ingredients from every belt storage page, whether the lower panel shows **Inventory** or **Belt**.

A pinned recipe uses the real crafting grid and station supplies first, then your backpack and hotbar, then your worn belt. The result updates as those personal supplies change. Each completed craft pays for its ingredients once; a missing ingredient or blocked result leaves them in place. Returned containers follow the workbench's usual station-storage and player-inventory handling. Belt pickup settings and collection filters do not restrict crafting ingredients.

## Collect drops with your Omni

Equip a Work Belt with storage. Every Omni-Tool automatically collects block drops into that belt. Swapping belts immediately changes the destination. This works without a chute, Gathering treatment, Belt Terminal fitting, or magnet. Keep the belt equipped while working.

**Gathering** adds direct collection into your backpack for broken-block drops that the equipped belt cannot accept. To fit it, open **Equipment** at an ordinary Project Table, put your Omni in **Gear** and one **Create Chute** or **hopper** in **Material**, then take the result. It uses one treatment slot and can be fitted once. A Toolmaking Module is not required. A full treatment budget or an already-installed Gathering treatment leaves the inputs untouched.

A Belt Magnet collects nearby loose item entities separately. Its pickup switch, radius, and filters apply to that nearby collection; they do not gate the Omni's own block drops or directly earned rewards.

## Build from the belt with a Builder's Wand

Craft a **Builder's Wand** from two copper ingots across the top right, a third copper ingot below them on the right, a stick in the centre, and a stick in the lower left. It places one chosen block, paid for from your equipped belt, so you do not have to carry stacks on the hotbar.

- **Choose a block:** Shift-use a block in the world, or Shift-use the wand in the air while holding the block in your other hand. In the belt or any inventory, right-click a stored block with the wand on the cursor, or right-click the wand with a block on the cursor. Nothing moves. The wand keeps the exact item, including its components. Each wand remembers its own block and mode, so you can keep several wands set up for different blocks.
- **Build:** use the wand on any block to place against the clicked face. The block faces the way it would if you placed it by hand, so logs and stairs follow the clicked face.
- **Change the mode:** crouch and scroll with the wand in hand (down for the next mode, up for the previous), or Shift-use it in the air with an empty other hand. **Single** places one block. **Line** places a horizontal row, five blocks on a new wand. From a side face it runs straight out; from a top or bottom face it runs the way you are facing, so you can lay a row across a floor from above. **Column** places a vertical row of the same length: up from a top face, down from a bottom face, and from a side face up, or down when you look steeply down, as off a ledge. Both start against the clicked face and stop at the first taken spot. **Surface** extends the clicked face across neighbouring blocks of the same kind, nine on a new wand.
- **Grades:** each wand grows from the blocks it places for a survival builder. At 500 blocks it reaches **Grade II**, with Lines and Columns of 9 and Surfaces of 25. At 2,000 it reaches **Grade III**, with 16 and 49. The tooltip shows the wand's grade, its count and what the next grade gives; the mode names show the current reach. The grade belongs to that wand, not to you: a new wand starts at Grade I, so keep a good one. Creative building does not count.
- **Repair** a worn wand in **Project Table → Equipment**. Place the wand on the left and copper ingots or nuggets on the right. Hover over the result to check the durability gain, cost and change before taking it. No Toolmaking Module needed. At default rates, one ingot restores 192 of 384 durability here or 96 on an anvil. The final use still counts. A spent wand stops building and keeps its exact progress, block and mode through either repair.
- **Payment:** the equipped belt pays first. It never goes below the supply reserves set on its fitted Project Table or refinery, and your inventory pays the rest. Creative players pay nothing.

Each block is paid only once it is in place. A taken spot, a spot you may not build at (spawn protection, claims, the hub), or a spot past your stock costs nothing. Each use that places at least one block wears the wand by one point; a wand lasts 384 uses. Building practice counts each placed block once, exactly as if you had placed it by hand. A wand use still rolls for at most one Builder's dividend or reserve, as one hand placement would. While you hold the wand, outlines show where the next use builds, in red past what you can pay for. Spots you may not build at have no outline. A line above the hotbar shows the block, the mode and how many are ready. The chosen block also appears in the corner of the wand's slot.

<a id="quest-rewards"></a>

## Quest and skill rewards

Earned item rewards fill your equipped Work Belt first, up to its installed storage capacity. Anything the belt cannot accept goes to your player inventory. A belt carried in an ordinary inventory slot does not receive rewards; without an equipped belt, delivery works as before.

This applies to the quest book's item rewards, village commissions, industrial village work, advancement milestone bonuses, Mining mineral pockets, hand-sifting minerals and panning bonuses, Harvest finds, and recurring Builder dividends. You do not need an Omni, Gathering treatment, installed magnet, or enabled pickup setting for these earned payouts. Named items and other item components remain intact, and the belt's existing restrictions on nested storage still apply.

When neither destination can hold a complete native village commission parcel, its claim stays available and neither destination receives a partial payment. Recurring Builder dividends also retain their whole-payment retry behavior and do not fill an empty active hand. The quest book, Mining and Harvest payouts, and hand-sifting outputs keep their normal dropped-remainder behavior if both inventories are full. XP and progression rewards continue to apply to the player.

Quest objectives that ask you to collect or own items also count matching supplies in your equipped belt. The belt is checked once per second and storage or equipment changes go through the quest book's normal deferred detection, without spending those items. For an objective that explicitly requires handing items over, move the items into player inventory before submitting; crafting-only objectives still require the actual craft.

## Check your installed version

The earlier reward-delivery consistency fix is included in **The Copperline 0.36.2**. The equipped-item bench workflow below was added later; its exact source and validation are recorded in the [equipped bench and mastery receipt](evidence/equipped-bench-masteries/README.md). The 0.36.2 label alone does not identify a build containing that workflow. Check the version shown in Minecraft's Mods list after rebuilding and restarting the game. Several earlier PR builds all used the name `mycraft-copperline-0.36.1.jar` despite having different contents, so that older version label does not identify a particular PR. A merged GitHub change reaches your game after its launcher or installation has rebuilt and loaded it.

## Charge equipment from the belt

A **Belt Charger** is an optional fitting. At a crafting table put a shaft in the middle, an electron tube above it, a brass sheet below it and Red Alloy Wire on either side. Hold your Work Belt offhand and crouch-use the fitting on a Project Table. The charger stays fitted. Its Battery comes out.

Without Curios, wear the belt in the chest slot. It takes the place of chest armor or a Rotor Harness.

1. Charge a base [Battery](fe-power.md) on your FE line, then break it to take the charge along. Reinforced and larger batteries do not fit.
2. Wear the belt. Press **E** and choose **Belt** if you start in the Workbench. Open **Charger**. Pick up one Battery from inventory and click **Insert**.
3. Use **+** and **−** to keep a reserve in steps of 4,000 FE. Select target groups. **Hands** covers the selected hotbar slot and offhand. **Hotbar** covers the other eight. **Inventory** covers the 27 main slots. **Belt** uses unreserved supplies. **Armor** and **Curios** cover worn equipment and active accessories.
4. For Spring Cells or a grounded Rotor Harness, enable **Wind**. Click **Off** to turn charging on. All switches start off. Use **Eject** with an empty cursor to get the Battery back with its remaining FE.

All groups share **32 FE per game tick**. The belt rotates through eligible items, paying for one actual fill per tick. A compatible FE tool gets one FE per FE spent. Winding costs four FE per drive unit and works in one direction. A single empty 24,000-unit Spring Cell costs 96,000 FE and takes 3,000 ticks at full speed, or 150 seconds at 20 TPS. A 100,000 FE Battery with a 4,000 FE reserve covers that exactly.

Charging pauses with an item on your cursor or while modifying the belt at the bench. It skips active flight, locked stock, items being modified, cosmetic slots and the contents of bags or machines. Only [verified receive-only FE tools](dependency-integrations.md#work-belt-charging-313) qualify. The pack's Spring Cells and Rotor Harness use **Wind** even when no compatible FE tools are installed.

## Fit a Project Table

Keep one Project Table placed and make a **spare** to carry. A bare belt, its small crafting grid and its ordinary storage upgrades work before you add a workshop. A Barrel Drawer is optional for this job. See the [materials for each start](audits/foldstone-270.md#routes-by-start-and-profile).

1. [Rinse four cobblestone with a mesh](refinery-meshes.md#your-first-foldstone-grain). Combine one Foldstone Grain, one andesite and one iron nugget in your 2×2 grid to make a **Stabilized Foldstone Fitting**.
2. Open **Equipment** at the placed Project Table. Choose **Placed item**, put your Work Belt on the left and the fitting in Material, then take the belt from the result slot. This uses one fitting and installs the permanent workshop socket.
3. Put the belt back on the left, put the spare Project Table in Material and take the result. The spare becomes your workbench. No Toolmaking Module is needed.
4. Wear the belt and press **E** to open its **Workbench**. You can also use the belt while holding it.

For either installation you can select your worn belt under **Equipped item**, add the part and click **Apply**. Another option is to hold the belt offhand and crouch-use each part on the placed table, fitting first.

A belt with a workshop from an older world already has its socket. You can use a gifted fitting or belt immediately. To make your own discovery, try a mesh in flowing water.

The Workbench has the Project Table crafting grid, recipe pinning and supplies. Gathering, maintenance, manual transfers and crafting use the same belt drawer. A separate Supplies screen is no longer needed for that same stock. The grid and pinned recipe remain with the belt when the screen closes or the world reloads.

The installed table contributes its own base storage page where room remains. At the 243-group limit, its intrinsic base page can overlap existing space; an additional paid Barrel Drawer is never silently discarded. Combining two filled inventories must fit all of their items within the supported capacity, or the fitting is refused without payment.

## Fit a refinery through Toolmaking

You can fit a refinery directly after [installing the socket](#fit-a-project-table) or upgrade the table already on your belt. Both routes use the same permanent socket. Install a **Toolmaking Module on the station performing the work**, then select the belt and put an **Advanced Refinery** in Material. A plain station shows the missing-module requirement. The server checks the gate again when the result is taken or Apply is clicked.

Installing a refinery preserves the belt's fitted workbench, grid, pin, supplies and upgrades. When promoting an existing workbench, the donor refinery must have an empty, unconfigured workbench of its own. Two conflicting workshop configurations are refused rather than replacing one of them.

The belt accepts the refinery's compatible meshes, cog cores, engine mills, Solar Hearth, Mechanical Crafting Module and Mechanical Crafters through Equipment. These refinery fittings require Toolmaking. Drawers, matrices in their grade order, magnets in their tier order, and the basic table fittings retain their early access. Unsupported, duplicate and full fittings consume nothing.

In the belt screen, choose **Refine** to open the refinery's normal controls. Use **Start** and **Pause** to control production. The refinery runs while the belt is equipped in its belt or chest slot, or held offhand. It uses the installed engine rack's real stress capacity, its water and lava reservoirs, and the usual heat requirements. Its running state and in-progress production are saved on the belt. It pauses in the public Exchange. The belt refinery does not spend player XP.

## Manage refinery overflow

Open **Refine → Overflow** on a placed or portable Advanced Refinery. New machines use **Void Excess**. Machines saved before this setting was added use **Stop**.

| Mode | What happens when a product will not fit |
| --- | --- |
| Stop | The line holds its whole batch for retry. Other lines can continue. |
| Void Excess | Store what fits and discard the excess from full groups. Hold unfamiliar drops until a slot opens. |
| Void All Overflow | Discard every remainder, including rare drops with no free slot. |

If a gravel group has room for three and the line produces twelve gravel and two iron fines, **Void Excess** keeps three gravel and both fines if they fit. The nine discarded gravel appear in the [loss totals](evidence/reclamation/overflow.png). Fit a Storage Matrix for more of the same item or a Barrel Drawer for more groups. Paid washing, smelting, crafting and golem jobs keep their outputs.

### Recover Minecraft XP

Craft one **Reclamation Module** with redstone dust in the center, copper ingots above and on both sides, and an iron ingot below. Wear a Work Belt with an Advanced Refinery. At any Equipment bench, choose **Equipped item**, select **Work Belt**, add the module and [press Apply](evidence/reclamation/apply.png). This fitting needs no Toolmaking Module or spare upgrade slot. It keeps the current overflow setting.

Only fresh source products discarded on a powered, running belt worn in a belt or chest slot count. At the defaults, 64 losses earn one Minecraft XP, up to one point per 100 game ticks. Each player keeps the remainder across belts and saves. Whole points above the limit expire. Retries, offhand belts and placed machines earn nothing. The server settings are `advancedRefinery.reclamationItemsPerXp` and `advancedRefinery.reclamationCooldownTicks`.

## Dock golems on the belt

See the in-game [Golems page](evidence/belt-golems/docks.png), [completed steel sheet request](evidence/belt-golems/steel-sheet.png), [Artisan controls](evidence/belt-golems/artisan.png) and [Gardener pots](evidence/belt-golems/pots.png).

Fit an **Advanced Refinery** and at least one compatible engine mill. Wear the belt, press **E**, then choose **Golems** on the station rail. Each of the four docks accepts a Press, Mixer, Assembly Golem, Artisan or Gardener. Click with a packed worker to install it, or shift-click it from your inventory. Click an occupied socket with an empty cursor to take the worker back. **Open** takes you to that worker's own controls.

Start the drive in **Fluids** or **Belt**. Golems share the refinery's engine capacity and counted supplies, including stock reserves. They can work with the refinery's production lanes turned off. The belt must stay equipped and outside the Exchange. Closing the screen lets work continue. Removing the belt pauses it. Portable workers use their own belt and fitted parts and have no access to nearby chests, shafts, village jobs or walking routes.

### Request steel sheets

1. Dock a **Mixer and Press**, or a single **Artisan**. Leave their personal targets clear so they can take station orders. The Artisan can switch between mixing, pressing and sequenced assembly as the order requires.
2. Fit a **Concentrated Solar Hearth** for superheated mixing. Put three iron ingots and six coal dust into belt supplies. If you already have steel ingots, the Press can use them directly.
3. Drag **Steel Sheet** from JEI into the brass target on **Golems**. Check the recipe, choose **Make once**, enter **3** units and click **Add order**. You can also open **Orders** first and use its target slot.
4. Check **Orders** for the remaining quantity or a missing requirement. The workers mix steel as needed, then press the sheets into belt supplies. Existing sheets do not count toward a one-time request. A recipe that produces several items always delivers its whole final batch.

**Keep in stock** counts existing and incoming supplies. **Continuous** runs as long as ingredients and space allow. One active order is available with the engine. Fitting a **Workshop Coordinator** in Equipment adds the **Production** shortcut and expands the queue to 64. A personal target set through a worker's own JEI slot takes priority for that worker. Clear it to release the worker for shared orders.

Paid batches wait for output space. Finish or cancel a one-time order before taking its busy worker out. Canceling stops future batches and leaves already-paid work with the golem. Use **Bucket** with a single fluid container on the cursor to fill or drain a worker's basin. An Artisan's **Buffer** holds its own supplies.

### Tend pots

Choose **Pots** beside a Gardener. Install up to four Crop Pots or Tree Pots for that worker. **Open** a pot to choose its plant with JEI or add the seed, soil and fertilizer yourself. Use **Water** with a water bucket on the cursor or put water buckets in belt supplies. The Gardener plants, tends and harvests into the shared supplies. Remove its pots before undocking the Gardener. A removed pot keeps its plant, growth, soil, water and tray contents.

## Start the belt's internal kiln

1. Wear the upgraded belt outside the Exchange. Press **E** and choose **Fluids** on the left. A plain table or belt has no refinery tanks.
2. Pick up a water bucket on your cursor and click **Fill** beside Water. Put the empty bucket down. Repeat with a lava bucket beside Lava. The kiln needs **1,000 mB of each**. One lava bucket is enough even though the gauge holds four.
3. With an empty cursor, click **Start**. If the button says **Pause**, the refinery is already on. Check **Engines** for an installed mill and an enabled bank.
4. Open **Smelt → Trays**. Put furnace inputs on the left and collect the results on the right. **Kiln bay** shows the shared batch. The tray works even with the Refine lane off.

To take fluid out, pick up an empty bucket and click **Drain** beside the tank you want. A single filled bucket comes back on the cursor. With stacked empties, the filled bucket needs a free inventory slot. Each click transfers one whole bucket. Draining below the operating charge pauses the kiln. **Belt** still has the quick **Fill / drain** button and collection filters.

The running belt uses its lava fan for heat unless a Solar Hearth is installed. A fitted hearth takes priority and needs to reach Kindled heat. A thermal cell stores heat and can travel in the belt's supplies with its charge intact. It does not go in the kiln tray or hearth socket.

## Upgrade equipment while wearing it

The Equipment bench now offers **Placed item** and **Equipped item**. Placed work retains the normal take-result flow. Equipped work offers compatible held tools, armor and functional accessory slots. Use the arrows to select a slot, put the fitting or repair material into Material, inspect the preview and quoted cost, then click **Apply**. The actual item stays equipped; neither its displayed copy nor the result preview can be taken.

A worn belt can upgrade itself. Open its Workbench with **E**, select **More → Equipment**, then **Equipped item**. The bench selects its own belt first. Add a Toolmaking Module and click Apply; advanced belt work becomes available immediately. You can then fit the refinery, storage or other compatible parts without removing the belt. The open bench keeps its material remainder and returns to the upgraded workshop through **Tasks → Workbench** in the side rail.

Applying rechecks the actual item, station capabilities, current materials and quoted cost. Replacing or moving the selected item requires selecting it again. If wear changes a repair's cost, the preview updates before payment. Put down a carried item before switching sources or applying work; return a placed workpiece before selecting equipped gear.

The same belt identity, name, contents, recipe pin and processing state survive a self-upgrade. Current supplies and progress are used when Apply is clicked, including changes since the preview appeared. Automatic spring winding remains available for an item physically placed in a powered bench; equipped previews never charge the item by themselves.

## Fit a companion

A packed Companion Golem can also go in Equipment. Put the compatible part in the material slot and take the result. The golem keeps its identity, ownership, recovery ticket, name, cargo, equipment, skills and workshop state. A different owner's companion, or an obsolete packed body, cannot be modified. Refinery installation at Equipment requires the station's Toolmaking Module.

A deployed companion still accepts parts by right-click. Project Tables, refineries, drawers, matrices, supported modules, meshes, cog cores and hearths use their corresponding sockets and limits. Crouch-right-click an eligible mill to fit the refinery's engine rack; ordinary right-click uses the companion's drive socket. Bucket interactions fill its reservoirs. Packed Equipment fitting uses the refinery rack when a refinery is present.

Both portable workbenches support Toolmaking, Survey Receiver and refinery-dependent Mechanical Crafting. The Work Belt also supports a Workshop Coordinator for its docked golems. Transit still requires a placed station.

## Shared interface behavior

The belt, Omni selector and maintenance settings use the Project Table's frame, colors, buttons and selected-state styling. Belt supplies show stored quantities, with exact counts in tooltips. Filter samples have distinct ghost slots and never consume the sampled item. Scroll over belt supplies, or use the scrollbar beside them, to change storage pages. The **Belt** tab under every station has the same scrollbar. Drag the thumb to any page, click the track to turn one page, or scroll over the bar, which never shows a tooltip. JEI leaves room for the capability rail.

A belt workbench's drawer has the same **Filters** panel as a placed Project Table (#243). The Work Belt's supplies have it too: the funnel sits between **Sort** and the magnet button. Both views show the belt's own storage, so they share one saved set of choices, separate from a placed table's. The server lays out the filtered supplies, so the page count, scrollbar and clicks follow the filtered list. Pickup, the collection filter, sorting and crafting still see every group. The lower **Belt** tab under stations does not filter yet.

Maintenance settings retain the existing protected XP floor, finite allowance and payer authorization. Editing another field or resizing the screen does not renew an untouched budget. See [the Omni equipment evidence](evidence/omni-equipment/README.md) for the original repair implementation and [the portable workshop evidence](evidence/portable-workshop/README.md) for this extension.

On every Work Belt screen that shows its supplies, with or without a workbench fitted (#128, #571), Shift-click moves items between the hotbar and main inventory. A full destination leaves the remainder in place. Ctrl+Shift-click sends a player stack to supplies, and Ctrl+Shift+double-click sends every stack in your inventory with the same item and components (#482). Ctrl is the default **Belt storage** key, Cmd on macOS. Rebind it under Controls, Coppermine Equipment, and the tooltips name the key you chose. It is a screen key, so it never conflicts with Sprint. Shift is already part of the gesture and can’t be the storage key. Both work while you carry a stack, which stays on the cursor. Whatever supplies can't take stays where it was. From supplies either gesture extracts to the player inventory. Placed stations keep their usual shortcuts.

In both kinds of station, **Alt-click** an ingredient to put it into the crafting grid, and **Ctrl+Shift-click** a grid square to send it to the other inventory than Shift would (#243). Alt is the default **Crafting grid** key and has its own entry beside **Belt storage** in Controls. The grid-square gesture uses the Belt storage key, so it moves with it (#535). The full table is in [PLAY.md](../coppermine/PLAY.md).

### Diagnosing slow inventory clicks

To capture a short trace for [#250](https://github.com/zekenaulty/Coppermine/issues/250), add `-Dcopperline.traceInventory=true` to the client's JVM arguments for one launch. Compare a quiet table with one being stocked by a hopper. Try a drawer pickup, a result click, a Belt cell, a page change and an Alt-click. Repeat with Find active. Let one change appear before the next click, then try rapid clicks.

Search `logs/latest.log` for `INVENTORY INPUT`. Each line identifies the menu, integrated or remote server, click or button, slot, state numbers and time until a rendered change. A predicted change can appear before the server reply. An unrelated inventory update can also arrive first. Overlapping inputs and screen changes end a sample. A timeout means the watched values stayed unchanged for two seconds. Share the lines around the pause with the action you tried.

The same JVM flag on the server logs `INVENTORY FULL` with the duration of each full inventory resync. A late click can trigger one. Match the menu and state numbers in a controlled session. Remove the flag after collecting the trace. It is off by default and sends no additional network messages.
