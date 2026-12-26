# A walk inside a barrel

A pair of fine threads passes through a Foldstone grain. Hold both hands empty and look at a Coppermine tiered barrel in Survival. Follow the two threads, crouch and use the barrel. Keep looking at it and click **Step inside** in chat within 15 seconds. You can also type `/coppermine fold` after examining the seam. Ordinary use opens the usual storage screen. The visit needs no upgrade, discovery, claim, companion or travel item.

Walk toward either light to leave, or use `/coppermine unfold` immediately. The visit ends after 90 seconds. The gallery gives a 15-second warning. Another player can keep using the barrel. A visit keeps its source available for inspection. It does not supply the ticking needed to keep machinery running.

## What can cross

Only a living player on safe ground can enter. Dismount, let shoulder pets down, finish using items, stop flying and leave combat first. Clear status effects, hands, crafting grid and cursor. A lock, unread loot table, another team's claim, a protected start or a missing claims manager can keep the seam shut. This pilot intentionally has a narrower admission rule than a normal storage screen.

[FoldGallery](../coppermine/src/main/java/dev/zythis/coppermine/FoldGallery.java) checks the source at the invitation, on acceptance and through the visit. Authorization never loads a source. It binds the dimension, position, block entity, lifetime and original claim. Replacing the block with an identical one cannot revive a stale invitation. A new owner or lost access ends the visit. Each visit holds a temporary radius-zero ticket on its already loaded source. That keeps one full chunk available without block or entity ticking. It expires after 1,800 server ticks at most. Exit, revocation, failed travel, logout and shutdown explicitly release it. Unexpected unloading still ends the visit.

Each of four short-lived visits gets a private cell in one dedicated gallery dimension. Cell centers are 2,048 blocks apart. Each fixed room occupies two chunks, so no more than eight room chunks need permanent server claims. Ordinary player view distance still applies around each room. The room has no stock, storage capabilities, ticking machines or falling entities. [Protection and upgrade checks](dependency-integrations.md#foldstone-gallery-boundary-478) apply to the whole dimension.

## Return and recovery

Before travel the server verifies a fallback at world spawn and saves the original dimension, position, rotation, emergency tile and a visit ID on the player. It moves the actual player. There is no second copy of the player or inventory to restore. Only the return address is durable.

A logout releases the cell. On reconnection after a disconnect or server restart, a player in the gallery without a live visit goes straight to recovery. Departure checks the original site, nearby authorized footing, then a freshly validated landing at world spawn. Loading a destination for a real return is separate from checking the source. If all landings become unsafe, the player stays protected and the server retries. Restore safe public footing at world spawn if emergency recovery is blocked. A successful return clears the address and synchronizes slots.

## Rehearsal

Use the [disposable playtest workflow](../.agents/skills/copperline-playtest/SKILL.md) and the [gallery scenario](../tools/mcbotty/scenarios/fold_gallery.py). Its operator commands replace the test platform and player loadout. Use only the named, isolated flat QA world. Keep the run digest and record the full UUID, inventory including equipment and components, selected slot and experience. A missing player or an inaccessible dimension is a failure. A screenshot alone cannot prove a return.

Run the empty shell before introducing any projection. Check immediate return and spent invitation, blocked feet, replacement or removal, changed lock, denied entry, blocked controls, disconnect, unloading, then save and stop inside. Restart the same QA server and resume the parked evidence folder. Require the original player, safe footing, a consumed return address and an identical inventory after recovery.
