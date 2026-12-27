# Does a second casting earn its space?

[How to run the Hall](../../refinery-hall.md) · [Casting trial](../visible-pour-673/README.md) · [Acceptance](https://github.com/zekenaulty/Coppermine/issues/673) · [Field order](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8110619618)

![Thirty pieces placed from the first 32. Two bends connect a Project Table and two barrels.](route.png)

**Choose the Hall for repeated orders when you want the grid free or copper is scarce.** A loaded 3 × 3 mechanical grid won the first order. Four loaded grids shared a drive and finished 128 sooner than the Hall finished its first 32. The Hall took one click to run three more orders. Neither test measured an automated grid loader.

## Two live controls and one Hall

Matched disposable client and dedicated server on each run. Flat 673, Normal industry and 64 RPM unless specified, Peaceful, English, 1280 × 720 at GUI 2. These are game ticks. The server sometimes ran below 20 TPS. McBotty used the game UI, with console setup for the plants, supplies, settings, teleports and test interruptions. No production saves or accounts.

| Machine | Source revision | SHA-256 of the JAR on both sides |
| --- | --- | --- |
| Compact | `2a7f080c` | `2d4c6fb354e076131c59bf6cd16c574c2db031f9441339d5af66819254e67d36` |
| Hall | `3c0a94f3` | `e2c3ae894fb97053a750c3bd400b3bc6f2a2374a704acca50134c6efcc6f23f0` |
| Display fixes and water wheels | `379107fe` | `5da16fbfe805f5a4fb2976ce9b58a3afee5940fabd60afe5a9a7f0fc13946609` |
| Quest and profile checks | `88bf0925` | `7ce0b739143e719905fd2df539b93c3ec97341295de18b9608840a0a1aaf928b` |

| Measured work | One compact | Four compacts | Hall |
| --- | ---: | ---: | ---: |
| Fresh items for one 32 per plant | 36 | 144 | 34 |
| Last delivery to drawers on dedicated lines | +4 ticks | +4 ticks | +4 ticks |
| Plant stress at 64 RPM | 4,864 SU | 19,456 SU | 4,736 SU |
| Output | 32 | 128 | 32 |
| Last complete result seen after start | +63 ticks | by +66 ticks | about +75 ticks |
| Occupied mechanical crafting cells | 9 | 36 | 0 |

**Controls.** Use [refinery_hall.py](../../../tools/mcbotty/scenarios/refinery_hall.py) at y108. Each refinery had its own Mechanical Crafting Module and nine crafters. Four [copies of the ordinary recipe](grid.png) were loaded per grid, then Craft All. In the [excluded pilot](pilot.csv) stepping frozen ticks left all 4,032 work pending for 100 observations (6,041–6,140), despite a stored 64 RPM. Production resumed on unfreezing. The measured trial kept production live. [Remaining work](compact-work.csv) started at 4,032 per lane. One lane ran at 8,794–8,857, four at 11,234–11,300. Last pending reads were +62. The earlier control's 32 stayed in the first plant, so [four results](four.png) brought total stock to 160. Staging by recorded clicks took 372 ticks for one and 357, 303, 862 and 799 ticks for four. This includes bridge and screen latency. A practiced player's time will differ.

**Feeding.** The [supply ledger](compact-feed.csv) counts all five parts in each drawer. One shared Speed 7 source provided the four 36-item kits by +4, +9, +14 and +19. Four dedicated inlets did it in one pulse. None of those times delayed the next shaft cycle for stocked inputs. One Hall order averaged 34 × 20 / 76 = 8.95 incoming items and 8.42 outgoing items per 20 ticks on Repeat. The output moves as a burst of 32. These are ordinary item ports. The Hall needs neither fluid transport nor a new duct.

## Walk the first order

[Before installation](compact.png) · [Plate seated](fitted.png) · [Commissioned](rail.png) · [Panel](panel.png) · [JEI](jei.png)

1. At (47, −59, 40) put a south-facing Advanced Refinery on a Solar Hearth. Set the right face to Input and the left to Products. A Z shaft one north reaches an Industrial Heavy Water Mill two north. Supports at x45 and x49 straddle a chunk boundary. Run each side conduit one block north to a barrel at z38. Give the inlet barrel a Speed 7 extractor. Extract only Coppermine Conduits from Products at Speed 7. Limit the receiving barrel to 32. Supply one fresh example of the Foundry casting.
2. Approach each support from outside. Fit the left at x44 looking east, use the right at x50 looking west. Both at pitch 48°. The marked 7 × 7 working floor covered x44..50, z37..43. Looking directly into the barrels from behind used z36. The matching front view used z44. The test floor had no walls.
3. The first client disconnected during setup. On reconnect I checked that both supports were unoccupied and the drawer fully stocked, then supplied one plate. From [the ledger](milestones.csv), the staged rig was ready for fitting at 5,414 and the plate was seated at 5,495, an 81-tick interval. Stone at (47, −58, 39) blocked Form. The drawer, charge and stress stayed unchanged. Remove that stone, Form again and wait for Ready. By 5,972 the plant had completed a dry turn. Those next 477 ticks included the refusal, camera travel, menus and captures. The model for the dry turn alone is ceil(1,200 / 64) = 19 ticks. Measured load rose from 3,712 to 4,736 SU.
4. Press Draw 32. The [sampled trace](draws.csv) shows stock at 6,744, paid travel by 6,748, 32 in the drawer at 6,818–19 and 32 in the barrel by 6,821. In a barrel press R on the result and select the bedplate tab. The Normal JEI page showed 14 sheets, eight alloy and four each of dust, shafts and pipes. The ordinary tab still showed eight outputs.
5. Shift-click that stack out. Use the [Machine 33 setup](../machine-33-232/README.md) translated +32 along X. Place the conduits on the floor by hand in Survival instead of filling them by command. [Every click](route.csv) consumed one. The run used 13 east, four north and 13 west, including both bends. Two remained. Set the fixture ports and contents by console. At 11,613 the north barrel held 12 copper and five iron. The south barrel was empty. Set the fourth rule's insert channel to yellow. At 11,723 all 12 copper reached the [receiver](receiver.png). The five iron stayed. The counts held through the 12,110 check. This exercises delivery and stock accounting. Explorer edits have their own two-client test.

## Returning stock

In a separate fixture put five returned pieces in the empty field box. Feed four complete bills through the source. Draw once. The order paid at 14,218. The box reached its 32-piece insert limit and the drawer held five at 14,300–302. Then choose Repeat. With the box still full, the drawer grew to 37, 69, then 101 at 14,675. Stop was confirmed at 14,888. The 128 new and five returned pieces reconcile as 101 + 32. A capped barrel limits export. Use the pause signal if the plant itself must stop.

[Draws](draws.csv) condenses changes between repeated observations. Read times bracket sequential requests. A transport pulse can happen between plant and barrel reads. Check stable rows for totals. A blank paid-travel cell means no paid lot. Travel 0 means a new lot just paid. Each shaft step advances by 64 here, ending at 4,800. On Repeat the next payment takes another tick. Between admissions at 14,524 and about 14,600 the observed cadence matches the model of 76 ticks per 32. At a steady 20 TPS that would be 505 conduits/minute with stock, heat, drive and drawer space.

## Capital and repeat demand

The numbers below are **modeled raw stock units**. They count each ingot, log, bucket or other raw supply as one, irrespective of rarity. Compare the same build across modes, or two builds on the same mode. Timing comparisons use Normal only.

| Mode | Bare refinery ×1 / ×4 | Mechanical grids ×1 / ×4 | Hall with existing heat / new hearth | First 32 ordinary → Hall | Sustained per 32 ordinary → Hall |
| --- | ---: | ---: | ---: | ---: | ---: |
| Easy | 183 / 701 | 254 / 955 | 238 / 292 | 27 → 25 | 25 → 23 |
| Normal | 213 / 819 | 284 / 1,073 | 268 / 329 | 35 → 33 | 33 → 31 |
| Expert | 254 / 983 | 328 / 1,249 | 309 / 394 | 55 → 53 | 53 → 51 |
| Extreme | 543 / 2,143 | 641 / 2,493 | 601 / 742 | 143 → 141 | 141 → 139 |

Reproduce [cost.csv](cost.csv) with [profile_costs.py](../../../scripts/profile_costs.py). For each profile use `producers(recipes(root, mode))`, map `#c:plates/brass` to Create Brass Sheet and add the Mechanical Crafting Module from its shaped recipe. Expand each build as **one order** to share spares across all branches. Add up `order.materials`. Each grid includes one refinery, one module and nine fitted Mechanical Crafters. The bare plants exclude those grid parts. The Hall uses one bare refinery, 54 iron ingots, one shaft and a water bucket. Drive, heating plant, workshop, transport and prior capital are excluded for all three. Retain a Foundry, mold and separate support pair for casting. A player with a spare casting and supports pays nothing extra to Form.

For repeat costs compare 32 standard outputs to the fourfold active recipe bill minus two direct sheets. Compute one lot from empty intermediates, then 18 together and divide by 18 to spread whole batches of shafts and nuggets. The remaining parts still include the copper in four pipes and all higher-tier hardware. A 64-piece order saves four direct sheets. For 256 it saves 16. For 1,024 it saves 64. When fueling or firing the higher-tier parts dominates, that saving alone will do little for delivery rate.

**A Normal replacement estimate.** The two supports tie up two iron blocks and a shaft. The plate ties up four more blocks and uses a quench. At [unlocked shop prices](../../../coppermine/src/main/resources/data/coppermine/copperline/shop.json) buying 54 iron at 8 XP and one eight-shaft parcel at 12 XP costs 444 XP, with seven shafts left over. Avoiding two purchased sheets at 8 XP per draw matches that outlay after **28 draws, 896 pieces**. At 6 XP per ingot and your own press it takes 37 draws. This comparison assumes an existing Foundry, reusable mold, heated refinery, spare drive capacity and free water refills. The plate and supports are recoverable. It excludes labor, power and tooling. The first casting still takes [64 heat deliveries, two tip turns and a 40-tick quench](../../industrial-foundry.md).

## One space, two viewers and a cold restart

From 101, inject another 124 counted conduits through Input and one bill, leaving the capped barrel alone. Choose Draw 32. Follow the last rows of [the draw ledger](draws.csv) and the [longer checkpoints](milestones.csv). Repeat stayed off throughout. A second English client used the same JAR and a separate bridge and Survival character.

| Event | Drawer | Field box | Paid in refinery |
| --- | ---: | ---: | ---: |
| [31 free](held.png), tick 15,695 and reopen 16,081 | 225 | 32 | 32 |
| [Two panels](observer.png), 22,896 | 225 | 32 | 32 |
| Operator [lifts the plate](hand.png), 23,608 | 225 | 32 | 32 |
| Plate refitted, panel reopened 24,248 | 225 | 32 | 32 |
| Save flush 24,498 and [dedicated server restart](restart.png) 25,406 | 225 | 32 | 32 |
| Immediately before raising the barrel limit, 25,545 | 225 | 32 | 32 |
| One exported, 25,546 through 25,549 | 224 | 33 | 32 |
| Next retry at 25,550 and panel reopen 25,784 | 256 | [33](box.png) | 0 |

- Changing the second viewer from Survival to Adventure closed that player's panel and blocked reopening. The original remained open. Returning to Survival restored the second view.
- With 34 stacks of granite and the two spare conduits taking the other 35 ordinary inventory slots, an empty-hand use on the left returned one bedplate to that hand. The support emptied, the other player [saw the service interruption](service.png) and a six-block loose item check found none. Refitting transferred it back. The paid lot stayed in the plant.
- Close the guest, flush the save and stop the server. Start that same save and reconnect. Verify stock **before** changing any receiver rules. Increase only the barrel insert limit from 32 to 33. The new space went to one ordinary conduit from the drawer. The drawer then had room for the whole paid lot. Total remained 289 and the source stayed empty.

## A partial draw travels in the refinery

Supply one more bill with 256 already in the drawer and the barrel set to 33. Start Draw 32. Cut power with a redstone signal before halfway. The ledger shows **2,048 / 4,800** through all four interruptions and disassembly.

1. Move the signal from the front to above the controller before removing the front block. [The stopped carriage](paused.png) held. For each next test introduce the new fault before clearing the previous one. Remove the [rear shaft](missing-shaft.png), power the hearth from below to [cut heat](cold.png), then block the [rear rail](repair.png).
2. Choose Release. At 27,199 the drive load returned to 3,712 SU. Clear the rail, mine the controller in Survival, pick up the single drop and crouch-use it on top of the hearth facing north. At 27,462 the packed item contained one lot of 32 with the same travel and 256 in the drawer. At 27,599 the [replaced plant](replaced.png) still had those values and needed Form. The old commission was gone. After another dry turn, the one paid lot finished and waited at the full drawer.
3. Set spawn chunk radius to zero. Move the only player 352 blocks east. At 28,391 both the refinery and right end failed the loaded test and both block reads reported an unloaded position. Return in Adventure. Remove the barrel cap. While the operator lacked build access, the existing 256 could export through Products. At 28,556 and 28,617 the box held 289 and the Hall still held its paid 32. On restoring Survival the box reached **321**, the drawer emptied and the lot cleared at 28,701. There was no new material supply during recovery.

The first build exposed two display issues. The [goggles](goggles-before.png) reported 3,712 SU at 26,173 with the server drawing 74 × 64 = 4,736 SU. After a refused one-shot draw, the [shortage message](shortage-before.png) still requested copper at 29,310 even though the drawer already held a full bill.

## Reading the repaired controls

On a fresh copy of the same layout, [the network](display.csv) read 3,712 SU at tick 4,508. After Form, the [goggles](coupled.png) agreed with the server at 4,736 SU. [Release](released.png) brought both back to 3,712. The [commissioning samples](commissioning.csv) caught the dry turn at 64, 448, 832 and 1,200 RPM-ticks. Their read intervals are consistent with 19 ticks at 64 RPM.

Choose Draw 32 with no parts. After the refusal, supply one full bill and leave the panel open. At 5,815 the [refilled panel](refilled.png) said Ready. All 34 parts remained and no lot had started. Press Draw 32 again. This time the charge cleared the drawer at 5,960–61. At 6,034 the paid draw had reached 4,736 / 4,800. At 6,035 the drawer held 32 and at 6,036 the barrel held all 32.

## How many water wheels?

Leave that barrel full. Replace the mill with shafts on x47, y−59, z36 through 38. Put two south-facing small water wheels on the same axis at z34 and 35. Under each, run a water channel at y−60, x46 through 49, with the source at x46. Keep other loads off the shaft. Follow the second half of [the stress ledger](display.csv). Its RPM column records saved shaft speed. An overloaded network still saved 8 RPM while the panel showed zero effective speed.

| Action | Used / available SU | What moved |
| --- | ---: | --- |
| Feed one bill on two wheels | 464 / 512 | The bare refinery turned. |
| Form | 592 / 512 | [Dry turn stopped at zero](two-wheels.png). All 34 parts remained. |
| Release and Form again | 464 then 592 / 512 | The drive recovered and stopped again. |
| Add a third wheel and matching channel at z33 | 592 / 768 | The dry turn finished with all 34 parts still present. |
| Press Draw 32, then remove the third wheel | 592 / 512 | The [carriage](three-wheels.png) had started. Paid travel held at 1,184 / 4,800 at ticks 8,038 and 8,121. |
| Restore that wheel | 592 / 768 | By 8,841–42 the drawer held 32 new pieces, the barrel still held the first 32 and no lot remained. |

## Hookup and discovery

The frame occupies a five-wide, two-deep, two-high work area. Allow extra room for the hearth, drive, pipes and access as in [the field setup](#walk-the-first-order). Facing south, the west face takes Input and the east exports Products. Plan for bursts of 32 out every 76 ticks at 64 RPM with stocked inputs. Each bill brings in 26 items on Easy and 34 on Normal, Expert or Extreme. The two harder bills substitute eight industrial parts for eight sheets relative to Normal.

The optional [Advanced Refinery quest](../../../coppermine/content/chapters/07-quarryworks.json) gained a discovery paragraph. The task still checks `coppermine:quarry/made_advanced_refinery` and [refinery_drawer](../../../coppermine/schema/rewards.json) still gives one packed Barrel Drawer to the team. The quest build, check and preview covered all four generated books.

## From the quest to a working machine

On a new disposable server at seed 673, start on Normal. Keep the same client and use the console to queue Easy, Expert and Extreme in that order. Save and stop cleanly between modes. Rejoin after each restart and verify the **active** mode with `/coppermine difficulty`. The [ledger](profiles.csv) records observation ticks. It includes GUI time and setup, so use it to check the order of events, not crafting speed.

1. **Set up a repeatable claim.** In each profile the fixture cleared the test character's inventory and belt slot, supplied the water and lava fan lessons, completed the four prerequisites of quest `3385D580B3540820`, revoked the Advanced Refinery advancement and reset this one quest. It opened the card by ID. This skips the earlier progression and the search for the card.
2. **Earn the receipt.** Start with zero refineries and zero drawer rewards. The console supplied the five parts. In Survival, place each part into the [Project Table grid](normal-assembly.png) and shift-click the result. Only then did the advancement check pass. The inventory contained one refinery and no packed drawer.
3. **Check the claim.** Click the team reward. [One drawer](normal-claimed.png) arrived. Scroll down to the [Hall instructions](normal-hint.png), reopen the card and click the same reward again. The count stayed at one. Resetting the test fixture between modes lets each mode exercise the full claim.
4. **Use that refinery.** Crouch-place it on the hearth at the ledger's x coordinate, y−59, z40. The console set up the drive, supports, ports, one casting and one bill. Seat the casting by hand, Form and Draw 32. Verify the full bill at the end of the dry turn, an empty drawer and no open payment after delivery, and exactly 32 in the receiving barrel.
5. **Compare recipes.** Press R on that barrel stack with Sort Hovered unbound. The crafting tab showed eight in every profile. Switch to the bedplate tab with Shift+Page Down. Check the label and parts against the bill charged in step 4.

| Hall page | Sheets | Extra parts | Items paid | Conduits delivered |
| --- | ---: | --- | ---: | ---: |
| [Normal](normal-jei.png) | 14 | — | 34 | 32 |
| [Easy](easy-jei.png) | 6 | — | 26 | 32 |
| [Expert](expert-jei.png) | 6 | Four Pressure Frames and four Ceramic Seals | 34 | 32 |
| [Extreme](extreme-jei.png) | 6 | Four Frame Banks and four Thermal Regulators | 34 | 32 |

On each rejoin, before resetting the claim, every previous rig still had 32 in its barrel and no paid or stored output inside. This exercise used completed draws across profile changes. At ticks 18,553–18,555 the four barrels together held 128 conduits. The [separate restart trial](#one-space-two-viewers-and-a-cold-restart) kept a paid lot on Normal.
