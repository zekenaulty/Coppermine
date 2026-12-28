# Tiered chests and barrels

Coppermine's own chests and barrels grow in place, from a vanilla chest or barrel up to Netherite (#392). Each tier adds slots. From Copper onwards you can also fit [Storage Matrices](tiered-storage-matrices.md) to hold more of the same item in each slot. A barrel still opens with a block on top of it.

| Tier | Slots | Rows | Material per step |
|---|---:|---:|---|
| Wood (vanilla) | 27 | 3 | — |
| Copper | 45 | 5 | 8 copper, zinc or tin ingots |
| Iron | 54 | 6 | 8 iron, bronze or brass ingots |
| Gold | 81 | 9 | 8 gold, rose gold or steel ingots |
| Diamond | 108 | 12 | 4 diamonds and 4 glass |
| Netherite | 126 | 14 | 1 Netherite ingot |

Metals of the same tier can be mixed in one recipe. The material sets the tier, not the finish: a bronze step makes an Iron chest. One recipe set serves Easy, Normal, Expert and Extreme; how fast you reach each metal is what changes between difficulties.

## Two ways to step up

Both routes cost the same.

- **Craft it.** Put the previous chest or barrel in the centre of a crafting grid with the material around it. For Diamond, the diamonds go on the edges and the glass in the corners. For Netherite, combine the Diamond container with one Netherite ingot in any arrangement.
- **Upgrade it where it stands.** Craft an upgrade kit from the same ring of material with nothing in the centre. For the Netherite kit, a single Netherite ingot is enough. Use the kit on a placed container of the previous tier. Kits fit chests and barrels alike: a chest stays a chest and a barrel stays a barrel.

Each kit works for one step only. A Copper kit fits a plain vanilla chest or barrel. An Iron kit fits a Copper container, and so on.

## What an upgrade keeps

A successful upgrade uses one kit and keeps:

- the contents in their slots, including names, enchantments, damage and other item data, plus each installed Storage Matrix;
- the container's custom name and lock, and any other block data it carried;
- its facing, and whether a chest is waterlogged;
- its place in hopper, Create, conduit and golem lines.

Every check runs before anything changes. If the upgrade is refused or cannot finish, nothing moves, nothing drops and the kit stays in your hand. A kit refuses:

- **a double chest.** Break one half to separate it first.
- **trapped chests, ender chests and other blocks.** It only fits plain chests and barrels.
- **an unopened loot container.** Open it once to claim the loot. This keeps Lootr's per-player loot working.
- **a container someone has open.** Try again once it is closed.
- **a container of the wrong tier,** with a message naming the tier it needs.

## The screen

Up to six rows show at once. Scroll the rest with the bar on the right edge, or with the mouse wheel over the rows. The label under the rows shows which rows are on screen.

Shift-click from your inventory fills the whole container, not just the rows on screen. **Sort** merges partial stacks and orders everything by item. The sort key (R by default) does the same over the container's slots. Inventory Tweaks' own button would sort only the visible rows, so this screen hides it.

**Find** sits under the rows, where the inventory label is on a vanilla chest. Type part of an item's name, including a name given at an anvil, and the whole container is searched, rows off screen included:

- matching slots on screen light up;
- the scrollbar marks every row that holds a match;
- if no match is on screen, the screen scrolls to the first;
- **Enter** shows the next marked rows below the screen, then wraps to the top.

The marks follow the contents as hoppers and other players change them. **Ctrl+F** jumps to the box; clicking anywhere else gives the keys back to the inventory.

## More stacks per slot

Close the container. Crouch and use a Storage Matrix on it. The first one gives each slot room for five normal stacks. The message tells you what fits next. Hover an item to see the exact slot count, capacity and total for its variant across every row.

Click to take a normal stack or right-click for half of the available stack, rounded up. With an item on your cursor, click a matching slot to add it or right-click to add one. Shift-click moves up to one stack and fills matching slots before starting a new one. For safety, drag, hotbar swaps and generic sorting tools cannot edit fitted slots. Use the screen's **Sort** control.

**Eject** returns the highest installed grade, one matrix at a time. Clear your cursor, leave space in your inventory and wait for other viewers to close the container. If reducing the depth would overfill a slot, the tooltip identifies the first one to empty down to the new limit. Empty every slot before removing the last fitting.

