# Copperline progression and acquisition audit — 12 December 2026

## Findings that matter for the current playthrough

**The next useful work is to make the existing routes visible and predictable. There is already substantially more machinery and material access than the chapter order suggests.** The pack has a viable pre-brass refinery route, pre-Nether heat and alloy routes, an underground heat route, and progressively more capable versions of the same workshop. Several of those routes are poorly exposed; some current guides describe older yields. The full recipe and quest inventories below make those distinctions inspectable.

The most consequential findings are:

1. **The Advanced Refinery quest was hidden behind lapis/brass, although neither is required to fabricate it.** The real acquisition path is the mill/roll lessons, Twin-source Refinery Works, kiln, washing chamber and exchanger. This change set corrects that card's dependencies and its outdated three-mesh/packed-input instructions. All published IDs are retained.
2. **A basic refinery's mesh replaces the metal-crushing payout; an Advanced Refinery adds one mesh payout to it.** Fitting all four advanced meshes allocates one quarter of cobble charges to each specialty. That changes gold, tin, quartz and glowstone wait times substantially. This difference now appears in the relevant guides and quest text. [Sources: basic refinery][basic] · [advanced refinery][advanced]
3. **The Advanced Refinery trades a considerable amount of source throughput for compactness and services.** Its cobble lane produces about 3.36/13.33/26.67 charges per minute at 32/128/256 RPM, against 9.52/36.36/70.59 for a continuously supplied basic Quarry Refinery. This is a source-code result, not a client benchmark. Whether that trade is intended needs an explicit decision before any balancing. [Sources: basic refinery][basic] · [advanced refinery][advanced]
4. **Solar storage was difficult to size because plain receivers always asked for the highest sustainable heat.** At baseline, adding a second charged cell could shorten a receiver's useful run by raising it from Kindled to Seething. The current change set adds a receiver heat cap, matching Hearth controls; runtime validation is owned by the main implementation task. Capacity, available discharge and desired heat must all be visible together. [Source: network solver][solar]
5. **The opening farm/golem path has a substantial clay cost and an unshown kiln prerequisite.** A Crop Pot and Tree Pot together require 39 clay balls, plus construction dirt, and both pots are consumed in the first Gardener. More growing pots must then be provided. This is a useful early investment if it is taught as one; it can feel like a detour when the quest graph presents it as an immediate homestead step. [Sources: pot recipes][crop-recipe] · [tree recipe][tree-recipe] · [Gardener plan][gardener-plan]
6. **The UI should distinguish access, installed capability and current readiness.** A visible card, a learned plan, a fitted module, sufficient materials, power, heat, fluids and output room are separate conditions. Showing them as a single “available/unavailable” state creates much of the current ambiguity. This is a design inference from the gate and machine implementations, not a claim that every screen currently has the same defect.

No broad recipe, price or throughput rebalance is included in this audit. The implemented content changes are deliberately limited to a false quest prerequisite and instructions whose current source behavior is unequivocal.

## Scope, evidence and reproducibility

The baseline is commit **`4f52bac6aaa4cbddd823b8a57274d4a3a60bab33`** in `zekenaulty/Coppermine`. Source citations in this report are pinned to that commit. The “implemented in this change set” section describes subsequent working-tree edits separately. The user’s running client, world configuration and installed JAR were not identified by this audit; a source finding does not prove that a particular save already has that code.

| Inventory | Baseline coverage |
| --- | ---: |
| Authored chapters | 9 |
| Authored quests | 108 |
| Pack-owned recipe definitions | 202 |
| Project Table integration plans | 30 |
| Ada shop offers | 40 |
| Native journal entries generated from chapters | 57 |

The 202 definitions include replacements under Create's namespace. They **do not** include every native Minecraft/Create recipe shipped by the pinned external mods. Ordinary components such as a Mechanical Arm, Mechanical Crafter, brass, and a filled Blaze Burner therefore still have external recipe dependencies. The inventories preserve tags and alternatives rather than inventing a unique bill of materials for them.

Reproduce the baseline inventory and rate workbook with:

```bash
python scripts/audit_progression.py
```

The script reads Git objects at the pinned revision, so unrelated edits in the working tree cannot contaminate the audit. It also checks missing quest links and cycles. It emits:

- [Complete inventory, raw definitions, gate mapping and probability models](progression-2026-12-12-inventory.json)
- [All 108 quest nodes, prerequisites, tasks, facts and rewards](progression-2026-12-12-quests.csv)
- [All 30 integration plans with counted ingredients and personal mastery gates](progression-2026-12-12-plans.csv)
- [All 202 recipes with outputs, chances, processing times and heat](progression-2026-12-12-recipes.csv)
- [All 40 shop offers with prices and exact unlock expressions](progression-2026-12-12-shop.csv)
- [Calculated rates across 8–256 RPM](progression-2026-12-12-rates.csv)

**Rate assumptions:** 20 TPS, loaded chunks, stable rotation, no redstone pause or overstress, sufficient input and operating fluids, and clear output. Chance values are long-run expectations. The single-fan processing parameter is assumed to be the default 150. Startup latency, transport, inventory capacity, manual work, fuel gathering and ingredient competition are excluded unless stated. At 15 TPS, a tick-based process takes roughly one third longer in wall-clock time. External datapacks or server settings can change the inputs to these calculations.

## 1. What actually unlocks what

### Starting-world assumptions

| Supported start | Available foundation | Different acquisition pressure |
| --- | --- | --- |
| Default | Ordinary terrain and Minecraft resource distribution | Natural ores, structures and animals can bypass some workshop resource-generation needs; the peaceful Overworld rule still applies |
| Sky Island | Copperline homestead, renewing cobble, crops, saplings, Springs and starter supplies | Space and careful stock preservation matter; use closed resource loops or the Wilds for terrain-dependent supplies |
| Stone Block | The same homestead in a lit hall, surrounded by layered stone | Natural stone/deepslate access is easier; panels need a real open-sky path, while a Hearth works underground |
| Ocean World | The same homestead on an island over an ocean/sand floor | Water and sand are accessible; dry build space and terrain-specific supplies remain practical constraints |
| Copperline Hub | Protected shared arrival plaza, then a team/personal home in one of the three home-world types | Team membership and the permanent home choice matter; a shared quest reward is not personal fabrication knowledge |

The three current non-default starts use the same latest homestead design. It has real wheat/cane, saplings, tools, a safe generator, a furnace and ordinary supplies; it does **not** start with Crop/Tree Pots. Hub homes are separated by 4,096-block plot spacing. Nether and End generation are normal. The Wild Gate costs four obsidian, four gold and a compass and provides access to the ordinary-terrain Wilds with hostile mobs at the selected difficulty. Overworld/home worlds suppress spontaneous hostile spawning, so hostile-drop assumptions should be tested in the appropriate dimension. [Sources: current start guide][starts] · [start builder][start-builder]

Older staged demonstration maps, including Last Siding evidence, are useful teaching and regression fixtures but are not identical to every current new-world preset. Their supplied parts, route landmarks and portal landings must not silently enter a bill of materials for a fresh homestead. Likewise, this audit has no evidence about which optional cards or personal facts the user's existing save already holds.

### Four distinct kinds of progression

| Layer | What it changes | What it does not prove |
| --- | --- | --- |
| FTB quest dependencies | Which authored cards are startable/readable; party-facing order | That the server has granted a fabrication lesson to every player |
| Advancement facts and `FabricationKnowledge` | Personal, persistent integration-plan knowledge; real witnessed work | That all ingredients, fluids or machine capabilities are present |
| Recipe and equipment requirements | Whether the available station can execute a recipe | That its output can leave or the input is stocked |
| Shop unlocks | Which parcels a particular player may buy with vanilla XP points | A new first-time machine route when the parcel is gated behind making that machine |

The quest compiler emits hidden-until-startable cards. The journal derives its entries from facts, rather than interpreting the chapter dependency graph as a machine lock. Integration plans are a custom recipe type queried by the Project Table; their mastery conditions are checked server-side, including shared/pinned crafting. Learned knowledge can be recovered from genuine existing fabrication receipts on upgraded saves. [Sources: quest compiler][quests] · [integration implementation][integration]

