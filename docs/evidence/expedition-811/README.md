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

## Reading the order while it runs

The [next runtime](https://github.com/zekenaulty/Coppermine/commit/fef4f80d28fae54a2b16156d03cd095f9d5f0c61), SHA-256 `eeef4e989b0e111f7f31e53964e4092ac545c116643454347ea4156b080501b4`, reopened the same disposable world. The player printed and anchored another personal path. The registered installation survived the restart. [Send first](live-send.png) predicted four at the port only if four became available. The [full table](live-max.png) and [locked table](live-lock.png) suppressed that choice.

For the large order the builder stayed braked and Deliver stayed off. Commands staged Storage Matrices, removed the reserve, set Keep 2,048, added 2,048 plain bricks and eight stone, then reduced stock by four. The server was slowed temporarily to 3 TPS to catch the short payment interval and restored to 20 TPS. The duration row always uses the stated 20 TPS assumption.

- [2,044 in the drawer and four paid](live-replace-0.png). The shortfall is zero. Free excludes the pending four.
- [2,048 in the drawer and zero paid](live-done.png). See the [dedicated process restart](../crew-accounting-811/README.md) for the independent stop after payment.
- [64 on hand and 64 protected](live-reserve.png). After resetting the drawer, setting Keep 64 and resuming the order, the target is satisfied and zero can travel.

### One group can look like many slots

A receiver holding 254 of 256 gave a false four-space quote on this build. Simulating stacked insertion over empty slots repeatedly credited space in the same matching drawer group. Trip now checks the linked face and simulates one deposit into the counted drawer. For the separate slots of a barrel, the sided handler still determines the fit.

On [0bd43956](https://github.com/zekenaulty/Coppermine/commit/0bd43956fecb9a61c9fd71c4c2847186700494aa), runtime SHA-256 `07f1e59899a65454c76b4585edf0c9385ae4c4ed57b7e9cb5a22205bce3c5f8e`, the client reopened the staged setup with the linked table at 254 of 256. Deliver was enabled and the builder braked. [Trip warned about the two spaces](fixed-room.png). Resuming Keep 68 spent four stone. [After the trip](partial-end.png), the actual drawers read 66 at home including 64 protected, 256 at the receiver, and no remaining stone. The braked path remained open.

The integrated [wider load case](../../../coppermine/src/testmod/java/dev/zythis/coppermine/MasonryChoiceGameTests.java) gives both jobs access to 16 free bricks with two spaces in the second drawer. The fixture deliberately ticks the courier first. It takes 16 and returns 14. The builder finishes four pavers from that return. The final 74 at home include the protected 64 plus ten free. The four-unit comparison sets no limit on actual cargo.

## While the path is being paved

[Steward’s successive loads](../steward-811/README.md) exposed an old label suggesting both workers were waiting with two pavers left. On [0ce443a5](https://github.com/zekenaulty/Coppermine/commit/0ce443a553c1421235b62bc1d4375bceb9353e67), runtime SHA-256 `d2fc0f13f79f1628289f3d2cab3970b3e07564614806cf47b11c3a1d9df1a505`, a fresh personal copy used the same plot. The player kept Deliver off and paused the order. Commands staged 68 bricks with 64 protected, an empty receiver and the redstone brake. The player assigned the Artisan with paper and a brick offhand. Stepping a frozen server initially showed zero shaft power, so this replay instead ran continuously at 3 TPS during construction, then restored 20 TPS.

[Four gaps, braked](count-four.png) → [three left](count-1.png) → [two left](count-4.png) → [one left](count-6.png) → [personal build complete](count-done.png)

After releasing the brake, the first placement removed both comparison buttons. Trip kept the assignment visible through the last open paver. The drawer read 68 → 67 → 66 → 65 → 64. All four queried positions matched, the personal plot cleared and the receiver stayed empty. With the plot gone Trip offers the next print. The completion message is from normal construction.
