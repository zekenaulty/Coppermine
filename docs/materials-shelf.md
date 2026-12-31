# Ada's Metals & Gems shelf

Open **Ada's Supply Shelf → Metals & Gems** in the quest book, or run
`/coppermine shop materials`. Both interfaces use the same catalog and the
same server purchase command. The shelf sells one item per parcel; **Stack**
uses the existing bulk purchase action and stops when XP or inventory room
runs out.

The shelf contains the pack's ten metal families: copper, iron, zinc, tin,
bronze, brass, gold, rose gold, steel, and netherite. Each has an ingot offer
and a separate sheet offer. Diamond has its own offer. Emerald is available
from the beginning and appears first on this shelf.

## Earn each form once

Sheets need one thing more than ingots: **pressing**. Press any item once in a
press you own, or have a teammate do it, or take delivery of a pressing order
from a golem or companion. That covers every metal, but you must still hold
each kind of sheet once. Leaving the team later doesn't remove it. Placing a
finished sheet under a press, or compacting in a Basin, doesn't count. Sheets
already unlocked before this rule stay unlocked. Create's own record that you
used a press counts for older worlds.

Obtain the exact item to unlock its offer permanently. The first bronze
ingot unlocks bronze ingots; obtaining a bronze sheet, once pressing is
learned, unlocks bronze sheets. The same rule applies to every other metal. Owning an ingot
does not establish that its sheet has been obtained, and a skill rank or
another metal does not substitute for that first acquisition. Diamond also
needs its first acquisition. Emerald needs no discovery.

Discovery is personal and persists after the item is used, after death, and
across reconnects. Existing backpack and cursor items, plus the stock in a
held or equipped Work Belt, are recognized automatically. Quest rewards
delivered directly into belt storage count when the delivery succeeds.
Take a sample from a station's storage to record that form. A teammate's
shared quest-book progress does not grant your own purchase permission.

Every sheet has a real one-ingot-to-one-sheet Create pressing recipe.
Copper, iron, golden, and brass sheets use Create's items and recipes;
bronze retains the existing Coppermine item and recipe. Tin, zinc, rose
gold, steel, and netherite complete the set with their own sheet items.
The shop therefore becomes a repeat supply source after the player has
obtained a working example of that exact form.

The [catalog](../coppermine/src/main/resources/data/coppermine/copperline/shop.json)
is authoritative for prices and gates. It also generates the quest-book
cards, and the chat purchase checks the same gate on every click. The
[eight-section supply shelf](supply-shelf.md) preserves all **81 offers**
present before its reorganization: item, ID, parcel count, price, unlock
conditions, requirement text, and persistent quest/stock identity. Only
section placement changes. All 22 Metals & Gems offers remain together;
Andesite Alloy now appears under **Parts & Kinetics**, with its existing
four-for-20-XP price and Building 3 gate.

