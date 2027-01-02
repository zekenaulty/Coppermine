# Golems on the workshop floor

A golem can now leave its frame, collect supplies or deliver a selected product and return to its own dock. It uses Minecraft's ground navigation and collision. The same worker keeps its name, paint, tools, training and orders.

## Lay out the dock

Put the Project Table or Advanced Refinery **behind** the frame. New placement faces the golem away from a neighboring workstation. The rear service coupling links the workstation and accepts shaft power. Top and bottom retain the dock's vertical through-drive. Removing the worker leaves that drive installed. Keep the block in front clear, with a walkable floor and room around the destination.

Older front-facing workstations still work. When both sides have a workstation, the rear connection takes priority. An unmodified worker stays docked and manufactures as before. A walking worker pauses manufacturing. A paid batch finishes before it can depart, and station dispatch does not assign another job to an away worker.

## Fit power

Open a worker's **Stock → Power and routes** page. A Gardener has a direct **Power / routes** button. You can also look at a golem while holding an Omni-Tool and press **Shift + R** (`Shift + Golem Link`). Install a [Spring Cell](clockwork-equipment.md#wind-the-spring) in Battery. The three sizes hold 24,000, 96,000 and 384,000 drive units by default. A fitted battery adds four SU per RPM to the shaft network. Dock winding needs at least 32 RPM and stops without drive or when overstressed. Its default rate is 0.5 drive units per RPM per tick, capped at 256.

The separate Engine slot accepts a sealed Advanced or Industrial Water Mill. It retains that physical mill's components and gearbox settings. The four accepted tiers replenish 8, 16, 24 or 32 drive units per tick, including while the worker travels. The internal engine powers its battery; it does not add capacity to the dock's external Create network. Removing it returns the same mill. Batteries and engines stay locked while the worker is away.

Travel spends two drive units per active tick. Admission reserves `512 + 160 × Manhattan distance` for travel and the return. A low battery waits to charge instead of leaving. Remote gardening actions cost a further 80 units. Docked manufacturing continues to use its original shaft and stress rules.

For a [mobile Construction Golem](construction-supply.md), open the Artisan’s **Order → Power and routes**, insert the cell and leave ordinary routes off. Use a Companion Rotor on the dock for flight. Assign the anchored blueprint or active workshop upgrade with plain paper.

## Register places with the Omni-Tool

1. Hold your Omni-Tool, look at a golem dock or walking golem, and press **R** (`Golem Link`, configurable under **Coppermine Equipment**).
2. Look at a storage, conveyor, fluid, table or pot block face and press **R** to register that location and side. Pressing **R** on the same face again removes it.
3. Press **R** while looking into the air (or at an ordinary floor/wall) to inspect the linked worker and its registered locations in chat, or press **Shift + R** on the golem to open its **Power and routes** screen.

Each worker remembers up to eight ports within 32 blocks, configurable up to 48. Registration records the dimension as well as positions and sides. Unsupported blocks may stay registered; they cause no travel or interaction. Right-clicking blocks and golems retains normal menus and smart tool behavior. **Clear ports** removes all registrations while docked. Moving a dock disables mobility until you confirm its setup. Ports from another dimension must be cleared and registered again.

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

## Working while away

An assigned Companion can mine, turn a crank, tend a linked pot and deliver after you log out or change dimensions. Powered workers, couriers and assigned Builders can also keep going. They use the same supplies, power, travel, wear and storage. A follow order, personal inventory, aimed action, signing a new job or using a commissioning plan still needs you.

1. Test the job once while present. Check the assigned links, owner, power, tool and output space. For delivery check the actual receiver and leave a clear return path.
2. Open the **FTB Chunks** claims screen. Left-click a square to claim it, then Shift-left-click a claimed square to force-load it. Check the marker and your team's allowance. Cover the worker, power source, inputs, outputs, worksite and entire route, including room for navigation. Shift-right-click removes the load selection. Claiming alone protects land.
3. Check with your server operator that the server keeps ticking when empty and allows offline loading. Fresh Coppermine defaults allow it for your explicit selections. Existing worlds can have different settings. Closing a local world stops the server. Time spent paused produces nothing.
4. If progress stops, compare a fueled furnace in the same chunk before and after leaving. A cold furnace with unchanged fuel and input suggests the area stopped ticking. A working furnace alone cannot prove a walking worker or a distant stop is ticking. Check each end and the path. Walking navigation also needs the surrounding terrain loaded.
5. Read the Companion's links or the dock's status. Restore team and machine interaction rights, clear obstructions, supply charge or empty the destination. A waiting link can resume on its own. Check cargo and actual placed blocks before resupplying. Return to use a personal plan or correct a missing owner record. Only relink a removed site or changed receiver.

