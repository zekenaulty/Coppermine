# Metallurgy and the Omni-Tool

Tin comes from a refinery mesh. Alloys are mixed in a Create Basin over a Blaze Burner, the way Create makes brass: bronze, rose gold and steel. The tool you make from them is the **Omni-Tool**: one tool for the whole journey. It mines as a pickaxe, axe and shovel at once. It gets better with use, and you develop it in **Equipment** at the Project Table. Basic equipment work is available immediately; the Toolmaking Module adds advanced metallurgy and precision work. Wear never destroys the item.

## Tin

Fit an **Iron Mesh** to a Quarry Refinery or Advanced Refinery. Craft it from a Fiber Mesh and two iron plates. Each charge using Iron adds **1 Tin Fines** and a 25% chance of Coal Dust while retaining Fiber's quartz and flint results. Copper, Brass, Gold, and Diamond retain these tin and coal results too. A basic Quarry Refinery replaces its normal crushing output with the full mesh roll. An Advanced Refinery keeps its base crushing output and adds the highest-tier fitted mesh's cumulative roll on every Gravel crush charge. Every mesh also works by hand with four matching cobblestone, sand, or gravel in flowing water. See [mesh feeds and upgrades](refinery-meshes.md) for the different feed results.

Tin fines work like the other metals: nine make a pile, washing doubles them, and the kiln fires the washed piles into ingots. A single fine smelts into a tin nugget. Tin ingots, nuggets and blocks craft into each other as usual.

## Alloys

Each alloy is mixed by a Mechanical Mixer in a Basin over a Blaze Burner. Each has nuggets and a storage block like any metal.

| Alloy | Mix | Heat | Makes | For the Omni-Tool |
| --- | --- | --- | --- | --- |
| Bronze | 3 copper ingots, 1 tin ingot | Heated | 4 | An iron-tier core that lasts; **Enduring** |
| Rose gold | 3 gold ingots, 1 copper ingot | Heated | 4 | Speed and enchantability; **Attuned** |
| Steel | 1 iron ingot, 2 carbon flux (coal dust or cinder flour) | Superheated | 1 | The best iron-tier core |

Superheating means feeding the Blaze Burner a Blaze Cake, so steel is the first alloy that asks for Create's late fuel. Press bronze ingots into **bronze sheets**. Blocks of rose gold and steel need an iron tool to mine.

## The Omni-Tool

Craft it from two copper ingots, a flint and two sticks, so it is one of the first things you can make:

```text
C F C
  S
  S
```

A new tool has a **copper core**. It mines at stone tier, has 180 durability and speed 4.5.

**Mining.** It is a pickaxe, an axe and a shovel at once, and the block decides which. Enchantments, skills and other mods treat it as all three.

**Smart right-click.** By default the Omni-Tool is in **Smart** mode and acts by target on right-click, without manual mode switching:

| Target | Right-click | Alternate / Override |
| --- | --- | --- |
| Create machines | Their own right-click comes first: a Postbox opens its menu and a Depot takes or hands back items. If the machine passes the click on, a working tool can turn it in place | **Shift + right-click** inspects lesson targets or opens upgrades on your registered workshop machine. Pickup elsewhere needs **Engineering**. Use **Ctrl** to wrench past a menu |
| GUI workstations & containers (chests, furnaces, golem docks, Advanced Refineries, Precision Extractors) | Opens the inventory or workstation menu | **Ctrl + right-click** rotates; **Ctrl + Shift + right-click** steps ordinary blocks or uses fitted Engineering for pickup |
| Logs, stems & bamboo blocks | Turn like other pillars and **keep their bark**: Smart never strips, because a turn may have been meant and bark can't go back on | **Shift + right-click** steps the axis; choose **Strip** to strip |
| Copper | Left alone, so right-click stays free for your off hand | Choose **Strip** to scrape oxidation or remove wax |
| Grass, dirt, podzol, mycelium, coarse & rooted dirt | Left as they are: Smart makes no paths. Lit campfires are put out | **Shift + right-click:** tills soil with the fitted **Tilling** hoe function; choose **Path** to make dirt paths |
| Sheep, mooshrooms, full beehives & vine tips | **Auto-shears** once **Shearing** is added, routing harvest drops into a worn Work Belt | Leaves, cobwebs and wool also mine fast while keeping natural tree drops |
| Pumpkins | Left whole: Smart never carves | Choose **Shear** to carve them, with the seeds going to your Work Belt |
| Other rotatable blocks (stairs, glazed terracotta, pillars, observers, pistons) | Turns a quarter the way the clicked part of the face asks (see **Aim the turn**) | **Shift + right-click** steps through all valid facings or axes, and flips a single slab between the bottom and top of its block |
| Non-rotatable blocks (stone, ores, planks) | Leaves right-click unused for offhand torches, blocks or food | — |

