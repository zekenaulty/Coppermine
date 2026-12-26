# The Companion Golem

Place the packed golem to deploy it. Right-click with an empty hand to choose Assist, Defend, Explore or Follow, manage its cargo, and open any installed workshop. Crouch-right-click with an empty hand to pack it, including all contents. A name tag and dye personalize it. Fit a Companion Rotor to bring it along on a Chopper flight.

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

The companion earns its own Salvage, Guarding, Scouting, Toolmaking and Mining levels through work. That practice also buys its own [skill-tree nodes](skill-trees.md#golems-and-the-skill-trees). Quarry Rhythm speeds up its mining, the Combat nodes strengthen its defense and Trail Stride speeds up its movement. Hover over **Pockets** above your inventory to see the work levels and purchased talents. With a Project Table fitted, it records routes, marked waypoints and key block sightings in the onboard survey. Use a compass to mark a waypoint or a book to collect a snapshot. A paired radio can also report to a receiver at home.

The portable workshop follows the companion between worlds. Refining requires the owner in the same world and pauses in the public Exchange. Work under way and paid materials are saved when the golem packs.

## Work assignments

[See Controls and Links in Minecraft](evidence/companion-rounds/README.md)

Give one companion a work round. For a small farm, set a Crop Pot, a Cobbleforge and a Project Table a few blocks apart with a clear walking path. Fit an Omni-Tool on the companion and put a Gardener Golem in the last profession socket.

1. Crouch-use your own Omni-Tool on the companion or press **Link site** in its controls. It glows for 30 seconds while selected. Crouch-use it again to cancel.
2. Crouch-use the tool on a site. Repeat those two steps for each additional site. Each successful link clears the selection. Repeating a site leaves its place in the queue unchanged.
3. Open **Links** to see the active site and each set of coordinates. Remove one site with **×**. Choose **Unlink all** or confirm a follow mode to call the companion back.
4. Click **Start packing** if you want it to combine spare materials automatically. This is off for new and existing companions. See [compressed resources](resource-compression.md) for reversible recipes.

One companion remembers up to 16 sites. Keep them within 24 blocks of the companion and one another. Placed Crop Pots and Tree Pots need a Gardener fitting. A linked pot works even with nearby gardening stopped. Watering uses spare refinery water above 1,000 mB, then basin water or a full bucket if it fits. The Cobbleforge needs a usable fitted Omni-Tool. To link a Create Hand Crank, fit one Omni-Tool on the companion and crouch-use a second one to select it and link the crank. Turning the crank needs no profession fitting and adds no tool wear. A placed Project Table or Advanced Refinery receives supplies. The golem walks up to each site and checks access before it works.

**How the round runs**

- A ready pot comes first. The companion collects, harvests or tends it for up to four actions, then checks the next site. With no ready pots it works a Cobbleforge for up to four cuts, or turns a Hand Crank for four seconds, before checking again. Forges and cranks take turns.
- When cargo and installed supplies are short of space, or a batch is blocked, the companion walks to a linked table. It transfers up to four stacks at a time into the supplies drawer. It leaves upgrades, protected reserves, repair supplies, working ingredients and maintained stock on board. A locked table cannot accept deliveries. A full one gets a retry later. No linked storage is required for mining.
- Compression pays nine matching plain items for each block and can continue up the tiers. It leaves named stacks, protected reserves and the active recipe alone. You can unpack a block one tier at a time in your own crafting grid.
- Jobs survive a save and reload. Old single-forge assignments become one-stop rounds. Packing or recovering the companion ends the round, keeping its inventory, fittings, production and compression setting.

### Cobbleforge work

The companion walks to a free spot beside or on top of the forge and mines it at half a player's pace with its fitted tool. The tool's Mining level and the companion's own Mining level speed it up. Every cut is stored whole: the cobblestone plus the forge's gravel and sand bonuses. See [where its finds go](#where-its-finds-go). You and other companions can mine the same forge at the same time.

Its cuts train the forge's Forging and Honing tracks, the fitted tool's Mining (one point per cut, plus the Honing payout) and the companion's Mining level. The tool wears as it would in your hand. Companion cuts never pay the forge's spendable XP or your Mining marks.

Linked companions stay at work while you are online and the area is loaded. Mining can continue if you change dimensions. The companion checks your access at the forge before every cut. If you lose access, that link drops out of the round. Once you have permission again, return and link the forge again. A mineral find waiting for room stays with the companion.

Pot care, crank turning and table deliveries wait for your return to the same dimension. Closing the controls resumes the round. An unloaded site waits without loading chunks. A removed, inaccessible or unreachable site drops out of the round without taking the remaining links with it.

### Hand Crank work

Link a Create Hand Crank to keep a small machine line running. From within reach, the companion turns it just as you would: 32 RPM, the crank's own stress capacity, and the direction it was last turned. To reverse it, crouch-turn it once yourself with an empty hand. Two companions on one crank don't make it faster or stronger. Valve handles are not crank work.

A crank linked on its own keeps turning without pauses. In a round with forges or other cranks, each one gets four seconds and then waits its turn, so a machine on that crank runs in bursts. Create stops a crank half a second after its last turn. So it stops when the companion walks away, is recalled or packed, loses access, or the link is removed. Nothing keeps running unattended.

The companion's cranking costs no hunger and earns you no Builder practice, which comes only from turning a crank yourself. It does no other work while it cranks.

### Where its finds go

A companion with an installed Project Table, or an installed Refinery with its built-in table, stores what it mines and picks up in that table's supplies drawer first. Each item joins its existing group or takes a free group, within the drawer's normal capacity. Anything the drawer can't hold goes to the cargo slots. Without an installed workshop, everything goes to cargo as before. Ordinary pickups leave existing cargo alone. You can still take items out through the companion’s menu.

A forge cut lands as a whole or not at all. If the cobblestone fits the drawer but the bonus gravel fits nowhere, nothing is stored and nothing is paid. The companion holds that finished stroke and reports full storage. Once there's room it stores the whole cut, splitting it between the drawer and the cargo if it must. Storage transfers treat a companion the same way: the table's supplies first, then cargo.

### Mineral pockets

Open your companion's controls and check **Pockets · Golem · You**. The last two numbers are the worker's Mining rank and yours, each out of 40. **Pockets** shows the rank used for the next Cobbleforge find. Hover over the row or a linked Cobbleforge for the current mode and next milestone. The separate Mining speed level runs to 20 and can keep growing while the reward rank stays put.

Under the default [industrial settings](industrial-difficulty.md), Easy uses the worker's rank. The other three modes use **the lower rank**. For example, a rank 9 golem with a rank 2 operator on Normal can find coal, andesite, flint and base metal nuggets. Work with a pickaxe or hand-sift at a stream to raise your own Mining rank. The worker keeps all its earned practice.

| Mode | Raw iron, copper and zinc | Redstone, lapis and quartz | Gold | Carbon and diamonds |
|---|---:|---:|---|---|
| Easy | 3 | 6 | Gold nuggets at 6 | Diamonds at 9 |
| Normal | 4 | 6 | Gold fines at 7 after gold recovery | Coal dust at 11 after firing a carbon pellet |
| Expert | 5 | 7 | Gold fines at 9 after gold recovery | Coal dust at 15 after firing a carbon pellet |
| Extreme | Process stone | Process stone | Process stone | Use the heated press |

For gold credit, recover natural gold ore or hand-sift gold fines with a Copper Mesh or better. For carbon credit, crouch-use paper on a permitted furnace before a carbon pellet finishes firing. Stay within eight blocks and watch it finish within two minutes. These demonstrations belong to the operator in that mode. Picking up someone else's output grants no credit. See the [mesh and carbon guide](refinery-meshes.md) for the production routes.

The base chance rises from 1 in 16 to 1 in 5. The first pocket arrives within 12 stored cuts. Later guarantees shorten from 21 cuts to 12, or sooner with a seasoned Omni-Tool. Prospector and Prospecting Mastery improve the chance. Rich Seams improves ordinary yields. The worker keeps its own streak and spends its own practice. Its pockets grant no player XP, Mining practice or Mineral Discoveries specimens.

The forge rings when the cut and its pocket both fit in storage. A full drawer or pack holds the roll. Unlinking, packing and reloading preserve it, including a miss. Before delivery, the server checks the current operator and mode again. If a pending find is no longer eligible, it becomes three coal. Items already stored stay yours.

## Production on the move

Open **Production**, then drag a JEI sample onto the target or click with a hotbar sample. Right-click clears it. Use the recipe arrows to choose an alternative. Materials come from travel cargo and the fitted workshop. A linked table is a delivery point, so put ingredients on the companion itself. Give it a charged Spring Cell or drive. Manufacturing continues while the companion travels or works its round.

| Order | What happens |
| --- | --- |
| Continuous | Keep the recipe and resume when supplies arrive. This is the companion and Gardener default. |
| Craft | Make the requested number of new items in complete batches. Craft 7 planks uses two logs and returns eight planks. Other newly fitted manufacturing workers default to Craft 1. |
| Maintain stock | Count the chosen item in storage and replace withdrawals up to the requested amount, rounding to a complete recipe. |
| Until depleted & clear | Work until usable materials run out and clear the target. |

A paid batch stays with the companion if you change recipes, fill its storage or pack it. The old products finish without satisfying the new count. The onboard basin holds 4,000 mB. Water and lava left over from buckets stay available for later recipes.

The five sockets keep the packed golems you put in them. Artisan adds processing, cutting, stripping, smelting and fabrication. Assembly runs sequenced assemblies. Mixer adds mixing and fabrication. Press adds pressing and compacting. Gardener tends pots and fields. The corresponding tools, materials, heat, learned plans and mechanical crafting grid still matter.

## Nearby tasks and defense

**Start garden** lets a fitted Gardener work nearby pots and mature field crops while following you. It reserves a seed for replanting, waters pots, supplies soil and composts excess plants with gravel. Leave it stopped to restrict pot work to your round.

**Start mining** follows your aim within eight blocks. Each successful break costs 100 heat and wears a suitable fitted Omni-Tool. It skips block entities and unbreakable blocks and respects protected areas. Click **Stop mining** when you finish. These buttons name what a click does, and light up while the job is on.

In each follow mode the companion defends you with its fitted Omni-Tool. Against visible skeletons and creepers the shoulder laser uses 200 heat per shot. The heat bank holds 20,000 heat. The companion can use a thermal panel, a refinery hearth or plain coal, charcoal or coal blocks in cargo as needed.

## Shorelines and travel

Fit a Companion Rotor before leaving shore. Its blades turn on a jointed mast a full block above the companion's head, clear of its arms and fittings. The mast is decoration only: the companion keeps its own small collision box, so in a tunnel lower than two blocks the blades show through the roof. The companion rises above surface water, holds position if you dive under another water block or a roof and crosses the bank before descending onto dry ground. Give it a clear flight path. If there is no safe target it waits. Return to open air and a dry landing or go back and pack it. Without a rotor it waits on shore. Neither version deliberately swims after you. Avoid lava and pack before hazardous crossings.

A deployed companion checks for a safe arrival in its owner's world once per second while its source chunk ticks. It prefers a nearby dry floor and can use clear air with a rotor while you fly. It cannot wake an unloaded source. Return to the departure point to resume following or pack it for the trip. Travel and chunk unload do not entitle you to another companion. Refining pauses while separated or in the Exchange. Dock-based village deliveries stay in their own dimension.

### Automated travel checks

Copperline 0.40.0, Minecraft 1.21.1, NeoForge 21.1.268. [CompanionTravelGameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/CompanionTravelGameTests.java) drives the rotor across a water fixture beside lava, blocks the air target with water and stone, and returns the owner to a dry bank. The first landing attempt stopped over the last water cell. Maintaining clearance until above the bank fixed it.

The server tests use Overworld → Nether → Overworld twice, first on foot and then with a rotor and an air-only destination. They compare owner, bond, ticket, entity UUID, health, name, paint, radio, pending survey, portable table, drawer and cargo through native entity replacement and NBT reload. An unsafe destination leaves the source intact. The [recovery suite](../coppermine/src/testmod/java/dev/zythis/coppermine/CompanionGameTests.java) separately checks ownership and invalidation of stale bodies. The standard GameTest world lacks Hub homes. The second level stands in for a home, and a real Exchange gate trip and a stopped source chunk still need hands-on checks on a Hub save. Use the [return visits](handoff/six-day-playtest.md#after-day-six--four-short-return-visits) on a copy.