**For server operators** — Check `force_loading.force_load_mode` in `config/ftbchunks-world.snbt` and the world's `serverconfig/ftbchunks-world.snbt`. The pack supplies `always` as a default. Existing overrides and limits still apply. `default` uses server permissions for offline loading and `never` disables offline loading. Check the empty-server pause setting too. No golem requests its own tickets.

Trips wait for their home and route to tick. If the next step goes inactive, the worker stops spending travel charge. Restore ticking along the route to resume, or use **Recall** if the way home is available. If a saved port is now outside the configured range, the courier turns back with its load. Once it docks, register a port within range. A worker waiting at its drawer keeps its load without spending more travel charge. Make room for that specific item or restore access to the original station. Routes are bounded, and failed paths retry with a delay. A blocked outbound path returns home when possible. A blocked return tells you where to clear the aisle. Ground workers avoid water and lava and rely on native traversability. They cannot fly or swim.

If a worker is disabled, lost or stranded beyond practical recovery, mine and relocate its dock. The dropped worker retains its battery, engine, tools, skills, registered ports and cargo. Relocation revokes the old trip and disables mobility. A stale walking representation then disappears when loaded. There is no automatic duplicate worker or free cargo teleport. Automatic lost-worker detection and a reclaim service remain deferred.

The first Garden adapter handles trays and harvests. Remote sowing, watering and soil replacement remain local gardener work. Hearth engines, thermal-to-drive conversion, internal refinery modules and team charging/control golems are future parts of the [mobile power design](mobile-golem-power.md).

## Take a companion

Craft a **Companion Golem** and use the item on a floor to deploy it. Use an empty hand to open [companion controls](companion.md) and choose a mode. Crouch-use an empty hand to pack it with its name, paint, mode, radio and pending readings. Dyes and ordinary name tags customize it.

| Mode | What it does while following you |
| --- | --- |
| Follow | Stays with you without collecting marked drops or roaming ahead. A paired radio or workshop still lets it survey nearby sights. |
| Assist | Collects your marked drops. A fitted rack can stow mining drops in cargo. See [where its finds go](companion.md#where-its-finds-go). |
| Defend | Engages nearby hostile mobs targeting you or responding to a recent hit on you. |
| Explore | Scouts walkable ground within ten blocks of you. With a radio installed, it records spaced trail points and checks for key blocks more often. |

The companion uses ground paths and tries to rejoin you on safe footing after falling behind. It can follow you through a dimension change when its current chunk is still ticking and the destination has safe footing. Pack it before a long journey through unloaded terrain if you want to carry it all the way.

Craft a **Companion Rotor** and use it on the companion. The rotor spins up to follow the Clockwork Chopper, Rotor Harness or Elytra and settles back onto safe ground when you land. It keeps a position behind and to the side while airborne. The fitting stays with the companion through packing and redeployment.

### Report back to the workshop

1. Crouch-use a **Workshop Survey Receiver** on a Project Table or Advanced Refinery.
2. Crouch-use a **Golem Radio** on that workshop to pair it, then use the radio on your companion. A crouch-use fits it to an existing docked worker instead. That worker records the ports it actually reaches on its normal routes.
3. Take the companion exploring. It records visible ores, landmarks, Coppermine machines and selected Create logistics blocks. The pack's `coppermine:companion_survey` block tag controls that list. Trail points go into the report in travel order. Use a vanilla compass on the companion to mark a waypoint at your feet. Rename the compass at an anvil if you want a named waypoint.
4. Crouch-use a blank **Book** on the workshop to collect a **Workshop Survey** with coordinates, dimensions and time remaining. The book keeps its snapshot. The workshop keeps recent readings for **three hours of running server time**. Revisiting a place refreshes its reading.

The paired receiver works across dimensions while loaded. When it is unavailable, the golem retains a bounded recent report and retries. Moving to a new workshop address requires pairing again. An in-place refinery upgrade preserves the receiver, readings and radio pairing.

## Runtime contract

`GolemMobility` stores the canonical power, task and cargo state on the dock. `MobileGolem` is a native PathfinderMob holding the home address, worker UUID and a revocable trip UUID. It contains no duplicate inventory and produces no replacement worker item when removed. Home and destination mutations run on the server thread. Arrival rechecks capabilities, sides, permissions, available capacity and protected stock.

The planner considers at most eight registered ports every 40 ticks. Each item-handler scan is capped at 4,096 slots. An active route requests a native path at most every 40 ticks to the standing cell on the registered face. Arrival also checks a clear interaction ray. A valid path is reused between checks. It refuses to plan beyond already-loaded chunks. There are no global world or inventory scans. Logical tasks and cargo survive saves; cached paths are recomputed after loading.

Use the GolemReach tags for compatible storage, conveyors and fluid sources. Add role-specific adapters for machines with input/output/fuel semantics. A capability alone does not authorize a source. For a new adapter, keep payment, cargo ownership, skill credit and arrival validation explicit. The dock's existing workstation activity bus remains the manufacturing interface; mobile cargo stays owned by its saved trip.