**Omni Functions and explicit modes.** Press **Shift + middle mouse** (`Omni Functions` under **Coppermine Equipment** in Controls) to check your equipped Work Belt, adjust Maintenance settings, or choose the **right-click mode**. Smart is the default. Choose an explicit mode when you want one job and nothing else:

| Mode | Right-click | Needs |
| --- | --- | --- |
| **Smart** | Lets the block's own right-click go first, then acts by target, as in the table above. Never strips, scrapes, removes wax, makes paths or carves pumpkins, and a click that changes nothing costs no wear. | — |
| **Mine** | Nothing: right-click stays free for blocks and your off hand. Mining and attacking work as usual. | — |
| **Strip** | Strips logs, scrapes copper and removes wax. | — |
| **Path** | Makes dirt paths and puts out campfires. | — |
| **Till** | Tills soil. | Tilling (a hoe) |
| **Shear** | Shears blocks and animals and carves pumpkins, collecting harvests into a worn Work Belt. | Shearing (shears) |
| **Wrench** | Turns blocks **before their own right-click**, so furnaces, chests and Create machines with menus turn instead of opening. Crouch-use steps through all directions, or takes a Create machine apart into your Work Belt where it fits, and into your inventory otherwise. That includes commission targets such as a millstone, which Smart inspects instead. It **never strips a log**: a block that cannot turn that way says so. | None for basic turns. Engineering for pickup and special actions |
| **Golem Link** | Uses Golem Link on docks, storage and fluid ports; right-click in the air reports the linked worker. Crouch-use a dock for mobility settings. | — |
| **Measure**, **Survey Compass** | The fitted survey instrument. | The instrument fitted |

Each tool remembers its own mode across swaps, saves and restarts, and its head shows the chosen mode. **Ctrl + right-click** still force-wrenches in every mode.

**Golem Link.** Press **R** (`Golem Link` under **Coppermine Equipment**) while holding the Omni-Tool and looking at a golem dock or walking worker to pair it, press **Shift + R** on a golem to open its Power and Routes menu, press **R** on a storage or fluid block face to toggle port registration, or press **R** in the open to inspect the linked worker.

**Wrench rules.** Halves of multi-block structures (doors, beds, tall plants, double chests and extended pistons) and turns that would leave a block unable to stand are refused.

**Aim the turn.** Smart, Wrench and Ctrl turns of ordinary blocks read where you click a face, split into a 3×3 grid as you see it. Click the part you want to move:

| Upper left: tip, then swing | **Top:** pushes the top away, so the bottom face comes toward you | Upper right: tip, then swing |
| --- | --- | --- |
| **Left:** pushes the left side away, so the right face comes toward you | **Centre:** turns it clockwise about the face, as you see it | **Right:** pushes the right side away, so the left face comes toward you |
| Lower left: tip, then swing | **Bottom:** pushes the bottom away, so the top face comes toward you | Lower right: tip, then swing |

