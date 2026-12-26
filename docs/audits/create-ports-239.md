# Native Create ports and physical handoff

[Issue #239](https://github.com/zekenaulty/Coppermine/issues/239) · [baseline 77588aa](https://github.com/zekenaulty/Coppermine/tree/77588aa) · [mod pins](../../demo/mods.lock.json). Inspected the installed Create 6.0.10 NeoForge jar, SHA-256 `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`. Reproduce with JDK 21 `javap -p -c -classpath <jar> <class>`. Locate the named block entities with `jar tf`, read registerCapabilities and its lambda, then follow the handler. A non-null handler only establishes exposure. Simulate the actual stack and amount on the selected face before paying.

## What to connect

| Endpoint | Native exposure and constraints | Recommended line |
| --- | --- | --- |
| Chute, smart chute | All faces. ChuteItemHandler exposes the current packet, accepts only when empty and splits on extraction. SmartChuteBlockEntity also checks activation and its filter. Its registered default is powered and rejects all insertion. | Send into the top. Leave native descent clear. A chest above also works. |
| Depot | All faces. DepotItemHandler inserts into slot 0 subject to merge and output occupancy. Its other slots expose processing returns. | Place the fan across the top. Filter the return so it cannot withdraw untreated stock. |
| Belt | BeltBlockEntity initializes its handler only for a transportable segment with a valid controller. A vertical drive or missing segment cannot stand in for a carrying lane. | Send to a horizontal segment. A queued packet blocks another insertion at the same point even before the next tick exposes the stack. |
| Basin | All faces expose both combined item and fluid capabilities. Input and output compartments have separate insert/extract constraints. | Meter ingredients into the basin. Respect recipe, heat, outlet and tank capacity. |
| Crusher | CrushingWheelControllerBlockEntity exposes the gap inventory, not the two wheel axles. ProcessingInventory accepts only an empty input slot 0 and refuses extraction. | Use a real powered inward pair. Feed the gap from above or use a chute. A depot immediately below keeps results inside inventory even when full. Filter the input to valid recipes. |
| Millstone | All faces. MillstoneInventoryHandler accepts only processable input and extracts only output. | Feed wheat and collect flour, including secondary results. Stock waits without torque. |
| Mechanical crafter | All queries delegate to ConnectedInput.getItemHandler for the configured group. | Feed the actual connected inputs. Route the physical product to a separate receiver. |
| Deployer | All queries resolve DeployerItemHandler. Held tool, installed filter and overflow determine extractability. | Supply the requested tool or ingredient. A matching filter protects held stock. Changing it on a powered deployer moves displaced stock into extractable overflow. |
| Funnel | FunnelBlockEntity has no registered standalone inventory. Its job is moving stock across the attached boundary. | Target its backing storage. A pulling funnel facing against belt travel can hold a packet when the filter rejects it or storage fills. |
| Mechanical saw | Item handler on every face except down. ProcessingInventory disallows extracting the active input. | Use its normal output path and a catcher. |
| Packager | All faces. PackagerItemHandler deals in boxes and checks pending work and unpack simulation. | Route packages or use the attached inventory for ordinary stock. |
| Item drain, spout | Drain items horizontally and access fluid except from above. Spout fluid on every face except down. | Leave the working surface clear. Probe fill/drain separately. |
| Vanilla and Copperline | Barrels store ordinary items. Furnaces separate charge, fuel and result. Table and kiln roles rotate with the machine. | Use configured roles. Do not bypass locked, player-specific or absent handlers, including instanced loot containers. |

## Evidence and remaining checks

[Port tests](../../demo/src/testmod/java/dev/mycraft/copperline/CreateConduitPortGameTests.java) query six real faces, fill a spout, check millstone input protection and move four of ten ingots through a conduit to chutes and a depot. An incompatible second item stays in the barrel. The return must restore ten. [Workshop tests](../../demo/src/testmod/java/dev/mycraft/copperline/CreateWorkshopGameTests.java) run barrel → chute → kiln → funnel → table with a disabled and reopened outlet. [Conduit tests](../../demo/src/testmod/java/dev/mycraft/copperline/ConduitPortGameTests.java) exercise a vanilla furnace, alternate faces, filters and Create tank transfer. [Precision extraction](../../demo/src/testmod/java/dev/mycraft/copperline/PrecisionExtractionGameTests.java) covers basin interactions. The table above also contains bytecode observations, not a claim of live production on every machine.

[Route discovery](../../demo/src/main/java/dev/mycraft/copperline/ConduitRoutes.java) skips unloaded destinations. [Transfer](../../demo/src/main/java/dev/mycraft/copperline/ConduitTransfer.java) queries current handlers, simulates available space, pays and returns changed-mind remainders. Its last-resort item refund can drop an item if even the source refuses the return. That exceptional fallback is distinct from full receivers, which never authorize extraction. Do not generalize it into an outlet.

### Powered lines and reloads

[Line tests](../../demo/src/testmod/java/dev/mycraft/copperline/CreateConduitLineGameTests.java) exercise the real item handlers with a four-item transfer limit. The lines use native Create tickers and disposable test worlds.

| Setup | Required outcome |
| --- | --- |
| Barrel → conduit → moving belt → brass funnel → barrel | Of six named ingots, four enter the belt. A second pulse at the occupied entry costs nothing. The packet stops for a rejecting filter, waits for space after the filter opens, then enters the single free slot with its name intact. |
| Barrel → conduit → powered deployer above a depot | A plank filter rejects stone and protects four planks against withdrawal. One shaft and one plank become a cogwheel. A second conduit withdraws the cog before the next cycle. Changing the filter makes the other three planks recoverable once. |
| Barrel → conduit → powered wheel gap → blocked depot | The controller accepts four of seven sand and protects its input. A save and load of the controller must preserve the four clay balls and the exact number of gold fines rolled before discharge. |
| Barrel → paired conduits → distant depot | After four of seven named ingots arrive, let the remote chunk unload. Retry while absent and wait through an automatic extraction interval. The test reloads the chunk, withdraws the first packet from the new handler and sends the last three. |

Remove a finished cogwheel promptly if you want a small one. Create can deploy a second plank onto that cogwheel to produce a large cogwheel. An input filter on the deployer does not control what the depot offers for processing.

The crusher accepts items even without a recipe. Create clears those inputs during processing. Its ProcessingInventory can call its insertion callback during simulation, so a timer alone does not prove a payment. Check both inventories. Place a compatible catcher directly below the controller before starting. Without one, Create can discharge loose items itself.

The remote test covers a receiver unloading between paid batches. It does not interrupt a synchronous server transaction. Additional cases for investigation include competing extractors, live facing changes, denied claims, connected crafter products and powered saw output. None of these fixtures adds an adapter.

## World fitting implementation

See [setup and limits](../conduits.md#sending-a-packet-into-the-world) and [the server fixtures](../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitWorldGameTests.java). The nozzle debits only its opposite staging barrel, after a successful entity join and a second live check. There is no spill receiver in the ordinary route list. The intake offers to existing filtered receivers and pays only for the committed count. The native wheel controller remains the target for crushing. Tests of the physical arm must refuse release if a controller replaces its mouth.

[Survival client evidence](../evidence/world-fittings-239/README.md) shows both installations, the two independent switches and the exact count at each location.

The matrix below records the original criteria and candidate values. The previous native runs do not establish any fitting result.

## Approved scope for a separate implementation

The [owner approved opt-in, face-specific ejection and collection](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-7974585558). The [native client checks](../evidence/create-ports-239/README.md) established backpressure and conservation on stock Create endpoints. They did not exercise a world fitting. At [7ec8a9a](https://github.com/zekenaulty/Coppermine/tree/7ec8a9a) the fitting remains a feature assignment. The following names and numerical limits are proposals.

### Candidate behavior

Keep automatic spill disabled. Offer a paid chute nozzle or screened intake on one exposed physical arm only. No virtual machine-face outlet. Require an explicit mode, direction, item allowlist, channel and redstone enable. Permission-check placement and operation against both cells, suspend on unknown owner or changed claim, and never load a chunk. Exclude portable hosts.

Trial one four-item packet per 10 ticks. Sample at most eight entities within the immediately adjacent cell, using a shared per-level work budget and bounded entity query. Pause at four loose stacks, a blocked mouth, inactive processing path or uncertain destination. Track origin and cooldown to prevent recapture. Collection respects owners, pickup delay, filters, stock limits and exact components. Simulate insert before reducing a world stack by only the accepted amount. Ejection needs a reserved refund path if spawn fails. Recheck the actual handler and permission before committing on the server thread.

For wheels aim into the supported gap from above, for fans use a protected downstream catcher, and for streams require a clear downstream collection cell. Compare against a chest, chute and hopper first. Test canceled spawns, simultaneous players, backpressure, chunk edges and redstone changes. No adapter or world transfer is enabled by this audit.

### Acceptance for the first fitting build

Use one named packet and a second distinct control. Log source, route, catcher, both players and nearby item entities before release and at rest. Include the cursor and any pending return or refund. Count products against the actual recipe and its secondary roll.

| Test | Required evidence |
| --- | --- |
| Native controls | Run the same line with a chute and hopper first. Keep the ordinary inventory transfer when available. A full receiver never spills. |
| Wrong side, denied permission or missing filter | Neither source nor world changes. Repeat after the owner or claim changes at either cell. |
| Canceled spawn, congestion, blocked mouth or disabled redstone | No debit or a single complete refund. Exercise the actual configured rate, batch and congestion boundaries. |
| Two players and a competing pickup | Each component-preserving unit has one destination. Check pickup delay, ownership, partial capacity and origin cooldown. |
| Wheels, fan lane and stream | Verify the physical target, successful processing, downstream catch and blocked return independently. |
| Unloaded neighbor or edge of pickup range | Work stays inside the configured range. Record chunk availability before and after the failed attempt and verify no forced load. |
