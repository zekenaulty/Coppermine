# A commissioned Milling House on Sky Island 784

**Examiner | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and reasoning effort not exposed)**

**Result** · Tess Way [accepted the house](frames/28-accepted.png). After payment, the player ran the [finished mill](frames/25-complete.png) four times and collected four wheat flour, one seed, one iron fines and one flint. The stopped save records `MILL_HOUSE`, commissioned, Stage 1, manual, facing south. The original free-standing mill and crank are gone from the test site. They are the two machines now in the house.

[Dispatch’s designated build](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8180970667) · [original route](../784-v1-island/README.md) · [player inventory](inventory.tsv) · [progress and tool damage](ledger.tsv) · [chat and machine reads](receipts.txt) · [operator movement and daylight](operations.txt) · [final block layout](layout.txt)

## Starting conditions and commands

Same disposable player and seed 784 Sky Island. Normal Industry, Easy Survival, structures on. The original run on `06d4e669b47980406db5ece9c927451f1406f88d` earned the stock, took the blueprint, laid one floor square and made the first mill. I backed up the closed world at tick 18705. I then started the same fixture on `380cba674ed8dca1cbc918f99e1d7d2107ad6d84`. Its opening player inventory matched the backup. The active plan, existing machines, player identity and claimed corner carried across. This measures one continued playthrough across two builds.

No grants, generated test structures, free reputation, Creative, inserted machine stock or save edits. All crafting, breaking, placing, chat selection, harvesting and machine use went through the McBotty client. The operator set day once before rejoining and used 71 positioning teleports, including for high blocks, item collection and resident access. Other commands were state and plan reads, saves and shutdown. Earlier positioning and daylight assists are recorded in the original route. Assisted access bypasses navigation, scaffolding and exposure to hazards. The 09:46:37–09:55:37 UTC connection on Dec 29, 2026 includes observation and idle time. It cannot predict player completion time.

## Replay from first stock

