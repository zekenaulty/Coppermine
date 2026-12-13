# Metallurgy and the Omni-Tool

Tin comes from a refinery mesh. Alloys are mixed in a Create Basin over a Blaze Burner, the way Create makes brass: bronze, rose gold and steel. The tool you make from them is the **Omni-Tool**: one tool for the whole journey. It mines as a pickaxe, axe and shovel at once. It gets better with use, and you develop it with materials at the **Toolmaking Module**. It is never destroyed.

## Tin

Fit an **Iron Mesh** to a Quarry Refinery or Advanced Refinery. Craft it from a Fiber Mesh and two iron plates. Each charge using the Iron Mesh gives **1 Tin Fines** and a 25% chance of Coal Dust. On a basic Quarry Refinery this replaces the normal crushing output. An Advanced Refinery keeps the base crushing output and cycles one fitted mesh per charge: with all four fitted, one in four cobble charges uses Iron.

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

**Right-click modes.** Right-click does nothing until you choose a mode, so you never strip a log by accident. Crouch-use in the air to cycle through the modes:

| Mode | Right-click |
| --- | --- |
| Mine | Nothing |
| Strip | Strips logs, scrapes copper, removes wax |
| Path | Makes paths, puts out campfires |
| Till | Tills soil (once tilling is added) |
| Shear | Shears sheep, carves pumpkins, harvests honeycomb, trims plants; leaves and wool drop as with shears (once shearing is added) |
| Wrench | Turns blocks; Create's machines once Engineering is added (below) |

**Wrench mode.** Every tool has it from the start. Wrench mode acts before the block's own right-click, so a furnace or chest turns instead of opening.

* Right-click turns a block a quarter turn about the vertical.
* Crouch-use steps its facing or axis through every direction it has, so a hopper or observer can face up or down and a log can lie down.
* Halves of something don't turn on their own: doors, beds, tall plants, double chests and extended pistons. Nor does a turn that would leave the block unable to stand.
* A Create block is turned by Create's own wrench logic, which keeps its shafts connected, but only once the tool has **Engineering**. Without it the tool says so and lets the block's own right-click happen. With it, crouch-use picks the machine up, as a Create Wrench does.

**The line's inspector.** A working Omni-Tool, in any mode, stands in wherever the line asks you to crouch-use a copper ingot or paper. It registers stations, arms the kiln, checks the press and the Hydraulic gauges, and reads fan and refinery trial marks, and it is never spent.

* On a depot under a press it checks the press. Anywhere else it reads the fan marks.
* So it can still turn ordinary blocks, it only inspects a barrel that is a station (a Freight Station, or one with an upright lightning rod) and a furnace that is a kiln (hopper and chest below).
* Boarding a train still takes paper, tuning still takes a copper sheet, and dispatch still takes redstone.

**Engineering.** Put a **Create Wrench** beside the tool at the Toolmaking Module to add it. You need Building rank 2 (`engineeringRank`). Each Create wrench action earns about a third of a point of engineering experience. Engineering levels count toward the tool's grade and treatment slots, and your Building rank makes it learn faster.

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

**It never breaks.** At its last point of durability it stops working. It gives no mining speed, no drops and no right-click actions, and it hits like a fist. It still keeps everything. Mend it to use it again.

**Mending.** Each unit of the tool's **core material** restores a quarter of its durability. You can mend it in several places:

* in any crafting grid (crafting table, inventory, Project Table): the tool plus one to as many units as it needs;
* at an anvil, as with any tool;
* by **Mending**, as with any tool;
* at the Toolmaking Module.

Mending keeps the tool's identity, experience, investments, treatments, enchantments and name. Two Omni-Tools can't be combined in a crafting grid, grindstone or anvil, so you can never lose one into another.

**Enchanting.** Enchant it at an enchanting table or with books at an anvil. Efficiency, Unbreaking, Fortune, Silk Touch and Mending work as on any tool, and Fortune and Silk Touch stay exclusive. Its enchantability comes from its core and investments.

