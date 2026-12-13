# Golems on the workshop floor

A golem can now leave its frame, collect supplies or deliver a selected product and return to its own dock. It uses Minecraft's ground navigation and collision. The same worker keeps its name, paint, tools, training and orders.

## Lay out the dock

Put the Project Table or Advanced Refinery **behind** the frame. New placement faces the golem away from a neighboring workstation. The rear service coupling links the workstation and accepts shaft power. Top and bottom retain the dock's vertical through-drive. Removing the worker leaves that drive installed. Keep the block in front clear, with a walkable floor and room around the destination.

Older front-facing workstations still work. When both sides have a workstation, the rear connection takes priority. An unmodified worker stays docked and manufactures as before. A walking worker pauses manufacturing. A paid batch finishes before it can depart, and station dispatch does not assign another job to an away worker.

## Fit power

Open a worker's **Stock → Power and routes** page. A Gardener has a direct **Power / routes** button. You can also crouch-use an Omni-Tool in Link mode on the dock. Install a [Spring Cell](clockwork-equipment.md#wind-the-spring) in Battery. The three sizes hold 24,000, 96,000 and 384,000 drive units by default. A fitted battery adds four SU per RPM to the shaft network. Dock winding needs at least 32 RPM and stops without drive or when overstressed. Its default rate is 0.5 drive units per RPM per tick, capped at 256.

The separate Engine slot accepts a sealed Advanced or Industrial Water Mill. It retains that physical mill's components and gearbox settings. The four accepted tiers replenish 8, 16, 24 or 32 drive units per tick, including while the worker travels. The internal engine powers its battery; it does not add capacity to the dock's external Create network. Removing it returns the same mill. Batteries and engines stay locked while the worker is away.

Travel spends two drive units per active tick. Admission reserves `512 + 160 × Manhattan distance` for travel and the return. A low battery waits to charge instead of leaving. Remote gardening actions cost a further 80 units. Docked manufacturing continues to use its original shaft and stress rules.

## Register places with the Omni-Tool

1. Crouch-use the tool in the air until its mode reads **Golem Link**.
2. Use it on a dock or walking golem to select that worker.
3. Use it on a block face to register that location and side. Using the same face again removes it.
4. Use the tool in the air without crouching to inspect the linked worker and its registered locations in chat.

Each worker remembers up to eight ports within 32 blocks, configurable up to 48. Registration records the dimension as well as positions and sides. Unsupported blocks may stay registered; they cause no travel or interaction. Wrench mode retains its normal behavior. **Clear ports** removes all registrations while docked. Moving a dock disables mobility until you confirm its setup. Ports from another dimension must be cleared and registered again.

Claims and build rights are checked when registering, before departure and at arrival. Remote storage uses the GolemReach storage/conveyor tags, and remote fluids use its fluid-source tag. Project Tables have a deliberate storage adapter that preserves protected-stock floors. The protected hub itself does not allow autonomous collection.

## Choose useful work

| Job | Operation |
| --- | --- |
| Fetch | Collect a needed ingredient from a registered inventory and bring it to the shared drawer |
| Deliver | Take up to 16 of a selected item from spendable workshop stock to registered storage |
| Fluid | Bring up to 1,000 mB from a registered fluid source to an Artisan or Process golem's existing basin |
| Garden | A Gardener collects a registered pot's output or harvest, preserving the pot's chosen plant |

**Auto** makes Fetch follow that worker's current missing ingredient request. Set a specific item using the ghost sample, **Use held item**, or JEI drag-and-drop. A ghost sample is a filter and never creates items. Right-click it to clear. Delivery needs an explicit sample, so it cannot drain arbitrary workshop materials. It honors the table's protected inventory. Remote garden harvests use the actual fitted tool and credit successful work once; carrying an already-filled tray grants no extra harvest or tool XP.

Clearing or changing a production order cancels its automatic ingredient request and recalls an outbound automatic fetch. An explicit item sample remains a separate supply order. If the drawer has room for only part of a load, the worker takes that smaller amount; a full drawer causes no departure.

Enable **On / off** after configuring the route. Switching it off while away requests a return. **Recall** also sends the worker home. A full destination returns unaccepted delivery cargo to the shared drawer. If the home drawer fills while a worker is out, the worker waits at the front with its cargo retained. Make room to finish docking.

The power page, Jade and goggles show the mode, spring charge, destination, elapsed trip time and the condition blocking work. Battery and engine cases occupy the existing rear equipment cradle. Walking treads follow distance travelled; the road wheels spin on fixed axles. The vacant frame continues to show its turning shaft and inspection gears.

## Recovery and limits

Nothing forces chunks to stay loaded. A trip waits when its home or route is unloaded and resumes when normal chunk loading permits it. Routes are bounded, and failed paths retry with a delay. A blocked outbound path returns home when possible. A blocked return tells you where to clear the aisle. Ground workers avoid water and lava and rely on native traversability; they cannot fly or swim.

If a worker is disabled, lost or stranded beyond practical recovery, mine and relocate its dock. The dropped worker retains its battery, engine, tools, skills, registered ports and cargo. Relocation revokes the old trip and disables mobility. A stale walking representation then disappears when loaded. There is no automatic duplicate worker or free cargo teleport. Automatic lost-worker detection and a reclaim service remain deferred.

The first Garden adapter handles trays and harvests. Remote sowing, watering and soil replacement remain local gardener work. Hearth engines, thermal-to-drive conversion, internal refinery modules and team charging/control golems are future parts of the [mobile power design](mobile-golem-power.md).

## Runtime contract

`GolemMobility` stores the canonical power, task and cargo state on the dock. `MobileGolem` is a native PathfinderMob holding the home address, worker UUID and a revocable trip UUID. It contains no duplicate inventory and produces no replacement worker item when removed. Home and destination mutations run on the server thread. Arrival rechecks capabilities, sides, permissions, available capacity and protected stock.

The planner considers at most eight registered ports every 40 ticks. Each item-handler scan is capped at 4,096 slots. An active route requests a native path at most every 40 ticks to the standing cell on the registered face. Arrival also checks a clear interaction ray. A valid path is reused between checks. It refuses to plan beyond already-loaded chunks. There are no global world or inventory scans. Logical tasks and cargo survive saves; cached paths are recomputed after loading.

Use the GolemReach tags for compatible storage, conveyors and fluid sources. Add role-specific adapters for machines with input/output/fuel semantics. A capability alone does not authorize a source. For a new adapter, keep payment, cargo ownership, skill credit and arrival validation explicit. The dock's existing workstation activity bus remains the manufacturing interface; mobile cargo stays owned by its saved trip.
