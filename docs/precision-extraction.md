# Precision extraction

Copperline 0.33.0 adds a Precision Funnel and Precision Chute. Upgrade a Create Brass Funnel or Smart Chute with two Electron Tubes, a Brass Sheet and a Comparator. The ordinary Create versions keep their existing behavior.

Place a funnel between a source inventory and its destination. The broad inlet takes from the block behind it. The narrow nozzle sends forward. A belt or depot can sit one block below that outlet. The chute takes from above and sends down. A Create Wrench rotates the block. Right-click with an empty hand to configure it.

## Set a material order

The nine slots are ghost samples. Drag items from JEI onto them, or select a slot and click a sample in your inventory. The samples cost nothing. Use **+** and **−** to change the selected count, **Clear** to remove it, or right-click a ghost to clear it directly.

| Extraction mode | What it does |
| --- | --- |
| First match | Takes the first allowed extractable slot in the source. Empty filter accepts anything. |
| Slot round robin | Remembers the next source slot. Separate stacks each receive a turn. |
| Item round robin | Remembers the last item type, including its components. Twelve stacks of flint and one stack of coal still alternate between the two materials. |
| Recipe ratio | Uses the ghost counts as the order. For carbon pellets set **8 Coal Dust** and **1 Flint**. For diamonds use **8 Fired Carbon Pellets** and **1 Quartz**. |

Leave **Full batch · wait** on for a recipe line. The source must hold the whole order before any of it is extracted. If coal runs out, flint stays in the source. With **stream**, the extractor collects one ingredient at a time in order and waits at a missing ingredient. It still completes that order before beginning the next one.

**Per turn** sets the parcel size in the first three modes. Recipe ratio uses the counts on the ghost samples instead. The extractor attempts a delivery every eight game ticks.

## Let the line fill and stop

Extracted goods wait in a small internal buffer until the target accepts them. A full depot or belt stops delivery. Create's ordinary depot holds one parcel at a time, so the Mechanical Arm collects that parcel before the next ingredient arrives. There is no loose-item overflow from a blocked outlet.

**Cap** cycles through unlimited, 16, 32 and 64 of each item type in the immediate destination. With a Basin directly attached, it counts that Basin's contents. With a belt or depot, it counts that belt position or depot. It cannot see a later Basin served by an arm. Use the recipe ratio to control that line, and clear the old excess flint from the Basin and belt once before starting it.

Use a receiving funnel or a suitable stop and collector at the end of a moving belt. An open belt end can still eject items through Create's ordinary behavior. Set a direct cap at least as high as a recipe's largest ingredient count.

The redstone control offers **Always**, **With signal**, **Without signal** and **One batch per pulse**. A sustained signal pays for one order in pulse mode. The next order needs a new rising edge. At most one pending pulse is retained while an order is blocked.

Mining the extractor preserves the material order, cursor, redstone setting and reserved goods in its dropped block. Configured blocks do not stack. Existing paid goods finish before a changed order starts.

## Use the same inlet with conduits

Point the precision outlet into a Coppermine Conduit. At the destination, use an Omni Tool on the face touching the receiving inventory and switch **Insert** on. A brass flange appears on that face. The extractor feeds inserting faces of every channel, through each face's insert filter, highest priority first. Faces begin **off**, so updating an existing heat network does not start feeding its neighboring inventories. A face saved as an item outlet by an earlier version loads as an inserting face.

The extractor sends through open, loaded conduit segments to those enabled outlets. It never loads chunks. A search visits at most 128 segments per attempt. The source inventory is excluded from its own destinations. The existing wrench isolation applies to item routes as well as heat.

Multiple destinations take turns receiving whole reserved orders. Coal and flint from one reserved batch stay with the same receiver, including across a save and reload. A blocked receiver holds the rest of its paid order. After rebuilding a route, the **Route** button releases the old receiver so those goods can use a new outlet. Relocating the extractor also releases its old receiver. Its paid goods remain stored.

## Set conduit faces to pull and push

Each conduit face has its own item port. Use an Omni Tool on the face and switch **Insert** or **Extract** on. An extracting face shows a brass cog. An inserting face shows a brass flange. Without an inventory on that side the face shows no port.

Once a second, each extracting face moves up to a stack from the inventory beside it, to the inserting faces of its channel, taking them in turn. Channels, filters with stock levels, priority, round robin, self-feed, rate and redstone control are described in [Coppermine Conduits](conduits.md). By default a redstone signal on the conduit pauses its extracting faces.

## Counted orders on an ordinary conduit

An ordinary **Items** rule can do the counting at the source, on any arm with no world fitting. Precision starts off. The following settings describe the server rules. The dedicated conduit screen controls are a separate part of the workshop update.

* **First match**, **Slot round robin** and **Item round robin** use an amount of 1–64 per turn. Slot visits stacks in order. Item gives each distinct type and component combination a turn. The face still shares its normal rate across all rules and channels.
* For **Recipe ratio**, edit the **extraction** filter. Allow Coal Dust in the first slot and Flint in the second. Set the recipe counts to **8** and **1**. Use exact samples. Leave **Stock** off unless you want to keep a reserve at the source. Enable insertion for both ingredients at the receiver on the same channel.
* With **Full batch**, seven spare dust and one flint stay put. The eighth dust allows collection. Large orders can take several turns to collect. Delivery starts only once the conduit has collected everything. A receiver may accept the ingredients separately. With **Stream**, eight dust can go ahead while the conduit waits for flint. The next eight wait their turn.
* **Cap** limits each matching item at the receiving inventory. For a Basin, try 16. **One batch per pulse** uses the selected redstone signal in place of the usual run condition. A sustained signal starts only one order. One more pulse can wait.

Each order stays with one receiving rule, even through a save and reload. If it stalls, check that face, its channel and filter, its free space and cap, then check for ingredients above reserve. Restore the route and resume extraction to finish before changing the order. Copying settings leaves goods behind. Breaking the source conduit drops only the goods it still holds.

### One barrel for ingots and sheets

Place a barrel beside the Depot under a powered Mechanical Press. Put two connected conduits along the same side, one touching each block. On both faces touching the blocks, enable insertion and extraction on white. Use **First match** with one item per turn. Set just the two extraction Allow lists.

| Take from | Allow |
| --- | --- |
| Barrel | Iron Ingot, Copper Ingot, Gold Ingot |
| Depot | Iron Sheet, Copper Sheet, Golden Sheet |

Leave room for three different sheets in the barrel. With no space, a finished sheet can sit on the Depot until you clear a slot. To export only gold, add a separate extraction rule on the barrel for Golden Sheet on orange and enable orange insertion at the outside store.

## Verification

See the [acceptance notes and screenshots](evidence/precision-extraction.md). The native tests exercise the original mixed-inventory problem, persistent round robin, missing ingredients, a real Basin, a depot, conduit batch allocation, a full target, one pulse, and packed settings. The carbon-press and moving-belt checks cover the actual Create processing and transport boundaries. The client check uses a separate disposable world with supplied parts.

## Sharing a crowded station connection

Coppermine Conduits carry heat, items, fluids, FE and redstone on the same segments. A face set to **extract** pulls whatever its extract filter allows from a neighboring drawer. For counted batches, use a counted item rule or feed the network with a Precision Funnel or Precision Chute. Set the destination conduit face to **insert**. The destination station's configured item side must accept insertion. A Create Wrench closes a face for all domains.

A refinery with an installed hearth can keep its heat connection on a side and use the freed bottom for its extraction or shaft connection. Top-dropped items still enter its shared drawer. The same segments carry FE ([FE power](fe-power.md)). ROTATION remains an extension point.