The four recovery additions and 14 recipe-priced parts/mills are documented
in [Ada's supply shelf](supply-shelf.md). Their exact ingredient-cost rule
does not change the material prices or processing allowances below.

## Prices in vanilla XP points

Each number below buys **one item**:

- Copper: **6 XP per ingot; 8 XP per sheet**.
- Iron: **8 XP per ingot; 10 XP per sheet**.
- Zinc: **6 XP per ingot; 8 XP per sheet**.
- Tin: **8 XP per ingot; 10 XP per sheet**.
- Bronze: **8 XP per ingot; 10 XP per sheet**.
- Brass: **8 XP per ingot; 10 XP per sheet**.
- Gold: **24 XP per ingot; 30 XP per Golden Sheet**.
- Rose gold: **22 XP per ingot; 28 XP per sheet**.
- Steel: **24 XP per ingot; 30 XP per sheet**.
- Netherite: **120 XP per ingot; 150 XP per sheet**.
- Diamond: **48 XP** after the first diamond.
- Emerald: **64 XP**, immediately available.

These are spendable vanilla experience **points**, not levels or permanent
Mining, Harvest, or Building marks. The existing cobblestone offer stays at
**16 cobblestone for 24 XP**, preserving its **1.5 XP per block** floor.

## How the prices were chosen

[ProjectE](https://github.com/sinkillerj/ProjectE) is the modern rewrite of
Equivalent Exchange 2. Its EMC values provide a useful scarcity reference;
the Coppermine shop continues to use its existing XP currency.

The starting guide for a raw material is:

```text
raw guide = max(1.5, 0.5 × sqrt(reference EMC))
```

The square root compresses the range to fit the established shop. The
coefficient calibrates iron to **8 XP**; cobblestone's existing **1.5 XP**
remains the floor. Applying literal EMC at 1.5 XP per unit would price one
iron ingot at 384 XP, eight times the existing 48 XP Mechanical Drill, so
that conversion would not fit the current shop.

Copper, iron, tin, and gold round the guide **up to the next multiple of
2 XP**. Diamond, emerald, and netherite round **up to the next multiple of
8 XP**. These bands produce the listed values rather than silently treating
rounding as a free balancing adjustment:

- ProjectE's metal rules establish copper at 128 EMC, iron and tin at 256,
  and gold at 2,048. Their compressed guides round to **6, 8, 8, and 24 XP**.
- Its defaults give diamond 8,192 EMC and emerald 16,384. Their rare-material
  rounding gives **48 and 64 XP**; diamond's unrounded guide is about 45.25.
- Netherite uses the recipe reference of four 12,288-EMC scraps plus four
  2,048-EMC gold ingots: 57,344 EMC. Its guide is about 119.73, rounded to
  **120 XP**.
- Zinc uses the same **6 XP common-metal band as copper**, reflecting this
  pack's early refinery supplies. This is a Coppermine balancing choice;
  the cited ProjectE metal defaults do not assign zinc that value.

Alloys follow this pack's actual ingredient quantities and output yields,
then add a processing allowance:

- Bronze: three copper and one tin make four ingots. The input cost per
  output is `(3 × 6 + 8) / 4 = 6.5 XP`. Add 1 XP for heated mixing and round
  up to an even price: **8 XP**.
- Brass: one copper and one zinc make two ingots. The input cost is
  `(6 + 6) / 2 = 6 XP`; the same heated-mixing allowance and rounding give
  **8 XP**.
- Rose gold: three gold and one copper make four ingots. Its input cost is
  `(3 × 24 + 6) / 4 = 19.5 XP`; add 1 XP and round up to **22 XP**.
- Steel: one iron and two carbon-flux ingredients make one ingot under
  superheating. The budget is **8 XP iron + 2 × 6 XP flux + 4 XP heating**,
  giving **24 XP**. The flux allowance uses coal's compressed 128-EMC band;
  it is a pricing allowance, not a new coal-dust or cinder-flour shop offer.

Sheets add **25% of their ingot price, with a minimum 2 XP allowance**, then
round up to an even price. Thus iron is `8 + 2 = 10 XP`, gold is
`24 + 6 = 30 XP`, rose gold is `22 + 5.5`, rounded to **28 XP**, and netherite
is `120 + 30 = 150 XP`. Pressing the material yourself retains that margin.

## Processing and XP review

The new offers do not add a sell-back path, an EMC conversion system, or XP
rewards for purchasing or discovering a material. The existing builder
checks reject single-slot unpacking and reversible storage compression, so
packing and unpacking bought ingots is not a new paid crafting loop.

This is a relative shop-price guide, not an enforced conservation economy.
Existing skill dividends can pay more XP than some purchased crafting
inputs, particularly after mastering Building. At the highest manual rank,
qualifying Project Table work can roll a 36 XP dividend at one-in-two odds,
plus a 4 XP stroke at one-in-three odds, with a dry-streak guarantee as well.
The approximate expectation before that guarantee is 19.3 XP per eligible
craft. The current [BuilderSkill](../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java)
and old offers retain that behavior.

The pinned Create 6.0.10 recipes provide two concrete comparisons:

- **Fluid pipes:** two copper sheets and one copper ingot make **four pipes**.
  Buying those inputs directly costs `8 + 8 + 6 = 22 XP`. Buying three
  ingots and pressing two first costs **18 XP plus the actual pressing work**.
  That latter production route can therefore return a small expected XP
  surplus at the highest Building rank.
- **Shafts:** two Andesite Alloys make **eight shafts**. The existing alloy
  offer already prices those two inputs at **10 XP**, below that same
  high-rank crafting expectation. The new materials shelf does not change
  this older route.

These are bounded source checks, not a claim that every recipe, villager
trade, or mod interaction conserves XP. First-acquisition gates preserve the
initial production or discovery step; subsequent purchases trade XP for
convenience. Broader changes to skill dividends or old prices are a separate
balancing decision.

## Reference records

ProjectE's `mc1.21.1` source was read at commit
`f432b0c66837759fb0731c9144dc53176b949c5d`:

- [ProjectE README](https://github.com/sinkillerj/ProjectE/blob/f432b0c66837759fb0731c9144dc53176b949c5d/README.md)
  identifies its Equivalent Exchange 2 lineage.
- [Default values](https://github.com/sinkillerj/ProjectE/blob/f432b0c66837759fb0731c9144dc53176b949c5d/src/datagen/generated/data/projecte/pe_custom_conversions/defaults.json)
  provide cobblestone, coal, diamond, emerald, and netherite-scrap references.
- [Metal values and conversions](https://github.com/sinkillerj/ProjectE/blob/f432b0c66837759fb0731c9144dc53176b949c5d/src/datagen/generated/data/projecte/pe_custom_conversions/metals.json)
  provide iron, copper, tin, gold, and the bronze ingredient relation.
- [Coppermine alloy recipes](../coppermine/src/main/resources/data/coppermine/recipe/mixing/)
  supply the bronze, rose-gold, and steel quantities and heat requirements.
- [The pinned mod lock](../coppermine/mods.lock.json) identifies Create 6.0.10.
  Its native `data/create/recipe/mixing/brass_ingot.json`,
  `data/create/recipe/crafting/kinetics/fluid_pipe.json`, and
  `data/create/recipe/crafting/kinetics/shaft.json` were read directly from
  that locked jar for the brass yield and the two XP comparisons above.
