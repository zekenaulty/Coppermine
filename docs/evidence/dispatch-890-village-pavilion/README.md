# The Village Pavilion, #890

Directed engineering captures from one disposable McBotty world at 1280×720, GUI scale 2. Keep apart from independent player trials. The PNGs are original client frames. [Checks and readbacks](checks.json) pin commits, JARs, the local resource pack, GameTest results, server responses and frame checksums. No new art.

| View | Default | Copper & Canvas 64× Test 0030 |
| --- | --- | --- |
| Previous two-high plan | [Street](old-active.png) · [inside](old-eye.png) | [Street](canvas-before.png) · [inside](canvas-old-eye.png) |
| New shell, standing Bell under the board | [Street](stacked-streetwide.png) · [inside](stacked-eye.png) | [Street](canvas-stack-streetwide.png) · [inside](canvas-stack-eye.png) |
| Hanging Bell, board on a plank | [Street](final-streetwide.png) · [inside](final-under.png) | [Street](canvas-after-streetwide.png) · [inside](canvas-after-under.png) |

[Closer approach](final-street.png) · [Evening](evening.png) · [Meeting time](visitors.png) · [Three visitors](party1.png)

## Staged surroundings

The test platform, paths, representative starter press and wool market stalls were built by command. This was a south-facing plan, with a Farmer and Mason held still. Setup began in Creative and switched to Survival before the job. The old job used an existing village, with the Bell staged inside the plot for the before and after comparison. No game code moved it. For visibility we staged the blocks, camera positions, time, weather and later layout changes. Paper and ink were supplied. This check measures operation and appearance. A separate Artisan test measured the structural bill. No unassisted build, personal world, pack edit or release.

## What changed

1. The existing unversioned commission on #904 reopened on [the candidate](base-legacy.png) with the same anchor, plan and copy. Three obstructions still counted. We recovered and cancelled this unpaid sheet, cleared the old rim and took a fresh job through the existing village board commands. The 25 floor blocks, eight posts and original stack stayed in place.
2. The new [guide](guide.png) asked for 49 more structural blocks. [Four hanging lights](lanterns.png) were last. The live board showed [145/145](built.png) with the stack in place. Structural positions total 82, with 56 passages and seven clear or optional positions. The shell alone also passes in GameTests.
3. One [Inspect and claim](paid.png) gave a Barrel Drawer in the Work Belt, 768 XP, 768 Building marks, 180 village reputation and 75 trust. [All three fixtures](done.png) were recognised. The [table](table.png) showed the [bill](bill.png) and [optional bays](optional.png). [Print copy](print.png) left one paper and one ink sac from two each, with one personal layout 2 print.
4. With the [table removed](removed.png) the paid notice reverted to Meeting canopy. We restored the table, hung a Bell from the beam and replaced the lower Bell with a plank. [Village Pavilion](fitted.png) returned. Inventory, credit, settlement and print readbacks matched across the changes. After rejoining with the pack, [the board](canvas-fitted.png) and [table](canvas-table.png) opened again.
5. With an empty hand we used the [standing](standing-target.png) and [overhead](high-target.png) bells. A newly created bell_ring objective went from unset to 1 and 2. These are the two measured uses, excluding an earlier setup ring. We then set time to 9600 and summoned three mobile adults outside the shelter without meeting memories. All three acquired the same meeting point (3, 82, 6). In the first group sample two stood under the roof, including one directly beneath the Bell. No path or position commands were given to these adults. A separate GameTest checked the meeting POI, hearing and collision for a player and villager along both axes.

## Reading the log

Each server array contains feedback status, inventory, XP, commission ledger, Mining and Building marks, Work Belt, Mason offers, Mason settlement and a loose-item presence check within 48 blocks. The last response “Test failed” means the entity query found no loose items. Mining marks were absent. Only the hanging arrangement was sampled with mobile residents. The stationary adults were used for commissions. The street comparisons use staged elements for scale. The pack check is specific to the local Test 0030 file identified in checks.json.
