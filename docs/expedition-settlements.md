# Expedition settlements and vaults

## At the settlement

Follow the dirt road to the bell. Each village has a farm, beds and a copper-roofed workshop with a **Line Fitter**. At novice level the fitter takes twelve flint for an emerald and sells four Create shafts for an emerald. An apprentice buys copper and sells cogwheels. Experienced fitters offer a gearbox, a spare vise and eventually a Counterweighted Grip. The vise is a real villager workstation. A villager can claim a crafted vise at your base, and a fitter needs access to its own vise to replenish its trades.

A small village builds on both sides of the four streets around its square and extends one lane along each of two streets, leaving room for all five job houses within its existing maximum reach. An ordinary village runs a lane down every street, for about two dozen plots. A large village adds a second lane to each street, for about forty plots, and its industry sits at the far end of three of them. The island grows with the village.

Fresh Coppermine settlements also have five job houses: a renovated sand mill, a crushing house, a washhouse, a blast house and a pressing house. Each is a vanilla building refitted around a small Create line, with its own Miller, Crusher, Washer, Smelter or Presswright. Use the mill's collection barrel, supply gravel to the crusher, or set material on the washing, blasting and pressing depots. These templates apply to newly generated or placed Coppermine settlements; existing chunks are not rebuilt, and ordinary vanilla villages in the Wilds do not receive them automatically. See [village job houses](village-jobs.md) for access, operating instructions and trades. Past the last houses, a works street leads to the lumber mill and the ore dressing works; see [the works quarter](works-quarter.md).

Cottages, trades, stables, animal pens, farms and village greens are drawn from weighted pools. Every cottage has one resident, and pens and stables come with their livestock. A building that would clip a neighbor, a road or an industrial site gives way to a smaller one, so long buildings such as the larger library are rare in a crowded lane. Stone farmers have lanterns hanging over their irrigation channels.

## At a ruin

* **Tide Pump.** Follow the old sluice between the copper banks. The service chambers and gallery lead to the dry vault.
* **Relay Archive.** The reading hall has a stair to the stacks above, a glazed clerestory and a lower passage behind the catalogues.
* **Lost Foundry.** The cold furnaces fill the direct approach. Follow the service passage across the grated slag channel to the raised vault.

