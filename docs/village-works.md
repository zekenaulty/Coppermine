# Village works

Crouch-use an adult villager near a meeting bell to open commissions. A normal right-click opens its native trade menu. The villager keeps its profession, regular offers and work schedule. Working residents carry an additional parcel. Farmers sell flax seeds, leatherworkers and cartographers sell Work Belts, and masons and toolsmiths sell Barrel Drawers. Existing cartographer Field Bag offers become Work Belt offers without changing their prices, demand or remaining trades.

Stand at the near left corner of an available plot and face into it before accepting a commission from chat. The plan gives its coordinates, orientation, materials and reward. Use `/coppermine village plan` to recall it. The rows extend away from the corner, and the columns extend to your right. Dots leave the cell to your design.

| Commission | Matching supply | Vanilla XP | Base skill marks | Village reputation / resident trust |
| --- | --- | ---: | --- | ---: |
| Footpath lanterns | Survey Cord | 384 | 256 Mining | 100 / 40 |
| Meeting canopy | Barrel Drawer | 768 | 768 Building | 180 / 75 |
| Village growing beds | Crop Pot | 1,024 | 1,024 Harvest | 200 / 80 |
| Public receiving depot | Precision Funnel | 2,048 | 2,048 Building | 300 / 120 |

Return to a resident of that village and select **Inspect and claim**. Inspection checks the built blocks and reports the coordinates of mismatches. Make space for the matching supply before claiming. The village and the inspecting resident remember your contribution. The receiving depot becomes available at 180 village reputation.

The commission system uses meeting bells in existing vanilla villages and the expedition settlements of Sky Island, Ocean World and Stone Block, including their Hub home dimensions. In an area without residents, build a safe room with an available bed, a Fitter's Vise and a bell nearby. Stand inside with two clear blocks directly in front of you and four emeralds in one stack. Run `/coppermine village recruit` to invite a native Line Fitter. This is also the way to found a settlement in the Nether or End. In ultrawarm worlds the garden uses mature Nether wart on soul sand. From the protected Exchange, take a gate to a home world to build.

Mining, Harvest and Building now run to rank 40. The first ten ranks retain their bonuses. Each further rank adds one percentage point to that trade's commission marks. Omni-Tool functions and golem disciplines have 20 levels. Beyond level 10, each level adds one quarter of the earlier speed increase. Golem work speed also follows the server's configured maximum. Existing worlds with an explicit 40% maximum retain that setting.

## The village noticeboard

A **Village Noticeboard** pins up every job a village offers in one place. Craft one from three paper, three planks of any wood and two sticks, and place it within 40 blocks of the village's meeting bell, where its residents gather. Anyone can use it. You don't need a command or operator rights. Placing the board changes nothing else in the village: it reads the bell and residents already there.

Use the board to open its notices. Each notice shows the following:

- **Tier and kind.** The four Village Works commissions here are tier I, except the receiving depot, which is tier II. A [Village on the Clock](village-industry.md) contract's tier is the village level it needs. Its kind is its district: Industry, Agriculture, Logistics, Civic or Works.
- **Requester and contact.** Any resident can issue a Works commission, and the board picks the nearest. A contract comes from its specialist, and the board picks the one here with the highest job level.
- **Objective and pay.** What to build, and what the job pays: the supply parcel, vanilla XP, trade marks with your rank bonus, village reputation and resident trust.
- **Status.**
  - *Open:* you can take it now.
  - *Locked:* the notice names everything still missing, such as a village level, a specialist who doesn't live here yet, a specialist's job level or your reputation.
  - *Waiting:* you already have another commission open.
  - *Accepted*, *Active* (with its plot and progress) or *Done.*

Filter the notices by tier, kind and status. Scroll the list, and the chosen notice, with the mouse wheel. Hover over a locked notice to see what it needs.

**Accept** takes an open job. Its requester becomes your contact, just as if you had crouch-used them, but nothing is built or claimed yet. Then go to your plot:

- For a Village Works commission, stand at its near left corner facing into it.
- For a contract, stand at one corner of the site facing its length.

Select **[Start the plot here]** in chat, or run `/coppermine village board start`. The commission then starts exactly as it would from the resident, with the same plot checks. Your contact must be within 40 blocks (48 for a contract). Speaking to another resident in between doesn't change who issued the job. **Set aside** forgets an accepted job before its plot is started.

While a commission is active, its notice shows the plot and how much of it matches the plan. **Show plan** prints the plan in chat and marks the plot. **Cancel job**, clicked twice, cancels it. As before, you show the finished work to a resident of the village (for a contract, the specialist who commissioned it), and they inspect it and pay you once.

The board keeps no quest state of its own. It reads your village ledger, the village's level and the residents nearby, and it accepts and cancels through the commissions' own paths. Its first use records the quest book's *The village noticeboard* card.

These village jobs are not on the board:

- Villager trades and town parcels: trade with the resident as usual.
- Material deliveries apart from a contract's golem cargo.
- Requests from individual villagers.

Your quest book lists the chapter quests.

## Work Belt

Craft a Work Belt and equip it in Curios. Open the held Omni's **Shift + middle-click** selector to check automatic belt access. A separate Belt Terminal remains optional. To expand the belt, use a Project Table's **Equipment** view, or hold the belt offhand and the fitting in your main hand and crouch-use the station. Start with a Barrel Drawer or Packed Barrel Drawer. Each barrel adds 27 storage groups. Feed the same Storage Matrices in the same grade order as the Project Table to increase each group's depth.

The belt has linen hip pouches and a brass buckle on the player. A fitted Belt Magnet hangs from its side and changes from steel and red to brass and blue, then resonant violet and teal, as you upgrade it. The belt follows the Curios visibility toggle. The inventory and JEI icon use the linen pouch graphic; the separate Linen Field Bag has been retired, and existing bags convert safely when carried.

Use the terminal to open the equipped belt. A belt held in hand can also open its own storage. Click with a stack to deposit, click a group with an empty cursor to withdraw at most a stack, or right-click to withdraw half of one, rounded up. Shift-click transfers between the belt and your backpack. Hover a group to read its stored count.

Any Omni-Tool you use automatically sends qualifying block drops to belt space without a Gathering treatment or chute. Every four eligible Mining or Harvest marks from the Omni-Tool earn one extra mark. Quest items, mineral pockets, hand-sifting minerals and other skill payouts also use equipped belt space before the backpack; those rewards need no tool link. See [collection, rewards, and Gathering fittings](belt-workshop.md).

Fit a Belt Magnet after installing a drawer. Focused and Resonant upgrades fit in sequence and increase the pickup radius from 3 to 6 to 10 blocks. The terminal toggles pickup and opens the filter grid. Select **All items**, **Allow list**, or **Block list**. Click a filter cell with an item sample to set it, or right-click it to clear the entry. A filter sample stays in your hand. Protected, reserved, delayed and obstructed drops follow their pickup restrictions. A full belt leaves the remaining drop in the world.