The narrative **Age II** is earned from the kiln and survey. It governs the freight/press commission sequence. It is not a blanket prohibition on every Create machine: the code explicitly allows prototyping the press before the corresponding commission. Many Copperline items, including base solar hardware and the Mechanical Assembly Golem, use ordinary shaped recipes. Treating chapter order as a universal technology tree would therefore misdescribe the pack. [Sources: progression events][copperline] · [assembly recipe][assembly-recipe] · [solar panel recipe][panel-recipe]

### Witnesses that commonly look like missing unlocks

| Lesson | Work that must actually happen | How the player records it |
| --- | --- | --- |
| Kiln | The prescribed four-stone furnace/hopper demonstration | Follow the kiln inspection task; placing finished stone alone is insufficient |
| Quarry milling | Sand becomes gravel in a native Create Millstone | Inspect that Millstone with paper or the usable Omni inspector |
| Quarry rolls | Ordinary gravel is processed in a native opposing Crushing Wheel pair | Inspect either wheel; possession of fines alone does not substitute |
| Water fan | A real water-fan wash of dry metal fines or a dry pile on a Depot | Inspect the processed Depot; a belt process does not sign that Depot's plate |
| Lava fan | Sand becomes glass on a Depot under a lava fan | Inspect that Depot |
| First water wheel | A native wheel is driven by real water flow | Copper-ingot or Omni inspection; backdriven/lava arrangements do not count |
| Geared/heavy line | The required real-water-wheel network reaches the prescribed 256 RPM witness | Inspect a speedometer/stressometer; compact motors and unrelated generators do not replace the native demonstration |
| Solar array | A real receiver or Hearth reaches Kindled | Earn the personal solar fact; a panel item alone is insufficient |
| Golemwork | Fabricate the first Gardener Golem | Enables Mixer, Press and Artisan integration plans |

The mill/roll and fan lessons are intentionally demonstration gates. Clear quest wording and an inspector that says **what was observed and what is still missing** are preferable to weakening those gates. [Sources: quarry commission][refiner-witness] · [fan commission][fan-witness] · [hydraulic commission][hydraulic-witness] · [integration knowledge][integration]

### The safe opening route

```mermaid
flowchart TD
    start["Wood, crops, water and renewing cobble"] --> mesh["Fiber Mesh and hand sifting"]
    start --> hammer["Hammer, compost and loam"]
    mesh --> alloy["Andesite and iron nuggets"]
    alloy --> mill["First Millstone and rotation"]
    mill --> gravel["Mill sand into gravel; record lesson"]
    mill --> fines["Mill gravel; collect nine iron fines"]
    fines --> wheels["Claim the first Crushing Wheel pair"]
    wheels --> rolls["Crush gravel; record roll lesson"]
    rolls --> metals["Copper, iron, zinc, clay and coal dust"]
    hammer --> dirt["Renewable dirt"]
    dirt --> clay["Mill dirt for clay dust"]
    clay --> pots["Fire clay and make pots"]
```

The Assay Office's wheel reward is a deliberate bootstrap: the first pair does not require an already established large Mechanical Crafter array. Additional pairs are sold only after the roll lesson, or can later be made through Create's normal route. The reward is team-scoped; a multiplayer group should understand who claims it and where it goes. [Sources: reward catalog][rewards] · [Assay chapter][assay-chapter] · [shop catalog][shop]

### Compact refinery acquisition, including the corrected card path

```mermaid
flowchart TD
    mill["Mill lesson"] --> column["Milling Column drawing"]
    mill --> refinery["Quarry Refinery drawing"]
    rolls["Roll lesson"] --> crusher["Paired Roll Crusher"]
    crusher --> refinery
    lava["Cobble Crucibles and Deepslate Core"] --> works["Twin-source Refinery Works"]
    refinery --> works
    crusher --> works
    wash["Water-fan lesson"] --> chamber["Hydraulic Washing Chamber"]
    blast["Lava-fan lesson"] --> exchanger["Thermal Exchanger"]
    kiln["Kiln lesson"] --> exchanger
    kiln --> integrated["Integrated Kiln"]
    works --> advanced["Advanced Refinery"]
    chamber --> advanced
    exchanger --> advanced
    integrated --> advanced
    table["Project Table"] --> advanced
```

**No brass, lapis or solar heat is required on this path.** The ingredients still have real acquisition costs. In particular the works contains two Cobble Crucibles, a Deepslate Core, a Gearbox, an additional Paired Roll Crusher and a Quarry Refinery; the latter already contains its own crusher. The five constituent machines in the final plan must not be mistaken for the entire expanded bill of materials. [Sources: works plan][works-plan] · [Advanced Refinery plan][advanced-plan]

### Freight remains a related, separate branch

```mermaid
flowchart TD
    origin["Read the origin"] --> survey["Survey the route"]
    kiln["Witness the kiln"] --> age["Age II"]
    survey --> age
    age --> press["Press commission"]
    press --> tuned["Tune the station"]
    tuned --> fares["Claim two initial redstone fares"]
    tuned --> delivery["Send a delivery"]
    fares --> delivery
    delivery --> return["Complete return freight"]
    return --> station["Portable freight-station drawing"]
    return --> passenger["Passenger service"]
```

Initial redstone fares are already supplied after tuning; quarry redstone is the sustainable route. A player can build a substantial workshop without finishing this narrative branch. That is a useful freedom, but the book should explain it instead of letting players infer that missing route paperwork locks all later machinery. [Sources: Resonance chapter][resonance-chapter] · [progression events][copperline] · [rewards][rewards]

## 2. Quest coverage and missing connective tissue

| Chapter | Nodes | What it teaches | Smoothing needed |
| --- | ---: | --- | --- |
| Homestead | 10 | Hammer, soil, crops, pots, Gardener | Make the clay investment and kiln prerequisite visible; acknowledge different starts |
| Fieldwork | 16 | Table, kiln, survey, Age II | Clarify which are workshop lessons and which are route-story milestones |
| Resonance | 13 | Press commission, tuning, freight, passengers | Separate a working prototype from the recorded commission |
| Postmarks | 4 | Optional investigative/world signals | Keep optional status clear; avoid suggesting these gate materials |
| Assay | 7 | Dry/wet samples, first wheels, dispatch | Surface the first-wheel reward while players are planning a refinery |
| Hydraulics | 10 | Native water demonstrations and compressed mills | Show total SU capacity versus chosen RPM, and when sealed operation begins |
| Fanworks | 4 | Two Depot demonstrations and compact services | Explicitly distinguish Depot evidence from belt processing; link both lessons from the advanced route |
| Quarryworks | 27 | Sources, basic/advanced refining, meshes, carbon, heat, compressed tiers | The main overloaded chapter; use resource routes and separate “first capability” from compression tiers |
| Toolmaking | 17 | Omni growth, bronze/module, investment, treatments, golems | Add mechanical-module/grid installation and make function-specific growth visible |

The complete node graph is in the quest CSV and JSON. The baseline authored graph has no missing references or cycles. That is a syntactic finding; it does not establish that every survival route is cheap, well signposted or available in every world. [Source: authored chapters][chapters]

The most significant remaining display/runtime mismatches are:

- **Gardener:** the Homestead card follows pots and timber, while the actual plan needs the kiln lesson. Link or display that lesson without requiring the player to infer it from a locked integration result.
- **Lava Well:** the card follows the Cobble Crucible, while fabrication also needs kiln knowledge and a supported heat block. Show both conditions and the two valid heat-source routes.
- **Assembly Golem:** its Toolmaking card sits behind golemwork, but its ordinary shaped recipe has no `golemwork` requirement. Decide whether the story should present it as an independent precision-machine route or whether a real gate was intended; do not silently add a gate to established saves.
- **Mechanical Crafting Module:** the feature has documentation and code but no comparable guided installation path. Installing a module is insufficient until enough Mechanical Crafters are fed into the refinery for a square grid.
- **Compression quests:** most higher-tier recipes depend on the original solar or hydraulic lesson, not on completing every intermediate card. Recipes naturally require lower-tier hardware, which is different from a new mastery requirement.

These findings follow the authored `requires` arrays and actual integration JSON. They are design inconsistencies to resolve, not proof that the underlying server incorrectly enforces its existing rules. [Sources: integration recipes][integration-dir] · [Homestead][homestead-chapter] · [Quarryworks][quarry-chapter] · [Toolmaking][toolmaking-chapter]

## 3. Every integration plan, grouped by its real gate

Counted ingredients, exact IDs and receipt facts are preserved in the plans CSV. This table is the human-readable gate index; recipes in a row share the listed mastery, not necessarily all material prerequisites.

