# Ada’s trade ledgers

Working the quarry, woods, fields and workshop yourself builds persistent trade ranks that stay with you when you die. Type `/coppermine skills` to inspect all active trades together, or check `/coppermine mining`, `/coppermine harvest` and `/coppermine build` (`/coppermine craft`) individually.

## Mining (`/coppermine mining`)

Take a pickaxe to the generator or an ore vein, or pan four cobblestone in flowing water with a Fiber Mesh. Every eligible unplaced stone you mine earns **1 mark**, hand-sifting four cobble earns **2 marks**, and mining ore or ancient debris earns **3 marks**.

| Rank | Title | Marks | Pocket chance | Max dry streak | Pocket XP | Stroke XP roll |
| ---: | --- | ---: | ---: | ---: | ---: | --- |
| 1 | Prospector | 0 | 1 in 16 | 12 (first) / 21 | 7 | 1 in 3 for +2 |
| 2 | Stoneworker | 32 | 1 in 14 | 20 | 9 | 1 in 3 for +2 |
| 3 | Quarry Hand | 128 | 1 in 13 | 19 | 11 | 1 in 3 for +2 |
| 4 | Assayer | 384 | 1 in 11 | 18 | 13 | 1 in 3 for +2 |
| 5 | Master Miner | 1,024 | 1 in 10 | 17 | 15 | 1 in 3 for +3 |
| 6 | Seam Cutter | 2,304 | 1 in 9 | 16 | 17 | 1 in 3 for +3 |
| 7 | Pit Foreman | 4,608 | 1 in 8 | 15 | 19 | 1 in 3 for +3 |
| 8 | Deep Delver | 8,192 | 1 in 7 | 14 | 21 | 1 in 3 for +4 |
| 9 | Lode Master | 14,336 | 1 in 6 | 13 | 23 | 1 in 3 for +4 |
| 10 | Ironmaster | 24,576 | 1 in 5 | 12 | 25 | 1 in 3 for +4 |

Your first pocket arrives within 12 strokes. Right from **Prospector** (Rank 1), stone pockets can hold coal, andesite, flint, iron nuggets, **Create copper nuggets**, or **Create zinc nuggets** (starting at 3 coal/andesite/flint or 4 nuggets and scaling upward with rank). On Easy, from **Quarry Hand** (Rank 3) onward, raw iron, raw copper, and raw zinc join stone pockets; from **Seam Cutter** (Rank 6) onward, redstone, lapis, quartz, and gold nuggets join, with rare diamonds at **Lode Master** (Rank 9+).

See [mining profiles and tuning](mining-profiles.md) for Normal, Expert and Extreme. Their rare bonus finds pay a single item regardless of yield talents.

Hand-sifting cobble with a Fiber Mesh always delivers at least 1 andesite and 1 iron nugget, advances your pocket counter toward stream-panning mineral pockets, and from **Stoneworker** (Rank 2) onward has a `25%–65%` chance on a rinse without a pocket to pan bonus copper nuggets, zinc nuggets, flint, or coal dust.

The Mining tree's **Quarry Mastery** increases ordinary mineral pocket materials and mesh hand-sifting, including those guaranteed minerals and optional stream finds. Its bonus is `50% × mastery rank / (mastery rank + 20)`: +2.38% at rank 1, +10% at rank 5, and +25% at rank 20, on average. Fractional gains become chances of an extra item, so even a one-nugget sift benefits. **Rich Seams** adds to this bonus for pockets only. **Quarry Rhythm** remains the pickaxe-speed talent. See [skill trees](skill-trees.md) for mastery costs and prerequisites.

Pockets in ore give extra pieces of what your pick actually harvested (1 extra at Ranks 1–3, scaling to 2–3 at higher ranks). Diamond and emerald join ore pockets at **Assayer** (Rank 4). With Silk Touch you receive stone pocket supplies instead. Ultimine credits every eligible block in the vein while sharing one bonus roll per server tick.

## Harvesting (`/coppermine harvest`)

Fell grown trees, clear wild grass and foliage, or harvest ripe crops by hand, tool, right-click, or Ultimine. Logs, stems, mushroom caps, gourds (melon and pumpkin), torchflowers, chorus flowers, and ripe crops earn **2 marks**. Natural leaves, wart blocks, mangrove roots, wild grass, ferns, dead bushes, vines, sugar cane, kelp, bamboo, cactus, chorus stems, and ripe berries earn **1 mark**. Re-placed blocks and unripe crops do not award marks.

