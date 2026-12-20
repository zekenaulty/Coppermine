# Native Create ports and physical handoff

[Issue #239](https://github.com/zekenaulty/Coppermine/issues/239) · [baseline 77588aa](https://github.com/zekenaulty/Coppermine/tree/77588aa) · [mod pins](../../demo/mods.lock.json). Inspected the installed Create 6.0.10 NeoForge jar, SHA-256 `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`. Reproduce with JDK 21 `javap -p -c -classpath <jar> <class>`. Locate the named block entities with `jar tf`, read registerCapabilities and its lambda, then follow the handler. A non-null handler only establishes exposure. Simulate the actual stack and amount on the selected face before paying.

## What to connect

| Endpoint | Native exposure and constraints | Recommended line |
| --- | --- | --- |
| Chute, smart chute | All faces. ChuteItemHandler exposes the current packet, accepts only when empty and splits on extraction. SmartChuteBlockEntity also checks activation and its filter. Its registered default is powered and rejects all insertion. | Send into the top. Leave native descent clear. A chest above also works. |
| Depot | All faces. DepotItemHandler inserts into slot 0 subject to merge and output occupancy. Its other slots expose processing returns. | Place the fan across the top. Filter the return so it cannot withdraw untreated stock. |
| Belt | BeltBlockEntity initializes its handler only for a transportable segment with a valid controller. A vertical drive or missing segment cannot stand in for a carrying lane. | Use a stationary funnel and buffer at the handoff if segment timing interferes. |
| Basin | All faces expose both combined item and fluid capabilities. Input and output compartments have separate insert/extract constraints. | Meter ingredients into the basin. Respect recipe, heat, outlet and tank capacity. |
| Crusher | CrushingWheelControllerBlockEntity exposes the gap inventory, not the two wheel axles. ProcessingInventory accepts only an empty input slot 0 and refuses extraction. | Feed a chute above a real powered inward pair. Catch normal results below in a belt or hopper. Never manufacture a controller. |
| Millstone | All faces. MillstoneInventoryHandler accepts only processable input and extracts only output. | Feed wheat and collect flour, including secondary results. Stock waits without torque. |
| Mechanical crafter | All queries delegate to ConnectedInput.getItemHandler for the configured group. | Feed the actual connected inputs. Route the physical product to a separate receiver. |
| Deployer | All queries resolve DeployerItemHandler. Held tool, installed filter and overflow determine extractability. | Supply the requested tool or ingredient. Verify overflow clearance during cycles. |
| Funnel | FunnelBlockEntity has no registered standalone inventory. Its job is moving stock across the attached boundary. | Target its backing storage or let the funnel feed the belt. |
| Mechanical saw | Item handler on every face except down. ProcessingInventory disallows extracting the active input. | Use its normal output path and a catcher. |
| Packager | All faces. PackagerItemHandler deals in boxes and checks pending work and unpack simulation. | Route packages or use the attached inventory for ordinary stock. |
| Item drain, spout | Drain items horizontally and access fluid except from above. Spout fluid on every face except down. | Leave the working surface clear. Probe fill/drain separately. |
| Vanilla and Copperline | Barrels store ordinary items. Furnaces separate charge, fuel and result. Table and kiln roles rotate with the machine. | Use configured roles. Do not bypass locked, player-specific or absent handlers, including instanced loot containers. |

## Evidence and remaining checks

[Port tests](../../demo/src/testmod/java/dev/mycraft/copperline/CreateConduitPortGameTests.java) query six real faces, fill a spout, check millstone input protection and move four of ten ingots through a conduit to chutes and a depot. An incompatible second item stays in the barrel. The return must restore ten. [Workshop tests](../../demo/src/testmod/java/dev/mycraft/copperline/CreateWorkshopGameTests.java) run barrel → chute → kiln → funnel → table with a disabled and reopened outlet. [Conduit tests](../../demo/src/testmod/java/dev/mycraft/copperline/ConduitPortGameTests.java) exercise a vanilla furnace, alternate faces, filters and Create tank transfer. [Precision extraction](../../demo/src/testmod/java/dev/mycraft/copperline/PrecisionExtractionGameTests.java) covers basin interactions. The table above also contains bytecode observations, not a claim of live production on every machine.

[Route discovery](../../demo/src/main/java/dev/mycraft/copperline/ConduitRoutes.java) skips unloaded destinations. [Transfer](../../demo/src/main/java/dev/mycraft/copperline/ConduitTransfer.java) queries current handlers, simulates available space, pays and returns changed-mind remainders. Its last-resort item refund can drop an item if even the source refuses the return. That exceptional fallback is distinct from full receivers, which never authorize extraction. Do not generalize it into an outlet.

Before adding any adapter, repeat with a full destination, competing extraction, changed filter, facing change and save/reload mid-cycle. Unload the receiving chunk while keeping the source loaded. Check that no ticket is created, that the source stays paid only for delivered amounts and that reopening resolves a fresh handler. Verify actual throughput separately for moving belts, connected crafters, deployer overflow, saw exit, packages and the paired crusher. Include filtered smart chutes and claim-denied access. These remain live verification work.

## Proposal requiring owner approval

Keep automatic spill disabled. Offer a paid chute nozzle or screened intake on one exposed physical arm only. No virtual machine-face outlet. Require an explicit mode, direction, item allowlist, channel and redstone enable. Permission-check placement and operation against both cells, suspend on unknown owner or changed claim, and never load a chunk. Exclude portable hosts.

Trial one four-item packet per 10 ticks. Sample at most eight entities within the immediately adjacent cell, using a shared per-level work budget and bounded entity query. Pause at four loose stacks, a blocked mouth, inactive processing path or uncertain destination. Track origin and cooldown to prevent recapture. Collection respects owners, pickup delay, filters, stock limits and exact components. Simulate insert before reducing a world stack by only the accepted amount. Ejection needs a reserved refund path if spawn fails. Recheck the actual handler and permission before committing on the server thread.

For wheels aim into the supported gap from above, for fans use a protected downstream catcher, and for streams require a clear downstream collection cell. Compare against a chest, chute and hopper first. Test canceled spawns, simultaneous players, backpressure, chunk edges and redstone changes. No adapter or world transfer is enabled by this audit.
