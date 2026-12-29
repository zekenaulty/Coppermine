# Choosing a start

When you create a world, click **World Type** to choose a start. **Default** is the ordinary world with all of its usual setup options. The three Coppermine types share the same useful first stations, in three different landscapes:

| World type | What surrounds the start |
| --- | --- |
| **Sky Island** | Scattered islands, villages and old installations across open sky. **Windward Terrace** spreads across connected grassy lobes and broad western stone workyards, above layered, tapering rock keels. |
| **Stone Block** | Tunnel through tuff, stone, andesite, granite and diorite to find inhabited caverns and connected galleries. Deepslate lies below y 0. Start at y 64 in **Emberspring Hollow**, a compact lantern-lit cave with a stone work alcove, a spring, a small field and a taller oak grove. |
| **Ocean World** | Sail through Minecraft’s Deep Ocean to harbors, empty islands and old installations. Beneath the waves, kelp forests and seagrass grow on rolling beds of sand, gravel and stone. **Tidebreak Cove** has a supported sandy shore, a sheltered western landing, a northwest power yard and a southern works terrace. |

In Ocean World and the Hub’s ocean home, open water is 35–53 blocks deep. The top water block stays at Y 63. In an existing Coppermine world, sail beyond previously generated chunks to find the new seabed. Keep older Mycraft saves in their [original installation](coppermine-migration.md).

