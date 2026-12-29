# From the running island wheel to a first delivery

**Examiner | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and reasoning effort not exposed)**

**Passed.** The original paid mill [reached Stage III](frames/28-finish.png) and shipped again after Finish. Three separate fresh wheat delivered **one flour each** into the new collection barrel. All three were picked up. No remaining progression blocker through this step. The last batch left one seed for manual removal. Longer unattended runs with this filter are unverified.

[Completed mill](frames/30-mill.png) · [Commission continuity](continuity.tsv) · [Delivery counts](delivery.tsv) · [Observed transfers](readings.tsv) · [Remaining stock](stock.tsv) · [Site changes](blocks.tsv)

## Reproduce the start

Continue [the stopped water mill](../784-island-water-commission/README.md) from tick 47276. I backed up the closed, disposable Sky Island 784 world, verified the copy and resumed that player with Normal Industry, Easy Survival and the same offline play jar. No played save, shared install, generated test structure, granted input, skill edit or shop purchase. My evidence branch starts at draft #803 commit `2e76f3156c55fdd9c4c5b2ddd46ae3b324b8c4c6`. Its `coppermine/src` matches the tested overlay `a2d009991f15cef6a760c5f5189d1459190c5ceb` exactly. The newer draft includes the previous evidence.

Use the [same isolated setup and launch commands](../784-island-water-commission/README.md#reproduce-the-continuation) with Java 21, a private loopback pair and the operator’s accepted EULA. Play jar SHA-256 `47845ecab52439fafb14a4cb97a1f03c1aa496669a7ce7718064b88e44471c92`. McBotty used virtual client input on a private display. See [operator assists](assistance.tsv), [player inventory](inventory.tsv) and [progress and tool damage](ledger.tsv). All positions are x,y,z. Frame clocks use UTC−6.

### Stock and labor

1. The original paid Millstone at (−25,65,28) was spinning at +8 rpm. Both inventories were empty. The player had 75 reputation, 30 trust with Tess Way and four cobble, one log and three planks. In the [starter barrel](frames/01-reserve.png) (1,64,6), set aside **four of 11 shafts** in the last slot. Only seven count as available. The previous client log mentions Building dividend odds at rank-up. I found no itemized award explaining those four. Store all 11 old flour and the recovered crank there too. Take 12 bread and eat two.
2. Mine the Cobbleforge (−1,64,−7) using the existing stone pick. Start on the south side, then stand above it aiming down. Collect stray drops on the north side. **66 pick wear** yielded 66 cobble plus four andesite, six zinc nuggets, 12 copper nuggets, two raw zinc, two raw iron, six raw copper and four gravel. One requested 940-tick hold hit McBotty’s 30-second wait limit. Attack released, inventory was sampled and the remaining holds used at most 350 ticks. Use actual stock as the stopping condition. Mining finds vary.
3. Fell the two five-block trunks at (−29,64,6) and (−15,64,29), replanting an oak sapling at each site. Ten axe wear yielded 11 logs and three sticks. Craft nine logs to 36 planks, 24 planks to 48 slabs, and 18 cobble to 18 walls at the existing table (−11,64,6).

### Earn the public works

At the noticeboard (1,64,−2), select Public works, accept the job and use its blueprint on the grass corner while facing south. The footprint extends west and south. Work one row at a time from the north. Replace all grass at y=63 with cobble and stack two walls at each corner. Use two temporary dirt steps per site to place the corner slabs at y=66, then work across the side faces of the slabs from below. Check the corner positions and headroom before using a slab. Grass can spread onto the dirt steps. Check for grass as well as dirt when recovering the depot steps.

| Job | Corner | Floor | Walls | Slabs | Other site costs |
|---|---|---:|---:|---:|---|
| [Meeting canopy](frames/07-built.png) | (−5,63,8) | 25 | 8 | 16 around the perimeter | Extra cut at (−8,62,9) repaired with dirt |
| [Public receiving depot](frames/13-receiving.png) | (−2,63,17) | 25 | 8 | 25 | Extra cut at (−3,62,21) repaired with dirt |

The two floors returned **50 dirt net**. All four steps were recovered. Shovel wear was 56 including the extra cuts, repairs and steps. No additional leveling was needed. Crouch-use Robin Moss empty-handed and choose **Inspect and claim** in chat. [Payment](frames/09-canopypaid.png) gave one Barrel Drawer, 768 XP, 768 Building marks, 75 trust and 180 reputation. The [depot opened](frames/10-depot.png) at 255 reputation.

Craft two alloys from the four andesite and four zinc nuggets. Strip a log and apply one alloy to make the casing. Recover it with the axe and put the second alloy above the casing for a Create Depot. Each barrel takes two slabs and six planks. Put the Depot at (−4,64,19) with barrels at x=−5 and −3. Leave all three there. Return to Brin Dock and choose **Inspect and claim**. The [payout](frames/15-depotpaid.png) was **two Precision Funnels**, 2,048 XP, 2,048 Building marks, 120 trust and 300 reputation. The player now had 555 reputation. Only this commission added funnels.

| Measured across both commissions | Spent or installed | Left at depot payout |
|---|---|---|
| 70 cobble | 50 floors and 18 for walls | 2 cobble and 2 of the 18 walls |
| 12 logs and 3 old planks | 1 casing log and 9 logs for planks. Of 39 planks, 24 went to 48 slabs and 12 to two barrels | 2 logs, 3 planks, 3 slabs after 41 roof and 4 barrel slabs |
| 4 andesite and 6 zinc nuggets | 2 alloys | 2 zinc nuggets |
| 7 usable shafts | None | 7 budgeted, 6 new unexplained and 4 still isolated |

The [water-first estimate](../784-island-water-commission/README.md) called for **64 more cobble, nine more logs, four andesite and four zinc nuggets** for the two sites. That reconciles with the installed and crafted bill given the four cobble, one log and three planks already held. The actual harvest overshot it by two cobble, two logs and two zinc nuggets. The separate shipping barrels and gable come later.

Three extra cogs and six extra shafts appeared between the completed shell and the depot parts check. I excluded these from costs and usable stock. The [Building code](../../../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java#L439-L445) sends transient dividend notices. The [gift table](../../../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java#L487-L495) can produce these counts at ranks 3–5. There was no itemized log receipt establishing the cause.

## First delivery before formal approval

Fell and replant the tree at (9,64,30) for five logs. Turn three logs into 12 planks. With the three leftover planks make six more slabs, then two more barrels from 12 planks and four slabs. Crouch-use a book on the **original** mill and display the Stage III guide. At y=65, z=28 lay out the [line](frames/19-line.png) from east to west.

| x | −23 | −24 | −25 | −26 | −27 |
|---|---|---|---|---|---|
| Block | Inlet barrel | West-facing Precision Funnel | Paid Millstone | West-facing Precision Funnel | Collection barrel |

Place each new block on a temporary dirt block. For both funnels aim east from the west side. Recover all four supports. Leave the inlet unrestricted. Borrow one of the 11 old flour to set the [outlet ghost filter](frames/18-filter.png) to wheat flour, first match, always, one. Return it before feeding. Harvest and replant the ripe wheat at (3,64,0).

| Game tick | Measured state |
|---:|---|
| 69845 | One wheat held, zero flour held, 11 flour in the starter barrel. Both new barrels, both buffers and the powered mill empty. |
| 69905 | Sample immediately before shift-clicking **only the wheat** into the inlet. |
| 69950 | One wheat inside the original Millstone. |
| 70096 | One Create wheat flour in the output barrel. |
| 70253 | Shift-clicked out of the [collection barrel](frames/21-collected-chest.png). One flour held, 11 still reserved, line empty, mill at +8 rpm. |

These are observation bounds. No direct insertion into the mill, output transfer by hand or player crank during this batch. This proved the shipment path. The [workshop book](frames/22-after.png) still showed **52 add, 90 keep, zero blocked** with Test and Finish disabled. The architecture bill therefore matters to recognition even though the funnels already deliver.

## What the last 52 blocks actually took

This was the route played from the post-delivery stock. It includes optional storage and capital equipment. It is not a minimum.

1. Run 48 of the 65 dirt through the same inlet. Wait for the mill to empty its input. The flour-only outlet left **96 clay dust and ten seeds** in the mill. Collect by hand, pack the dust four at a time into 24 clay balls. Fire in the starter furnace at (0,64,6) on three coal to 24 brick items and pack into six brick blocks.
2. Mine another 137 cobble from the forge. The old pick broke after nine more uses. Three cobble and two sticks made its replacement, which took 128 damage. Two old cobble plus 137 less three left 136. Mining raised raw iron from two to 12, raw copper from six to nine, and coal from two to six. Spend two logs on a chest at (−12,64,5) and put the first delivery there apart from the original 11. Stow the 13 shafts and three cogs. Withdraw **one** budgeted shaft.
3. Fire 12 iron on two coal and two copper on one coal. Make one iron block and three alloys from six andesite and six zinc nuggets. Strip and encase two logs. One casing plus the block and shaft made a Mechanical Press. The other casing and last alloy made another Create Depot. Use three temporary dirt and recover all three. Put the Depot at (−15,64,4), press at (−15,66,4), and the old crank on its west side. Approach the Depot from the east. The gap immediately north drops five blocks. One positioning attempt landed below before I moved back out. Turn at −32 rpm to [press](frames/iron-press.png) two iron and two copper sheets. One iron ingot left.
4. Reap and replant four mature wheat at x=4 through 7, y=64, z=−2. Five wheat collected. Save one. Craft four sticks and four wheat into a Fiber Mesh, upgrade with two iron sheets and then two copper sheets. Stand on (−27,64,31). Aim at the flowing water at (−26,64,31), Copper Mesh in hand, loose cobble in the other. [Rinse](frames/copper_mesh-first.png) once per cooldown, in two runs of 16. **128 cobble → 32 luminous grit → eight glowstone dust → two glowstone.** Other observed gains included 32 tin fines, 32 iron nuggets, 32 andesite, 15 coal dust, 13 gold fines and a Foldstone Grain. Keep incidental drops separate from guaranteed yields.
5. Fell three more five-log trunks at (27,64,−14), (30,64,2) and (26,64,22). Replant at the first two using the last two saplings. Turn eight logs into 32 planks, retain six for stripping and one spare. Fire four of the last eight cobble to stone, then four of six sand to glass. Fuel spent across the two loads was one coal and three sticks, including a restart on the last sand. Craft four stone bricks and keep two.

### Build around the old roof

The [Island list](frames/22-after.png) showed 30 planks and two iron bars. I used solid oak for both grille positions under the [allowed alternatives](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopArchitecture.java#L70-L101). The existing roof stays in place. All ranges below are inclusive.

| y | x | z and placement |
|---|---|---|
| 64–67 | −28, −23 | At z=26 place a stone brick with three stripped logs above. Use two dirt as steps at z=25 for each pier and recover them. |
| 67 | −28, −23 | Extend the old roof sideways with planks for z=27–29. |
| 68 | −28, −23 | Brick block at 26, planks at 27–29. |
| 68 | −27 through −24 | Oak at 26 and 29. Add glowstone at z=27 only at x=−27 and −24. |
| 69 | −27, −24 | Brick block at 26, planks at 27–29. |
| 69 | −26, −25 | Glass at 26 and 29. |
| 70 | −26, −25 | Brick block at 26, planks at 27–29. |

## Test, Finish and ship again

The [book recognized all 142 cells](frames/25-ready.png), with nothing to add, swap or unblock. The two oak substitutions worked. Use **Test before feeding**. Every run began with the mill, funnel buffers and both barrels clear. Only the inlet barrel received wheat. The mill ran at +8 rpm. The outlet accepted only flour.

| Batch | Empty start | Before click | Wheat in mill | Flour in barrel | Collected |
|---|---:|---:|---:|---:|---:|
| Before the gable | 69845 | 69905 | 69950 | 70096 | 70253 |
| [Test started](frames/26-started.png) | 96631 | 96725 | 96782 | 96939 | [97460](frames/29-collected-chest.png) |
| After Finish | 98234 | 98289 | 98329 | 98510 | [98678](frames/31-collected-chest.png) |

Each row used one newly harvested wheat and delivered one flour. The nearby tick readings bracket inventory inspections and include UI and sampling time. The [transfer log](readings.tsv) gives the UTC observations. The [saved samples](delivery.tsv) distinguish stock in the barrel from actual pickup.

After the trial delivery, open the book with flour still in the output barrel. [Proven](frames/27-proof.png) enabled **Finish**. By tick 97317 the upgrade was complete with the item still there. Collect and put that flour beside the first in the chest. Harvest and replant at (7,64,1) and feed the third batch without Test. The delivery succeeded. **One seed remained in the Millstone** after the flour was collected. Empty-hand use recovered it, bringing held seeds from 28 to 29. No jam observed. A longer run would need to account for byproducts.

### Reconcile the stopped world

- [Saved workshop](continuity.tsv), ticks 47276 → 99020. The same building, builder, village, drive, plot and paid mill record survived. Only Stage and Branch changed on that building, from 2 water to 3 automatic. The original cogs, gearbox, shaft, wheel and Millstone remained in place. The two new jobs paid once each. Reputation 555, trust 30 / 75 / 120, no active job or repeat mill payment. XP remained 4,145 through Test, Finish and final collection.
- [Block comparison](blocks.tsv) includes changed cells in the sampled sites and unchanged Create drives. The line added four blocks and the architecture added 52. Seven wall connection states changed. Grass beneath the two piers became dirt. No cost assigned to those state changes.
- **Labor** across this continuation was 203 uses of stone picks (75 on the old one and 128 on its replacement), 42 axe wear, 67 shovel wear, 32 paid hand rinses, two hand-cranked press loads, six trunks felled, five saplings planted and six wheat plants harvested and replanted. The three wheat batches used three of the seven wheat collected. Four went into the mesh. Two bread eaten. All temporary steps and supports recovered. Final health 20 and food 17.
- **Materials** start + gathered − used = left. Cobble 4 + 203 − (68 public works + 3 pick + 128 rinses + 4 stone) = 4. Logs 1 + 31 − (10 public works + 3 shipping + 2 chest + 2 press station + 14 roof) = 1. Dirt 15 + 50 net − 48 = 17 outside the starter barrel. Fuel 2 coal + 7 more − 7 = 2. Three sticks also burned. Mining, sifting and incidental rewards varied. These are observed balances, not promised drops.
- **Shaft budget** of seven less one for the press leaves six. The chest holds 12 physically, including the six later extras. The four original extras are still isolated in the starter barrel. Three additional cogs stayed in the chest. No unexplained part was needed. The press still uses the recovered crank. [Loose stock](stock.tsv) excludes installed blocks. Flour totals **14** across 11 reserved, two in the chest and one carried. Both barrels, both buffers, furnace and mill ended empty.

### Assistance and checks

The [operator log](assistance.tsv) lists 326 player positioning commands including height, alignment, collection and retries, plus six daylight resets. QA denotes the same player throughout. Other operator access included read-only difficulty, time, position, inventory, entity and block queries, save flushes and offline save comparisons. Client actions used assisted aiming, held inputs, GUI clicks and waits. The 42-minute connection (08:10:43–08:52:43 local) included investigation, tool setup and idle time. It does not measure unassisted walking, survival difficulty or optimal build speed.

I verified the carried stock and commission ledger against the backup on entry and the final sample against the stopped save. The ore3 and wood columns sum both cobble stacks (64 + 6) from observed inventory. Input release passed with no held keys or world buttons, then disconnect left zero players. Both offline launches exited 0 and the loopback ports cleared. The offline client also logged a public key fetch failure. A later bridge shutdown hook warned while trying to release input again. No live production failure was observed. This session did not relaunch after Stage III or exercise multiplayer, specialist branches or long-run throughput. No test registrations changed.
