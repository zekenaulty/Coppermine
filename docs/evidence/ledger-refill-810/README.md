# One withdrawal, one refill

[Focused GameTest](java/dev/zythis/coppermine/LedgerRefill810.java) · [state transitions](run.txt) · [two-workshop layout](../../workshop-tiers.md#supply-the-press-from-a-mixing-house)

On #854 `1feb4e3cb95a413e051424214e21f77056b2f8c7`, both sheets waited in the press collection barrel while the drawer held one Order Ledger. After a single shift-click the Artisan took both sheets together and replaced the ledger. One order saved, same ID throughout. No personal recipe or second save.

## Replay

Use an isolated disposable checkout of this evidence commit with JDK 21, the pinned mod cache and warmed offline Gradle dependencies. Run `python3 -B docs/evidence/ledger-refill-810/replay.py` from the root. The [runner](replay.py) allocates a new directory in runs. The [opt-in script](probe.gradle) adds only this fixture to the test build, skips quest compilation and selects the single ledger_refill_810 batch. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. The log excerpt preserves REFILL810 lines, test count and shutdown. Startup diagnostics included absent first-run properties and an offline public-key lookup.

## Setup and limits

* Staged two disjoint completed plan samples, terrain, captured Blaze Burner, installer parts, server viewer positions and the drawer’s starting ledger, Book, Electron Tube and Precision Mechanism. Both automatic plans passed before changing the press outlet to Brass Sheet. Mixer outlet Brass Ingot. Empty inlets. The four White item conduits ran front mixer barrel to rear press barrel. Both water drives stayed powered at 32/8 RPM. The Artisan ran at −64 RPM from an Advanced Compact Water Mill and Vertical Gearbox. Only the front press barrel was in reach.
* Used server block interactions for placements, Coordinator fitting and fuel. Opened Production from the Project Table, inspected the product and submitted one Keep in stock 1 via the menu's SAVE handler. Reopened to inspect, never to issue another job. The drawer ledger was stock. No ledger module was fitted. Shift-clicked the copper and zinc into mixer supply, then later the original ledger out of the table using its visible drawer slot. No hand transfer of intermediate items.
* The viewer creates server menus directly. The first harness attempt lacked a channel for menu updates. The replay uses an embedded test channel with outbound packets discarded. The ghost filter uses the server handler with a synchronous context. Crew and Trip readings are server snapshots at normal broadcast cadence, checked against [the screen source](../../../coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java). No real client, JEI gesture, walking, blind play, unload, second demand cycle or personal-order transition tested. The [Clear button](../../../coppermine/src/main/java/dev/zythis/coppermine/client/ArtisanGolemScreen.java#L29-L32) was checked against [its handler](../../../coppermine/src/main/java/dev/zythis/coppermine/ArtisanGolemMenu.java#L83-L85). This Artisan started clear.

## Observations

| Test tick | Stock and work |
| --- | --- |
| 125–208 | One order saved. One copper and one zinc ingot entered the empty line. Both waited in the Basin for 60 samples. One charcoal consumed from below at 198, Kindled. Orders **Stock satisfied**, Crew **Ready**, Trip on hand/free/paid/short 1/1/0/0. |
| 281–307 | Two brass in Basin. Press supply received one at 283 and another at 303. Conduit meter read two offered, two accepted, zero elsewhere. The second waited in the press inlet. |
| 420–667 | Two separate strokes. Sheets on Depot at 420 and 663, in press collection at 427 and 667. Zero direct fetches, zero batches, all four drawer items untouched. |
| 767 | After 100 more ticks with two sheets waiting, shift-click put one ledger into the empty inventory. Stock 0, pending 0, completed 0. |
| 777 | Press collection 2 → 0. Fetched counter 0 → 2. Pickup source Brass Sheet at barrel (1,1,0). Drawer held both sheets and all three other ingredients. Crew briefly reported **Make room in workshop stock for crafting returns**. Trip 0/0/0/1. |
| 778–787 | All five ingredients debited once at 778. One pending, zero completed. Next menu update showed Crafting and Trip 0/0/1/0. No intervention or extra stock. |
| 810–1010 | One ledger in drawer, one retained by player, pending 0, completed 1. By 817 Crew was Ready and Trip 1/1/0/0 again. Stable 200 ticks, no drops, other inputs, outputs, buffer stock or extra jobs. Copper Sheet restored and trial lines rechecked. |

The [worker checks payment before fetching](../../../coppermine/src/main/java/dev/zythis/coppermine/ArtisanGolemEntity.java#L746-L756). Once the fetch fills the shortage, the [fallback message](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L323-L335) can say to make room until the next attempt. A persistent full drawer was outside this case. Short states can fall between menu updates.

Compare quantities and order of events. Wheel phase and dispatch timing vary. Each server tick checks reachable storage, power, metal conservation through payment, direct pickup identity, stock, pending and completed work, player inventory and nearby drops. Both mixer buffers and press outlet read zero between ticks. A single sample cannot order events within one tick.
