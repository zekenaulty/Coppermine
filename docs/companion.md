# The Companion Golem

Place the packed golem to deploy it. Right-click with an empty hand to choose Assist, Defend or Explore, manage its cargo, and open any installed workshop. Crouch-right-click with an empty hand to pack it, including all contents. A name tag and dye personalize it. Fit a Companion Rotor to bring it along on a Chopper flight.

You can also put your packed companion in the Project Table's **Equipment** view to fit workshop parts. Refinery installation there requires a Toolmaking Module. The result keeps the same companion, cargo, ownership and recovery ticket. Refinery meshes can be fitted by right-clicking the deployed companion as well as through the workshop. See [portable workshop fitting](belt-workshop.md#fit-a-companion).

| Fitting | Use |
| --- | --- |
| Omni-Tool | Fit it in the Tool socket. It adds the tool's damage to successful defenses and takes wear. Use the tool's matching nugget, ingot or storage block on the golem to mend it. The golem uses suitable material from cargo when it has enough wear. |
| Companion Cargo Rack | Use a rack on the golem to add nine travel slots. Two racks bring it from 9 to 27 slots. Assist stows your marked mining drops here when your pockets are full. |
| Project Table | Use a table on the golem. Open Workbench for the usual grid, pin, reserves and counted drawer. Fit Barrel Drawers, Storage Matrices and a Toolmaking Module using the items on the golem. |
| Advanced Refinery | Fit the refinery directly or upgrade an installed Project Table with a refinery whose workbench is empty and unconfigured. The grid, drawer, upgrades and pin carry over. Fit meshes from the refinery menu and use water and lava buckets on the golem to fill its reservoirs. Start and pause production from the companion screen. |
| Spring Cell and drive | A Spring Cell stores drive work. A fitted Advanced or Industrial Water Mill winds it. Crouch-use an eligible mill to fit it into the refinery engine rack instead. Refining speed depends on the installed power and stress load. |
| Solar Thermal Panel | Fit a panel in the Solar socket. It winds the spring in open daylight and contributes heat to a fitted Solar Hearth. Weather and the available sky affect output. |
| Solar Hearth | Use a hearth on the golem to fit it. It works with the onboard refinery. With lava and rotation, the integrated fan can also supply Kindled heat. The Smelt tab accepts individual jobs, including carbon pellets. |

The companion earns its own Salvage, Guarding, Scouting and Toolmaking levels through work. With a Project Table fitted, it records routes, marked waypoints and key block sightings in the onboard survey. Use a compass to mark a waypoint or a book to collect a snapshot. A paired radio can also report to a receiver at home.

The portable workshop follows the companion between worlds. Refining requires the owner in the same world and pauses in the public Exchange. Work under way and paid materials are saved when the golem packs.

## Shorelines and travel

Fit a Companion Rotor before leaving shore. The companion rises above surface water, holds position if you dive under another water block or a roof and crosses the bank before descending onto dry ground. Give it a clear flight path. If there is no safe target it waits. Return to open air and a dry landing or go back and pack it. Without a rotor it waits on shore. Neither version deliberately swims after you. Avoid lava and pack before hazardous crossings.

A deployed companion checks for a safe arrival in its owner's world once per second while its source chunk ticks. It prefers a nearby dry floor and can use clear air with a rotor while you fly. It cannot wake an unloaded source. Return to the departure point to resume following or pack it for the trip. Travel and chunk unload do not entitle you to another companion. Refining pauses while separated or in the Exchange. Dock-based village deliveries stay in their own dimension.

### Automated travel checks

Copperline 0.40.0, Minecraft 1.21.1, NeoForge 21.1.268. [CompanionTravelGameTests](../demo/src/testmod/java/dev/mycraft/copperline/CompanionTravelGameTests.java) drives the rotor across a water fixture beside lava, blocks the air target with water and stone, and returns the owner to a dry bank. The first landing attempt stopped over the last water cell. Maintaining clearance until above the bank fixed it.

The server tests use Overworld → Nether → Overworld twice, first on foot and then with a rotor and an air-only destination. They compare owner, bond, ticket, entity UUID, health, name, paint, radio, pending survey, portable table, drawer and cargo through native entity replacement and NBT reload. An unsafe destination leaves the source intact. The [recovery suite](../demo/src/testmod/java/dev/mycraft/copperline/CompanionGameTests.java) separately checks ownership and invalidation of stale bodies. The standard GameTest world lacks Hub homes. The second level stands in for a home, and a real Exchange gate trip and a stopped source chunk still need hands-on checks on a Hub save. Use the [return visits](handoff/six-day-playtest.md#after-day-six--four-short-return-visits) on a copy.