Read the warning at the entrance. Crossing the marked threshold starts the first of two guardian waves. Follow the clues at the valves, buttons or draft lever. The [room mechanism](dungeon-world.md#the-three-mechanisms) must be solved and the first wave defeated before the second wave arrives. Defeated guards stay down while you retreat, resupply or invite a friend.

When the bars open, use the seal in the last room to uncover a barrel of expedition supplies. The contents can include emeralds, metalworking supplies and food. With Lootr installed, as in the Coppermine pack, the barrel holds a separate share for each player who opens it. Without Lootr there is one shared barrel, and an emptied barrel stays empty.

Older seals without a room mechanism still wake guards when used. On Easy and Normal a vindicator and a pillager defend those caches. Hard adds a second vindicator.

Each ruin also has three loot chests along the way: a workroom chest of Create parts and copper, a gallery chest of food, fuel and raw materials, and a hidden cache of rarer parts with a guaranteed bottle of experience. The fitter's workshop has a chest of spare parts. Lootr gives every player their own contents from each of these chests. Lootr also handles the chests in vanilla houses. Barrels in the industry sites are job sites and work stock, so they are not loot.

On Peaceful, solve the room mechanism and look for the high lamp above the cache. When it lights, use a compass on the iron bars below it. A regular compass, a Survey Compass or an Omni-Tool in fitted Survey Compass mode works. The bars open without mining or spending your compass. Use the seal to reveal the barrel, then open the barrel for your share. Older seals without a mechanism still take a compass directly. Ordinary travel and village life retain the home world's usual spawning rules.

## Template authoring

The native structures live under `data/coppermine/structure/expedition/v1`. The weighted `squares`, `homes`, `workshops`, `jobs`, `yards`, `greens`, `decor` and `dungeons` lists under `data/coppermine/worldgen/template_pool/expedition/v1` accept datapack entries. `jobs` holds the Coppermine job houses under `data/coppermine/structure/village/jobs`, which lane plots build first. `yards` holds farms, pens and stables, `greens` the small fill-ins for narrow plots, and `decor` the lamps, flowers and hay that a building's own decor sockets receive. The village templates themselves come directly from Java Edition 1.21.1. To inspect an entry, load its name in a structure block, for example `minecraft:village/plains/houses/plains_small_farm_1`.

Each of the four street connections in a square needs a horizontal `minecraft:street` jigsaw. The attached roads use the real plains straight street pieces. Doorways align at the corresponding `minecraft:building_entrance` jigsaw. Coppermine composes a bounded number of plots as rigid pieces because the unmodified streets use terrain matching against a column heightmap. Roads and industry are laid first. Each plot then takes the first building from its pool whose box stays clear of every road line, industrial site and earlier building. The plaza streets have doorways on one side only, so the far side mirrors the doorway across the three-wide road. On these maps that heightmap can describe a cavern roof or the ocean beneath the intended village. It reads each selected piece's actual sockets and reports the final footprint to the terrain generator before placing either the terrain or the village. The completed structure start records the individual pieces and rotations.

Every variant guarantees a fitter, a vanilla farm and two vanilla cottages next to the square. Choose homes with a villager socket, a bed and a usable entrance. Each cottage draws one inhabitant from the native plains villager pool. The first cottage always gets an adult. The vanilla farmer uses the composter. Coppermine's fitter uses the vise. Lights on an underground farm are a sparse overlay on the original farm piece.

The checked-in v1 binary templates are ordinary Minecraft structure NBT. The development authoring script rebuilds the six templates, the pool definitions and the fitter assets from source. Run `python scripts/expedition_templates.py` with nbtlib 2 and Pillow installed. It owns every entry of the pools it writes (`squares`, `homes`, `workshops`, `dungeons` and `underworks_courts`), so add a building to its `pools()` rather than to the JSON, or the next rebuild drops it. It places the loot chests from `scripts/structure_loot.py` itself, writes only files whose content changed, and `--check` lists any file that differs without writing anything. Run `python scripts/structure_loot.py` only after changing a loot table, which it writes under `data/coppermine/loot_table/chests`. A loot chest stores only its loot table, never items, so Lootr can claim it when the structure is placed. Normal packaging uses the checked-in assets.

For a new dungeon template, keep the entry at the floor plane and provide a walking route to the final room for each rotation. Leave clear dry floor for the guards. Use exactly one `coppermine:survey_vault` for the finite encounter. The three current rooms put it at local (35, 3, 14). The engine instantiates these same pool pieces in every expedition environment. Placement in a future Wilds site can supply an appropriate natural floor and clearance using the same pools.

## Reproducible playtest

Use hub world seed `672941` with the [default village gap](exploration-sites.md#village-spacing). Centers are in their respective home dimensions.

| Site | Position | What to inspect |
| --- | --- | --- |
| Small sky village | -360, 83, 1528 | Two extended lanes, five job houses, fitter, farm, railings |
| Ocean village | 1256, 66, -248 | About two dozen plots, landing, underwater island shelf |
| Large stone village | -1096, 51, 4872 | About forty plots, lantern trellises above the small farms |
| Sky dungeon | 72, 70, 472 | Rotated vault ruin |
| Ocean dungeon | 888, 66, 88 | Ruin visible from the water |
| Stone dungeon | 472, 51, 472 | Walkable vault in a carved envelope |

These checks were made with the earlier, smaller layout. On a fresh dedicated server with this seed, each of the three fitters claimed its own vise. A sale returned four shafts for one emerald. The fitter replenished the offer during a subsequent work period. Between two and four villagers claimed native beds at the sampled sites. Both underground farm overlays produced growth light on all 54 planted squares.

A walkability scan on the generated blocks found continuous standing-height routes from the square to 4/4 sky, 8/8 ocean and 12/12 underground frontages. Reloading the server preserved the fitters and their job-site claims. To exercise breeding, the test supplied bread, brought two adult residents together near the square and advanced the normal AI schedule. All three settlements gained a child, and the children acquired beds. Villagers in a large settlement may be farther from a bed than the distance of one vanilla path search.