| Rank | Title | Marks | Find chance | Max dry streak | Find XP | Stroke XP roll |
| ---: | --- | ---: | ---: | ---: | ---: | --- |
| 1 | Gleaner | 0 | 1 in 14 | 10 (first) / 20 | 6 | 1 in 3 for +2 |
| 2 | Woodcutter | 32 | 1 in 13 | 19 | 8 | 1 in 3 for +2 |
| 3 | Crofter | 128 | 1 in 12 | 18 | 10 | 1 in 3 for +2 |
| 4 | Forester | 384 | 1 in 10 | 17 | 12 | 1 in 3 for +2 |
| 5 | Orchardist | 1,024 | 1 in 9 | 16 | 14 | 1 in 3 for +3 |
| 6 | Timberwright | 2,304 | 1 in 8 | 15 | 16 | 1 in 3 for +3 |
| 7 | Seedsman | 4,608 | 1 in 7 | 14 | 18 | 1 in 3 for +3 |
| 8 | Land Steward | 8,192 | 1 in 6 | 13 | 20 | 1 in 3 for +4 |
| 9 | Master Forester | 14,336 | 1 in 5 | 12 | 22 | 1 in 3 for +4 |
| 10 | Grand Steward | 24,576 | 1 in 4 | 11 | 24 | 1 in 3 for +4 |

Your first harvest find arrives within 10 harvests, awarding extra matching logs, sticks, and apples on trees; extra grain/root **and** seeds together on wheat and beetroots; extra produce on carrots, potatoes, berries, gourds, cane, kelp, and bamboo; and extra seeds, sticks, string, and wild garden starts (carrots, potatoes, beetroots, melons, pumpkins, berries, cocoa) on wild grass.

**Woodland Mastery** increases materials from timber, crop, forage and shearing finds by `40% × mastery rank / (mastery rank + 20)`, adding to Timbercraft or Field Bounty once per reward stack. That is +8% at mastery rank 5 and +20% at rank 20 on average. Fractional gains can add an item even to a one-item find. **Woodland Rhythm** remains the axe-speed talent; ordinary harvested drops, find chances, marks and XP are unchanged.

## Building & Engineering (`/coppermine build` or `/coppermine craft`)

Craft multi-part recipes, work at a Project Table, build structures and bridges, install machinery, fit workshop drawers or liners, and complete witnessed machine commissions.

- **Crafting:** Non-reversible recipes using at least two grid slots earn **1 mark** for components and building materials, **3 marks** for tools, redstone devices, containers, and Create/Copperline mechanisms, and **6 marks** for Project Table Machine Integration plans.
- **Project Table** adds **1 mark** per manual craft or **2 marks** if pinned. It improves the dividend chance by 3 steps, up to 1 in 2. Easy pays the full bench amount in the table below. Other profiles pay half that amount and check your personal shop eligibility before giving a bonus fitting. Shaping a single material into building blocks earns practice only.
- **Fittings** earn **6 marks** for a Barrel Drawer, **16** for a Packed Barrel Drawer and **8** per Crucible Core type on your first installation of each kind. A Kiln Liner still earns **10 marks**.
- **Placement** earns **1 mark** for architectural blocks and **3 marks** for workshop blocks and machines. Moving the same block type uses up reclaimed units first. Eligible structures return matching supplies up to 50% on Easy, 35% on Normal or 25% on Expert and Extreme. Each delivered reserve parcel earns **1 XP**.
- **Hand Cranking** earns **1 Builder mark** per second of active use. Reverse turns count. Both hands and all cranks share the interval. Cranking alone grants no Minecraft XP, supplies or progress toward the next dividend.
- **Machine Milestones:** Completing Coppermine’s witnessed machine trials, drawings, and compact fabrications awards **12–22 marks** once per milestone plus an immediate engineering supply dividend (and bonus XP on milestones without built-in advancement XP).

The table shows base amounts before mode and price limits. See [Building balance](building-balance.md) for examples, including the craft and placement limits.