| Personal mastery | Integration plans | Additional requirement that is easy to overlook |
| --- | --- | --- |
| Kiln | Integrated Kiln; Kiln Liner; Gardener Golem; Lava Well | Gardener consumes Crop Pot + Tree Pot; Well consumes a Cobble Crucible and a supported heat source |
| Return freight | Freight Station | A successful return journey, not just sending a first parcel |
| Geared line | Compact, Advanced Compact, Industrial Compact Water Mill | Higher tiers consume four of the preceding tier plus fittings |
| Heavy line | Heavy, Advanced Heavy, Industrial Heavy Water Mill | The heavy native-water demonstration; four lower-tier mills per upgrade |
| Water fan | Hydraulic Washing Chamber | Four Encased Fans, Depot, tank, glass and pipes |
| Kiln + lava fan | Thermal Exchanger | Existing kiln demonstration plus real sand-to-glass fan evidence |
| Quarry mill | Milling Column | Three Millstones, two chutes, casing |
| Quarry rolls | Paired Roll Crusher | Two actual Crushing Wheels, chute, gearbox, casing |
| Quarry mill + quarry rolls | Quarry Refinery; Twin-source Refinery Works | Refinery contains two Millstones and a crusher; works includes another crusher and two sources |
| Water fan + lava fan | Advanced Refinery | The final plan's five constituent machines carry their own earlier lesson/material requirements |
| Solar array | Concentrated/Radiant/Master Panel; Reinforced/Industrial/Master Cell; Concentrated/Radiant/Master Hearth | Nine compression recipes; first base hardware uses ordinary crafting |
| Golemwork | Mixer Golem; Press Golem; Artisan Golem | First Gardener teaches mastery; Artisan consumes the three workshop golem types |

The `press` mastery enum exists but none of these 30 baseline plans currently requires it directly. Its existence should not be used to invent a hidden blanket press gate. [Sources: integration implementation][integration] · [all authored plans][integration-dir]

Packed-content rules also differ by plan. Ordinary integration generally refuses stock-bearing components to prevent loss. The Advanced Refinery explicitly migrates packed Project Table and Integrated Kiln contents. Thermal compression carries charge. Lava Well assembly carries the source's fitted core and records the heat type. A universal “empty every machine before any upgrade” instruction is therefore inaccurate. [Sources: integration implementation][integration] · [refinery migration][upgrade]

## 4. Resource routes, output semantics and circular dependencies

### Material flow around the user's next milestones

```mermaid
flowchart TD
    cobble["Renewable cobble"] --> sand["Mill to sand"]
    sand --> gravel["Mill to gravel"]
    gravel --> metals["Crush: iron, copper and zinc fines"]
    metals --> wash["Wash and fire: double metal yield"]
    gravel --> fiber["Fiber weave: quartz chips"]
    gravel --> copper["Copper weave: luminous grit and gold"]
    gravel --> iron["Iron weave: tin fines"]
    copper --> core["Glowstone Core"]
    wash --> heat["Panels and receiver, or Solar Hearth"]
    core --> heat
    heat --> alloys["Brass and bronze"]
    iron --> alloys
    fiber --> brassmesh["Brass weave"]
    alloys --> brassmesh
    brassmesh --> lapis["Lapis and amethyst"]
    lapis --> compression["Compressed heat hardware"]
```

The diagram shows logical resource transformations. In a **basic** refinery each selected weave is an alternative to normal crushing; in an **advanced** refinery normal crushing and one weave happen together. The latter is not four specialty operations per source charge. [Sources: basic refinery][basic] · [advanced refinery][advanced] · [sifting definitions][sifting-dir]

| Resource | Source or conversion | Acquisition implication |
| --- | --- | --- |
| Andesite, first iron | Hand-sift 4 cobble for 1 andesite + 1 iron nugget | Deterministic starter route; mining/panning skill can add bonuses |
| Iron, copper, zinc | Crush one gravel for one fine of each | Bare basic full line or advanced base payout; wash before firing to double |
| Gold | Copper Mesh: 30% one gold fine; crushed sand: 15%; netherrack routes also exist | Random early bottleneck; separate a guaranteed luminous product from its gold byproduct |
| Tin | Iron Mesh: one tin fine per matching weave charge | Bronze requires heat as well as this metal; four advanced weaves divide tin duty |
| Quartz | Four chips per quartz; Fiber guarantees one chip per matching charge | Four basic Fiber charges per quartz; sixteen total charges on an all-four advanced line |
| Glowstone | Four luminous grit per dust; Copper guarantees one grit per matching charge | First Core uses four dust: sixteen Copper charges |
| Lapis | Four concentrates per lapis; Brass pays one plus an independent 20% extra | Average 3.33 matching charges per lapis; batches and random extra change the first item |
| Redstone | Deepslate crushing: one grit + 20% extra; four grit per quarry redstone | Average 0.3 redstone-equivalent per deepslate; deepslate can be pressed without heat |
| Clay | Bare gravel crushing: one dust + 5% clay ball; four dust per ball; sand crushing: one ball | Sand crushing is the direct pottery route once wheels are available |
| Coal | Gravel milling: 18.75% dust; crushing: 70%; eight dust per coal | Crushing yields 3.73 times as much dust per input; milling guarantees flint |
| Diamond | 8 dust + flint → pellet; fire it; 8 fired pellets + quartz → heated compacting | 64 dust + 8 flint + quartz, plus smelting fuel/heat; no input diamond |
| Bronze | Heated mix: 3 copper + tin → 4 bronze | Tin source and Kindled heat; no brass prerequisite |
| Rose gold | Heated mix: 3 gold + copper → 4 rose gold | Gold supply dominates before sustained Copper-weave output |
| Steel | Superheated mix: iron + 2 carbon flux → steel | Seething heat is a distinct milestone; more iron alone does not unlock it |
| Obsidian | Unheated compacting of 1,000 mB water + 1,000 mB lava; or heated magma then washing | A first Obsidian Core is an accelerator, not the first source of obsidian |
| Netherrack | Unheated lava compacting, or heated cobble/redstone/coal-dust route | Does not universally require entering the Nether |
| Blaze materials and wart | Pack mixing/compacting recipes, with catalysts/spores and heat | Audit the actual ingredient tags; neither a generic “all Nether-only” claim nor “everything is free” is accurate |

All quantities in this table come from the pinned recipe inventory, except the hand-sifting action, which is code-driven. [Sources: hand sifting][hand] · [Create gravel milling override][gravel-mill] · [gravel crushing override][gravel-crush] · [pack recipes][recipe-dir]

### Apparent cycles, and the real exits

| Apparent cycle | Actual exit at baseline | Remaining clarity issue |
| --- | --- | --- |
| “Need brass crafters to make the first wheels; need wheels to get zinc for brass” | The Assay reward issues a first pair after genuine milling and nine fines | The reward needs a prominent connection to the quarry route |
| “Need brass for a Brass Mesh; need a mesh for brass heat” | Copper Mesh supplies glowstone; the first Hearth needs no brass | Show Copper → Core → Hearth → brass directly |
| “Need lapis to reach Advanced Refinery” | Final refinery and constituents do not consume lapis/brass | False quest dependency corrected in this change set |
| “Need a Nether core to get netherrack for the core” | Pack compacting recipes or natural Nether materials supply the starter netherrack | A core is a renewable source upgrade, not its own bootstrap |
| “Need an Obsidian Core to get obsidian for the core” | Water/lava compacting or heated magma/washing precedes the diamond/brass core | Explain the cheap first block versus the sustained source |
| “Need solar sunlight in Stone Block to make first brass” | A Glowstone Core Hearth generates constant heat under a roof | Show Hearth as a peer first-heat route |
| “Need hostile Overworld mobs for useful XP” | Mining, harvesting and building award vanilla XP through their own events | Explain the peaceful Overworld and the Wilds; do not price shop access by mob-farm assumptions |

The checked authored quest graph is acyclic. Recipe reversals such as ingot/block packing intentionally form cycles in a raw recipe graph; cycle detection alone cannot label them exploits or deadlocks. A full resource-solvability proof would need the loaded native recipe registry, loot tables, starting inventory, world generation and human action model. This audit identifies concrete reachable exits in the relevant pack-owned routes, rather than claiming such a proof. [Sources: reward catalog][rewards] · [world starts][starts] · [recipes][recipe-dir] · [MiningSkill][mining]

