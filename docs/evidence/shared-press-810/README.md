# Share the Depot while the Artisan waits

Use **Items → Depot face → Extract filter → Allow** with only **Brass Sheet** copied from JEI. Leave Stock off. Enable From block after setting the sample. Use To block on the up face below the Project Table, white on both ends. Use the [raised layout](../../village-workshop-houses.md#from-presswright-to-order-ledger) and a personal Craft 1 ledger order. Wait for the first Brass Sheet in the drawer. Press an Iron Ingot, right-click the Depot empty-handed to take the Iron Sheet, then feed the second Brass Ingot.

Two separate directed checks on #848 main `946f3932f3147e413d6a5bb11f91c59bdbd278cf`, Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. No player-discovery or continuous production claim.

## Can someone without a sheet set the filter?

Yes. [JEI hover before dragging](before.png) · [saved rule after reopening](saved.png) · [inventory and block readback](menu.txt).

In an isolated McBotty client (1280 × 720, GUI scale 2, bridge 1.1.8+drag1), create a fresh Superflat world with commands, seed 810208. Stage a Depot at (3, −60, −1), conduits at (3, −60, 0) and (3, −60, 1), a Project Table over the second and an Omni-Tool in hand. Switch to Survival. The zero-count command `clear @s create:brass_sheet 0` found none before or after the drop.

From the west, open the first conduit with the tool. Select north (Depot), change Insert filter to Extract filter and leave Allow selected. The bridge could not type in JEI search, so I used JEI’s page arrow via Session.press. On this build Brass Sheet was on page 47 of 55. Hover it, then drag from the list into slot one with Session.drag. I used GUI points (607,91), (588,97), (270,206). Enable From block, close and reopen, select north and Extract filter again. Slot one still shows Brass Sheet. The two frames are actions `f13c180bba4e` at ticks 2935–2941 and `9f1bacc6feb8` at 3797–3800. [JEI targets](../../../coppermine/src/main/java/dev/zythis/coppermine/compat/ConduitJEI.java#L29-L53) send the [server drop](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitGhostPayload.java#L29-L38).

## Does the iron stay on the same Depot?

Run `python3 -B docs/evidence/shared-press-810/replay.py` in a fresh checkout of this evidence branch with the pinned offline cache. The [runner](replay.py) creates a new scratch directory and uses an [opt-in Gradle script](probe.gradle) to run only the [mixed test](java/dev/zythis/coppermine/SharedPress810.java). No shipping or regular test sources change. Quest compilation is skipped. The [log](mixed.txt) retains startup diagnostics for fresh server properties and offline key lookup, 1/1 passed and normal shutdown.

The test generates the real unrotated SKY Presswright house, supplies equipment to a synthetic player, stages one each of Precision Mechanism, Book and Electron Tube, selects an Order Ledger and supplies two Brass Ingots and one Iron Ingot in separate slots. It uses block interactions from the aisle and server menu buttons for the mill and ports. It calls the server sample setter for the JEI drop checked separately above. No starting sheets or ledger. Water drives the house press at 8 RPM and the raised Artisan runs at 64 RPM. No command moves ingredients between them.

| GameTest tick | Observation |
| --- | --- |
| 60 → 186 → 194 | First brass fed, pressed and in drawer. One accepted transfer. |
| 294 | Waiting for one sheet with all three other ingredients intact. |
| 314 → 440 → 490 | Iron fed, pressed and left on Depot for 50 ticks. Zero offered or accepted. Empty-hand block use gave the player one Iron Sheet. One Brass Sheet still in drawer. |
| 490 → 683 → 694 | Final brass fed, pressed and in drawer. Second accepted transfer. |
| 695 → 727 → 847 | Two sheets and all other inputs paid once. One ledger in drawer, still one 120 ticks later. Zero pending units, raw stock, spare brass sheets, drops or direct fetches. One player Iron Sheet. |

The first observation attempt saw collection but its 200-tick counter expired during the final feed. Feeding immediately after iron collection can catch the press on its return stroke. The replay uses consecutive 60- and 200-tick [observation windows](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitObservation.java#L44-L83) for each feed. It still requires both accepted brass deliveries, zero iron offers and exact stock throughout. No forced pulls. Timing varies with scheduled pulses. No claim for arbitrary alloys, extra routes, other power or worker intent.