| Rank | Title | Marks | Standard dividend | Project Table dividend | Base dividend XP | Stroke XP roll |
| ---: | --- | ---: | ---: | ---: | ---: | --- |
| 1 | Apprentice | 0 | 1 in 14 | 1 in 11 | 6 (9 at bench) | 1 in 3 for +2 |
| 2 | Joiner | 32 | 1 in 13 | 1 in 10 | 8 (12 at bench) | 1 in 3 for +2 |
| 3 | Mason | 128 | 1 in 12 | 1 in 9 | 10 (15 at bench) | 1 in 3 for +2 |
| 4 | Tinker | 384 | 1 in 10 | 1 in 7 | 12 (18 at bench) | 1 in 3 for +2 |
| 5 | Millwright | 1,024 | 1 in 9 | 1 in 6 | 14 (21 at bench) | 1 in 3 for +3 |
| 6 | Machinist | 2,304 | 1 in 8 | 1 in 5 | 16 (24 at bench) | 1 in 3 for +3 |
| 7 | Artificer | 4,608 | 1 in 7 | 1 in 4 | 18 (27 at bench) | 1 in 3 for +3 |
| 8 | Master Builder | 8,192 | 1 in 6 | 1 in 3 | 20 (30 at bench) | 1 in 3 for +4 |
| 9 | Chief Engineer | 14,336 | 1 in 5 | 1 in 2 | 22 (33 at bench) | 1 in 3 for +4 |
| 10 | Grand Architect | 24,576 | 1 in 4 | 1 in 2 | 24 (36 at bench) | 1 in 3 for +4 |

## What to do with the XP

Open the **Ada’s Supply Shelf** chapter in the quest book. Each shelf is a row of parcel icons; hover for the price, click one, then click **[Buy]**, **[×4]** or **[Stack]**. **[Stack]** buys up to a full stack of the item, or as many parcels as you can afford short of that (`/coppermine shop buy <id> stack`, or `<id> <1–64>` for a count). A locked parcel stays off the book's shelf until you unlock it, and chat says “New on Ada’s shelf: …” when it arrives (the game grants a hidden `coppermine:shop/offer/<id>` advancement, checked every five seconds; in an FTB team, a teammate's unlock shows the parcel to everyone, but only players who meet the unlock can buy it). Or open `/coppermine shop` in chat and click a shelf tab (`[Supplies & Parts]`, `[Wheels & Tools]`, `[Machines]`, `[Metals & Gems]`, or `[All]`), or buy directly with `/coppermine shop buy <id>`. All three run the same purchase: it checks the unlock, your balance and your inventory room each time. A sale plays the experience chime and a refusal plays a villager’s “no”, so you hear the result with the book open; the receipt goes to chat and the action bar. The book can’t show your balance, so each shelf page links the chat shelf, which does. These prices come out of the same XP bar you use for enchanting. Spending leaves all of your trade ranks intact.

The offers live in `data/coppermine/copperline/shop.json`. The game reads it for the command and JEI, and `scripts/quests.py build` writes the quest-book shelf from it, so the two can’t disagree.

Prices are anchored around **1 Cobblestone = 1.5 XP** (`16 × Cobblestone` for `24 XP`). Early mining earns roughly `1.25–1.75 XP` per cobble (~1:1 replacement), while an hour of single-block generator mining (~2,400 cobble across Ranks 1–6) earns roughly `5,800 XP`—enough for ~3,850 extra cobble if spent purely on rock. Four bought blocks cost 6 XP per hand sift. At Mining rank 10, pocket rewards and ordinary strokes together can return more than that cost on average. Individual rinses vary. Higher parts and mastered machines follow their recipe materials plus an assembly margin, and compact machines only unlock after you have personally fabricated your first unit at the Project Table.

**Tuning (this pass).** Deepslate and netherrack fell from 3 XP a block to 2, closer to cobble’s 1.5, since a crucible core makes both renewable. Obsidian fell from 12 to 10 a block. New: bone meal for the garden (2 XP each), fluid pipes for plumbing a Lava Well, and the Lava Well itself once you’ve built one. A shop-bought Lava Well has no core and a Solar Hearth’s heat.

### Shelf 1 · Supplies & Parts (`/coppermine shop supplies`)

| Parcel | Command ID | XP points | Available |
| --- | --- | ---: | --- |
| 2 × Bread | `supper` | 4 | Immediately |
| 8 × Torch | `torches` | 6 | Immediately |
| 4 × Andesite | `andesite` | 12 | Immediately |
| 16 × Cobblestone | `cobble` | 24 | Immediately |
| 8 × Cobbled Deepslate | `deepslate` | 16 | Mining 3 · **Quarry Hand** |
| 8 × Netherrack | `netherrack` | 16 | Mining 4 · **Assayer** or fit a **Crucible Core** |
| 4 × Obsidian | `obsidian` | 40 | Mining 6 · **Seam Cutter** or fit a **Crucible Core** |
| 8 × Bone Meal | `bone_meal` | 16 | Harvest 2 · **Woodcutter** |
| 8 × Shaft | `shaft` | 12 | Building 2 · **Joiner** |
| 4 × Cogwheel | `cogwheel` | 12 | Building 2 · **Joiner** |
| 4 × Large Cogwheel | `large_cogwheel` | 16 | Building 2 · **Joiner** |
| 2 × Andesite Casing | `casing` | 18 | Building 3 · **Mason** |
| 4 × Andesite Alloy | `alloy` | 20 | Building 3 · **Mason** |
| 8 × Create Fluid Pipe | `fluid_pipe` | 24 | Fabricate a **Lava Well** |
| 8 × Coppermine Conduit | `conduit` | 28 | Focus a Kindled **Solar Heat Receiver** |

