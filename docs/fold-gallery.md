# A walk inside a barrel

A pair of fine threads passes through a Foldstone grain. Hold both hands empty and look at a Coppermine tiered barrel in Survival. Follow the two threads, crouch and use the barrel. Keep looking at it and click **Step inside** in chat within 15 seconds. You can also type `/coppermine fold` after examining the seam. Ordinary use opens the usual storage screen. The visit needs no upgrade, discovery, claim, companion or travel item.

Walk toward either light to leave, or use `/coppermine unfold` immediately. The visit ends after 90 seconds. The gallery gives a 15-second warning. Another player can keep using the barrel. A visit keeps its source available for inspection. It does not supply the ticking needed to keep machinery running.

## Reading a load

The list is **as of entry**. Return outside and step in again to take a new reading. The wheel pages through groups of eight without moving you. Look toward a nearby bay to highlight its row. A single block sits alone. Larger piles grow in steps and the largest can spill into empty bays. The count is the number of items in the barrel, including for compressed blocks. The space they occupy can reflect how much they would unpack into.

Numbers such as `#1` identify distinct component variants within this one reading. They are local labels in slot order, not identifiers to carry across visits. The client sees each kind, count and variant number. It gets no custom names, inventories inside items or component contents. Only vetted solids use block models. Other loads appear sealed.

If gravel holds up the aisle, look down. The floor is always solid. The loose piece is drawn on the client, and the crunch follows the block sound volume. Set Screen Effects to zero to skip the fall. For Ada’s optional captions, type `/coppermine fold ada` outside the gallery. Repeat to turn them off. The scene plays at most once in a visit.

## What can cross

Only a living player on safe ground can enter. Dismount, let shoulder pets down, finish using items, stop flying and leave combat first. Clear status effects, hands, crafting grid and cursor. A lock, unread loot table, another team's claim, a protected start or a missing claims manager can keep the seam shut. This pilot intentionally has a narrower admission rule than a normal storage screen.

[FoldGallery](../coppermine/src/main/java/dev/zythis/coppermine/FoldGallery.java) checks the source at the invitation, on acceptance and through the visit. Authorization never loads a source. It binds the dimension, position, block entity, lifetime and original claim. Replacing the block with an identical one cannot revive a stale invitation. A new owner or lost access ends the visit. Each visit holds a temporary radius-zero ticket on its already loaded source. That keeps one full chunk available without block or entity ticking. It expires after 1,800 server ticks at most. Exit, revocation, failed travel, logout and shutdown explicitly release it. Unexpected unloading still ends the visit.

Each of four short-lived visits gets a private cell in one dedicated gallery dimension. Cell centers are 2,048 blocks apart. Each fixed room occupies two chunks, so no more than eight room chunks need permanent server claims. Ordinary player view distance still applies around each room. The room has no stock, storage capabilities, ticking machines or falling entities. [Protection and upgrade checks](dependency-integrations.md#foldstone-gallery-boundary-478) apply to the whole dimension.

The entry message reads at most 126 native slots and groups by item and exact components. It never opens a menu, resolves a loot table, asks a handler to simulate extraction or follows nested storage. All references to the source stacks are local to the sampling call. No client request resamples a visit. The level-specific view is discarded on exit or disconnect. The renderer draws at most eight loads, 121 block models including the lamps and loose stone, and at most 145 floor and marker faces. Nothing scales with the number of base units in a compressed stack.

## Return and recovery

Before travel the server verifies a fallback at world spawn and saves the original dimension, position, rotation, emergency tile and a visit ID on the player. It moves the actual player. There is no second copy of the player or inventory to restore. Only the return address is durable.

A logout releases the cell. Even if another visitor takes it before the original player reconnects, the server blocks player tracking and pushing throughout the dimension. On reconnection after a disconnect or server restart, a player in the gallery without a live visit goes straight to recovery. Departure checks the original site, nearby authorized footing, then a freshly validated landing at world spawn. Loading a destination for a real return is separate from checking the source. If all landings become unsafe, the player stays protected and the server retries. Restore safe public footing at world spawn if emergency recovery is blocked. A successful return clears the address and synchronizes slots.

## Rehearsal

See the [travel, gravel and two-player evidence](evidence/fold-gallery-478/README.md).

Use the [disposable playtest workflow](../.agents/skills/copperline-playtest/SKILL.md) and the [gallery scenario](../tools/mcbotty/scenarios/fold_gallery.py). Its operator commands replace the test platform and player loadout. Use only the named, isolated flat QA world. Keep the run digest and record the full UUID, inventory including equipment and components, selected slot and experience. A missing player or an inaccessible dimension is a failure. A screenshot alone cannot prove a return.

Run the empty shell before introducing any projection. Check immediate return and spent invitation, blocked feet, replacement or removal, changed lock, denied entry, blocked controls, disconnect, unloading, then save and stop inside. Restart the same QA server and resume the parked evidence folder. Require the original player, safe footing, a consumed return address and an identical inventory after recovery.

With the projection installed, run the [stock scenario](../tools/mcbotty/scenarios/fold_gallery_stock.py). Compare the solitary dirt block, a full copper barrel and gravel. Run the two-player case with a second isolated client. Check the labelled frames as well as the counts. The first player should still see dirt after the outside hopper empties. The second player and a new visit should see the extra stock, including the distinct variant. The adjacent unvisited line must finish with exactly the same contents. Run the travel scenario’s `residency` phase to check solo dwell without the fixture ticket. Use the stock scenario’s `walk` phase to check both lit exits with the movement keys. The `unload` phase is for the pre-ticket build.