## Breaking and automation

Empty fitted storage and remove every matrix before breaking it or moving it with Create. A kit can still upgrade it in place while full. Breaking an ordinary chest or barrel drops the contents. A named container keeps its name as an item. Netherite containers resist explosions and survive lava as items.

Hoppers, Create funnels and chutes and Coppermine conduits can reach all slots from every side. Comparators measure how much of the installed capacity is full. Fitted storage uses the item handler for automation. Put a hopper between a vanilla crafter and a fitted container to collect the output.

## Appearance

Each tier wears vanilla wood under a metal trim, and each finish has its own trim in its metal's colours. The wood comes from the active resource pack, so a pack that repaints vanilla chests and barrels repaints these too. Copper has plain rims. Iron adds plates on the outer corners. Gold widens the rims. Diamond and Netherite carry larger plates and rivets. Barrels have two hoops on every tier. Chests leave the row where vanilla's lid overlaps its body to the pack's own seam line, since two trims in one plane would flicker. A darker shade of each metal borders its trim, so the metal stands apart from the wood.

Every look is a plain texture file, so a resource pack can repaint any one of them:

- Chests: `assets/coppermine/textures/entity/chest/storage/<look>.png`, over vanilla's 64×64 chest layout.
- Barrels: `assets/coppermine/textures/block/storage/<look>_barrel_{top,side,bottom}.png`, over vanilla's barrel faces.

`<look>` is the tier (`copper`, `iron`, `gold`, `diamond`, `netherite`) or the tier and finish (`copper_zinc`, `iron_bronze`, `gold_rose_gold` and so on). A pack can also replace a tier's barrel model, `models/block/<tier>_barrel.json`; finished barrels swap only the hoop sprites that model names, so faces drawn from other sprites stay as the pack drew them. The upgrade kit is still one grey texture tinted with the tier's colour.

A Copper, Iron or Gold chest, barrel or kit made from eight of one other metal of its tier takes that metal's finish (#426): zinc or tin for Copper, bronze or brass for Iron, rose gold or steel for Gold. A bronze Iron barrel has bronze hoops and still holds 54 slots. The finish shows in the world, in hand and in the tooltip. It stays with the container when it is placed, broken or saved, and a kit's finish replaces the old one when upgrading. Anchor-metal and mixed rings record nothing, so they keep the tier's own look and stack together. A kit without a finish gives the new tier's own look. Diamond and Netherite have one material each, so they have no finishes.

## For maintainers

- **Tiers:** `StorageTier`.
- **Shared core:** `TieredStorageEntity`, used for capacity, saving, viewers and the item handler.
- **Blocks:** `TieredChestBlock` and `TieredBarrelBlock` handle presentation.
- **Upgrades:** `StorageUpgrade` holds the checks and the kit.
- **Art:** `scripts/storage_finish_textures.py` writes every chest and barrel trim and the tier barrel models from `StorageFinish` and its own palettes; CI runs it with `--check`. `client/TieredStorageClient` draws chest trims, and `client/FinishedBarrelModel` swaps barrel hoops from the block entity's model data or the item's finish. `scripts/art/tiered_storage.py` paints the upgrade kit.
- **Finishes:** `StorageFinish` and the `coppermine:storage_finish` item component. `TieredStorageRecipe` (`coppermine:tiered_storage_shaped`) is a shaped recipe whose crafted item gains the ring's finish, so crafting tables, crafters and Create's mechanical crafters agree. Loot tables copy the component.
- **Screen:** `TieredStorageMenu` and `client/TieredStorageScreen`. Find sends `TieredStorageFindPayload`; the server matches names across the whole storage and syncs a bitmask of matching rows, since the client only holds the rows on screen.
- **JEI:** info pages for every chest and barrel and for the kits, in `compat/CopperlineJEI`.
- **Recipes:** in `data/coppermine/recipe/<tier>_{chest,barrel,storage_upgrade}.json`. The accepted metals are listed in `data/coppermine/tags/item/storage_metals/`.
- **Tests:** `TieredStorageGameTests` covers recipe matches and collisions, upgrades, refusals, capacity, automation through an upgrade, the screen, Find, finishes, saving and breaking.

The [matrix transfer notes](tiered-storage-matrices.md) describe the save format, transfer boundaries and checks for fitted containers.
