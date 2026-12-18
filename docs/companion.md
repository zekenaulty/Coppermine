# The Companion Golem

Place the packed golem to deploy it. Right-click with an empty hand to choose Assist, Defend or Explore, manage its cargo, and open any installed workshop. Crouch-right-click with an empty hand to pack it, including all contents. A name tag and dye personalize it. Fit a Companion Rotor to bring it along on a Chopper flight.

You can also put your packed companion in the Project Table's **Equipment** view to fit workshop parts. Refinery installation there requires a Toolmaking Module. The result keeps the same companion, cargo, ownership and recovery ticket. Refinery meshes can be fitted by right-clicking the deployed companion as well as through the workshop. See [portable workshop fitting](belt-workshop.md#fit-a-companion).

| Fitting | Use |
| --- | --- |
| Omni-Tool | Fit it in the Tool socket. It adds the tool's damage to successful defenses, lets the golem [mine a Cobbleforge](#work-assignments) and takes wear. Use the tool's matching nugget, ingot or storage block on the golem to mend it. The golem uses suitable material from its cargo or [workshop supplies](#where-its-finds-go) when it has enough wear. Cargo wins a tie, and protected reserves are never spent. |
| Companion Cargo Rack | Use a rack on the golem to add nine travel slots. Two racks bring it from 9 to 27 slots. Assist stows your marked mining drops when your pockets are full. An installed workshop's supplies take them first; see [where its finds go](#where-its-finds-go). |
| Project Table | Use a table on the golem. Open Workbench for the usual grid, pin, reserves and counted drawer. Fit Barrel Drawers, Storage Matrices and a Toolmaking Module using the items on the golem. |
| Advanced Refinery | Fit the refinery directly or upgrade an installed Project Table with a refinery whose workbench is empty and unconfigured. The grid, drawer, upgrades and pin carry over. Fit meshes from the refinery menu and use water and lava buckets on the golem to fill its reservoirs. Start and pause production from the companion screen. |
| Spring Cell and drive | A Spring Cell stores drive work. A fitted Advanced or Industrial Water Mill winds it. Crouch-use an eligible mill to fit it into the refinery engine rack instead. Refining speed depends on the installed power and stress load. |
| Solar Thermal Panel | Fit a panel in the Solar socket. It winds the spring in open daylight and contributes heat to a fitted Solar Hearth. Weather and the available sky affect output. |
| Solar Hearth | Use a hearth on the golem to fit it. It works with the onboard refinery. With lava and rotation, the integrated fan can also supply Kindled heat. The Smelt tab accepts individual jobs, including carbon pellets. |

The companion earns its own Salvage, Guarding, Scouting, Toolmaking and Mining levels through work. That practice also buys its own [skill-tree nodes](skill-trees.md#golems-and-the-skill-trees): Quarry Rhythm speeds up its mining, the Combat nodes strengthen its defense and Trail Stride speeds up its movement. Hover over the skills line in its controls to see them. With a Project Table fitted, it records routes, marked waypoints and key block sightings in the onboard survey. Use a compass to mark a waypoint or a book to collect a snapshot. A paired radio can also report to a receiver at home.

The portable workshop follows the companion between worlds. Refining requires the owner in the same world and pauses in the public Exchange. Work under way and paid materials are saved when the golem packs.

## Work assignments

A companion with an Omni-Tool in its Tool socket can mine a Cobbleforge for you.

1. Crouch-use your own Omni-Tool on the companion. It glows for 30 seconds while selected. Crouch-use it again to cancel.
2. Crouch-use the Cobbleforge within 24 blocks of the companion. While a companion is selected, this assigns the forge instead of picking it up. Other blocks are refused and the selection stays.

The companion walks to a free spot beside or on top of the forge and mines it at half a player's pace with its fitted tool. The tool's Mining level and the companion's own Mining level speed it up. Every cut is stored whole: the cobblestone plus the forge's gravel and sand bonuses. See [where its finds go](#where-its-finds-go). You and other companions can mine the same forge at the same time.

Its cuts train the forge's Forging and Honing tracks, the fitted tool's Mining (one point per cut, plus the Honing payout) and the companion's Mining level. The tool wears as it would in your hand. Companion cuts never pay the forge's spendable XP or your Mining marks.

It keeps working while you're online and its area is loaded, wherever you go. It doesn't follow you, fly after you or change worlds while it has a job. It pauses while you're offline or have its menu open. It waits, and tells you once, when its storage is full, its tool is worn out or missing, or the forge's area isn't loaded. It never loads chunks. Leave the tool's core material in its cargo or workshop supplies and it mends the tool itself. It gives up and returns to you if the forge is removed, it can't get within reach for 15 seconds, or you no longer have permission to work there.

### Where its finds go

A companion with an installed Project Table, or an installed Refinery with its built-in table, stores what it mines and picks up in that table's supplies drawer first. Each item joins its existing group or takes a free group, within the drawer's normal capacity. Anything the drawer can't hold goes to the cargo slots. Without an installed workshop, everything goes to cargo as before. Nothing already in cargo is moved, and you can still take it out from the companion's menu.

A forge cut lands as a whole or not at all. If the cobblestone fits the drawer but the bonus gravel fits nowhere, nothing is stored and nothing is paid. The companion holds that finished stroke and reports full storage. Once there's room it stores the whole cut, splitting it between the drawer and the cargo if it must. Storage transfers treat a companion the same way: the table's supplies first, then cargo.

### Mineral pockets

Each forge stroke rolls the mineral pocket that the same stroke would give you (#259):

- **The same odds.** The base chance comes from the companion's own Mining practice, at the rank your marks would give: 1 in 16 at first, 1 in 5 at the top.
- **The same guarantee.** Its first pocket turns up within 12 strokes. Later ones come within 21, falling to 12 as its rank rises, and sooner with a seasoned Omni-Tool.
- **The same table.** A pocket holds the supplies yours would: coal, andesite, flint, nuggets and, at higher ranks, raw ores, redstone, lapis, quartz, gold nuggets or a diamond.
- **Its own talents.** Prospector and Prospecting Mastery add to the chance, and Rich Seams adds to the pocket's size. The companion buys them itself with its Mining practice.

A pocket is stored with its stroke, in the same transaction, so both land or neither does. A stroke held for room keeps the pocket it rolled. It doesn't roll again. The forge rings when a pocket is stored.

The companion keeps its own pocket ledger, separate from yours, so mining beside it doesn't change your odds or guarantee. It earns no Minecraft XP from pockets, and you earn none from its work.

Two player rewards don't carry over. Mineral Discoveries specimens need Deep Work, which golems never buy, and a pocket's Minecraft XP has no golem equivalent. These deviations are open for review on #259.

To call it back, crouch-use it with your Omni-Tool. It stays selected, so you can assign another forge straight away. Picking a mode in its controls also calls it back. The controls title shows what it's doing. Packing the companion ends the job; reloading the world keeps it.

[CompanionWorkGameTests](../demo/src/testmod/java/dev/mycraft/copperline/CompanionWorkGameTests.java) covers selection, refusal, assignment, release and the pickup gesture; a companion walking to its forge; cuts beside a player with exact cargo, wear and XP; full cargo and worn or missing tools; reload, forge removal and an unreachable forge; cuts landing in an installed table and then a Refinery past a full old cargo, through a reload; a bonus cut that fits nowhere being refused whole and later split between supplies and cargo; pickups and tool repairs using the supplies; the first pocket within twelve cuts, from the rank-one table, into storage and through a reload, with no player XP; and a held stroke keeping its pocket, refusing to split it from the cut, and storing both exactly once.

## Shorelines and travel

Fit a Companion Rotor before leaving shore. Its blades turn on a jointed mast a full block above the companion's head, clear of its arms and fittings. The mast is decoration only: the companion keeps its own small collision box, so in a tunnel lower than two blocks the blades show through the roof. The companion rises above surface water, holds position if you dive under another water block or a roof and crosses the bank before descending onto dry ground. Give it a clear flight path. If there is no safe target it waits. Return to open air and a dry landing or go back and pack it. Without a rotor it waits on shore. Neither version deliberately swims after you. Avoid lava and pack before hazardous crossings.

A deployed companion checks for a safe arrival in its owner's world once per second while its source chunk ticks. It prefers a nearby dry floor and can use clear air with a rotor while you fly. It cannot wake an unloaded source. Return to the departure point to resume following or pack it for the trip. Travel and chunk unload do not entitle you to another companion. Refining pauses while separated or in the Exchange. Dock-based village deliveries stay in their own dimension.

### Automated travel checks

Copperline 0.40.0, Minecraft 1.21.1, NeoForge 21.1.268. [CompanionTravelGameTests](../demo/src/testmod/java/dev/mycraft/copperline/CompanionTravelGameTests.java) drives the rotor across a water fixture beside lava, blocks the air target with water and stone, and returns the owner to a dry bank. The first landing attempt stopped over the last water cell. Maintaining clearance until above the bank fixed it.

The server tests use Overworld → Nether → Overworld twice, first on foot and then with a rotor and an air-only destination. They compare owner, bond, ticket, entity UUID, health, name, paint, radio, pending survey, portable table, drawer and cargo through native entity replacement and NBT reload. An unsafe destination leaves the source intact. The [recovery suite](../demo/src/testmod/java/dev/mycraft/copperline/CompanionGameTests.java) separately checks ownership and invalidation of stale bodies. The standard GameTest world lacks Hub homes. The second level stands in for a home, and a real Exchange gate trip and a stopped source chunk still need hands-on checks on a Hub save. Use the [return visits](handoff/six-day-playtest.md#after-day-six--four-short-return-visits) on a copy.
