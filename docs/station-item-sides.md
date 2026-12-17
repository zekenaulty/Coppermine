# Station item sides and direct transfer

A Project Table or Advanced Refinery can exchange items with the blocks beside it without a conduit. Open the workbench, choose **Item sides**, and configure each of the six faces in one view.

## The Item sides view

The face buttons and role choices work as before. The upper half of the screen now shows the block beside each face instead of the crafting grid. Each tile sits above its face's button, and the grid comes back when you return to the drawer.

- **Neighbour.** The tile draws the neighbouring block the way the conduit's Port map draws blocks, and names it. A dimmed block has no item inventory on that side.
- **Role colour.** The strip along the bottom of a tile has the same colour as the face's role strip below.
- **Flow.** Gold pulses travel toward the neighbour for **To block**, and mint pulses travel away from it for **From block**. These are the conduit's colours. As on the Port map, the pulses show the setting even when nothing is moving.
- **Selection.** Click a tile to select its face. Gold brackets mark the selection, and the role buttons below act on it.

The status beside the toggles reads **Passive** when a face has no direct transfer. Otherwise it reads **Moving** after a successful turn, **Waiting** when there was nothing to move or no room for it, or **No inventory**. Hover a tile for the face, its world direction, the neighbour and the current transfer.

## Roles and directions

A face's **role** still decides what hoppers, funnels, pipes and conduits may take from it or put into it. **To block** and **From block** make the station act through that same face. They follow the same rules a hopper or conduit would meet there.

| Role | To block pushes | From block pulls |
| --- | --- | --- |
| Storage | Drawer stock above its reserves | Into the drawer |
| Input | Not available | Into the drawer |
| Crafted output | The pinned recipe's crafted result | Not available |
| Products (refinery) | Finished products, with drawer stock above its reserves | Not available |
| Off | Not available | Not available |

A face can do both. On such a face, From block takes only what the neighbour would not accept back, such as a furnace's result or a spent fuel bucket. It never takes the fuel or ore the face just delivered. A table under a furnace with Storage set to both directions therefore feeds coal and ore up and collects the ingots, while a chest on a both-ways face simply fills.

Changing a face's role keeps only the directions the new role supports. **Reset** clears roles and transfers together.

## Rules

- **Rate.** Each face moves up to 8 items every 8 ticks, a conduit's basic batch at a hopper's pace. A face that moved nothing waits 2 seconds before looking again, so an idle station costs almost nothing.
- **Redstone.** The station's pause holds its direct transfers, as redstone pauses a conduit's extraction by default. Unbound, any redstone signal at the station pauses them. Bound to a channel, only that channel does (see [built-in signals](conduits.md#built-in-signals)). Passive access through the role is unaffected.
- **Reserves.** Direct exports are automated work, so they leave [drawer reserves](advanced-refinery.md#protect-supplies-for-the-player) in place. Hoppers and conduits that pull from a Storage or Products face still take physical stock, as before.
- **Sided access.** The neighbour is reached through the face that touches the station, using its NeoForge item capability. A machine that only accepts fuel from the side gets only fuel.
- **No loss or duplication.** Every move is simulated on both sides first and then committed through the same step conduits use. A neighbour that refuses at the last moment hands the items back; anything that still will not fit drops at the station.
- **Neighbour changes.** Capability caches notice a neighbour being placed, removed or replaced. A replaced chest is served within about 2 seconds.
- **Placed stations only.** A packed table, a Work Belt workshop or a portable refinery keeps its settings but does not transfer. Packing, reloading and the in-place refinery upgrade preserve them.
- **Existing worlds.** Saves from before this change have no transfers, so every face stays passive until you turn one on.

## Authoring notes

`StationItemTransfer` owns the per-face flows (`TableItemTransfer` in the table's save data) and runs from the Project Table's server ticker and the refinery's tick. Moves call `ConduitTransfer.commit`, which the conduit's own item extraction also uses. The station's export source is `ProjectTableEntity.itemPort(side, true)`, an automated view that spends only reserve-free stock. The menu syncs flows and neighbour status in two appended data slots. Transfer actions use codes 96–119 (`ProjectTableMenu.transferButton`) and pass the same checks as role changes: Item sides open, empty cursor, permission to modify the block and a placed station. While Item sides is open, the grid and result slots are inactive on the client only, so their contents keep syncing; JEI recipe transfer is refused in this view.

Redstone uses the same six faces: each face has its own 16 conduit channels. See [station channels](conduits.md#station-channels).

See also [conduits](conduits.md) for the Port map and [the Advanced Refinery](advanced-refinery.md#export-completed-products) for the Products role.