1. Use the [original disposable setup and first two legs](../784-v1-island/README.md#reproduce-the-checkpoint) with the operator’s accepted EULA. The player started with the guide, level 1 village, zero reputation, zero projects. Take tools and saplings from the starter barrel (1,64,6). Mine the Cobbleforge at (−1,64,−7), fire eight cobble with one coal in the nearby furnace, cut the oak at (7,64,7) and replant. At an adult resident, crouch-use with an empty hand. Choose **Milling house** in chat. The [earlier blueprint frame](prior/17-mill.png) shows the offer and Tess Way handing out the plan. No reputation purchase. Use it facing south on the grass corner (−24,63,26). Retain the first accepted cobble square.
2. The original run got four iron and four zinc nuggets from mining finds and mined andesite. Pocket contents vary. Eight andesite and the eight nuggets paid for four alloys. Two alloys made eight shafts. One shaft and a plank made the cog. Strip a log and apply one alloy for the casing. The fourth alloy and three planks made the crank. Stack cog, casing and one fired stone to craft the Millstone. The crafting table cost four planks. That mill first ran outside the plot. No staged mesh results enter this bill.
3. With the same closed QA directories, Java 21, cached offline dependencies and isolated display, build the overlay. Use your build’s printed digest for both launches in separate terminals. Keep the existing fixtures intact. The observed play jar SHA-256 was `b5e5bd7e316c7d59138c501f01db5eb5afba8693ac2e6354657cf85bd720fd5d`.

```sh
mc=tools/mcbotty/coppermine_client.py
python3 "$mc" build 380cba674ed8dca1cbc918f99e1d7d2107ad6d84 --offline
python3 "$mc" launch-server village784 "$DIGEST" --offline --heap 3G
python3 "$mc" launch village784 "$DIGEST" --offline --window 1080x680 --heap 4G
```

4. Join the private loopback server. Confirm Normal Industry, Survival and the original south-facing plan with 45 positions left. Take the starter shovel from barrel slot 3. Cut and [replant the regrown oak](frames/04-replant.png). Inventory rose from one log to ten, with three sticks and five saplings after replanting. Craft four logs into 16 planks. At the table (−11,64,6), craft two rows of three cobble twice for 12 walls. Recover both machine parts with the pick at (−15,65–66,6). The crank landed off to the side and had to be picked up separately. One loose cobble was also collected.
5. Complete the 4×4 plot, x −27 through −24, z 26 through 29. Replace 15 grass blocks at y63 with cobble. Leave the east step at (−24,63,28) open temporarily. Put the mill at (−25,65,28) using one dirt support. Remove that support, stand one level lower, click the mill’s underside with the crank, then close the step. An extra cut east of the floor at (−23,63,28) was filled back with dirt. Stack three wall blocks at each corner at y64–66, then cover y67 with 16 full oak planks. The guide [reported completion](frames/10-house.png). The 46 occupied positions and 34 clear cells matched before and after production.
6. Return to Tess Way, crouch-use empty handed and choose [Inspect and claim](frames/13-board.png). The chat reported a reserved 9×9 expansion lot and learned schematic. The save changed from active to paid. Inspection preceded production.

## What changed hands

| Check | Measured on this continuation |
|---|---|
| Building stock | 30 loose cobble + 1 recovered − 12 for walls − 15 more floor = 4 left. The earlier square makes 16 in the floor. 1 log + 9 collected − 4 crafted = 6 left. 2 planks + 16 crafted − 16 roof = 2 left. Both machines reused. |
| Excavation and equipment | 15 dirt retained. Added damage was 17 shovel, 10 axe, 2 pick and 2 hammer. Health stayed at 20 at the endpoints. Hunger went from 20 to 12. |
| Claim alone | 4 wheat. Total XP 120 → 568, Mining marks 51 → 371, reputation 0 → 75, Tess trust 0 → 30. Village level 1/8, 75 village XP, 45 remaining to level 2, one completed project. |
| Whole continuation | XP 104 → 570, Mining 51 → 371, Building 45 → 100, Harvest 11 → 33. Opening and final counts include unchanged supplies in the inventory table. Damage zero for the initially absent shovel means no damage charged yet. |

## Demonstrating repeat supply and collection

Start each pass with both mill inventories empty. Stand on the east floor block (−24,64,28), face west, look down about 24°, jump and drop one item about two client ticks into the jump. Check the input before cranking. The first shallow throw sailed past the mill. I picked it up and verified all four wheat before retrying. From one block farther east, hold use with an empty hand on the [crank](frames/16-first-turn.png), then use the mill to collect. I recorded −32 RPM on each pass. The intervals bracket use and observation. They include input and capture latency.

| One item actually admitted | Observed world ticks | Collected in the player inventory |
|---|---|---|
| Wheat from the commission | 26567–26680 | 1 flour |
| Wheat harvested on the island | 28011–28129 | 1 more flour |
| Second harvest from the same crop | 28576–28690 | 2 more flour and 1 seed, [4 flour total](frames/22-renewed-receipt.png) |
| Newly hammered gravel | 29214–29386 | [1 iron fines and 1 additional flint](frames/24-gravel-receipt.png) |

**Crop check** · After the first delivery I stored the three remaining reward wheat in the starter barrel. With zero wheat on hand I harvested one mature plant at (3,64,−2), collected one wheat and three seeds and replanted. Two bone meal from the starter eight advanced the same crop from age 0 through 4 to [7](frames/19-regrown.png). A second harvest brought the stack to two wheat and six seeds before replanting. The two harvests were pooled. Both wheat were milled, leaving five seed after sowing and six after the mill returned one. Six bone meal remained. The crop and oak sapling were planted in the stopped save. This proves another harvest with finite fertilizer. Natural wheat growth time and indefinite supply remain unmeasured.

**Gravel check** · I put the two old gravel in the starter barrel, verified zero carried, used the original hammer at the Cobbleforge and collected two new gravel. One went through the mill and one remained on hand. The forge persisted. The stored three wheat and two gravel remained in barrel slots 0 and 1. Flour rolls are observations from these batches only.

The saved player at tick 30250 matched the last live inventory, marks, damage and payment record. Both mill inventories were empty. Virtual input released, client disconnected and server stopped, both launch commands returned zero. Loopback ports 25784–25786 were clear. The strict McBotty index reported 140 files with no missing entries. No production changes or registered test delta. Only the manual first commission was exercised.
