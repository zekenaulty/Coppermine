# Paying for Omni-Tool work with blocks, and its change, in a running client (#379)

`tools/mcbotty/scenarios/equipment_change.py`, run on `8a90ec25` (main's payment code, #415 onward). The world is Superflat, seed 3790, played in survival at a Project Table with a Toolmaking Module, in its Equipment view. Repairs are priced in ninths of an ingot: a copper block is 81 and a Compressed Copper Block 729. The bench charges the fewest ninths that cover the damage, and a ninth mends about ten points of a copper tool, so these one-point repairs cost one. Counts come from `clear @s <item> 0`, which counts without removing. Items on the ground were read with `/data get` before being cleared. [report.json](report.json) has every reading, and [bench-cases.webp](bench-cases.webp) shows the screens.

| Case | What went in | What came back | Result |
|---|---|---|---|
| Block repair | A Copper Omni-Tool with 1 damage and a copper block | The tool, mended (no damage left), plus 8 ingots and 8 nuggets | Pass: 81 − 1 = 80 ninths |
| Ingot repair | The same tool and one copper ingot | The tool, mended, plus 8 nuggets | Pass |
| Full inventory at the quote | The tool and a Compressed Copper Block, with 34 stacks of stone. The two free slots go to the bench | The quote reads "Make room for 3 stacks of change". The result slot stays empty, and a click takes nothing and drops nothing. With 2 stacks of stone cleared, the same click pays 8 blocks, 8 ingots and 8 nuggets | Pass: 729 − 1 = 728 ninths |
| Inventory filled after the quote | The block repair, quoted with room, then every slot filled before the click | On `8a90ec25` the click took the work and **dropped the 8 ingots and 8 nuggets at the player's feet**. Nothing was lost, but the bench didn't refuse | Gap, fixed in #496 (below) |
| Invest | An undamaged tool and a Compressed Copper Block (81 ingots) | "Invest · costs 1". The tool records `invested: {copper_ingot: 1}` and gains mining speed (4.55). 8 blocks and 8 ingots, 80 ingots, came back | Pass: 80 + 1 = 81 |
| Crafting table | The tool with 1 damage and a copper block in the grid | The tool, mended. 8 ingots and 8 nuggets stay in the grid as the craft's leftovers. Closing the table returns them, so the count reads 8 and 8; nothing is doubled | Pass |

## The fix (#496)
A take now re-checks the room for change, as the quote does. On #496's build (`37a37a5f`), the same filled-after-quote click left the tool and block on the bench, with the result empty and nothing on the ground. The bench read "Make room for 2 stacks of change" ([filled-after-quote-fixed.webp](filled-after-quote-fixed.webp), [report-496.json](report-496.json)).

## Not covered here
- **Companion-compressed stock.** The Compressed Copper Blocks came from `/give`; they're the same item a companion makes.
- **Batch (shift) takes** in a client are in [compressed-extras-379](../compressed-extras-379/README.md), with nuggets and a tier-2 block. #496's GameTest covers a batch take after the inventory fills.
- The fuel half of #379 is in [compressed-fuel-379](../compressed-fuel-379/README.md).