## 5. Throughput and acquisition rates

### The four numbers worth putting directly in the machine UI

For each active operation, show **expected output per minute, actual recent output, current limiting condition, and time to the next useful batch**. The expected number should come from the same recipe/machine calculations as execution. For example, “Copper: 1.5 ingots/min; next two-ingot batch in about 70 s; source limited” conveys more than several unrelated progress bars. This is a design proposal; actual recent output needs a bounded counter and a clearly defined time window.

The baseline formulas explain why an “advanced” block can feel slower even when its larger progress bars appear active.

### Refinery scheduler correction

The original measurements below identified a 62–65% compaction penalty. The corrected Advanced Refinery charges the sum of stage latencies for the first rock, then the maximum stage latency for each completed rock. Normalized progress carries across ticks, speed changes, packing and reload. The source slows to 85% of the component line by default. The integrated plant trades 15% of its steady capacity for automatic feeding, a shared drawer and its finishing stages.

The drill stage takes 2,048/RPM ticks for cobble and 3,072/RPM for deepslate. Each 250-duration mill takes one admission tick plus `ceil(250 / clamp(floor(RPM / 16), 1, 512))` working ticks. The single-item wheels take 12 processing ticks and one ejection tick at this recipe duration. A Twin-source Refinery Works is the intermediate fabrication item for those parts. It has no separate ticking machine.

| RPM | Native quarry cobble/min | Old advanced cobble/min | Current advanced cobble/min | Current advanced deepslate/min | First advanced cobble, powered ticks |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 32 | 9.52 | 3.36 | 8.10 | 10.63 | 388 |
| 128 | 36.36 | 13.33 | 30.91 | 42.50 | 112 |
| 256 | 70.59 | 26.67 | 60.00 | 78.46 | 65 |

In a dedicated NeoForge GameTest world, adjacent creative motors drove a continuously fed full Quarry Refinery and a wet Advanced Refinery at the same speed. The test drained native outputs, kept the advanced drawer unconstrained, and counted guaranteed copper fines. In 2,400 ticks after warm-up the native/advanced charge counts were **19/16 at 32**, **73/61 at 128**, and **141/120 at 256 RPM**. First native payouts arrived at ticks 265, 79 and 47; first advanced payouts arrived at 388, 112 and 65. A powered migration test resumed a half-finished old serial charge, applied the redstone brake and preserved the fractional remainder, outputs and fitted core through packing.

With six installed cores, a Brass Mesh, both fluid reservoirs and the finishing line enabled, the 256 RPM plant completed **1,760 cobble charges in 1,100 ticks**. The shared drawer gained **470 amethyst shards and 390 finished iron ingots** in that window. That was 8.55 shards per game-second in this random sample. The expected rate is 8.0. The input rate corresponds to 391.1 iron ingot equivalents at two ingots per nine fines, with the remainder carried in intermediate stock. Create reported **475,136 SU**.

Two repeats each completed 1,760 charges and delivered 390 iron ingots. Their amethyst yields were **430 shards (7.82/s)** and **441 shards (8.02/s)**. The last repeat ran with all 408 required GameTests passing.

