# Transfer stored supplies — Copperline 0.36.3

The **Transfer** card adds one temporary item slot beside your workshop.
Use it to move supplies between a placed or portable workstation and a
packed storage item without placing the packed item in the world.

## Using the slot

1. Open the destination's normal interface.
2. Put a packed Project Table, refinery, storage-upgraded Work Belt, or
   storage-bearing golem into the small Transfer slot. Shift-clicking a
   loaded or otherwise protected carrier from inventory also places it there.
   An empty Project Table goes to supplies. When the destination is belt
   storage, shift-click also stores packed golems intact. Place a Project
   Table, Companion or Artisan directly in **Transfer** to move its supplies.
3. Leave the direction on **Import** to move supplies from that item into
   the open interface. Click the direction button to select **Export**
   and move supplies from the open interface into the slotted item.
4. Click **Transfer**. The button's tooltip reports the result.
5. Take the item back. Closing the interface or navigating to another
   menu returns it through the normal inventory-return handling.

Every newly opened menu starts on **Import**. Putting an item in the slot
does not start a transfer by itself. The packed item remains in the slot;
only its eligible stored supplies move. The dock holds one item at a time.

The transfer fills the destination's available space and leaves anything
that does not fit in its source. Large counted groups move in bulk with
their full quantities; named items and other item components remain exact.
An empty source or a full destination moves nothing. A repeated click can
only transfer the stock that is still present.

## Where the card appears

- **Project Table:** its counted supply drawer. The same card appears in
  portable Workbench views on belts and companions.
- **Advanced Refinery:** its shared Project Table drawer, from either
  Workbench or refinery controls. Its personal smelting tray and paid kiln
  batches keep their existing controls.
- **Quarry Refinery:** the production-order screen also shows your player
  inventory and the Transfer card. Imports obey the native cobblestone
  intake and its capacity; exports remove uncommitted intake stock and
  finished output. Working charges, intermediate queues, and rolled
  products awaiting their processing stroke remain in the machine.
- **Work Belt:** a belt with at least one installed storage page uses its
  existing Stock inventory. This needs no additional Toolmaking Module or
  portable table fitting.
- **Companion Golem:** its cargo and fitted workshop supplies. Packed
  companions retain their owner, identity, and recovery state.
- **Artisan Golem:** its general supply buffer, also accessible through
  its Buffer screen. The fitted tool and paid work remain with the golem.

Those same storage-bearing item families can be placed in the dock.
Workers whose only internal items belong to active processing do not gain
a second supply inventory; use their linked Project Table or refinery.

## What travels with the packed item

The item's name, identity, ownership, upgrades, configuration, fluids,
crafting grid, recipe samples, fittings, tools, and work in progress stay
with it. Moving supplies does not install or remove equipment.

Items with stored cargo, pending container loot or protected companion
state stay in their source, preventing nested storage transfers. Empty
ordinary storage blocks can move as crafting materials even when Minecraft
attaches an empty container component: freshly crafted furnaces and empty
Project Tables enter belt or workbench supplies normally. A fresh golem's
name or paint alone does not make it loaded cargo. Belts and blocks that
natively forbid being placed inside other containers retain that restriction.
A host cannot transfer into its own item representation.
Packed companion ownership and recovery validity are checked again on
the server, as are station access and native locks.

This is an explicit player inventory action, so it can move supplies that
the player reserved from automation. Reserve rules themselves stay with
their original station. For automatic withdrawals, continue using the
station's normal sides, pipes, and production controls.

If player inventory is completely full when the menu closes, Minecraft's
normal menu-return behavior drops the docked item beside the player. The
slot does not retain an unseen item after closing.