New villages in Sky, Ocean, Stone, the Wilds and the ordinary Overworld aim for **40 chunks (640 blocks) between their edges**. The [village spacing setting](exploration-sites.md#village-spacing) controls the gap. Your starting village can still be close to home.

In every type, the Nether and the End generate normally. For bearings, example villages and a repeatable expedition route, see [Survey sites and new terrain](exploration-sites.md).

For a server, or a single-player world you may open to friends later, choose **Coppermine Hub (multiplayer)** instead. See [The hub](#the-hub).

## The hub

**The Millwright's Exchange** is a protected clockwork campus in the void. A copper gear crown rises above the open shaft tower, with planted courtyards, four workshop galleries and broad copper paths. The home gates sit flush in the larger deck: **Sky Island** north, **Stone Block** west and **Ocean World** east. Hover a gate for its destination and controls; JEI supplies its crafting recipe and travel explanation. The amethyst gate beside the entrance leads to [The Underworks](dungeon-world.md).

Each FTB team can found **one base in each of four home worlds**. A solo player's FTB personal team works the same way. Use a destination gate with an empty hand to found or revisit that team's home in that world. The moss-edged gate beside the oak founds a Wilds homestead in a dry clearing. A pair of lanterns marks the spruce door south of the arrival path. Inside the stone fort you’ll find the workshop, starter barrel and a red bed for the first night. The Cobbleforge, open wheat field, cane and Hub Gate are just outside. Hostile mobs spawn according to the world's difficulty. Teams receive widely separated plots and each world keeps its own address.

### Sharing the first workshop

On **Normal, Expert and Extreme**, your team's first Hub homestead supplies **one packed Companion Golem and one Omni-Tool**. Take them along when you move between home worlds. Later homes have the same food, hand tools, farms, water and workstations. On **Easy**, each newly founded home includes its own pair. Check [industrial difficulty](industrial-difficulty.md) before using the first gate. The active mode at founding determines the kit.

The game records the founding members when it supplies the pair, including on Easy. Regrouping the same players cannot earn another pair on the harder settings. A new team qualifies if at least one founder has yet to receive a kit. A team with an existing home has already had its first start. A direct Sky, Stone or Ocean start supplies the pair at spawn and counts as the first start for gates in that save. Revisiting a home or changing modes leaves every existing barrel alone. Server owners can adjust `oneStarterPair` for each mode.

In the Wilds, close the door and use the bed to set your respawn point. With the daylight cycle enabled, meeting the sleep threshold in either the Wilds or the Overworld brings morning to both. Sleepers in both worlds wake together. Existing homes keep their buildings and fields.

Craft Sky, Stone, Ocean and Wilds Homestead Gates to connect your bases directly. The gates work in ordinary single-world saves too, when those home dimensions are available. A Hub Gate returns to the protected plaza in a Hub save, or to the Overworld arrival in a single-world save.

Outside the protected hub, **crouch-use any Coppermine portal block with an Omni-Tool to pick it up**. This works in every tool mode and respects claims and building permission. A moved Wild Gate detaches its previous partner before being packed; its next trip makes a new pair. The abandoned partner cannot recreate a gate at the old site.

Chat travel visits homes you have already founded:

- `/coppermine home sky`
- `/coppermine home stone`
- `/coppermine home ocean`
- `/coppermine home wilds`
- `/coppermine home set` moves your current team's arrival within a home world it already owns. Stand on safe ground with two blocks of clear headroom.

Travel refuses an obstructed arrival without carving away the player's build. Beds remain useful; visiting a home updates the player's fallback respawn there. A Wild Gate remembers its linked home dimension; an unlinked Wild Gate in the Wilds returns to the traveler's last visited home.

### Learn at the exchange

Read **The Millwright's Field Manual** at the entrance or any gallery lectern. A first hub visit supplies a personal copy; craft a replacement from a book and copper, or use `/coppermine guide`. Its pages connect the early quest actions to JEI, explain speeds and stress, and cover portals, conduit extraction and refinery heat.

The north-west gallery has four water-driven Create wheels and five real doubling stages, from 8 to 256 RPM. Crouch-inspect a wheel hub and its high-end gauge with copper or an Omni-Tool for a reading. The viewing stair reaches the gauge. The north-east gallery processes a real cobble sample with a compact water mill, gearbox and millstone. The south-west gallery illustrates the enclosed cobble house, hand assay, composting and furnace-to-chest arrangement. The south-east gallery shows a nine-panel solar heat circuit, thermal store, receiver and basin. Its output follows the sun; there is no hidden creative motor or FE generator.

The galleries are demonstrations. Nothing in the Hub grants quests, lessons, mastery, skills or shop credit, whether you inspect it or just walk past. Readings still work, and the lessons count when you inspect your own wheels, gauges, millstones and solar builds outside the Hub.

The entrance court goes around a single broad oak, with clear paths between its canopy and the tower. The copper stair ends at a protected viewing deck within reach of the fast gauge.

Follow the south-west production line from the Cobble Crucible through the two-pass Milling Column and down into genuine Create Crushing Wheels. Hoppers and chutes transfer each pass. A belt and brass funnel deliver fines into a Project Table with 243 supply slots. Right-click the table as a visitor to see delivered assay stock. The nearby fan kiln runs a second Cobble Crucible's output through a lava-charged Thermal Exchanger using rotation alone. Barley marks the irrigated wheat plot, composter and crafting bench for the Homestead lessons.

Players cannot take exhibits or change the hub. Lecterns open a read-only copy, copper inspections give readings, players take no damage, and falls return them to the arrival. Operators in creative can build. New Hub saves generate the exchange automatically. To replace the public plaza in an **existing Hub save**, an operator can run `/coppermine hub rebuild` in the Overworld. This replaces the public design envelope around spawn, including operator alterations inside it; it does not rebuild team homes. Existing hubs are not silently overwritten during an upgrade.

## The homestead

* **North: the Cobbleforge.** Look for the copper rivet and blue and orange seams between the two lanterns. Hold mine with a pick or Omni-Tool for cobblestone, or a Stone Hammer for gravel. The block stays solid between strikes, so you can keep aiming at the same face. Crouch-use an Omni-Tool to pick it up, unless you have [selected a companion](companion.md#work-assignments) to work it.
* **East: the wheat field.** An open field of wheat at mixed ages around a water source, with a **Spring** at its corner.
* **West: the cane farm.** Sugar cane on sand along a water channel, with a second Spring at its end.
* **South: the workshop.** A Project Table, a furnace and the starter barrel, sheltered by an open masonry canopy on the islands, a rock-cut alcove in Stone Block or a small fort in the Wilds. See [Sharing the first workshop](#sharing-the-first-workshop) for the companion and Omni-Tool.
* **Around it all:** paths, lanterns, flowers and an oak tree.

The barrel holds a stone pickaxe, axe, shovel, hoe and **Stone Hammer**, oak, birch and spruce saplings, bread, wheat seeds, sugar cane, kelp, bamboo, cactus, sweet berries, melon and pumpkin seeds, torches, a bucket, eight dirt, four sand, Expedition Seeds and a spare Spring. Every start has **eight bone meal, no loose logs and no pots**. Take the axe, fell the living oak, and replant. The masonry shelter supplies no log posts to dismantle. The **Homestead** chapter of the quest book walks through what to do next.

New starts and newly founded homes get the Cobbleforge. Existing builds keep their generators. To craft one, line up a water bucket, hopper or Create chute, and lava bucket. Center a barrel directly underneath. Both buckets come back empty. Adding a Mechanical Drill above the middle ingredient makes the separate powered Cobble Crucible.

For automation, aim a stationary Mechanical Drill into the Cobbleforge and put a hopper below the face. A full hopper stops output until there is space. A bare drill can leave a stack on top. Moving drills treat the block as an obstacle. A companion golem with a fitted Omni-Tool can [mine it into its cargo](companion.md#work-assignments) while you work beside it.

### Leveling a Cobbleforge

Use the block with an empty hand to see all four tracks. Each has the Omni-Tool’s 20-level curve. The first three levels need 30, 90 and 220 successful cuts. The block keeps its progress when packed, and a freshly crafted one starts at zero.

| Track | Earn one point by | What improves |
| --- | --- | --- |
| Forging | Mining with a pick, Omni-Tool or Stone Hammer | At level 1, an extra gravel every 16 cuts. At level 2, an extra sand every 24. At level 3, one spendable XP every 32. By level 20 those intervals fall to 6, 8 and 12 cuts. |
| Screening | Mining with the Stone Hammer | The usual gravel plus extra sand every 12 hammer cuts at level 1, every 4 at level 20. |
| Honing | Mining with the Omni-Tool | One extra unit of Mining practice for the tool every 16 cuts at level 1, every 5 at level 20. The usual tool XP rate, skill and material bonuses apply. |
| Flywheel | Delivering a stationary drill cut | Two cobblestone instead of one every 16 cuts at level 1, every 5 at level 20. A blocked output earns nothing. |

A pick or Omni-Tool earns the usual Mining marks and pocket rolls once per cut. The bonus items travel through the same tool treatments and belt collection as the main drop. A drill trains only the Flywheel and grants no player XP. A companion's cut trains Forging, Honing, its fitted tool and its own Mining level, without the spendable XP or anyone's Mining marks. The mining face always stays cobblestone.

### Windward Terrace and Tidebreak Cove: room to build

Both islands spread out from the familiar first stations. Windward Terrace puts its two stone workyards on the western lobes, with a garden and tree ground to the east. Tidebreak Cove puts power on its northwest headland, production on the southern terrace, and its small utility court beside the western landing. Sandstone, a curving beach and a way to climb out of the water give the cove its own character. The sky island has deeper stone keels, short cliff shelves and scattered rock outcrops.

The extra room is useful ground. Decorations stay out of these areas:

| Space on each island | Clear size | Suggested early use |
| --- | --- | --- |
| Power yard | **16 × 12**, open overhead | Native water wheels, water channels, the full stepped gear train and a stressometer; later compact mills |
| Production yard | **12 × 10**, open overhead | Millstone, press and depot, basin/mixer, collection and storage |
| Utility court | **6 × 5** in Sky; **5 × 5** in Ocean | Project Table, chest/hopper/furnace stack, home barrel/rod and storage |
| Unplanted garden | **9 × 9** | Expand food or other crops by placing water and tilling the ground yourself |
| Second tree pocket | **7 × 7** | Plant another oak from the starter saplings, away from machines |

The workyards have at least six solid layers beneath them for trenches, bottom drives and hoppers, with a two-block ground apron. Their capacity follows the actual early hydraulics rig: four large wheels and six doubling stages need more room than a small decorative mill corner. The areas are empty when you arrive; build and power the machines yourself.

The original oak remains southeast of spawn. Keep its canopy open when building beside it. Space for a second tree is farther east; taller or wider trees still need their own room. The larger islands keep most of their depth in stone or sandstone, rather than giving away deep piles of soil.

These layouts apply to **new Sky/Ocean worlds and newly founded corresponding Hub homes**. Existing homes and player builds are not rebuilt.

### Emberspring Hollow: the Stone Block start

The hollow follows the same station bearings, with an irregular outline and connected alcoves instead of a square hall. Lower roofs shelter the workbench and spring; the ceiling rises over the central court and the oak. Tuff and andesite bands cross the rock, with a pale calcite seam and a short cascade beside the water. The floor is mostly stone. Fertile ground is concentrated in the wheat patch and the grove, leaving the surrounding rock for you to excavate and build into.

Take the **stone axe** from the barrel and fell the living oak to begin gathering wood. Replant at its original stump in the lit grove. Six spare oak saplings and a little bone meal provide a reliable restart; the grove's lamps stay in place when the tree is harvested. The pocket accommodates ordinary oaks. Dig more room before planting taller trees or a larger plantation. The workbench shelter is stone, so its supports do not provide a second pile of free timber.

The timber quest is available immediately, alongside the first wheat harvest. Manual harvesting advances the player's **Harvest** skill, and using the starter **Omni-Tool** also trains its separate **Woodcutting** skill. Farm by hand, turn stone into gravel and sand with the Stone Hammer, compost spare greens, and make more dirt as you expand. There is stone in every wall, so you can begin quarrying directly as well as use the Cobbleforge.

The starter camp supplies no pots or automated workstations. Pots remain a later clay-and-terracotta craft. The spring and crop lamps make the first manual loops sustainable without supplying an automated garden.

This layout is generated for **new Stone Block starts and newly founded Stone homes reached from the hub**. Existing homes are not rebuilt or overwritten.

## Dirt on demand

1. **Hammer stone into gravel, then sand.** The Stone Hammer (five cobblestone and two sticks) breaks stone and cobblestone into gravel, and gravel into sand. Mine the Cobbleforge with it.
2. **Compost for bone meal.** Feed spare seeds, wheat, saplings or kelp to a composter.
3. **Craft loam.** Two gravel, two sand and one bone meal make **four dirt**.

Later, a Create Mixer turns sand, gravel and a clay ball into two dirt, and a Gardener Golem composts spare greens with gravel into dirt by itself.

## Wood, wheat and the first pots

The start has no pots. Plant the barrel's saplings on the grass and fell them with the Omni-Tool or the axe, and farm the sown wheat field by hand. Pots are fired clay. A Create Millstone turns each dirt into two Clay Dust, and four dust make a clay ball; later, Crushing Wheels turn sand straight into clay balls. Fire clay blocks into terracotta, then craft a Crop Pot from three terracotta, a flower pot and a dirt, or a Tree Pot from six terracotta and two dirt. See [Pots and the Gardener Golem](garden.md).

## Springs

A **Spring** is endless water. Buckets and bottles fill from it, and Create pipes can draw from any side without it ever running dry. Craft one from four stone bricks, four cobblestone and a water bucket; you get the bucket back.

## A peaceful Overworld

In every world type, including Default, monsters never spawn in the Overworld (or a hub world's home worlds) on their own. That covers natural spawns, spawners, phantoms and raids. Spawn eggs and commands still work, and animals spawn as usual. A blocked monster leaves nothing behind: no chicken jockeys turn up later when you come home, and any that older versions saved with a home chicken are gone the next time that area loads, leaving an ordinary chicken. Name a jockey to keep it. Hunger, damage and everything else follow the difficulty you picked, and the Nether, the End and the Wilds are as dangerous as that difficulty makes them.

## The Wilds and the Wild Gate

The Wilds is a second, ordinary Overworld with normal terrain, caves, ores and structures, where monsters spawn at the world's difficulty. Reach it with a **Wild Gate**: 4 obsidian, 4 gold ingots and a compass.

Place the Wild Gate and use it with an empty hand to link an excursion at matching x/z in the Wilds. The **Wilds Homestead Gate** instead visits the team's recorded home. Existing Exchanges gain the moss-edged entrance on startup where the floor by the oak is clear and still uses its original blocks.

### Nether portals

An obsidian frame lights in the Overworld, the Wilds and every home world. The Hub's plaza, the Underworks, the arena and the Proving Ground don't light one.

- **Each Nether portal belongs to one world.** Players, items, mobs and Create trains going back through it return to that world, whoever built it. Portals from two home worlds stay separate, even where they arrive close together.
- **A portal first built in the Nether** belongs to nobody until someone uses it. It then leads to the home its first traveller entered the Nether from, and stays that way.
- **In a Hub save**, something with no known home stays in the Nether, so it can't drop into the void around the plaza.

### Companion recovery

Deploying a companion binds its identity, name, and gear to its operator. A fitted rotor can catch a fall. When the companion dies, look for the packed body as usual. If that item falls into the void, burns up, or despawns, the Homestead recovery quest opens. Use `/coppermine companion reclaim` after leaving a free inventory slot. `/coppermine companion` lists the lost bonds if there is more than one. The recovery uses the saved state of that companion and survives a server restart.

## End access: follow-up work

The ordinary End dimension is present, but the three home environments generate survey sites rather than vanilla strongholds. The Wilds uses ordinary Overworld terrain and structures, making it the existing stronghold route to investigate. The dormant portal in the separate **Last Siding** trial archive is not placed in every fresh starter world.

[Issue #15](https://github.com/zekenaulty/Coppermine/issues/15) tracks a discoverable, earned route from each start through portal activation and the dragon, plus reliable return behavior for beds, Hub homes and multiple teams. The island redesign does not add an activated portal or claim that this full journey has been verified.
