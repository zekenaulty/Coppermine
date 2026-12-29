# Four bricks before leaving

[Trip controls](../../workshop-production.md#before-a-trip) · [Two independent workshop replays](../machinist-811/README.md) · [Paid restart](../crew-accounting-811/README.md) · [Courier failure cases](../archivist-811/README.md)

## Client demonstration

These captures use [29b1bdab](https://github.com/zekenaulty/Coppermine/commit/29b1bdab801876cc7c0167fa2c7ee039739d1247), runtime SHA-256 `a170f615a3358422d43212ae43e5aab5dd626adba25c45a2c7251351772087d6`, in a disposable McBotty client, English at 1280 × 720, GUI scale 2. This is a staged Survival interaction. The receiver lock, partial fit, return checks and wording changes came after these frames.

The player took Footpath lanterns at a Village Noticeboard, anchored the offered design and returned for inspection after the blocks were supplied. Printed a personal copy at the Schematic Table with paper and ink. Assignment used paper on the Artisan with a clay brick in the offhand. Setup commands supplied the floor, matched blocks, ingredients, equipment, creative motors, order, one-stack reserve, charged dock and receiver link. Travel used teleports. The overhead views use a spectator camera. This measures neither progression time nor an unaided Survival start.

At the home table (180, 87, −11), stand north of the front. The producing Artisan is east facing west and the builder is west facing east, with a redstone lever north of the builder. The south-facing courier is one block south of the table. The separate receiving Project Table is five east and two south with the west face linked. Anchor the personal path facing south at (184, 86, −5). Leave the three floors at x = 181…183, z = −4 and the floor at x = 182, z = −3 empty at y = 86. The foreground is the personal path. The completed path in back belongs to the earlier inspection.

## Same stock, different choices

[30 minutes](trip-30.png) · [60 minutes](trip-60.png) · [90 minutes](trip-90.png)

The paused Keep 68 order has 64 protected, zero free and zero paid. Four stone are in the drawer. The three horizons show 36,000, 72,000 and 108,000 ticks at 20 TPS. The same shortfall remains. No simulated time passes. No worker gets an order from the buttons.

![One hour with four open pavers, a linked receiver and zero bricks above the reserve](trip-60.png)

| Real controls and checks | Home after | Receiving drawer | Foreground |
| --- | ---: | ---: | --- |
| [Brake the assigned builder and enable Deliver](send-plan.png) under Order → Power and routes. Resume Stone Bricks in Orders. | 64 | [4 in Supplies](receiver.png) | [Four empty cells](shipped-path.png) |
| Turn Deliver off, pause, reset stock and clear the receiver. Release the brake while still paused. The builder reports crafting Stone Bricks. | 64 | 0 | Four placed |
| Print and anchor another copy with the same four holes. Reset stock. Keep Deliver off. Resume with the brake on. [Check 68 in the drawer](pave-before.png) and release the brake. | 64 | 0 | [Four placed](pave-after.png) |

The courier used 178 drive units on the first run. Its remaining charge carried over to the paving runs. Each run spent the four stone. Both paving runs returned “Personal build complete”, removed the personal plot record and matched Stone Bricks at all four queried coordinates. The second table received no bricks during either run. A personal completion grants no commission or inspection payment.

![The four holes remain when delivery wins](shipped-path.png)
![The four holes close when paving wins](pave-after.png)

The [server replay](../machinist-811/observations.txt) starts both arrangements fresh and traces custody through payment, pending output, storage, cargo and placement. The integrated tests compare the snapshot against those stages. Neither setup demonstrates service while the simulation is unloaded.
