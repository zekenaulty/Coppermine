# Project Table drawer upgrades

## Test setup

The connected test uses the Copperline 0.8.0 release JAR with SHA-256 `0D3E599476BEC43B46FF877505FD49C367D37AFDB6C488B8C49FEC253C7A468F`, Minecraft 1.21.1 and NeoForge 21.1.268. The game runs on a private desktop in the disposable survival world `DrawerRelease`. It does not interact with the owner's window or worlds.

The fixture placed a vanilla crafting table beside a Project Table. All 27 original drawer cells held real stacks. Several sample stacks had custom names. A coal and a stick occupied the physical crafting grid. The player received nine barrels, nine copper ingots and eighteen iron nuggets to build fittings, along with two iron ingots, three loose coal and three loose sticks for the later crafting checks. No fitting or finished test output was granted.

## Fitting a full table

1. The player built nine Barrel Drawers on a vanilla crafting table. Combining four of those produced one Packed Barrel Drawer. Both operations used ordinary recipe results.
2. With the torch pattern pinned, the player crouch-used one fitting on the full Project Table. The server checked all 27 original stack counts and components, both occupied crafting cells and the remembered pattern. The single fitting was consumed and the table gained a second page.
3. The player moved three coal, three sticks and two iron ingots into [the new page](project-drawer-page-two.png). The page arrows, indicator, pin control, Sort button and drawer slots were readable. Page navigation while carrying a stack on the cursor was refused.
4. Back on page one, two individual result pickups made eight torches. The first batch spent the physical grid. The second spent one coal and one stick from page two while keeping the pinned pattern.
5. A packed fitting then added four pages. Three more ordinary fittings took the total to nine pages, or 243 real slots. Trying another fitting at the cap left the spare item in the player's hand.

## Reload and JEI

The game saved and exited normally. A second JVM opened the same world using the same release JAR. It found the five installed fittings, all nine pages, the original torch pin, the eight crafted torches and the exact remaining coal, sticks and iron. JEI refused to replace the still-pinned recipe.

After unpinning, the player used the page arrows to put both iron ingots in the very last drawer cell on page nine and returned to page one with no iron in their bag. JEI's real transfer filled the [piston recipe on page one](project-drawer-jei.png). Taking the piston spent three planks, four cobblestone, one redstone and one of the two remote iron ingots. Returning to [page nine](project-drawer-page-nine.png) showed exactly one ingot remaining in the bottom-right cell, with the piston in the hotbar.

[Connected-client receipt](project-drawers-receipt.txt). These checks used one connected survival player and two complete game processes. They do not measure performance for many simultaneous viewers.
