# Building rewards and production costs

Building marks still advance rank and skill training. Minecraft XP funds Ada’s shelf, enchanting and other expenses. These are different rewards. Use `/coppermine build` to see the active rates.

Each industrial profile has three server settings under `building`.

| Profile | `benchXpPercent` | `reservePercent` | `restrictDividends` |
| --- | ---: | ---: | --- |
| Easy | 100 | 50 | false |
| Normal | 50 | 35 | true |
| Expert | 50 | 25 | true |
| Extreme | 50 | 25 | true |

Expert and Extreme share the same construction limits. Their stricter supply rules already affect the available gifts. There is no extra multiplier on ingredient counts.

## What the table pays

A multi-part Project Table craft keeps its mark bonus, improved odds and shorter wait for a guaranteed dividend. The bench pays the configured percentage of the former 1.5× dividend. Fractional XP carries between actions and saves in hundredths. Two 4.5 XP bonuses pay nine points in total. Ordinary crafting keeps standard dividend XP. Shaping a single material into architectural blocks, such as three cobblestone into six slabs, earns practice only. Golems also skip the dividend roll for these conversions. Existing exclusions for unpacking and reversible storage still apply.

For repeat work without talents, let `p` be the base bench chance and `D = max(10, 18 − rank)` the guaranteed roll after the first find. Mean finds per action are `p / (1 − (1 − p)^D)`. Add one third of the stroke XP to the expected dividend. The figures assume distinct ticks, available storage, stable rank and no purchase price limit or one-time milestone. The table shows model estimates.

| Rank | Bench chance | Old / Easy XP per craft | Normal, Expert, Extreme XP per craft |
| ---: | ---: | ---: | ---: |
| 1 | 1/11 | 1.69 | 1.18 |
| 5 | 1/6 | 4.86 | 2.93 |
| 8 | 1/3 | 11.51 | 6.42 |
| 10 | 1/2 | 19.35 | 10.34 |

At rank 10, 30 qualifying bench crafts per minute yield about 581 XP on Easy or 310 XP on other profiles. Standard rank 10 crafting averages 7.69 XP under the same assumptions. A hand crank used on an empty shaft could previously reach that same average every second. A successful turn still trains Building once per second, in either direction, without rolling or priming any dividend.

## Limits on purchases and repeated work

- Where Ada sells every input, the total stroke and dividend XP from one craft cannot exceed half of the active profile’s listed input value. Count one unit per occupied cell, regardless of stack size. This checks direct purchases only. It does not estimate the cost of unsold inputs or trace alternative recipes.
- A new machine placement earns at most six XP and at most half its posted unit price if sold. On Normal, eight cobblestone cost 12 XP. Even two lucky awards for crafting and placing a furnace pay at most 6 + 6 XP. A purchased shaft worth 1.5 XP can repay at most 0.75 XP on placement. These limits apply to raw XP, excluding one-time milestone awards and the value of bonus items.
- Drawer and Crucible Core installations teach once per player per fitting type. Bulk installation, ejecting, swapping and changing stations all share that record. The permanent Kiln Liner still earns its ordinary award.
- With restricted dividends, premium gifts require the same personal unlock as Ada’s sale, including the current profile’s production quota. Brass nuggets check brass ingots. Basic supplies replace locked or unlisted parts. A golem cannot borrow a player’s shop history, so it uses the basic supply pool. Milestones retain their marks and one-time XP. Their supply gifts follow the same unlock check.

## Construction without multiplying blocks

Previously, a rank 10 player placing 100 eligible blocks could expect about 159 matching blocks back before talents. The expected return was `100 × 0.25 / (1 − 0.75^10) × 2/3 × 9`. Rank 9 already reached about 131.

Now each new eligible block funds a fraction of that same item on that profile. From an empty reserve, even perfect luck and full talents can return at most **50, 35, 25 or 25** matching blocks per 100 placements. The balance holds up to 12 blocks. Delivery spends whole units only after the parcel fits. Each delivered parcel pays one XP. Construction has its own guarantee counter and cannot prime a workshop gift.

Breaking a qualifying block records a unit against that player’s next placement of the same item. A double slab records two. The counter persists across saves and has no 32-mark cutoff. Old saves use up their existing untyped balance once. Other players’ actions and non-player destruction are outside this personal accounting.

Making a repeater or other support-dependent component still counts as before. Placing rails, ladders, signs, doors, lanterns, repeaters, comparators, bells or banners gives no placement payout. Breaking the support can return these parts without a player break on the part itself.
