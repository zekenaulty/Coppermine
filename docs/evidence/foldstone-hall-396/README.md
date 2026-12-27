# Will an unfolded Hall fit behind the workshop walls?

**Yes, in a centered 13 × 11 × 8 workshop with a compact drive.** A player can bring the plate in, reach both supports, collect an order behind the machine and take the plate back out. Keep the landing separate. Treat this as a tested layout. Final sizes can still change.

[Layout with coordinates](layout.txt) · [Observations and frame actions](observations.json) · [McBotty scenario](../../../tools/mcbotty/scenarios/foldroom_hall.py) · [Conductor’s reference installation](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8111666643)

![The reassembled Hall on its copper pad. The grey floor is space for service.](serviced.webp)

## What the extra space buys

The glass shell encloses a single chunk. The copper pad marks the earlier 7 × 7 starter floor, with the machine facing south. The end supports, short conduits, two barrels, shaft and mill all fit on the pad. So do the side stances, one block beyond each support. In that arrangement a starter wall would occupy both the rear [collection stance](service.webp) and the [front sightline](formed.webp). Fitting a machine and servicing it comfortably are different questions. This comparison does not exclude tighter layouts or alternate reach angles.

The player walked south through the two-wide opening onto the [lit landing](landing.webp). From a separately staged approach the player walked the west, rear, east and front aisles in sequence, using look and forward only. All 37 recorded foot positions were at y −59. The [western corner](west-aisle.webp) looks across the backs of the two barrels and the drive. No tool, block removal or flight was needed for the walk. The setup positioned the player at the individual operating stances by console.

The five-wide frame also checks for competing seats four blocks past either end. Its outer reads span 13 × 9, including unoccupied positions. Aligning this span with the chunk avoids needing another chunk for those checks. The occupied blocks and sightlines are a separate measure. The test supplies a compact mill and hearth. It establishes no clearance for an external waterwheel, a large stockroom or adjacent operating Halls.

## One order, followed by service

1. The [unformed refinery](front.webp) took 14 copper sheets, eight andesite alloy, four redstone, four shafts and four fluid pipes. The input line ran from the west barrel through two conduits to Right input. The east line drew Left products through a conduit whitelist and limited insertion at the barrel to 32. Both extractors used Speed 7. The Solar Hearth was below the center. The rear Z shaft connected to a Heavy Water Mill at 64 RPM.
2. The Survival player used the one-piece bedplate on the west support. The east support opened the real panel. [Form completed a dry turn](ready.webp) without spending stock. The server read 3,712 SU before coupling and 4,736 after, against 32,768 capacity. The old [client overlay](formed.webp) still showed 3,712. [Conductor updated the display calculation later](https://github.com/zekenaulty/Coppermine/commit/379107fe5d5f38bf81a730b6fa3e4b5cac42fb73).
3. Draw 32 consumed the bill once. A server read showed 960 travel with a paid lot and no input left. The click and first full box observation were bracketed by ticks 4196–4388, including bridge calls and a capture. That span is unsuitable for a speed comparison. The player opened the [rear box](box.webp) and [shift-clicked the 32](taken.webp). The drawer and both barrels were empty. No pending lot or drops.
4. Release uncoupled the idle machine. The player [lifted the only plate](lifted.webp), reseated it and formed the Hall again. No second bill. The stopped file held one plate, 32 conduits in the player's hotbar, a completed dry turn, zero paid waiting, empty drawer and barrels, no loose items in the chunk. Region LastUpdate 8596 and level time 8597. These are separate observations.

## Reproduce

Use [McBotty](../../../tools/mcbotty/README.md) with the pinned [#683](https://github.com/zekenaulty/Coppermine/pull/683) revision `3c0a94f3a86cd8d98c28271c2420c7d63174beb4`. My locally built client and server shared SHA-256 `b73b7c784657daee1d8151df8fe8b748a28d3fc3fd9647ce1ed3e08a81769846`. All observations here are on that earlier build.

**Comparison with [the merged Hall](https://github.com/zekenaulty/Coppermine/commit/4a7aa13b5060e154b16d9aea2e2d7e5c276b5ba8).** The frame, ports, support checks and bill match the measured revision. The Hall changes through `88bf0925` include using the coupling flag for displayed stress, clearing detached status and refreshing a shortage after refill. The Hall, supports, industrial clearance and Advanced Refinery entity sources match between `88bf0925` and `4a7aa13b`. The footprint recommendation stands. The screenshots predate those display changes. Conduit scheduling also changed between the measured and merged builds, so use a new run for throughput.

Prepare a fresh disposable client and loopback server named `hall396`, player `HallKeeper`, Normal pack, flat seed 673, GUI 2 at 1280 × 720. Start disconnected at title. Use the operator's accepted EULA file and standard bridge. From the repository root run

```sh
python3 tools/mcbotty/scenarios/foldroom_hall.py --evidence .local/rig
```

The recorded run used those methods in stages, then checked the saved file after both processes exited. The script requests a clean stop. The console supplied the enclosure, rig, stock and a fresh plate. It set vanilla difficulty to Peaceful. This tests operating clearance in an ordinary Overworld chunk. It grants no folded access and does not measure crafting cost, progression, live claim protection or exit recovery.
