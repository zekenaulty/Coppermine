# Leave the Presswright’s press running between two ingots

**Raise the Artisan two blocks above depot level.** A filter on the conduit alone cannot stop the Artisan fetching the ingot itself. This layout keeps both the table and the Artisan accessible from the aisle.

## Build from the aisle

In the [Presswright’s house](../../village-workshop-houses.md#crushing-and-pressing), find the two open floor squares from the depot toward the bed. In this unrotated SKY house the bed is south. Use the neighbors as your guide. Leave the original drive, torch, bed, window and roof in place.

| Height | First square beside depot | Second square beside bed | Aisle alongside first |
| --- | --- | --- | --- |
| Three above floor level | Vertical Gearbox | Leave clear | Advanced Compact Water Mill |
| Two above | Artisan Golem | Existing torch | Air |
| One above | **Air** | Project Table | Air |
| Floor level | Copperline Conduit | Copperline Conduit | Stand here |

1. Crouch-place the Vertical Gearbox under the roof, looking across the aisle at the wall. The shafts must face the aisle and down. Mount the [sealed mill](../../waterwheel-gearing.md#seal-the-water-in-advanced-and-industrial-mills) under the roof over the aisle, shaft toward the gearbox. Stand up and use an empty hand on the mill to choose **64 RPM**.
2. Place the bed-side conduit and the table above it against the window, facing the aisle. Place the Artisan against the wall below the gearbox **after** the table so it links automatically. Place the depot-side conduit on the floor. Leave one empty block between this conduit and the Artisan.
3. Use the [Omni Tool](../../conduits.md#opening-a-face) on the first conduit. Select the depot face in Items. Switch **Insert filter** to **Extract filter**, click a brass ingot in Samples and set **Deny**. Enable **From block**. On the second conduit choose the top face toward the table and enable **To block**. Keep the default channel and table settings. The [filter](../../conduits.md#filters) copies the ingot. Both inputs remain available. This rule passes anything except brass ingots, so dedicate the depot to this job.
4. Put one Precision Mechanism, one Book and one Electron Tube in the drawer. Drag [Order Ledger](../../../coppermine/src/main/resources/data/coppermine/recipe/order_ledger.json) from JEI to the [Artisan](../../advanced-refinery.md#artisan-golem) target. Check **Crafting** and **Craft 1**. Use one brass ingot on the depot. Once the first sheet arrives in the drawer, feed the second separately. Leave the ports alone and collect the ledger from the drawer.

**Equipment cost.** Bring the table, Artisan and reusable Omni Tool, plus two conduits, one Vertical Gearbox and one Advanced Compact Water Mill. One [conduit craft](../../../coppermine/src/main/resources/data/coppermine/recipe/copperline_conduit.json) makes eight from four copper sheets, two andesite alloy, one redstone, one shaft and one fluid pipe. The [mill plan](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/advanced_compact_water_mill.json) requires the [Geared line reading](../../../coppermine/src/main/java/dev/zythis/coppermine/HydraulicCommission.java#L125-L143) (measure 256 RPM on a gauge with at least four running water wheels), four Compact Water Mills, four Gearboxes and one water bucket. This assumes an equipped workshop. No switch, sheet sample, creative power or sheet handling.

## Why the extra block matters

The [depot is a conveyor](../../../coppermine/src/main/resources/data/coppermine/tags/block/golem_reach/conveyors.json). The [Artisan scans a 3×3×3 cube](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemReach.java#L55-L77), including diagonals, and [fetches inputs for missing ingredients](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L764-L808). The [conduit filter](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitTransfer.java#L68-L76) only governs pulls through that port. Raising the table one level preserves the [workstation link](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L512-L531) when the Artisan moves up. The torch above the table can stay.

[Reach control](reach.txt) used one conduit between depot and table, Artisan directly atop the conduit, the same filter and both working drives. Ingot one went on at tick 60. At 61 the drawer held one raw ingot, the Artisan’s fetch counter had increased to one, and it reported “Preparing Brass Sheet”. The watched port offered and delivered zero. This control stops there and passes only if it sees the bypass.

[Raised layout](raised.txt) started with two single ingots and zero downstream brass, sheets or ledgers. The house press ran at 8 RPM and the Artisan at 64 RPM. The test sampled stock every tick and watched [actual scheduled transfers](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitObservation.java#L36-L81). For each ingot it saw 125 consecutive raw samples, including 120 with the press running, then a sheet on the depot. Each window counted six excluded pulls and one accepted item at the table. Zero raw ingots in the drawer, zero Artisan fetches and zero sheets carried by the actor.

| GameTest tick | Raised layout |
| --- | --- |
| 60 → 186 → 189 | First ingot placed, first sheet visible, first sheet in drawer |
| 289 | Still powered, “Supply 1 × Brass Sheet to workshop stock”. All three other inputs intact, zero pending or completed |
| 309 → 435 → 449 | Second ingot placed, second sheet visible, two sheets in drawer |
| 450 | Both sheets and all three other inputs spent. One paid ledger pending |
| 482 → 602 | One ledger in drawer, one batch, zero pending. Stable for 120 further ticks, no nearby drops |

The pause before feeding again measures the wait. Neither a switch nor an operator releases the output. Pull phase varies by world position. The replay also accepts a sheet first observed in the drawer on the conversion tick if it sees the preceding press stroke and the port counters agree.

## Replay

[Assignment](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8207560875) on #837 `564beacd18627e313029bb2ccf0649883b27e07b`. Use a disposable checkout of this evidence branch, Python 3, JDK 21 and private populated Gradle and locked mod caches. From the root run

```sh
python3 -B docs/evidence/filtered-press-810/replay.py reach
python3 -B docs/evidence/filtered-press-810/replay.py raised
```

[Runner](replay.py) and [opt-in build](probe.gradle) run one local GameTest per new directory under ignored `runs/`. Quest compilation is skipped. Both runs passed 1/1 on Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, OpenJDK 21.0.13.1, four active JVM processors and tiered compilation level 1. Log excerpts retain startup errors for the absent fresh server.properties and failed public key lookup. Both servers saved all dimensions and exited normally.

**Staged** — The [test](java/dev/zythis/coppermine/FilteredPress810.java) places the [real house](../../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageJobGameTests.java#L53-L69) in an isolated lot, positions a synthetic non-creative player, supplies the equipment and inputs, and uses server methods for the drawer deposit and order selection.

**Executed** — Aisle reach and ray checks, placements into air, opening the mill, table, Artisan and conduit menus, mill and filter configuration, two separate depot clicks in the raised run, rotation, pressing, transfers, payment and output. Acquisition and unlocks were checked against source only. No claim of human or blind play, client UI validation, other orientations, continuous bulk feeding or mixed materials.