At 256 RPM one base line generates 60 each of iron, copper and zinc fines per minute. At nine fines per pile and two washed ingots per pile, that is 13.33 ingot equivalents per minute **of each metal** before output constraints. The native quarry takes 6,144 SU at that speed. The two self-supplying lanes and finishing tools in the advanced plant take 14,848 SU. Each additional drive credit adds that same base workload. The gameplay rates and socket costs are in the [refinery guide](../advanced-refinery.md#refinery-drive).

### Brass workshop production orders

A player can set a personal stock target and protect drawer supplies as soon as they own a crafting golem and table. Coordinating several recipes from the station costs a Precision Mechanism, two Redstone Links, a Brass Casing and an Electron Tube. A table can use the module with its first worker. Upgrading to an Advanced Refinery opens four worker positions and carries the order book with it.

In a disposable survival client, a press with two iron sheets already in stock made one more to reach its personal target of three. A separate station order placed through JEI consumed four of 70 iron ingots to keep four sheets in stock with 64 ingots protected. These checks verify payment and stopping behavior. The rate of production still depends on the workers, recipes and installed equipment. See the [workshop production guide](../workshop-production.md).

### Historical rock and refinery source rates before the correction

| Process, continuously running | 32 RPM | 64 RPM | 128 RPM | 256 RPM |
| --- | ---: | ---: | ---: | ---: |
| Cobble Crucible: cobble/min | 18.75 | 37.50 | 75.00 | 150.00 |
| Cobble Crucible: deepslate/min | 12.50 | 25.00 | 50.00 | 100.00 |
| Cobble Crucible: netherrack/min | 37.50 | 75.00 | 150.00 | 300.00 |
| Cobble Crucible: obsidian/min | 4.69 | 9.38 | 18.75 | 37.50 |
| Basic Quarry Refinery: full-line charges/min | 9.52 | 18.75 | 36.36 | 70.59 |
| Advanced Refinery: cobble charges/min | 3.36 | 6.70 | 13.33 | 26.67 |
| Advanced Refinery: deepslate charges/min | 6.19 | 12.37 | 24.49 | 48.00 |

Crucible work is 2,048/3,072/1,024/8,192 RPM-ticks for cobble/deepslate/nether/obsidian; it retains work remainder. The basic refinery pipelines its mills. A 250-time mill stage takes `1 + ceil(250 / clamp(floor(RPM/16), 1, 512))` ticks, including admission. Its single-item roll stage does not become the limiting stage at these speeds. [Sources: core constants][cores] · [Cobble Crucible][crucible] · [basic refinery][basic] · [Milling Column][column]

The advanced cobble lane instead sums source drilling plus both milling operations and crushing: `2048 + 3 × 250 × 12.5 = 11,423` work. The deepslate lane uses `3072 + 250 × 12.5 = 6,197`. Each source resets work to zero on completion, giving `ceil(work / RPM)` ticks per charge. It does not preserve the internal pipeline's steady-state throughput. This is the basis of the 2.6–2.8-fold same-RPM difference. [Source: advanced source scheduler][advanced]

**Recommendation:** first decide whether integration is meant to preserve paid machinery throughput or explicitly purchase compactness and convenience at a rate discount. If preserving throughput is the intended rule, model internal stages or derive capacity from their bottleneck; do not multiply rates until storage, washing, heat and stress are accounted for. Existing working machines and saves should retain all in-flight stock during any eventual scheduler change.

### Historical product rates before the correction

These are long-run product equivalents, assuming all four meshes are fitted and wash/heat output is unconstrained. All base iron/copper/zinc production is retained.

| Output per minute | 32 RPM | 128 RPM | 256 RPM |
| --- | ---: | ---: | ---: |
| Each of iron, copper and zinc ingots | 0.75 | 2.96 | 5.93 |
| Quartz | 0.21 | 0.83 | 1.67 |
| Glowstone dust | 0.21 | 0.83 | 1.67 |
| Lapis | 0.25 | 1.00 | 2.00 |
| Tin ingots | 0.19 | 0.74 | 1.48 |
| Gold ingots | 0.06 | 0.22 | 0.44 |
| Coal dust | 2.56 | 10.17 | 20.33 |
| Flint | 0.55 | 2.17 | 4.33 |
| Clay-ball equivalents | 1.01 | 4.00 | 8.00 |
| Redstone equivalents, independent deepslate lane | 1.86 | 7.35 | 14.40 |

For a single fitted Copper Mesh, multiply the gold and glowstone rows by four. For a single fitted Iron Mesh, multiply tin by four. Base metal output does not change. Quartz/lapis/gold/tin conversions require whole batch sizes, so fractional rates are not fractional items physically emitted each minute. [Sources: source scheduler][advanced] · [mesh recipes][sifting-dir] · [packing/washing recipes][recipe-dir]

A concrete early-play consequence: at 32 RPM the advanced cobble lane needs **160.65 seconds to generate nine guaranteed copper fines**, before washing, packing and heat handling. A first Hearth's direct 23-copper cost needs twelve two-ingot batches from an empty copper store, or 108 source charges: **32.13 minutes of source time** on that advanced line at 32 RPM, versus **11.34 minutes** on a bare basic line. At 256 RPM, the advanced source portion is **4.05 minutes**. This is a lower bound on the copper-production portion, not a promise for the complete build; glowstone, glass, existing stock, power upgrades and manual work change the actual session.

### Chance products: expectations and useful bounds

| Target, starting from no relevant stock | Expected matching inputs | 5th–95th percentile input range | What is excluded |
| --- | ---: | ---: | --- |
| Five gold fines, enough to wash/smelt into one ingot plus a spare nugget | 16.67 Copper-weave charges | 8–28 | Wash/smelt handling |
| Nine gold fines, first automatic two-ingot pile batch | 30 Copper-weave charges | 18–45 | Packing/wash/heat |
| 64 coal dust through crushing | 91.43 gravel | 82–102 | Flint, quartz and fuel |
| 64 coal dust through milling | 341.33 gravel | 281–407 | Quartz and fuel; flint is already guaranteed |
| Both 64 dust and 8 flint through crushing | 97.98 gravel | 83–129 | Quartz, pellet-smelting fuel and heated press |

These are exact independent-Bernoulli stopping models, reproduced by the audit script. They are **central 90% input ranges, not guaranteed lower and upper bounds**. There is no finite worst-case count for an unbounded random drop. Gold values count charges actually assigned to Copper; a four-mesh advanced line needs approximately four times as many total cobble charges, with a small starting-phase difference.

For the first automatic gold batch, that is about **120 total advanced charges on average**: 35.7 minutes at 32 RPM or 4.5 minutes at 256 RPM, before the final handling stages. Removing the other meshes while stocking gold quarters that source wait. The clear opportunity is an explicit mesh-duty control or request-aware selector, while preserving the current all-mesh cycling option. Such a control must show the trade: prioritizing gold also prioritizes Copper's glowstone output and temporarily deprioritizes tin/quartz/lapis.

Eight milled gravel guarantee the eight flint for a diamond and average 1.5 coal dust. Crushing for the remaining dust then takes 89.29 additional inputs on average, for about 97.29 total aggregate inputs. That barely changes the mean relative to pure crushing, but reduces flint-related long-tail frustration. It also supplies fewer crushed-metal byproducts. Smelting the eight pellets with coal requires one additional coal, or eight more dust if that is the fuel source; a lava-fan route avoids that dust-as-fuel expense. [Sources: gravel overrides][gravel-mill] · [crushing][gravel-crush] · [carbon recipes][recipe-dir]

### Washing, heat and batch granularity

The standalone washing chamber reproduces four-fan exposure. At default fan time 150, the required exposure is `150 × (1 + floor((batch − 1)/16)) + 3`, reduced by four each running tick. Higher RPM does not shorten this chamber's processing exposure.

| Input batch | Processing exposure | Time at 20 TPS |
| --- | ---: | ---: |
| 1–16 items | 39 ticks | 1.95 s |
| 17–32 items | 76 ticks | 3.80 s |
| 33–48 items | 114 ticks | 5.70 s |
| 49–64 items | 151 ticks | 7.55 s |

Pack fines before washing when routing permits: one pile represents nine fines, and one dry pile becomes two washed piles. Large batches and compressed inputs make an enormous difference; a per-item visual animation is a poor proxy for actual output. Transport and output clearance remain additional constraints. [Source: washing chamber][washer]

The advanced washer is different: it handles one packed pile with the four-fan amount scaled by RPM. At 32 RPM that is 39 exposure ticks plus a separate admission tick; at 128 RPM it is ten plus admission. Its integrated 32-slot heat bay scales a single-fan charge by `32 / RPM`: 153 heat ticks at 32 RPM, 39 at 128, 20 at 256, plus admission and output handling. Late arrivals can restart the early part of a charge. Do not describe all compact fan machinery with one shared “RPM has no effect” tooltip. [Source: advanced washer and kiln scheduler][advanced]

### Stress and power are part of the rate

| Source, configured at a suitable output RPM | Default total capacity |
| --- | ---: |
| Compact Water Mill | 1,024 SU |
| Heavy Water Mill | 2,048 SU |
| Advanced Compact / Heavy | 4,096 / 8,192 SU |
| Industrial Compact / Heavy | 16,384 / 32,768 SU |

A basic Quarry Refinery uses 24 SU/RPM; its separate Cobble Crucible adds four. Together they fit a 1,024-SU compact source at 32 RPM: 896 SU. The advanced refinery uses 58 SU/RPM at default constituent impacts, before installed crafters or attached golems. That is 1,856 SU at 32 RPM and 14,848 at 256. Increasing output RPM spends the same generator's fixed SU capacity faster; it does not increase its total capacity. Advanced and Industrial mills are sealed and do not require external flowing water. [Sources: water mill tiers][mill-tiers] · [mill implementation][mill] · [basic refinery][basic] · [advanced refinery][advanced]

A 256-RPM advanced refinery plus several golems and crafters therefore needs a budget, not just an RPM target. Show the remaining SU and identify installed but idle crafters that still contribute stress, rather than letting players discover the cost only through a stalled network.

## 6. Heat, solar acquisition and the next unlocks

### Two valid first-heat routes

| Direct hardware only | Materials before external press/mixer/basin infrastructure |
| --- | --- |
| Nine panels + receiver + one batch of eight conduits | 14 copper-ingot equivalents, 5 iron, 3 zinc, 10 andesite alloy, 10 glass, 2 smooth stone/brick blocks, 1 furnace or Stone Crucible |
| Same setup + one cell | 26 copper, 5 iron, 3 zinc, 11 andesite alloy, 10 glass, 6 masonry, furnace/crucible |
| One base Solar Hearth | 23 copper, 4 iron, 2 zinc, 5 andesite alloy, 8 glass, 4 glowstone dust, 6 masonry, furnace/crucible |

Copper sheets count as copper-ingot equivalents in this table. The eight-conduit batch includes spare conduit if the layout needs fewer. Base alloy costs are not recursively expanded into native Minecraft/Create ingredients. Every base heat component uses ordinary crafting; higher compression tiers require the personal solar lesson. [Sources: panel recipe][panel-recipe] · [receiver recipe][receiver-recipe] · [cell recipe][cell-recipe] · [conduit recipe][conduit-recipe] · [Hearth recipe][hearth-recipe] · [Core recipe][core-recipe]

Nine unobstructed base panels supply 9 kW at full sun, enough for one Kindled receiver. A Hearth supplies 10 kW constantly, includes storage and emission, and needs no sky. The Hearth has a higher copper/glowstone cost but a lower alloy/glass requirement than the nine-panel-plus-cell example. Which feels preferable depends on the world's light, material bottlenecks and intended fantasy; neither route should be hidden behind the other. [Source: network solver][solar]

### Solar and heat progression

```mermaid
flowchart TD
    metal["Copper, iron, zinc, alloy and glass"] --> outdoor["Panels and receiver"]
    metal --> hearth["Base Solar Hearth"]
    glow["Copper weave to Glowstone Core"] --> hearth
    outdoor --> kindled["Kindled: 9 kW"]
    hearth --> kindled
    kindled --> alloys["Brass, bronze and heated recipes"]
    kindled --> lesson["Solar array lesson"]
    lesson --> compressed["Compressed panels, cells and Hearths"]
    alloys --> lapis["Brass Mesh and lapis"]
    lapis --> compressed
    compressed --> seething["Seething: 24 kW"]
    seething --> steel["Steel and superheated work"]
```

| Heat level | Demand per active receiver | Full-sun base-panel equivalents |
| --- | ---: | ---: |
| Smouldering | 3 kW | 3 |
| Kindled | 9 kW | 9 |
| Seething | 24 kW | 24 |

Solar output follows the world sun angle, then rain/thunder modifiers, and checks sky access at each panel. Midday rain's 0.35 factor requires at least 26 panel-equivalents for a 9-kW load; thunder's 0.15 factor requires 60. The apparent nominal panel count alone is therefore not a reliable heat guarantee. [Source: solar factor and solver][solar]

| Family | Base | Tier 2 | Tier 3 | Tier 4 |
| --- | ---: | ---: | ---: | ---: |
| Panel generation, full sun | 1 kW | 4 kW | 16 kW | 64 kW |
| Cell stored energy | 1.8 MJ | 9 MJ | 45 MJ | 225 MJ |
| Cell maximum discharge | 12 kW | 60 kW | 300 kW | 1,500 kW |
| Hearth constant generation | 10 kW | 40 kW | 160 kW | 640 kW |
| Hearth stored energy | 1.8 MJ | 7.2 MJ | 28.8 MJ | 115.2 MJ |

Panel compression consumes four of the preceding tier; cell compression consumes five; Hearth compression consumes four. Stored heat survives mining and thermal compression. Larger cells do not themselves generate the energy that must fill them. [Sources: solar solver][solar] · [thermal stores][cell] · [integration recipes][integration-dir]

### Why the receiver heat-cap fix matters

At baseline the solver tries Seething before Kindled and counts available cell discharge when deciding what the network can support. With no sunlight:

- One full base cell cannot supply 24 kW, so one plain receiver uses Kindled and lasts about 200 seconds.
- Two full cells can supply 24 kW, so it uses Seething and their combined 3.6 MJ lasts about 150 seconds.
- Three full cells can spend 5.4 MJ at 24 kW for about 225 seconds. A deliberate 9-kW cap would instead support about 600 seconds.

These are ideal energy budgets; the half-second solver step and end-of-charge transition add small discrete effects. The baseline standby loss applies on the idle/equal-flow branch, not as an additional subtraction during active discharge. [Source: demand selection and energy integration][solar]

**Implemented in this change set:** the main task has added a cap to ordinary Solar Heat Receivers, using the same wrench cycle as Hearths and preserving it with the block. The default remains Seething for compatibility. This audit does not claim its new GameTests have passed; consult the main task's validation results.

The book should teach **cap Kindled → budget 9 kW per receiver → add daytime surplus → add sufficient storage**. Nine panels at perfect full sun already spend their entire 9 kW serving a Kindled receiver; they cannot also recharge its nighttime reserve. A tooltip should expose generation, demand, charge/discharge, stored energy and an approximate duration at the selected cap.

### Lava is another rate-limited utility

A Lava Well drills and melts concurrently; the slower stage sets output. For a plain cobble well with a base Hearth/burner heat type, steady bucket intervals are approximately 51.2/25.6/12.8/6.4 seconds at 32/64/128/256 RPM. Its formula is:

`seconds per bucket = (1000 / mB per stone) × max(drill work / RPM, melt work / (RPM × heat multiplier)) / 20`

Nether rock has half the base cobble melt work and half the drill work, so it doubles this output. A stronger heat source eventually hits the drill bottleneck; higher heat tiers are not an unlimited linear lava multiplier. The well stores four buckets and pushes down on a ten-tick cadence. The rate file contains every core/heat combination. [Source: Lava Well implementation][well]

## 7. Farming, golems and tool growth

### Early farm investment

A first Crop Pot uses three terracotta, a flower pot and dirt; a Tree Pot uses six terracotta and two dirt. Together this is **39 clay balls and three construction dirt**. Milling dirt yields two clay dust, or half a clay ball per dirt, so this route consumes **78 dirt for clay**, plus the three construction dirt: 81 total, before fuel and replacing farm land. On one 200-time mill at 32 RPM that clay feed alone represents about 6.57 minutes of ideal processing; at 8 RPM about 13.07 minutes. Once Crushing Wheels are available, 39 sand supplies the 39 guaranteed clay balls much more directly. [Sources: pot recipes][crop-recipe] · [tree recipe][tree-recipe] · [dirt milling][dirt-recipe] · [sand crushing][sand-recipe]

The Gardener plan consumes the two pots. They are part of its construction cost; productive pots still need to be placed. This is the best place for an explicit “parts consumed / working plot still needed” preview and a gentle path comparison, rather than a stealth price change. The latest starts intentionally provide real crops and saplings, not free automated pots. [Sources: Gardener plan][gardener-plan] · [start builder][start-builder]

| Pot condition | Crop cycle, before collection | Tree cycle, before collection |
| --- | ---: | ---: |
| Dry, no fertilizer | 60 s | 180 s |
| Water helps this plant, no fertilizer | 30 s | 90 s |
| Dry, continuous fertilizer | Approximately 24 s | Approximately 45 s |
| Water helps + continuous fertilizer | Approximately 17.14 s | Approximately 36 s |

The fertilized values use the code's average rate estimate, not an exact per-cycle guarantee: fertilizer is applied on a 200-tick world cadence. Sugar cane and kelp require water but do not receive the same doubled “water helps” rate. Tree harvests supply 4–6 logs plus five leaf-loot rolls. Water is retained. A full output tray or a tending golem's service interval changes realized collection rate. [Source: Garden Pot growth and harvest][pots]

### Golem acquisition and distinct roles

```mermaid
flowchart TD
    kiln["Kiln lesson"] --> garden["Gardener Golem"]
    pots["Crop and Tree Pot parts"] --> garden
    garden --> knowledge["Golemwork knowledge"]
    knowledge --> mixer["Mixer Golem"]
    knowledge --> press["Press Golem"]
    precision["Mechanical Arm, Deployer and brass parts"] --> assembly["Assembly Golem"]
    mixer --> artisan["Artisan Golem"]
    press --> artisan
    assembly --> artisan
    stock["Stone Crucible and Barrel Drawer"] --> artisan
```

The Gardener teaches golemwork. Mixer and Press integration plans add the expected Create machinery, brass sheet, cogs, shaft and electron tube. The Assembly Golem is an ordinary recipe and includes a Mechanical Arm and Deployer, so its material route carries precision-mechanism infrastructure even though its quest appears next to the other helpers. The Artisan consumes all three workshop golems, plus a Stone Crucible and Barrel Drawer. [Sources: golem plans][integration-dir] · [Assembly recipe][assembly-recipe]

The player's new requirement—golems grow in the skill they apply, and their equipped Omni-Tool grows through actual use—should be governed by completed useful work. Credit must follow the operation, not every idle tick, retry or item moved. A farmer cutting wood should develop that activity; an assembling golem should develop engineering. The tool should carry its own function experience when moved to another golem or back to the player. No player's XP/shop currency should be created merely by leaving an automated helper loaded.

The implementation of that behavior belongs to the companion golem change in this task. This audit's baseline does not claim it was already complete. Validation should cover blocked output, canceled work, insufficient ingredients, restart/unload, moving the golem, tool swapping and batches, especially where a job both prepares intermediates and finishes a target. A batch's credit policy should be stated once and used by every role.

### Omni-Tool development has multiple independent currencies

| Progression | Baseline rule | Why players need it separated |
| --- | --- | --- |
| Function XP | Thresholds 0, 30, 90, 220, 480, 960, 1,800, 3,200, 5,400, 8,800, 14,000 | A function's level follows using that function |
| Tool grade | Total function levels 0, 5, 12, 22, 35 | Broad use increases overall grade; not the same as mining rank |
| Treatment room | `1 + floor(total function levels / 3)` | Available capacity differs from materials already invested |
| Material investments | Rising per-unit cost with diminishing statistical gains | Four “units” are not four raw ingots at the default cost curve |
| Core eligibility | Material investment plus required Mining function level | Holding the material alone does not reforge the core |
| Added function eligibility | Actual added part, and personal skill where required | Engineering/tilling/shearing are capabilities, not merely UI modes |

At default investment costs the first four investments of the same material cost **1 + 2 + 2 + 3 = 8 raw items**. Bronze reforge requires four bronze units and Mining function level 2; iron four units and level 3; steel four units and level 4. Diamond needs three units, level 5; netherite one unit, level 7. These are the tool's levels, not the player's Mining ledger rank. The data map allows material behavior to be extended without separate replacement-tool items. [Sources: Omni implementation][omni] · [material data][materials] · [server configuration][config]

The Toolmaking Module itself uses two bronze sheets, a grindstone, two iron, a smithing table and a casing. It therefore belongs after access to tin and Kindled bronze mixing. The module's installation should expose a clear recipe preview, exact material cost, resulting core, retained history, repair outcome and remaining treatment room before the player takes the result. [Sources: module recipe][tool-module] · [Toolmaking menu][tool-menu]

**Design-record reconciliation still needed:** the current baseline uses the current core's material for repair after reforging. The persistent-tool design record calls for the original/base material to remain a usable repair route. The code preserves one continuing tool, but those two repair policies are not identical. Likewise, no complete soulbound recovery route was identified in this baseline; it should not be advertised as shipped. These are identified implementation/design gaps, not instructions to introduce a new unlock without review.

## 8. Shop economy and alternate acquisition

The shop uses **vanilla XP points**, not displayed experience levels. Its 40 offers mix open supplies, rank-gated fittings and post-fabrication replacement machines. Each entry in an `unlock` list is an alternative; `+` within an entry requires both conditions. That distinction matters for netherrack/obsidian and the Obsidian Core. [Sources: shop catalog][shop] · [shop enforcement][shop-code]

| Parcel | Cost in XP points | Gate | Role in progression |
| --- | ---: | --- | --- |
| Four andesite | 12 | Open | Helps starter/recovery supply |
| Eight deepslate | 16 | Mining rank 3 | Alternate starter rock for redstone/core route |
| Eight netherrack | 16 | Mining 4 **or** fitted any crucible core | Alternate first Nether-rock acquisition |
| Four obsidian | 40 | Mining 6 **or** fitted any crucible core | Alternate starter obsidian |
| Four andesite alloy | 20 | Building 3 | Reduces repeated component crafting |
| Paired Crushing Wheels | 160 | Quarry roll lesson | Replaces/duplicates a proven setup; not the initial wheel bootstrap |
| Three Solar Panels | 64 | Solar Kindled fact | Expansion after first heat |
| Thermal Cell | 112 | Made a thermal cell | Storage replication |
| Compact / Heavy Mill | 144 / 200 | Made the corresponding mill | Repeat capacity acquisition |
| Assembly Golem | 240 | Made Assembly Golem | Repeat helper acquisition |
| Quarry Refinery | 256 | Made Quarry Refinery | Repeat production capacity |

Mining marks and XP are different too. Eligible quarry stone gives one Mining mark and ore gives three; a hand rinse gives two. Mining XP has a one-in-three stroke roll plus pocket rewards and a dry-streak safeguard. It is not a flat two XP per stone. Player-placed repeats and fake-player work are excluded by the eligibility checks. Quoting a universal “minutes of mining per parcel” would therefore conceal rank, tool, block and action-speed assumptions. [Source: MiningSkill][mining]

The present economy should be playtested for **time to repeat a proven machine**, separately from time to discover/build it once. A low replacement price can be a deliberate reward for active mining/building; it becomes confusing if it appears to bypass a first-time gate or if the player thinks displayed XP levels equal the parcel's cost. Keep the server's personal recheck even when the team-facing book exposes a shelf card.

## 9. Interface and progression systems to build once

The companion UI work should establish a shared station frame. The audit suggests the following information model for the table, refinery, kiln, mills, utility blocks and golems.

| Shared area | Content | Interaction rule |
| --- | --- | --- |
| Station identity | Name, active capability, running/paused/blocked state | Stable position and vocabulary on every block |
| Capability navigation | Craft, storage, processing, tools, heat, mechanical grid when fitted | Show installed functions directly; explain discoverable locked functions without a dense wall of controls |
| Primary work area | The selected grid, recipe, operation or inventory | One dominant activity at a time; preserve scroll/filter/state while switching |
| Resource strip | Power/SU, heat/cap, fluids, output capacity | Clicking a shortage should reveal the specific remedy |
| Work card | Requested output, ingredient availability, expected batch and duration | Distinguish missing ingredient, unavailable recipe, missing module and blocked output |
| Details drawer | Side configuration, automation policies, matrices, modules, maintenance | Secondary controls remain reachable without occupying the everyday crafting area |

Use Minecraft's item icons, slot conventions, tooltips and world affordances as the visual grammar. Web-style hierarchy and spacing are useful; a dense dashboard of tiny independently invented buttons is not. The first question a player should be able to answer is **“What can I do here, and what is stopping this job?”** The second is **“What will this action consume or change?”**

A data-driven capability descriptor can supply consistent name/icon, installed/available status, screen entry, operating conditions and shortcut hint. This avoids repeating nav/button logic in every new block. A source-derived recipe/rate fact layer can similarly drive JEI, quest copy, machine tooltips and guides. The generator in this audit is an initial offline inventory, **not** that runtime API: its modeling constants still require intentional maintenance when code changes.

### Expansion opportunities with an existing gameplay purpose

| Priority | Opportunity | Reason and acceptance criterion |
| --- | --- | --- |
| First | Recipe and rate facts from loaded server data | JEI, machine readouts and authored documentation agree on chances, quantities, required lesson and expected rate |
| First | Explicit heat cap and runtime forecast | Adding storage no longer unexpectedly changes the player's chosen heat budget; forecast names its demand assumptions |
| First | Show mesh duty and a focused specialty choice | A player can predict why four fitted meshes produce gold more slowly than one |
| First | “Next useful batch” and bottleneck display | The player sees nine fines → two ingots, required stock and the real waiting stage |
| Next | Capability installation path | Toolmaking/module/grid/matrix upgrades are discoverable and use one shared interaction pattern |
| Next | Requested stock targets and bounded queues | Golems/refinery stop at a chosen useful stock level; avoid producing one resource until all drawer types saturate |
| Next | Distinct role feedback and work history | The golem's visible action, tool, skill and finished goods agree; idle motion cannot masquerade as productive leveling |
| Later | Freight contracts that consume useful workshop goods | Give a reason to scale after basic material access, using explicit repeatable orders rather than arbitrary new gates |
| Later | Biome/material specialties and optional production branches | Add demand for existing workshop capabilities only after survival playtests identify a gap |
| Later | Persistent-tool recovery and deeper specialization | Complete the continuing-tool contract with exactly-once recovery semantics before advertising it |

Broad expansion should follow evidence of an unmet need. The existing set already covers basic metals, redstone, quartz, glowstone, lapis, tin, alloys, diamond synthesis, stored heat, autonomous utilities and reusable workshop capabilities. The current risk is players failing to discover or understand those systems before they are offered more of them.

## 10. Prioritized findings and decisions

| ID | Priority | Evidence-backed finding | Action / status |
| --- | --- | --- | --- |
| P01 | High | Advanced card requires unrelated lapis branch | **Fixed:** real constituent dependency path; IDs retained |
| P02 | High | Current guide chances lag loaded recipe definitions | **Fixed in current guides:** 18.75% milling dust, 70% crushing dust, 30% copper gold, extra lapis/redstone where described |
| P03 | High | Receiver demand escalation undermines simple cell budgets | **Main task implementation:** receiver cap added; test result reported separately |
| P04 | High | The initial advanced source retained only 35–38% of native throughput | **Corrected.** The integrated source pays a configurable 15% throughput cost. See the [scheduler correction and measured rates](#refinery-scheduler-correction). |
| P05 | High | Mesh replacement versus additive/cyclic duty not consistently explained | **Fixed in relevant copy;** recommend runtime duty display |
| P06 | Medium | Gardener card omits kiln and productive-pot cost | Recommend visible prerequisite and bill-of-materials preview |
| P07 | Medium | Module/grid progression exists without a comparable teaching path | Add a guided installation card preserving current access behavior |
| P08 | Medium | Handwritten rates and percentage claims are repeated across guides | Generate facts from recipe/server definitions; archived evidence remains dated history |
| P09 | Medium | Team quest state and personal knowledge can disagree | Shared “lesson learned by you” indicator and explicit party-reward ownership |
| P10 | Medium | Soil/clay opening can be much longer than the card sequence implies | Time first two pots and first productive Gardener; evaluate recipe/quest pacing only after that measurement |
| P11 | Medium | Tool function XP, player ranks, grade, material units and raw items overlap in language | Separate these counters in preview and leveling feedback |
| P12 | Medium | Current repair policy differs from persistent-tool design guidance | Decide accepted base-material repair behavior; retain the tool's identity/components |
| P13 | Lower | Post-first-factory goals are predominantly compression tiers | Add purpose-driven orders/contracts after core usability and pacing are measured |

## 11. Focused playtest plan

Use the user's existing world for lived pacing, and a separate disposable world for controlled measurements. Record the installed JAR/version, relevant configs, world type, TPS, RPM, SU, fitted modules/meshes and initial inventory. A ten-minute measurement without those conditions cannot distinguish a rate defect from an unloaded chunk, blocked drawer or different datapack.

### Around the refinery unlock

1. Record whether the mill/roll inspections succeed after output is collected. Check the native machine, paper and Omni inspector routes. Confirm the quest teaches the required action rather than merely giving a blank locked result.
2. From nine actual milled fines, claim the first wheel pair exactly once for the party; prove that another player cannot accidentally duplicate a team reward.
3. Run a bare Quarry Refinery at 32 RPM for ten loaded minutes with a generous mixed-output buffer. Count copper fines, input cobble and block time. Then repeat with only Copper Mesh. The first run should have base fines; the second should have luminous grit and chance gold instead.
4. Fabricate the works, washer, exchanger and kiln without obtaining lapis. The corrected Advanced Refinery card should be readable on that route. Confirm fabrication still obeys the server's personal knowledge rules.
5. Upgrade a stocked table/packed kiln through the supported paths. Count grid stock, drawer items, fitted drawers/modules and pending work before and after. Do not use the main save for a destructive recovery experiment.
6. Compare advanced output at 32, 128 and 256 RPM, separating its two source lanes. Measure first-batch delay and ten-minute steady counts. The calculated rates are the hypothesis; the measurement is the observed result.
7. Compare Copper-only versus four-mesh operation. Explain the observed specialty-duty difference using both the screen and a player-facing sentence. If neither makes it obvious, the UI still needs work.

### First heat and stored heat

1. Build a nine-panel receiver and record output at full sun, roof obstruction, rain and dusk. Confirm that the player can see why nominal panel count and available power differ.
2. With a base Hearth, verify a first brass/bronze batch under a roof. Ensure solar knowledge unlocks the compression plans through this route too.
3. Set a receiver to Kindled, attach three fully charged cells, remove generation and record time until it can no longer hold Kindled. The ideal budget is about 600 seconds; state any difference caused by simulation/configuration.
4. Repeat at Seething and confirm that the cap persists after mining/replacing the receiver and after world reload. Leave the default untouched on an existing receiver to check compatibility.
5. Demonstrate that nine panels sustaining Kindled have no simultaneous charging surplus. Add generation, then verify the reserve can refill before promising overnight uptime.
6. Make one steel batch with Seething heat. Identify the actual gating shortage if the recipe refuses to start.

### Farm, golems and tools

1. Time the first Crop Pot + Tree Pot from the latest starter inventory. Record which clay route was used and whether the 39-ball cost was understood before committing dirt.
2. Build the Gardener and a working planted area. Confirm the recipe's consumed pots are not mistaken for the still-needed productive area.
3. For each golem role, perform one paid useful operation, a blocked-output retry, an invalid recipe, a pause, a reload and a packed relocation. Skill should follow completed useful work and persist; failed/repeated checks should not create XP.
4. Use an Omni-Tool in applicable golem work, move it to the player and another golem, and verify the same function XP follows the item. Observe whether the displayed gain and actual work multiplier agree.
5. Compare one craft versus a large batch and a job that prepares intermediates. Check the agreed credit policy and ensure owner/player XP does not grow from unattended work.
6. Test repair after bronze/iron/steel reforge and compare it with the intended persistent-tool policy. Verify name, experience, added functions, treatments and custom components survive.

### Usability acceptance

For the table, refinery, kiln and each golem, ask a player to locate the current job, its missing condition, the next batch, storage capacity and secondary settings. Time these tasks rather than asking only whether a screen “looks cleaner.” Check 1×/2×/3× GUI scales, a small window, long localized labels, large counts, scroll position, JEI open, and return navigation. The shared style succeeds when a player can transfer understanding between blocks without relearning their controls.

## 12. Implemented content changes and validation

The narrow quest change retains `quarryworks.advanced_refinery`, its task fact `mycraft:quarry/made_advanced_refinery`, reward, title and published generated identifiers.

| Before | After |
| --- | --- |
| `quarryworks.made_refinery` + `quarryworks.blue_sample` | `quarryworks.refinery_works` + `fanworks.made_chamber` + `fanworks.made_exchanger` + `fieldwork.made_kiln` |
| Three mesh slots described | Four actual mesh kinds/slots described |
| Packed parts universally refused | Supported packed Project Table/Integrated Kiln migration explained; other stock-bearing parts still require emptying |
| Specialty output implied per source charge for every mesh | One installed weave per cobble charge; base advanced output retained |

Changed current entry points and guides: `README.md`, `demo/PLAY.md`, `docs/refinery-meshes.md`, `docs/quarry-compaction.md`, `docs/handoff/gameplay.md`, `docs/metallurgy-and-tooling.md`, `docs/advanced-refinery.md`, `docs/assay-office.md`. The README/player guide also now state four meshes, chance-based extra redstone grit, four-stack base drawer capacity and the actual kiln-only Liner gate. Historical release receipts and old proposal estimates are left unchanged as history; this audit supersedes them for current numbers.

Validation performed for this audit's edits:

- `python scripts/quests.py build`: 9 chapters, 57 native journal entries, 49 generated files.
- `python scripts/quests.py check`: clean regenerated output.
- `python scripts/quests_test.py`: all 10 existing authoring tests passed.
- Compared generated baseline versus revised IDs: all **347** chapter, quest, task and reward identifiers preserved.
- `python scripts/audit_progression.py`: baseline inventories generated; no missing authored quest references or authored dependency cycles.

No Gradle or Minecraft client/server test was run by this audit agent. The main task owns the shared build, gameplay tests and release validation for the Java/UI/golem/solar changes. Estimated yields and source-derived throughput are deliberately not labeled as survival-playtest measurements.

## Source index

The following references pin the evidence used above. The JSON inventory additionally includes a pinned URL for every quest source, recipe and shop offer.

[basic]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/QuarryRefineryEntity.java
[advanced]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/AdvancedRefineryEntity.java
[solar]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/SolarThermalNetwork.java
[crop-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/crop_pot.json
[tree-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/tree_pot.json
[gardener-plan]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/integration/gardener_golem.json
[quests]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/scripts/quests.py
[integration]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/IntegrationPlan.java
[copperline]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/Copperline.java
[assembly-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/mechanical_assembly_golem.json
[panel-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/solar_thermal_panel.json
[refiner-witness]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/RefinerCommission.java
[fan-witness]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/FanCommission.java
[hydraulic-witness]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/HydraulicCommission.java
[rewards]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/schema/rewards.json
[assay-chapter]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/content/chapters/04-assay.json
[shop]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/copperline/shop.json
[works-plan]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/integration/refinery_works.json
[advanced-plan]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/integration/advanced_refinery.json
[resonance-chapter]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/content/chapters/02-resonance.json
[chapters]: https://github.com/zekenaulty/Coppermine/tree/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/content/chapters
[integration-dir]: https://github.com/zekenaulty/Coppermine/tree/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/integration
[homestead-chapter]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/content/chapters/00-homestead.json
[quarry-chapter]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/content/chapters/07-quarryworks.json
[toolmaking-chapter]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/content/chapters/08-toolmaking.json
[upgrade]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/RefineryUpgrade.java
[sifting-dir]: https://github.com/zekenaulty/Coppermine/tree/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/sifting
[hand]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/HandSifting.java
[gravel-mill]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/create/recipe/milling/gravel.json
[gravel-crush]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/create/recipe/crushing/gravel.json
[recipe-dir]: https://github.com/zekenaulty/Coppermine/tree/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe
[starts]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/docs/world-starts.md
[mining]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/MiningSkill.java
[cores]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/CrucibleCore.java
[crucible]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/CobbleCrucibleEntity.java
[column]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/MillingColumnEntity.java
[washer]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/HydraulicWashingChamberEntity.java
[mill-tiers]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/WaterMillTier.java
[mill]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/CompactWaterMillEntity.java
[receiver-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/solar_heat_receiver.json
[cell-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/insulated_thermal_cell.json
[conduit-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/copperline_conduit.json
[hearth-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/solar_hearth.json
[core-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/glowstone_core.json
[cell]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/InsulatedThermalCellEntity.java
[well]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/LavaWellEntity.java
[dirt-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/milling/dirt.json
[sand-recipe]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/crushing/sand.json
[start-builder]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/StartBuilder.java
[pots]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/GardenPotEntity.java
[omni]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/OmniTool.java
[materials]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/data_maps/item/omni_material.json
[config]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/CopperlineConfig.java
[tool-module]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/resources/data/mycraft/recipe/toolmaking_module.json
[tool-menu]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/ToolmakingMenu.java
[shop-code]: https://github.com/zekenaulty/Coppermine/blob/4f52bac6aaa4cbddd823b8a57274d4a3a60bab33/demo/src/main/java/dev/mycraft/copperline/MiningShop.java