### Shelf 2 · Wheels & Tools (`/coppermine shop tools`)

| Parcel | Command ID | XP points | Available |
| --- | --- | ---: | --- |
| 1 × Create Water Wheel | `water_wheel` | 20 | Inspect a turning Water Wheel (**Chalk on the rim**) |
| 1 × Create Large Water Wheel | `large_water_wheel` | 32 | Inspect a turning Water Wheel (**Chalk on the rim**) |
| 1 × Barrel Drawer | `drawer` | 24 | Building 4 · **Tinker** |
| 1 × Stone Crucible | `crucible` | 28 | Draw lava from a Stone Crucible |
| 1 × Create Mechanical Drill | `drill` | 48 | File **The gravel measure** |
| 1 × Create Mechanical Saw | `saw` | 48 | Harvest 3 · **Crofter** or Building 4 · **Tinker** |
| 1 × Deepslate Crucible Core | `deepslate_core` | 72 | Craft or fit a **Crucible Core** |
| 1 × Nether Crucible Core | `nether_core` | 88 | Craft or fit a **Crucible Core** |
| 1 × Obsidian Crucible Core | `obsidian_core` | 144 | Fit a **Crucible Core** and fire a **Carbon Pellet** |
| 2 × Create Crushing Wheel | `crushing_wheels` | 160 | File **The copper streak** |

### Shelf 3 · Unlocked Machines (`/coppermine shop machines`)

| Parcel | Command ID | XP points | Available |
| --- | --- | ---: | --- |
| 1 × Freight Station | `freight_station` | 64 | Fabricate a Freight Station |
| 3 × Solar Thermal Panel | `solar_panel` | 64 | Focus a Kindled **Solar Heat Receiver** |
| 1 × Cobble Crucible | `cobble_crucible` | 96 | Craft a Cobble Crucible |
| 1 × Solar Heat Receiver | `solar_receiver` | 96 | Focus a Kindled **Solar Heat Receiver** |
| 1 × Insulated Thermal Cell | `thermal_cell` | 112 | Craft an **Insulated Thermal Cell** |
| 1 × Thermal Exchanger | `thermal_exchanger` | 120 | Fabricate a Thermal Exchanger |
| 1 × Integrated Kiln | `kiln` | 128 | Fabricate an Integrated Kiln |
| 1 × Milling Column | `milling_column` | 136 | Fabricate a Milling Column |
| 1 × Compact Water Mill | `compact_mill` | 144 | Fabricate a Compact Water Mill |
| 1 × Hydraulic Washing Chamber | `washing_chamber` | 160 | Fabricate a Hydraulic Washing Chamber |
| 1 × Paired Roll Crusher | `roll_crusher` | 192 | Fabricate a Paired Roll Crusher |
| 1 × Heavy Water Mill | `heavy_mill` | 200 | Fabricate a Heavy Water Mill |
| 1 × Lava Well | `lava_well` | 224 | Fabricate a Lava Well |
| 1 × Mechanical Assembly Golem | `assembly_golem` | 240 | Craft a **Mechanical Assembly Golem** |
| 1 × Quarry Refinery | `quarry_refinery` | 256 | Fabricate a Quarry Refinery |

### Shelf 4 · Metals & Gems (`/coppermine shop materials`)

The [materials shelf](materials-shelf.md) offers ingots and sheets for all ten
metal families, plus diamonds and emeralds. Obtain each exact form once to
unlock its offer permanently: an ingot and its sheet unlock independently.
Diamonds also require a first acquisition; emeralds are available immediately.
Backpack items and stock in held or equipped Work Belts count, including
successful quest payouts into a belt. All prices are vanilla XP points and
all parcels on this shelf contain one item. The linked guide lists every
price and the compressed ProjectE reference used to balance them.

Your first hand sift pays 4 XP. Run sand through a powered Create Millstone, then crouch-use paper (or a working Omni-Tool) on that mill to file the drawing for another 12 XP and open the drill shelf. Your first crushing drawing pays 20 XP and opens the Crushing Wheel pair. Each witness pays once per player.