## The Toolmaking Module

Craft it from two bronze sheets, a grindstone, two iron ingots, a smithing table and an andesite casing. Crouch-use it on a Project Table or Advanced Refinery to fit it. It stays through packing and through the upgrade from table to refinery, and **Reset** returns it.

With the module fitted, open **Tooling** from the table's sidebar. Put the Omni-Tool on the left and a material beside it. The preview shows what taking the result will do. You can try a different choice or return to the workbench with both inputs.

* **Mend.** A worn tool and its own core metal default to repair. The preview shows the durability restored and the number of ingots used. Choose **Invest instead** to spend that metal on development, or **Repair instead** to switch back.
* **Invest.** Each unit adds the material's bonus. Further units of the same material add a little less and cost a little more. The first six units cost 1, 2, 2, 3, 3 and 4 items respectively. Materials track their investments independently.
* **Trait.** Four units of a material with a trait bring its trait.
* **Reforge.** A better core material reforges the tool around it once enough is invested and the tool's Mining level is high enough. If you paid the full investment before reaching the level, present one sample of that metal at the bench when you qualify. The reforge uses the invested metal and you keep the sample. The new core sets the tool's harvest tier, base stats and repair material.
* **Treat.** A treatment item works one more level of its treatment into the tool, if it has a free slot (see below).
* **Add a function.** A hoe adds **tilling**. Shears add **shearing**. A Create Wrench adds **engineering**. You need Harvest rank 2 for tilling, Harvest rank 3 for shearing and Building rank 2 for engineering.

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
| Gathering | 1 hopper | 1 | What the tool breaks goes straight into your inventory |
| Searing | 1 blaze cake | 1 | What the tool breaks comes out smelted |

Find the four craftable fittings in JEI. Place a fitting beside your Omni-Tool at the Toolmaking bench and take the result. Each fitting uses one earned treatment slot. A fresh tool has one slot, so you can choose harder hits, a shorter attack cooldown or faster work. The bearing helps an Artisan strip logs or use a fitted Saw Arbor. It also helps a Gardener use its fitted hoe or shears. Growing crops and waiting for ingredients still take their usual time.

Searing happens before Gathering, so a searing, gathering tool puts ingots straight into your pack. All wear shrugged off (level, Enduring and Reinforced together) is capped at 80%. Treatments stay through every repair and reforge.

## Golems and the Omni-Tool

Golems use the same tool with the same stats. Golem work levels the tool too, but no player earns skill from it.

* **Artisan Golem.** An Omni-Tool strips logs in its tool slot and learns woodcutting from them. Its woodcutting levels and Keen trait speed up the Artisan's actual stripping work. The paid batch awards tool experience only after its output is successfully delivered; a full drawer leaves the experience pending, and the fitted tool stays in place until that batch finishes. The Artisan keeps the tool mended with its core material from its stock. When the tool wears out, the Artisan fetches the material from storage in reach, or makes it, and mends the same tool. It prefers an available Omni-Tool to an axe or saw for stripping. When repair stock runs out, it can stow the worn tool and use an ordinary tool until it can mend the original. For a cutting order, supply a Mechanical Saw or fit a Saw Arbor to the Omni-Tool. In **Tooling** mode, at a station with the module, it mends worn Omni-Tools left in the drawer.
* **Gardener Golem.** One Omni-Tool with tilling and shearing can serve both pots from either compatible socket. Harvests train the function actually used. The Gardener mends the tool with its core metal from workshop stock or storage in reach. At a table with a Toolmaking Module it can also fit the heads itself. Place or open the worker after earning the corresponding Harvest rank, and supply a plain hoe or shears for each requested function. It keeps that lesson when packed. Named or enchanted garden tools are kept whole when exchanged.

