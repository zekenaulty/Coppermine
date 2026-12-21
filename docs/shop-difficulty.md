# Ada's shop across industrial profiles

Open `/coppermine shop parts` or `/coppermine shop machines` to see your
world's prices, missing milestones and personal output totals. The quest
book shows all four modes. JEI describes the active mode. A teammate can
reveal a card but each purchase uses the buyer's own production and XP.
The server checks the current profile even for a stack order, an old
quest link or a command typed directly.

| Profile | Parcels available after unlocks | Industrial rate | Role |
|---|---:|---:|---|
| Easy | 102 | 80% | Build more after discovery |
| Normal | 102 | 100% | Replace parts after the relevant milestone |
| Expert | 48 | 150% | Replenish basics and proven lines |
| Extreme | 34 | 200% | Support sustained production with selected spares |

Recovery, growing and building prices hold steady. A water bucket costs
32 XP everywhere. The five industrial sections use
`ceil(parcel basis × percent / 100)`. The multiplier applies **once**,
at checkout. A fixed budget buys roughly five Easy, four Normal, two
and two-thirds Expert or two Extreme parcels when their basis is equal.
The percentages are tuning choices. Each group in
[shop.json](../coppermine/src/main/resources/data/coppermine/copperline/shop.json)
declares both hard-mode policies. Zero keeps the ordinary gates, a positive
number requires that many units, and `make` removes the purchase route.
A missing or duplicate industrial rule fails validation.

## What unlocks a replacement

* Obtain the exact casing, Tool Drive Bearing, mill stage, gear train,
  gearbox variant, conduit, solar panel or solar receiver. Existing skill
  and lesson checks still apply. A kindled receiver alone cannot unlock
  conduits or panels. Building 2 alone cannot unlock mill stages.
* On Easy and Normal the open roll trial and a personal wheel unlock
  another pair. A team commission can supply the first pair. Expert and
  Extreme keep the second pair in production even after that trial.
  Both also reserve gear stages and trains, compound and Omni gearboxes,
  advanced mills, metal sheets, brass ingots, crucible cores, processing
  machines, solar receivers and golems for production.
* Works and Advanced replacements require the corresponding fabrication
  receipt. Normal also checks both Works production trials, with migration
  for recognized older factories. An Easy receipt alone does not qualify
  a new Normal factory. Expert and Extreme offer neither replacement.

Hard-mode amounts below count **finished units per player, item and
profile**. Personal crafts, paid golem orders and paid Create casing
applications can establish production. Queue repeat orders with an
Artisan and Workshop Coordinator. Anonymous machines, picking up a
gift, team rewards and purchases do not earn production. Deliveries
belong to the profile in which the order was paid.

| Product | Expert | Extreme |
|---|---:|---:|
| Each casing | 8 | 256 |
| Conduits | 64 | 512 |
| Solar Thermal Panels | 24 | 192 |
| Shafts, cogs, large cogs, andesite alloy, chutes, pipes, andesite funnels | 16 | 128 |
| Ordinary gearbox, depot, basin, bearing | 2 | 16 |
| Small or large water wheel | 1 | 8 |
| Mechanical drill or saw | 1 | Factory only |

Expert conduit and panel orders require eight recipe batches. Extreme
requires 64 batches of eight conduits or three panels. The 192 panels
feed three Master panels through three successive four-to-one upgrades.
The 256 casings represent four stacks. Either stripped-log or stripped-wood
application works for paid manufacturing.

## Timber from villagers

In every profile, a Master Sawyer trades **32 stripped oak logs for 5
emeralds** at base price, up to four trades per restock. Five apprentice
trades yield 30 logs. The two extra logs reward a bulk order. You still
need to supply the coating and make the casings. Older and cured Sawyers
exchange their former conduit offer for the same timber bundle. The
resident keeps its uses, demand, discounts and rewards across restarts
and profile changes. No buyer can unlock conduits by trading emeralds.

## Pricing the parcel

Create's casing applications spend one coating and one stripped substrate.
Normal's Andesite Casing costs 9 XP, including 5 for the alloy. Keeping the
same 4 XP allowance for wood and application gives **10 per copper casing**
(6 + 4) and **12 per brass casing** (8 + 4). A Tool Drive Bearing uses two
brass sheets, two cogs and one shaft, worth 20 + 6 + 1.5 = 27.5 XP.
Two bearings make a whole-point parcel. Eight chutes use four iron sheets
and two ingots, worth 56 XP. Eight pipes use four copper sheets and two
ingots, worth 44 XP. Previously their parcels cost 16 and 24 XP respectively.

| Parcel | Easy | Normal | Expert | Extreme |
|---|---:|---:|---:|---:|
| 2 copper casings | 16 | 20 | 30 | 40 |
| 2 brass casings | 20 | 24 | 36 | 48 |
| 2 bearings | 44 | 55 | 83 | 110 |
| 8 conduits | 32 | 56 | 102 | 330 |
| 3 panels | 40 | 64 | 129 | 346 |

To compare changing recipes, value priced ingredients at Normal unit
rates even when that mode has no seller. Glass, redstone and seals have
no direct shop value. The following **lower bounds** exclude them.
One smooth stone uses one cobblestone through two firings. With 16
cobblestone sold for 24 XP that accounts for 1.5 XP per smooth stone
before fuel. A Pressure Frame uses 28 XP of sheets. The Reinforced
Frame Bank uses four frames, two smooth stone and two seals, for a
priced subtotal of 4 × 28 + 2 × 1.5 = 115 XP. The Thermal Regulator
uses one copper sheet, one smooth stone, glass and a seal, which gives
8 + 1.5 = 9.5 XP in priced inputs.

| Parcel | Easy | Normal | Expert | Extreme |
|---|---:|---:|---:|---:|
| 8 conduits, priced inputs | 33 | 49 | 61 | 157.5 |
| Basis with 7 XP allowance | 40 | 56 | 68 | 165 |
| 3 panels, priced inputs | 26 | 40 | 61.5 | 148.5 |
| Basis with 24 XP allowance | 50 | 64 | 86 | 173 |

The former 28 XP conduit parcel undercut its 49 XP priced inputs. A
56 XP parcel matches the chute parcel and leaves 7 for assembly and
unpriced inputs. Panels retain their established 64 − 40 = 24 allowance.
Carry the same allowance into each recipe, round that basis up to a
whole point, then apply the profile rate. These allowances can be tuned
in the catalog without recursively scaling every stage.

## Can mining pay for it?

The [Cobbleforge audit](audits/machine-paths-217.md) gives a conservative
floor of 3,982 XP from 10,800 hand cuts at half a cut per second over six
hours. That covers 124, 71, 39 or 12 conduit parcels respectively after
unlocking, before other spending. The floor uses 384 forge XP and only
7 XP per complete 21-cut interval.

A developed miner can earn much more. At Mining 8,
[MiningSkill](../coppermine/src/main/java/dev/zythis/coppermine/MiningSkill.java)
awards 4 XP on one stroke in three and 21 per pocket. Base pocket chance
is 1/7 with a guarantee by cut 14. The expected interval is
`7 × (1 − (6/7)^14)` cuts. This gives **4.725 XP per eligible cut** or
**141.8 XP/minute** at the same pace, excluding talents, tool effects
and forge bonuses. A conduit parcel then costs about 14, 24, 43 or 140
seconds of steady mining. These are modeled earnings at a fixed rank.
Machine cuts do not supply this personal XP stream. The ability to stockpile
XP is why manufacturing checks protect milestones even when prices rise.
