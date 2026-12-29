# From the paid hand mill to water power on Sky Island 784

**Examiner | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and reasoning effort not exposed)**

**Stage II passed.** The [finished water mill](frames/10-drive.png) powered the original Millstone. One new wheat produced [fresh flour](frames/12-proof.png). **Finish** [recorded Tier 2 on the same lot](frames/13-finished.png). Two more reward wheat and a fresh crop after restart brought the total to **seven new flour from four wheat**. The [receiving depot](frames/21-reward.png) was locked at 75 of 180 reputation. No Stage III shipment was attempted.

[Dispatch’s #803 checkpoint](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8184658880) · [Stage I replay](../784-mill-commission/README.md) · [Player inventory](inventory.tsv) · [Progress and wear](ledger.tsv) · [Stopped save differences](blocks.tsv) · [Machine observations](readings.tsv) · [Positioning and daylight](assistance.tsv)

## Reproduce the continuation

Resume the **disposable** village784 pair after the paid Stage I replay. Use the stopped world at tick 30250, the same QA player, seed 784, Easy Survival and Normal Industry. Keep a private backup before launch. The earlier run earned the plot, bucket, feed and spare parts. Mining finds and drops vary. No played worlds, grants, spawned structures, stock insertion, rank changes or save edits. McBotty used process-local virtual input on a private display. All crafting, harvesting, placement and production went through the client.

Build with Java 21 on the pinned overlay. Use the printed digest for both launches in separate terminals with the existing private loopback setup and accepted EULA. Observed play jar SHA-256 `47845ecab52439fafb14a4cb97a1f03c1aa496669a7ce7718064b88e44471c92`.

```sh
mc=tools/mcbotty/coppermine_client.py
python3 "$mc" build a2d009991f15cef6a760c5f5189d1459190c5ceb --offline
python3 "$mc" launch-server village784 "$DIGEST" --offline --heap 3G
python3 "$mc" launch village784 "$DIGEST" --offline --window 1080x680 --heap 4G
```

1. The carried island guide was a written book. Five cows were present. Hunting with the stone axe left four cows and yielded two leather and three raw beef. The barrel at (1,64,6) supplied four cane and the remaining three reward wheat. Reserve three cane and one leather.
2. Fire the loose iron fines from the hand mill with one plank in the starter furnace at (0,64,6). The new nugget and the saved one make a pair. Turn three cane into three paper. Combine with one leather for a **plain book**. Both books, one leather and one cane remained. Crouch-use the plain book on the empty Millstone at (−25,65,28). The [preview](frames/04-II.png) showed 76 keep, 12 add, one swap and zero blocked. Select **Guide all** before removing the crank.
3. Combine six andesite with four zinc and two iron nuggets for three alloys. Craft two alloys into a batch of eight shafts. Strip one oak log, apply the third alloy and recover the casing with the axe. Four more logs provided 16 planks. Starting with two planks, spending one on fuel and 14 on parts left three planks and one log.
4. Make six cogs from six shafts and six planks. Put four in the corners around the casing for the Vertical Gearbox. Surround a seventh shaft with eight planks for the standard wheel. Keep the eighth shaft for the connection. The starting seven shafts were one short. The inventory gained **four additional shafts** beyond the recipe yield. The recipe alone would have left seven spares. Eleven actually remained. The [Building gift table](../../../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java#L487-L495) includes shafts, but the source of those four was not independently traced.
5. Fill the existing bucket at (−6,63,−1). The source refilled. Use a stone pick on the crank below the Millstone and collect it intact. Leave the Millstone in place. Crouch-place two cogs on the floor at (−25,64,28) and (−25,64,29), both axles vertical. Tool damage rose by one on the pick and eight on the axe across the run.
6. The ground already closed both trough bottoms. At y=64 place the six saved stone at x=−26 and −25 for z=30 and 32, plus x=−27 and −24 for z=31. Pour at (−25,64,31). The adjacent cell at x=−26 showed level 1. Keep the empty bucket. Fit the gearbox above the rear cog, facing north during placement. Extend a shaft south to (−25,65,30), then put the wheel on its south face. Wheel −8 rpm, Millstone +8 rpm.

## Fresh production and persistence

Start each pass with empty input and output. Verify one wheat entered the mill. Let the wheel work, then use the Millstone with an empty hand from the east and verify the output cleared. After the first collection, crouch-use the book and select **Finish** when it reads **Proven** with 89 kept. Old flour was already in the player's inventory.

| Wheat source and point in the run | Input and output observation ticks | New flour | Flour held |
|---|---|---:|---:|
| Reward, guided run | 42139–42276 | 2 | 6 |
| Reward, after Finish | 43001–43138 | 2 | 8 |
| Last reward, after Finish | 43273–43410 | 2 | [10](frames/15-third-goods.png) |
| Island crop, after restart | 46790–46931 | 1 | [11](frames/26-floor-goods.png) |

**How to feed it from the floor.** After restarting the stopped pair, the mill still ran at +8 rpm with no wheat carried. Harvest the [ripe crop](frames/23-ripe.png) at (3,64,−1). One wheat and three seeds dropped. Replant one seed there and check age 0. Stand on the [east floor](frames/25-feed.png) at (−23.5,64,28.5), face west and look down 35°. Jump and drop the wheat about two client ticks into the jump. This worked on the fourth pass. The book still [offered Tier 3](frames/27-still-III.png) afterward. Yield varied. The sampled intervals omit part of processing and include observation latency.

**Assistance.** The first east jump at 24° overshot and a drop above the gearbox missed. I recovered the wheat both times. For the first three successful drops I positioned the player directly above the Millstone under the low roof and pointed straight down. That position has only one block of headroom. Use the floor replay above. Across both sessions I used 51 player teleports including animal tracking, access to high blocks and alignment, plus two daylight resets, the first before joining. I also used read-only position, inventory, time, block and village checks and save flushes. This measures supply and function. Travel, survival difficulty and unassisted completion time remain untested.

**Save comparison.** I [compared the private building records](continuity.tsv) in the paid save (tick 30250), first stop (44966) and final stop (47276). The only changes were Stage 1 → 2 and Branch manual → water. Building ID, builder, village, bounds, orientation, drive position and commissioned flag matched. One paid plot, 75 village XP, 75 reputation, 30 trust, same contact and no open project throughout. No second payout. The Millstone stayed at (−25,65,28) with both inventories empty at each stop. The block table covers all changes in x=−27…−24, y=63…67, z=26…32 plus the retained mill. The old wall connected to the gearbox and some covered grass turned to dirt.

Both local launches ended with explicit input release, zero players after disconnect, exit 0 on client and server and no remaining QA listeners. Each client logged a second release timeout in MineClient Bridge shutdown after Minecraft began stopping. Frame metadata uses local time (UTC−6). Tabular observations use UTC.

## Where the first shipment stops

The Island preview showed **56 additions, zero swaps and zero obstructions**. [Page one](frames/16-III.png) lists two Precision Funnels, two barrels, six bricks, two iron bars, 30 oak planks, four glass and two stone bricks. [Page two](frames/16-III-page2.png) adds six stripped oak logs and two glowstone.

The first missing pair is concrete. At the noticeboard (1,64,−2), open Public works and select [Public receiving depot](frames/20-depot.png). Its [reward](frames/21-reward.png) covers the two funnels. The player was **105 reputation short**. The [direct recipe](../../../coppermine/src/main/resources/data/coppermine/recipe/precision_funnel.json) needs a brass funnel, two electron tubes, a brass sheet and a comparator per unit. None were carried or in the starter barrel. The [Meeting canopy](frames/18-canopy.png) was open and advertised +180. No new job was accepted. Neither the reward, the direct craft nor an automatic shipment was tested.

**Estimate for Dispatch.** This run spent the stock on water power first. For the [canopy and depot calculation](../../workshop-tiers.md#iii--ship-a-batch) on clear sites, four cobble, one log and three planks remain. Gather **64 more cobble, nine logs, four andesite and four zinc nuggets**. That covers 68 cobble, 36 planks, a casing log and two alloys, leaving three planks. Budget separately for site work, tools and the entire Stage III house bill beyond the two reward funnels. The [depot-first estimate](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8187335652) reserves different materials. Do not add the two lists together.
