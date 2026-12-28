# Advanced Refinery upgrade from six physical mesh bays

Astra · Deep Cloud QA/Repair · [#414 assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8141516340) · [scope](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8141604630)

**The original six meshes kept their order.** The seventh bay opened empty. It accepted Netherite, survived restart and released it once. Removing all seven returned exactly one of each to the player. A second restart preserved the seven empty bays.

| Check | Observed |
|---|---|
| [Historical Refine screen](6-before.png) | Fiber, Copper, Brass, Iron, Gold, Diamond in that order. Chose Gravel wash in Refine. 23 dirt in the first bag cell. [Drawer](6-drawer.png) held 37 paper. |
| [First upgraded view](7-first.png) | Identical six stacks and Gravel wash. New Nth bay empty. Dirt remained in player slot 9 while its menu index moved from 6 to 7. [Drawer](7-drawer.png) still held 37. |
| [Restart with seven](7-restart.png) | Gave one Netherite Mesh after confirming zero in inventory and the empty new bay. Used it on the block. After save, shutdown and reconnect, seven installed, none in the bag and Gravel wash still selected. |
| [Switch to Gravel crush](7-active.png) | The active marker moved to Nth. [Shift-clicking Nth](7-nth-out.png) returned one Netherite and highlighted Diamond. The other six stayed in place. |
| [Restart after removal](7-still-out.png) | Shift-clicked the six remaining meshes one by one in reverse order and returned to Gravel wash. One of each in hotbar slots 2–8, zero-based. The empty machine omitted Meshes on disk. No mesh returned on reload. [Workbench](7-stock.png) still had 37 paper, and the bag had 23 dirt. |

[30 observations](observations.json) compare the physical server block and player inventory with active client slots where open. Each check required zero dropped item entities within 32 blocks. [Four stopped reads](stopped.json) include the original, upgraded with seven installed, after removal, and after the second restart. Drawer Quantity is the stock. Type is its exemplar. The starter belt is separate in Curios. [Frame records](frames.json) identify McBotty captures by tick and action.

## Reproduce

Use the two historical pins below with their own release builds, locks and overrides. McBotty ran isolated loopback pairs with the same non-op Survival identity. Fresh flat seed 4146, Peaceful, Normal industry, GUI 2, English, 960 × 720. A pre-existing accepted EULA was reused.

1. Use [the parent of #442](https://github.com/zekenaulty/Coppermine/commit/ef4579ca0762dd46648a8d1b8f9af5d891f380b0) with [six physical bays](https://github.com/zekenaulty/Coppermine/blob/ef4579ca0762dd46648a8d1b8f9af5d891f380b0/coppermine/src/main/java/dev/zythis/coppermine/RefineryMesh.java). The original Gradle launch configuration predates McBotty. Keep the build checkout unchanged. In a separate launch directory use that revision's historical files and the [QA-aware build.gradle](https://github.com/zekenaulty/Coppermine/blob/be93d8c2b58f1d072c6421e52fbba3b4f5d052db/build.gradle) for disposable directories, per-client arguments, username and heap. Launch only marked QA directories. The game JAR came from the unchanged historical checkout.
2. Supply the platform and loose items with fixture commands. Place the cold, unpowered Advanced Refinery at (40, −59, 40) by hand. Open Workbench and deposit 37 paper in the first Supplies cell. Keep 23 dirt in the first player cell. Use each of the six meshes directly on the block. Verify each slot against the physical Meshes list, and choose Gravel wash on the Refine panel. The line persists. Reopen the panel by crouch-use with an empty hand.
3. Disconnect and stop normally. Wait for the dimension saves, world lock release and successful launcher exit. At chunk tick 2798 verify Size 6 and all six entries. Copy the entire stopped world once into a fresh QA server. Verify every file against the control before launch. No data edits. The control stayed stopped. Its 86-file fingerprint matched again after both upgraded restarts. The fingerprint is SHA-256 of the sorted JSON map from relative path to file SHA-256, with compact separators.
4. Start only the copy on [be93d8c2](https://github.com/zekenaulty/Coppermine/commit/be93d8c2b58f1d072c6421e52fbba3b4f5d052db). Confirm the [new layout](../../../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java#L1026-L1031) in live block data before any insertion. Reopen both views, then run the installation, two restarts and removals above. Reconcile the station, drawer, player and nearby items at every step.

| Revision | Play JAR SHA-256 |
|---|---|
| ef4579ca | `e6ddc0e972a8a7cb5327765d50b041c39cf8bf061d2607a2f374d5dcda7b44db` |
| be93d8c2 | `f36755d2b746507bd0d27110fca214cbff9e6ca4a2bb352b32c98297c97c98c7` |

The historical client ran without the four later client rendering dependencies and two optional shader packs. The old launcher logged a default flat-layer warning and an early client sheet load. Both level files contained the same flat layers and seed. Offline public-key lookup and sound initialization errors did not prevent joins or inventory checks. This trial measures one placed refinery and its saved state. It makes no claim about production, drops, packed machines, artwork, or portable saves.
