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

Point the precision outlet into a Copperline Conduit. At the destination, crouch-right-click the conduit with empty hands on the face touching the receiving inventory until the message reads **insert**. A brass flange appears on that face. Faces begin **off**, so updating an existing heat network does not start feeding its neighboring inventories. A face saved as an item outlet by an earlier version loads as an inserting face.

The extractor sends through open, loaded conduit segments to those enabled outlets. It never loads chunks. A search visits at most 128 segments per attempt. The source inventory is excluded from its own destinations. The existing wrench isolation applies to item routes as well as heat.

Multiple destinations take turns receiving whole reserved orders. Coal and flint from one reserved batch stay with the same receiver, including across a save and reload. A blocked receiver holds the rest of its paid order. After rebuilding a route, the **Route** button releases the old receiver so those goods can use a new outlet. Relocating the extractor also releases its old receiver. Its paid goods remain stored.

## Set conduit faces to pull and push

Each conduit face that touches an inventory has its own port. Crouch-right-click it with empty hands to cycle **off**, **insert**, **extract**, **insert and extract**. Aim at the arm on that side; the core picks the nearest face. An extracting face shows a brass cog. An inserting face shows a brass flange. Without an inventory on that side the face stays off.

Once a second, each extracting face moves up to one stack from the inventory beside it. It sends the stack through the connected conduits to the next inserting face, taking them in turn. Whatever that receiver has no room for stays in the source for the next move. A slot that no receiver accepts is skipped, so one unwanted item does not block the rest. An extracting face never feeds its own inventory. A redstone signal on the conduit pauses all of its extracting faces.

Conduit ports move everything. Use a Precision Funnel or Precision Chute when only certain items, counts or complete orders should leave a source.

## Verification

See the [acceptance notes and screenshots](evidence/precision-extraction.md). The native tests exercise the original mixed-inventory problem, persistent round robin, missing ingredients, a real Basin, a depot, conduit batch allocation, a full target, one pulse, and packed settings. The carbon-press and moving-belt checks cover the actual Create processing and transport boundaries. The client check uses a separate disposable world with supplied parts.

## Sharing a crowded station connection

Copperline Conduits carry heat and items on the same segments. A face set to **extract** empties a neighboring drawer. To choose what leaves, put a Precision Funnel or Precision Chute at the source instead and use its samples, counts and Complete Order policy. Set the destination conduit face to **insert**. The destination station's configured item side must accept insertion. A Create Wrench closes a face for all domains.

A refinery with an installed hearth can keep its heat connection on a side and use the freed bottom for its extraction or shaft connection. Top-dropped items still enter its shared drawer. The same segments carry FE ([FE power](fe-power.md)). ROTATION remains an extension point.
