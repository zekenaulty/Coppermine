# Where the brass went

Open the placed Artisan Golem and hover its work status. In [the first frame](pickup.png), the worker is preparing a Brass Sheet. **Last direct pickup · Brass Ingot from Depot** identifies the accepted ingredient and the block that supplied it. The workshop coordinates belong to the existing report. In [the same open menu later](later.png), Craft 1 has finished and the pickup has expired.

## Repeat the check

Use a fresh disposable Creative superflat world. This is a directed McBotty menu check with staged stock and power. It needs no house, press or conduit.

1. Face a north-facing Artisan Golem at (0, −60, 3) from the north. Put a north-facing Project Table immediately south, a Depot immediately east of the table and a downward Creative Motor at 16 RPM above the worker.
2. Stock the table with one Book, one Precision Mechanism and one Electron Tube. Set a personal Craft 1 order for an Order Ledger in Crafting mode. Start without brass, sheets or a ledger.
3. Put one Brass Ingot on the depot. Wait for the worker to prepare a sheet and request one more. Add the second ingot, open the Artisan with an empty hand within a couple of seconds, hover the status and keep the menu open for over 200 game ticks.

On seed 810104, Minecraft 1.21.1 with NeoForge 21.1.268, 854 × 480 at GUI scale 2, the second pickup was visible at ticks 699–700 (action `bf03be0682ae`) and absent at 928–929 (`0328aa703772`). The fixture used commands to stage the order, blocks and each ingot. The worker fetched and processed them. This checks the English inspection view, without measuring player discovery or multiplayer claim boundaries.

The [focused GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/GolemReachGameTests.java) cover accepted and returned items, matching stacks from different sources, a distant viewer, expiry, clearing and a conduit delivery. Filter on `artisanPickupReport`.