A corner does its top or bottom turn first and then its left or right turn, both about the axes you started with. On a side face, up is up. On a top face, the top of the grid is the side away from you; on a bottom face it is the side nearest you. So the centre of a top face always turns a block clockwise from above, as the old single turn did. The block takes one final state, and no intermediate one is placed. When a turn would leave a block as it was, such as an upright log turned about the vertical, or would need a state the block has no form for, such as a stair on its side, a slab on its edge or a hopper pointing up, nothing changes and the action bar says so. Signs, rails, buttons and other attached blocks turn only about the vertical. A press, fan, gearbox, Postbox or Golem Dock turns by region and keeps its contents.

A working Omni-Tool can also turn a bare shaft, a cogwheel or a [Compound Gearbox](compound-gearboxes.md#connect-it) in place. A mechanical pump reverses. These turns follow the clicked face as a whole. No attachment or Building rank is needed.

**Pickup and special actions need Engineering.** To pick up a machine, crouch-use in **Wrench** mode. The Work Belt takes what fits, then your inventory takes the rest. On a shaft with a bracket, a standing wrench click removes the bracket first. Belts, funnels, pipes, tanks and vaults keep their own wrench actions. **Ctrl** skips the menu and **Ctrl + Shift** requests the crouched action. Both respect the same attachment and claim checks.

**See it before you click.** While the tool is in **Wrench** mode, or while you hold **Ctrl**, the face under the crosshair shows its 3×3 grid and outlines the region you're on: green when it will turn, amber when the block already sits that way, red when it can't turn that way. Curved arrows show the turn: an edge swings the face you're looking at, the centre circles clockwise, a corner shows its tip and its swing. A translucent ghost shows the result. The preview uses the same plan the server carries out, so the ghost is what the click places. On a Create machine that keeps its own wrench, the whole face lights instead of one region and the ghost shows Create's result. The Compound Gearbox also shows its next axis and LOW/HIGH directions. A bracketed shaft shows no turn preview. Crouching steps through directions or takes a machine apart, so it shows nothing.

**The line's inspector.** A working Omni-Tool, outside the two explicit survey modes, stands in wherever the line asks you to crouch-use a copper ingot or paper. It registers stations, signs for a furnace over a hopper and chest, checks a press through its depot and the Hydraulic gauges, and reads fan and refinery trial marks, and it is never spent.

* On a depot under a press it checks the press. Anywhere else it reads the fan marks.
* So it can still turn ordinary blocks, it only inspects a barrel that is a station (a Freight Station, or one with an upright lightning rod) and a furnace that is a kiln (hopper and chest below).
* Boarding a train still takes paper, tuning still takes a copper sheet, and dispatch still takes redstone.

**Engineering.** Put a **Create Wrench** beside the tool in Equipment at any Project Table to add it. You need Building rank 2 (`engineeringRank`). Once fitted, each successful Create wrench action earns about a third of a point of engineering experience. Engineering levels count toward the tool's grade and treatment slots, and your Building rank makes it learn faster.

**Experience.** Each kind of work has its own level: **Mining**, **Woodcutting**, **Digging**, and **Tilling** and **Shearing** once added. Breaking a block earns experience in the function it uses, valued as the skills value it: stone 1, ore 3, a log or ripe crop 2, foliage and leaves 1, natural soil 1. Stripping, pathing and tilling earn 1, and shearing a sheep earns 2. Blocks a player placed earn nothing.

| Level | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Experience | 30 | 90 | 220 | 480 | 960 | 1,800 | 3,200 | 5,400 | 8,800 | 14,000 |

Each level of a function makes that function **8% faster**. It also shrugs off **4% of the wear** from that work, up to 40%. A golem using the tool works **5% faster** per level of the function it uses.

**Grades.** The tool's levels added up across every function give it a **grade**, like a magic item's rarity:

| Grade | Total levels | Name |
| --- | --- | --- |
| Common | 0 | Bronze Omni-Tool |
| Uncommon | 5 | Bronze Omni-Tool +1 |
| Rare | 12 | Bronze Omni-Tool +2 |
| Very Rare | 22 | Bronze Omni-Tool +3 |
| Legendary | 35 | Bronze Omni-Tool +4 (in gold) |

Each grade adds **+10% durability, +5% speed and +2 enchantability**, and the name takes the grade's colour. The three built-in functions top out at 30 levels, so a Legendary tool must also till or shear.

**Seasoned and mastered.** At level 5 in a function the tool is **seasoned** in it. At level 10 it is **mastered**. Either one feeds the skill that the work belongs to:

| Function | Seasoned (level 5) | Mastered (level 10) |
| --- | --- | --- |
| Mining | Mining pockets come due 3 strokes sooner | 6 strokes sooner |
| Digging | Natural soil counts as a Mining stroke and can turn up pockets | And 6 strokes sooner |
| Woodcutting | Harvest finds from logs come due 3 sooner | 6 sooner |
| Tilling | Harvest finds from crops come due 3 sooner | 6 sooner |
| Shearing | Harvest finds from foliage come due 3 sooner | 6 sooner |

A pocket or find is never due in fewer than 4 strokes. A worn-out tool brings nothing.

**Treatment slots.** A tool starts with one treatment slot and opens another for every **3 levels** it earns in total (see Treatments below).

**Your skills.** The tool learns faster in skilled hands: a tenth more per rank of your matching skill. Mining rank counts for mining and digging, Building rank for engineering, Harvest rank for the rest. A Mining rank 6 player teaches it 1.5 times as fast. The tool never awards skill marks itself: your skills advance exactly as they would with any pickaxe or axe. Harvest rank also gates new functions (below), and the tool's own Mining level gates better cores.

**It never breaks.** At its last point of durability it stops working. It gives no mining speed or mining drops, cannot perform its work-head actions, and hits like a fist. Its fitted belt terminal and survey instruments remain accessible, including while maintenance recovers the worn tool. It still keeps everything. Mend it to work again.

**Material repair.** Ordinary repair uses the tool's **core material**, restoring a quarter of its maximum durability per full unit by default. You can repair it in several places:

* in any crafting grid (crafting table, inventory, Project Table): the tool plus one to as many units as it needs;
* at an anvil, as with any tool;
* by **Mending**, as with any tool;
* in **Equipment** at any Project Table. A copper-core tool receives **50%** maximum durability per copper ingot here; other cores keep their ordinary rate. The table crafting grid remains ordinary quarter-rate repair.

A **storage block** of the core metal mends too, and nothing in a block or an ingot is lost (#379). At the bench a block or ingot repair is priced to the nugget: it takes exactly what the same repair would take in loose nuggets and gives back the rest as the fewest ingots and nuggets, so one point of damage from a copper block returns eight ingots and eight nuggets at most, and a partly spent ingot returns its unspent nuggets. A fully spent ingot gives nothing back. If the change doesn't fit, the bench asks for room and spends nothing until it does. In a crafting grid a block's unspent ingots come back in its slot, and the nuggets left from a block or an ingot come back in the tool's slot. Loose nuggets are spent whole and never come back as change.

Mending keeps the tool's identity, experience, investments, treatments, enchantments and name. Two Omni-Tools can't be combined in a crafting grid, grindstone or anvil, so you can never lose one into another.

**Enchanting.** Enchant it at an enchanting table or with books at an anvil. Efficiency, Unbreaking, Fortune, Silk Touch and Mending work as on any tool, and Fortune and Silk Touch stay exclusive. Its enchantability comes from its core and investments.

## Equipment at the Project Table

Open **Equipment** from any Project Table sidebar. Basic repair, copper and tin Omni investments, simple treatments, garden heads, the Create Wrench, utility attachments, maintenance fitting, armor copper work and Armor Laminate are available without the Toolmaking Module. Existing skill ranks, treatment capacity and physical ingredient costs still apply. A Work Belt can receive its drawers, matrices and magnet fittings at this same bench.

Advanced material investment/reforging, advanced treatments, harness fittings and powered winding still require the **Toolmaking Module**. The server checks the installed module when planning and taking the result. A changed module updates an open screen; a blocked operation consumes neither input.

Craft the module from two iron sheets, a grindstone, two iron ingots, a smithing table and an andesite casing. Crouch-use it on a Project Table or Advanced Refinery to fit it. It stays through packing and through the upgrade from table to refinery, and **Reset** returns it.

Choose **Placed item** to put the equipment on the left and a material or fitting beside it. The preview shows what taking the result will do. You can try a different choice or return to the workbench with both inputs.

**Paying with blocks.** An ordinary storage block pays nine ingots (four shards for amethyst, four quartz for a quartz block). A [compressed block](resource-compression.md#paying-for-gear) pays everything it holds, up to 3,486,784,401 ingots for a tier 9 iron block. The bench spends only what the work costs, from one block at a time, and gives back the rest. Change comes as the fewest items of the same family: compressed blocks, then ordinary blocks, then loose ingots. If your inventory has no room for the change, the bench asks you to make room and spends nothing.

Choose **Equipped item** to work on equipment you are wearing or holding. Use the slot arrows to select the item, put its material or fitting in **Material**, and review the preview and cost before choosing **Apply**. The item stays in its slot. This includes upgrading an equipped Work Belt from its own built-in table; its stored contents and installed modules stay with it. Selecting a slot or viewing a preview spends nothing. Automatic powered winding still uses **Placed item** at a turning Advanced Refinery.

* **Mend.** A worn tool and its own core metal default to repair. The preview shows the durability restored and the number of ingots used. Choose **Invest instead** to spend that metal on development, or **Repair instead** to switch back.
* **Invest.** Each unit adds the material's bonus. Further units of the same material add a little less and cost a little more. The first six units cost 1, 2, 2, 3, 3 and 4 items respectively. Materials track their investments independently.
* **Trait.** Four units of a material with a trait bring its trait.
* **Reforge.** A better core material reforges the tool around it once enough is invested and the tool's Mining level is high enough. If you paid the full investment before reaching the level, present one sample of that metal at the bench when you qualify. The reforge uses the invested metal and you keep the sample. The new core sets the tool's harvest tier, base stats and repair material.
* **Treat.** A treatment item works one more level of its treatment into the tool, if it has a free slot (see below).
* **Add a function.** A hoe adds **tilling**. Shears add **shearing**. A Create Wrench adds **engineering**. You need Harvest rank 2 for tilling, Harvest rank 3 for shearing and Building rank 2 for engineering.


### Utility attachments and maintenance

Fit a **Belt Terminal**, **Survey Cord** or **Survey Compass** by placing that item beside the Omni in Equipment and taking the preview. Each fitting consumes one physical item, preserves its saved components and preserves the Omni's identity, experience, treatments, enchantments and name. The utility mounts do not consume treatment slots. Installing a second copy is refused.

Any Omni-Tool uses your equipped belt for gathering and maintenance. Belt contents, filters and capacity remain on the belt. Maintenance can repair a worn tool. The fitted cord retains its knot and dimension; the fitted compass retains its survey mode and bearing.

Craft a **Maintenance Fitting** with a copper ingot, two iron nuggets, a cogwheel and string, then fit it in Equipment. It starts in **Materials** mode with zero XP budget. Hold the tool while wearing a Work Belt with storage. Once per second it can use matching core-material nuggets or ingots from the belt. It prioritizes small units, preserves fractional nugget value and waits when an item would overpay the current wear. It never consumes storage blocks or awards skill/tool XP for repairing itself. This field repair uses the ordinary quarter-rate economy; copper's half-rate benefit belongs to hand servicing at the table.

The selector's **Maintenance** screen offers Off, Materials, XP, and Materials then XP. Set a reserve in whole core-material units to protect stock for construction. XP repair additionally requires the real **Mending enchantment**, a protected XP balance and an explicitly assigned spending allowance. The allowance is a remaining budget, not a rate or a balance that renews on login. It is authorized for the player who assigns it; transferring the tool never authorizes spending the recipient's XP. Editing other settings preserves the live remaining allowance. If another holder changes the protected XP balance or an XP spending mode, the previous payer's authorization is cleared; a payer must explicitly assign a budget again before spending resumes.

Banked XP restores two durability per point, capped at four points per second by default. It uses the same current-bar accounting as the shop, stops at the savings floor or allowance, and leaves one final point of wear instead of charging a full point for it. Materials then XP uses one source per pulse and waits for a useful material repair before spending backup XP. Ordinary incoming-orb Mending remains unchanged.

See [the playtest allowance](playtest-equipment.md) for the one-time armor and usable belt issued by this testing build. The current hammer model and appearance assets are unchanged. Mode-specific heads and the proposed large rotating wrench cog are a separate visual follow-up.

Bonuses per unit (the first unit; later units add less):

| Material | Durability | Speed | Enchantability | Trait at 4 units |
| --- | --- | --- | --- | --- |
| Copper ingot | +12 | +0.05 | +1 | |
| Tin ingot | +10 | | +2 | |
| Bronze ingot | +30 | +0.05 | | **Enduring**: a fifth of all wear is shrugged off |
| Iron ingot | +15 | +0.2 | | **Keen**: a golem using it works a quarter faster |
| Gold ingot | | +0.4 | +4 | |
| Rose gold ingot | +10 | +0.35 | +6 | **Attuned**: it learns a quarter faster |
| Steel ingot | +35 | +0.15 | | |
| Zinc ingot | +6 | +0.1 | +2 | |
| Brass ingot | +8 | +0.3 | | |
| Andesite alloy | +8 | | | |
| Quartz | | +0.15 | +1 | |
| Amethyst shard | | | +4 | |
| Diamond | +40 | +0.2 | | |
| Netherite ingot | +60 | +0.25 | | |

Cores:

| Core | Harvest tier | Durability | Speed | Attack | Units to reforge | Tool Mining level |
| --- | --- | --- | --- | --- | --- | --- |
| Copper | Stone | 180 | 4.5 | 2.5 | (starting core) | |
| Bronze | Iron | 420 | 5.5 | 3 | 4 | 2 |
| Iron | Iron | 320 | 6.5 | 3.5 | 4 | 3 |
| Steel | Iron | 650 | 7 | 4 | 4 | 4 |
| Diamond | Diamond | 1,100 | 8 | 4.5 | 3 | 5 |
| Netherite | Netherite | 1,800 | 9 | 5.5 | 1 | 7 |

A tool is only reforged to a core of the same tier or higher. Bronze, iron and steel are all iron tier: bronze lasts longer, iron is faster, and steel is both and needs superheat. Investments made before a reforge keep counting afterwards.

## Treatments

Materials change what the tool is made of. **Treatments** are work done to it. Each level takes one treatment slot, and slots come only from levelling, so what a tool can carry grows with what it has done.

| Treatment | Item (per level) | Levels | Effect |
| --- | --- | --- | --- |
| Haste | 16 redstone, or 2 blocks of redstone | 5 | +6% speed a level, at everything |
| Reinforced | 4 powdered obsidian | 5 | A further 8% of wear shrugged off a level |
| Honed | 2 polished rose quartz | 5 | +0.5 attack damage a level |
| Weighted Impact | Steel Impact Head | 1 | +1 melee damage per hit |
| Counterbalance | Counterweighted Grip | 2 | +0.25 attacks per second per level |
| Geared Drive | Geared Tool Bearing | 2 | +10% base mining speed and +10% of base work speed on golem jobs that use the fitted tool function, per level |
| Saw Arbor | Saw Arbor | 1 | An Artisan with this tool can run its supported Create cutting recipes |
| Gathering | 1 Create Chute or 1 hopper | 1 | Broken-block drops left after belt collection go straight into your backpack |
| Searing | 1 blaze cake | 1 | What the tool breaks comes out smelted |

Find the four craftable fittings in JEI. Place a fitting beside your Omni-Tool in Equipment and take the result; precision fittings still need the Toolmaking Module. Each fitting uses one earned treatment slot. A fresh tool has one slot, so you can choose harder hits, a shorter attack cooldown or faster work. The bearing helps an Artisan strip logs or use a fitted Saw Arbor. It also helps a Gardener use its fitted hoe or shears. Growing crops and waiting for ingredients still take their usual time.

For **Gathering**, open **Equipment** at any Project Table. Put the Omni in **Gear**, one Create Chute or hopper in **Material**, then take the **Apply Gathering** preview. This uses one fitting and one free treatment slot; a Toolmaking Module is not required. A tool that already has Gathering cannot take a second copy.

An equipped Work Belt already collects the Omni's ordinary block drops without Gathering or a magnet. Gathering sends the remaining drops into your backpack, including when no equipped belt is available. Drops that fit in neither destination remain in the world. Belt collection works without a Belt Terminal.

Searing happens before belt collection and Gathering, so smelted drops enter the belt first and Gathering sends any remainder to your backpack. All wear shrugged off (level, Enduring and Reinforced together) is capped at 80%. Treatments stay through every repair and reforge.

## Golems and the Omni-Tool

Golems use the same tool with the same stats. Golem work levels the tool too, but no player earns skill from it.

* **Artisan Golem.** An Omni-Tool strips logs in its tool slot and learns woodcutting from them. Its woodcutting levels and Keen trait speed up the Artisan's actual stripping work. The paid batch awards tool experience only after its output is successfully delivered; a full drawer leaves the experience pending, and the fitted tool stays in place until that batch finishes. The Artisan keeps the tool mended with its core material from its stock. When the tool wears out, the Artisan fetches the material from storage in reach, or makes it, and mends the same tool. It prefers an available Omni-Tool to an axe or saw for stripping. When repair stock runs out, it can stow the worn tool and use an ordinary tool until it can mend the original. For a cutting order, supply a Mechanical Saw or fit a Saw Arbor to the Omni-Tool. In **Tooling** mode, at a station with the module, it mends worn Omni-Tools left in the drawer.
* **Gardener Golem.** One Omni-Tool with tilling and shearing can serve both pots from either compatible socket. Harvests train the function actually used. The Gardener mends the tool with its core metal from workshop stock or storage in reach. At a table with a Toolmaking Module it can also fit the heads itself. Place or open the worker after earning the corresponding Harvest rank, and supply a plain hoe or shears for each requested function. It keeps that lesson when packed. Named or enchanted garden tools are kept whole when exchanged.

**Worker practice.** Each golem also learns from its own completed work in nine separate disciplines: Crafting, Mixing, Pressing, Cutting, Assembly, Woodcutting, Gardening, Toolmaking and Smelting. Every level gives **4% more work speed in that discipline**, up to **40% at level ten** by default. Worker practice and tool experience are separate records; idle ticks, missing ingredients and blocked output earn nothing. Skills stay with a saved or packed golem, and its screen and goggles show its progress. Press, Mixer and Assembly golems learn their own work without needing an equipment slot. The same practice also buys the golem's own [skill-tree nodes](skill-trees.md#golems-and-the-skill-trees) automatically; Woodland Rhythm, for example, speeds up an Artisan's stripping. See the [golem learning audit](audits/golem-learning-2026-12-12.md) for action mappings, level thresholds, server settings and persistence tests.

## What a tool keeps

Everything about an Omni-Tool is on the item: its identity, core, experience per function, invested materials, treatments, added functions and mode. Its durability, mining rules, attack and grade are worked out from those. So a tool keeps all of it in a drawer, a chest, a golem, a packed golem, an anvil and every repair. Two tools are never merged in storage. Each new tool gets its own identity when it is made or first held.

## Settings

Server config `serverconfig/coppermine-server.toml`, section `omniTool`:

| Key | Default | Meaning |
| --- | --- | --- |
| `repairPerUnit` | 0.25 | Durability one unit of core material restores, as a fraction of the maximum |
| `investBaseCost` | 1 | Items the first unit of a material costs |
| `investCostGrowth` | 0.5 | Each further unit of the same material costs this much more, as a fraction of the base cost |
| `investFalloff` | 0.8 | Each further unit of one material adds this fraction of the previous unit's bonus |
| `xpRate` | 1 | Multiplier on all tool experience |
| `tillingHarvestRank` | 2 | Harvest rank needed to add tilling |
| `shearingHarvestRank` | 3 | Harvest rank needed to add shearing |
| `engineeringRank` | 2 | Building rank needed to add engineering |
| `levelsPerTreatmentSlot` | 3 | Total tool levels for each treatment slot after the first |

## Adding a material

What each material does is the item data map `data/coppermine/data_maps/item/omni_material.json`, which a datapack can extend or override:

```json
{
  "values": {
    "coppermine:bronze_ingot": {
      "material": "bronze", "color": "#c8873e", "durability": 30, "speed": 0.05, "trait": "enduring",
      "core": { "tier": 1, "incorrect_for": "minecraft:incorrect_for_iron_tool", "durability": 420, "speed": 5.5,
                "attack": 3.0, "enchantability": 15, "units": 4, "mining_level": 2 }
    },
    "coppermine:tin_ingot": { "material": "tin", "color": "#cfd8da", "durability": 10, "enchantability": 2 }
  }
}
```

`durability`, `speed` and `enchantability` are what the first unit adds. `trait` is `enduring`, `keen`, `attuned` or absent. A `core` makes the material a core: `tier` orders cores, and `incorrect_for` is the block tag the tool can't harvest. `units` is how many must be invested to reforge, and `mining_level` is the tool's Mining level needed. `color` tints the tool's head when this is its core. `material` names it, through the lang key `material.coppermine.<material>`. The built-in materials come from `MATERIALS` in `scripts/metallurgy_tooling.py`.

Treatments are the data map `data/coppermine/data_maps/item/omni_treatment.json`. Each entry names the treatment an item applies and how many of the item one level takes:

```json
{ "values": { "minecraft:redstone": { "treatment": "haste", "count": 16 } } }
```

The effects live in `OmniTreatment.Treatment`. The built-in item costs come from `TREATMENTS` in `scripts/metallurgy_tooling.py`.

## Next

* **Soulbinding.** An optional, permanent bond. The tool survives death, can't be thrown away by accident, and comes back safely from lava and the void. It is the same tool and returns exactly once, never a copy. You can unbind it or pass it on deliberately, and a golem using it with your permission doesn't trigger recovery.
* **Deployer chuck.** A possible wrist fitting lets a golem use its Omni-Tool for a recipe step. Start with Create's existing copper-grate restoration recipe. See the [four workshop examples and concept art](deployer-chuck.md).
* **Legendary abilities.** A Legendary tool could earn one signature ability per mastered function (for example, vein mining for Mining or felling whole trees for Woodcutting), chosen at the module.
* **More metals.** These are ideas taken from the old *Metallurgy* mod, but no part sets: each metal arrives as an investment material, a core or a treatment.
  * **Base metals.** **Damascus steel** (iron and bronze), **hepatizon** (bronze and gold) and **angmallen** (iron and gold) become alloy investments.
  * **Precious metals.** **Silver** from a new mesh makes **electrum** with gold, an enchantability investment. **Platinum** could be a diamond-tier core.
  * **Nether metals.** These become treatments. Searing already covers what **ignatius** did. **Midasium** would make the Mining skill's mineral pockets turn up more often. **Vyroxeres** would poison what it hits, and **kalendrite** would slowly mend the tool.
  * **Utility ores.** Sulfur, saltpeter, phosphorite and potash feed fertilizer and blasting. Bitumen becomes a grip treatment.
