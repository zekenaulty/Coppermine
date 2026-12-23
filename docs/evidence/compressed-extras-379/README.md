# Nuggets, loose versus compressed, a tier-2 batch and queued fuel, in a running client (#379)

`tools/mcbotty/scenarios/compressed_extras.py`, run on `37a37a5f` (#496's head, the payment and fuel code now on main). The world is Superflat, seed 3792, played in survival at a Project Table with a Toolmaking Module, in its Equipment view. Repairs are priced in ninths of an ingot. At the bench one copper ingot mends half a copper tool's durability (`copperBenchRepairPerUnit`), so a nugget mends about ten points, and the bench charges the fewest ninths that cover the damage. Counts come from `clear @s <item> 0`, which counts without removing. [report.json](report.json) has every reading, and [bench-and-fuel.webp](bench-and-fuel.webp) shows the screens, with the bench's own quote line.

| Case | What went in | What happened | Result |
|---|---|---|---|
| Nugget repair | A Copper Omni-Tool with 3 damage and 9 copper nuggets | "Repair 3 durability for 1." The take mended the tool and left 8 nuggets | Pass |
| Nuggets, undamaged tool | An undamaged tool and 9 nuggets | No result and no "Invest instead" button; nothing was taken | Pass: nuggets never invest (#425). The status read "Incompatible material", fixed in #497; see below |
| Nuggets with Invest | 3 damage and 9 nuggets | The bench never shows "Invest instead" with nuggets, so it stays a repair. The tool has no `invested` record afterwards | Pass |
| Loose ingots against a compressed block | 100 damage, mended once with 3 copper ingots and once with one Compressed Copper Block (81 ingots) | "Repair 100 durability for 2." with ingots, "for 1." with the block. Both spent 10 ninths. The ingots gave back 1 ingot and 8 nuggets; the block gave back 8 blocks, 7 ingots and 8 nuggets | Pass: the same price either way |
| Tier-2 batch | 150 damage and one tier-2 Compressed Copper Block (729 ingots, 6,561 ninths), shift-clicked from the result | Fully mended. Change: 8 Compressed Copper Blocks, 8 blocks, 7 ingots and 3 nuggets, 6,546 ninths in the fewest pieces | Pass: 6,546 + 15 = 6,561 |
| Queued fuel | A furnace lit by one Compressed Charcoal (8 charcoal in reserve), then one coal placed in its fuel slot, run at `/tick rate 100` | Across two burn boundaries the reserve fell from 8 to 6 and the coal stayed in the slot | Pass: the reserve burns first |

## The "Incompatible material" status
With an undamaged tool and nuggets the bench says "Incompatible material", although the same nuggets mend that tool once it's worn. The bench correctly does nothing, but the reason was wrong. #497 gives that case its own status: "Nothing to mend · this only repairs". Armor and pistols mend only with core ingots, so "Incompatible material" stays right for them.

## Not covered here
- Armor, pistol and shotgun payment in a client. GameTests cover them.
- A dedicated-server restart with fuel queued. A singleplayer reopen is in [compressed-fuel-379](../compressed-fuel-379/README.md).
- **Companion-compressed stock.** The blocks came from `/give`; they're the same item a companion makes.

Block, ingot and full-inventory payment are in [compressed-payment-379](../compressed-payment-379/README.md).