**Worker practice.** Each golem also learns from its own completed work in nine separate disciplines: Crafting, Mixing, Pressing, Cutting, Assembly, Woodcutting, Gardening, Toolmaking and Smelting. Every level gives **4% more work speed in that discipline**, up to **40% at level ten** by default. Worker practice and tool experience are separate records; idle ticks, missing ingredients and blocked output earn nothing. Skills stay with a saved or packed golem, and its screen and goggles show its progress. Press, Mixer and Assembly golems learn their own work without needing an equipment slot. See the [golem learning audit](audits/golem-learning-2026-12-12.md) for action mappings, level thresholds, server settings and persistence tests.

## What a tool keeps

Everything about an Omni-Tool is on the item: its identity, core, experience per function, invested materials, treatments, added functions and mode. Its durability, mining rules, attack and grade are worked out from those. So a tool keeps all of it in a drawer, a chest, a golem, a packed golem, an anvil and every repair. Two tools are never merged in storage. Each new tool gets its own identity when it is made or first held.

## Settings

Server config `serverconfig/mycraft-server.toml`, section `omniTool`:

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

What each material does is the item data map `data/mycraft/data_maps/item/omni_material.json`, which a datapack can extend or override:

```json
{
  "values": {
    "mycraft:bronze_ingot": {
      "material": "bronze", "color": "#c8873e", "durability": 30, "speed": 0.05, "trait": "enduring",
      "core": { "tier": 1, "incorrect_for": "minecraft:incorrect_for_iron_tool", "durability": 420, "speed": 5.5,
                "attack": 3.0, "enchantability": 15, "units": 4, "mining_level": 2 }
    },
    "mycraft:tin_ingot": { "material": "tin", "color": "#cfd8da", "durability": 10, "enchantability": 2 }
  }
}
```

`durability`, `speed` and `enchantability` are what the first unit adds. `trait` is `enduring`, `keen`, `attuned` or absent. A `core` makes the material a core: `tier` orders cores, and `incorrect_for` is the block tag the tool can't harvest. `units` is how many must be invested to reforge, and `mining_level` is the tool's Mining level needed. `color` tints the tool's head when this is its core. `material` names it, through the lang key `material.mycraft.<material>`. The built-in materials come from `MATERIALS` in `scripts/metallurgy_tooling.py`.

Treatments are the data map `data/mycraft/data_maps/item/omni_treatment.json`. Each entry names the treatment an item applies and how many of the item one level takes:

```json
{ "values": { "minecraft:redstone": { "treatment": "haste", "count": 16 } } }
```

The effects live in `OmniTreatment.Treatment`. The built-in item costs come from `TREATMENTS` in `scripts/metallurgy_tooling.py`.

## Next

* **Soulbinding.** An optional, permanent bond. The tool survives death, can't be thrown away by accident, and comes back safely from lava and the void. It is the same tool and returns exactly once, never a copy. You can unbind it or pass it on deliberately, and a golem using it with your permission doesn't trigger recovery.
* **Deployer chuck.** A possible Assembly Golem fitting could let its Omni-Tool perform a compatible tool step in a sequence. A recipe that calls for shears would still require the shearing head and spend the tool's usual wear. Test a sequence that stops just before delivery to check that each pass pays once.
* **Legendary abilities.** A Legendary tool could earn one signature ability per mastered function (for example, vein mining for Mining or felling whole trees for Woodcutting), chosen at the module.
* **More metals.** These are ideas taken from the old *Metallurgy* mod, but no part sets: each metal arrives as an investment material, a core or a treatment.
  * **Base metals.** **Damascus steel** (iron and bronze), **hepatizon** (bronze and gold) and **angmallen** (iron and gold) become alloy investments.
  * **Precious metals.** **Silver** from a new mesh makes **electrum** with gold, an enchantability investment. **Platinum** could be a diamond-tier core.
  * **Nether metals.** These become treatments. Searing already covers what **ignatius** did. **Midasium** would make the Mining skill's mineral pockets turn up more often. **Vyroxeres** would poison what it hits, and **kalendrite** would slowly mend the tool.
  * **Utility ores.** Sulfur, saltpeter, phosphorite and potash feed fertilizer and blasting. Bitumen becomes a grip treatment.
