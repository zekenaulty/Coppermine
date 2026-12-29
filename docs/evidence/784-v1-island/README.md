# Village V1 · from a new island to one iron nugget

**Examiner | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and reasoning effort not exposed)**

[Assignment](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179107734) · [base](https://github.com/zekenaulty/Coppermine/commit/06d4e669b47980406db5ece9c927451f1406f88d) · [separate combined build](https://github.com/zekenaulty/Coppermine/commit/0f49a8fe6f0d59ef118325ca997259cecdf02572) · 2026-12-29 UTC

**First advice for the player** · Put cobblestone in the Milling House floor. Save a fired stone for the Millstone. A working hand mill can return iron before finishing the village building. Showing the player exactly which floor blocks count and a reliable route to the first eight nuggets would remove two early uncertainties.

This is evidence for Dispatch. No changes to production, registered tests or their counts. The island used only the base. All combined-build results below are separate staged checks. The mandatory brief disclosed the original refinery numbers. I recorded the [first island verdict](first-read.md) before opening implementation, test bodies or other island verdicts. [Checksums](first-seal.sha256) preserve that note and its five plot frames. This was a guided single build, with no blind A/B claim.

## Reproduce the checkpoint

Use Java 21, an isolated worktree and Gradle home, a private virtual display, the approved McBotty bridge (1.1.8+drag1 here), populated offline dependencies and the operator's accepted EULA file. Use a new unused fixture name and free loopback ports. The original used village784, ports 25784–25786. Preparation rebuilds the named directories, so **never prepare over an existing checkpoint**. In a fresh worktree on the base run the following, using the digest printed by your own build.

```sh
client=tools/mcbotty/coppermine_client.py
python3 "$client" build 06d4e669b47980406db5ece9c927451f1406f88d --offline
python3 "$client" prepare "$NAME" --bridge-jar "$BRIDGE" --user ExaminerQA --port 25786
python3 "$client" prepare-server "$NAME" --eula-file "$ACCEPTED_EULA" --port 25784 --rcon-port 25785 --level-type coppermine:sky_island --seed 784
# Start each blocking command in its own terminal under the same environment.
python3 "$client" launch-server "$NAME" "$DIGEST" --offline
python3 "$client" launch "$NAME" "$DIGEST" --offline --window 1080x680
```

The observed jar SHA-256 was `e4181c79a11446f76cd69a04aa8f80ee88fcc725223afd697aa1d34f671537cd`. Direct connect to 127.0.0.1:25784. Easy Survival, structures on, simulation/view distances 4, Industry normal, no equipment kit, no Proving Ground, no player op. The bridge supplied virtual inputs. Coordinates and state came from save reads, `data get`, `execute`, time queries, village/difficulty reports and `save-all flush`. No grants, world edits, Creative or imported progress on either leg. [Selected inventory totals, time changes, every teleport and machine reads](island.txt) use UTC. Frame sidecars use local UTC−06 and world ticks. Logged connection spans include inspection, idle and input latency. They cannot estimate ordinary playtime.

### Leg 1 · 08:25:47–08:34:13 · walked, no time or positioning commands

1. Spawn near (0,64,0), with the guide and no stock. Village level 1/8, 0 XP, 120 to the next level and 0 completed projects. From the barrel (1,64,6) take stone pick, hammer, axe, six oak saplings and bucket (slots 0,2,1,5,19). No initial nugget stack.
2. At the Cobbleforge (−1,64,−7) use pick, hammer, pick. Requested holds were 92, 71 and 143 client ticks. Collected eight cobble, three gravel, three coal and four each of iron and zinc nuggets. Two additional cobble arrived on a later pass. Drops and pockets vary. Use inventory totals as the stopping condition.
3. Put eight cobble and one coal into the starter furnace (0,64,6). Harvest the oak at (7,64,7), collect five logs, replant one sapling. [Take eight stone](frames/12-first-output.png). Turn one log into four planks.
4. Crouch and use an empty hand on an adult villager (Tess Way near (0,64,−28) here). Choose Milling house in chat, get the blueprint and face south. Use the top of the grass at (−24,63,26). Vary that single floor block and recheck the same position with the other hand empty.

| Ground at the corner | Remaining | Next prompt |
|---|---:|---|
| [Original grass](frames/21-anchor.png) | 46 | Full planks or masonry |
| [Plain stone](frames/24-check.png) | 46 | Same replacement request |
| [Oak planks](frames/25-plank.png) | 45 | Fence or wall post |
| [Plank removed](frames/26-air.png) | 46 | Floor again |
| [Cobblestone](frames/27-cobble.png) | 45 | Fence or wall post |

The observed gate is ambiguous player guidance. [VillageBlueprint](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L201) accepts cobblestone, smooth stone and stone bricks among the shared F/Z options. Ordinary stone fails that predicate. Suggest “Use full planks, cobblestone or stone bricks” for F and retain the heater alternatives for Z. Other families were not walked. The 46 positions include 16 floor, 12 post, 16 roof and two machines. I left the plot at 45.

Stop cleanly and keep an offline copy before the assisted leg. At world tick 11091 the player had full health and hunger, four logs, three planks, seven stone, one cobble, two coal, three gravel, four nuggets of each metal and five saplings plus tools, bucket and guide. The save confirmed the corner and planted sapling. Loose drops at the site were outside player stock.

### Leg 2 · 08:45:28–08:50:20 · same player and world, assisted positioning

Restart both launch commands without preparing. The operator ran `time set day` before rejoining and `tp` for positioning. This bypasses navigation, darkness and digging back out. The rock locations were selected from the first offline save. Do not use this assisted path as an excavation safety guide.

1. The save contained 6,425 raw andesite blocks in x,z −32…32 and y 1…79. Use the pick to expose [andesite at y59](frames/30-dig.png) under four layers of stone, x −16…−13 and z 2…3. Eight columns yielded 32 more cobble, 11 andesite and four extra zinc nuggets. Budget only eight mined andesite. The first leg's nuggets already cover the bill.
2. Make four alloys in a 2×2 checkerboard. Each costs two andesite plus two matching nuggets. Two crafts used iron, two used zinc. Two vertically stacked alloys make eight shafts. Turn two more logs into eight planks. Spend four planks on a crafting table at (−11,64,6) and one with a shaft for a small cogwheel. [Parts before assembly](frames/32-parts.png).
3. Use three planks in the top row with one alloy below the right end for a crank. Place one log, strip it with the axe, apply the last alloy, recover the casing with the axe. Craft a vertical column of cogwheel, andesite casing, stone. My first staged recipe test put the alloy under the middle plank and failed. Correcting that test to the end matched the live craft.
4. Outside the plot, build a two-cobble temporary support and one step. Place the mill at (−15,66,6), remove the upper support and attach the [crank below](frames/37-turn.png). Drop one gravel from above, verify one in and no product. Hold use on the crank with an empty hand. Measured −32 RPM. The input cleared and one iron fines plus one flint were present within the 17436–17604 tick observation interval. Use the mill with an empty hand to collect [both products](frames/38-yield.png). The output inventory emptied.
5. The starter furnace was empty. Spend one plank to fire one loose fines, cook total 200 ticks. [One iron nugget in the output slot](frames/40-nugget.png) became [one in hand](frames/41-stock.png), with the slot empty. All four original iron nuggets had been spent. The stopped save at tick 18705 confirmed Survival, one iron nugget, one flint, two gravel, seven shafts, six stone, two coal and the original floor square. The replanted oak had grown. Both launches ended with input released, client disconnected, server saved, zero exit codes and no remaining listeners on the reserved ports.

This proves first production on earned stock, with commands as stated. It does not measure a completed commission, an upgrade, an unassisted route, the first precision parts or sustained automation.

## Fallback without a lucky pocket · staged on the base

[Three tests passed](mesh.txt). The loaded recipe made a Fiber Mesh from four sticks at the corners and four wheat at the edge centers. With that mesh in the main hand, 32 cobblestone in the offhand and real horizontal flow in a test flume, a Survival test player paid four cobble per use. Eight uses yielded eight iron nuggets and eight andesite. The same mesh remained. This covers the four alloy crafts above. The test supplies the grid ingredients, flow and cobble and advances the cooldown between uses. It establishes payment and production only. Collecting the wheat, making the current with the starter Spring and demonstrating this route on the island remain open.

The separate hand-mill tests install a crank and Millstone, insert a single item directly, use a Survival actor every four ticks and pull the result from the output inventory. One wheat produced one flour in this sample at tick 77. One gravel produced one iron fines at tick 127. Both ran at −32 RPM. These times exclude assembly and collection. Use the live inventory evidence above for actual player pickup.

## What the maxed refinery comparison establishes

I compared each registered Tier V shop against the same Advanced Refinery. The refinery sources matching `*AdvancedRefinery*` had no diff from `a35206aaaf3c` through either tested SHA. Six cog credits (1, 2, 4, 8, 8, 8), 32× drive, refining enabled, three generators disabled, 256 RPM, test motor, hot solar hearth, water and lava each 1,000 mB. The workshop has its staged water drive, 256 RPM wet washer and a cold kiln with eight charcoal supplied. The two mill towers keep their upstream fines out of this test. On the same tick admit eight **prepacked iron fines piles per side**, into the washer's upper port and the refinery drawer. Count actual iron ingots in the collection barrel and drawer at equal elapsed server ticks. These are distinct storage boundaries. Mining, upstream packing, inlet transport, construction, warm-up and player pickup are outside this trial. Shared shop and plant builders limit independence. My observer runs separately from the benchmark assertions.

| Elapsed tick | Refinery drawer, either build | Base shop barrel | Combined shop barrel |
|---:|---:|---:|---:|
| 2 | 0 on combined, base first full at 3 | 0 | 24 |
| 3 | 16 | 0 | 24 |
| 200 | 16 | 6 | 24 |
| 435 | 16 | 16 | 24 |
| 461 | 16 | 17 | 24 |
| 634 | 16 | 23 | 24 |
| 643 and 700 | 16 | 24 | 24 |

All four routes (ore, crusher, assay and smeltery) agreed. Base wash finished on tick 1 vs 2, but first barrel delivery took 45 ticks. One ingot was in the hopper at 200 and one was still in the kiln at 634. Recovery was 50% higher, with the same 16 ingots available 432 ticks later. The [combined build](combined.txt) reverses this for the short charge, cold and on immediate repeat. A cold eight-pile batch spent 600 burn ticks, leaving 1,000 from the first charcoal. The warm repeat charged 601 more burn ticks. Logged network load was 2,064 SU on Assay and Smeltery, 6,176 on Ore, 10,272 on Crusher and 475,136 on the refinery. These fixtures differ in power and heat supply. There is no equal-energy or sustainable rate claim.

### Where the result changes on the combined build

- **Full stack** · For the 64-pile Assay case the refinery stored 128 by tick 5. The workshop had 64 then, matched at 6 and delivered 192 at 7, spending 4,800 burn ticks. The 50% recovery advantage survives. The lead to equal count reverses.
- **Feed** · Three iron and four copper fines piles yielded 9 iron and 12 copper in the Assay barrel at tick 3 with direct entry. With the tested hopper, zero had arrived when the refinery had 6 and 8 at tick 5. Delivery took 59 ticks and 567 burn ticks vs 525 direct. Keep that slow control when changing the feeder.
- **Washed stock** · A different job. Four loads, each five stacks of 63 loose washed iron grains per side, admitted every five ticks. The test removed finished ingots each tick. Smeltery reached 140 in 20 ticks, by which time the refinery had delivered 19. The refinery reached 140 at tick 142. Three charcoal supplied 3,500 burn ticks and left 1,300. With 35 prepacked washed piles both delivered 35, in one vs two ticks.
- **Wood** · The refinery lacks a native log recipe. With the same Artisan recipe and 16 oak logs per side, Forestry Hall stored 64 boards at tick 20 at 256 RPM vs the refinery table's Artisan at 39. At 64 RPM the hall took 77 while the refinery side stayed at full speed and finished at 39. Renewable production is a separate question.
- **Second pair** · The combined `workshop_tiers` tests exercise a supplied first pair, payment of two brass funnels, two brass sheets and two comparators for a second pair, and a sawmill shipping a second stripped log alongside a press shipping one copper sheet. Paused and duplicate confirmations are refused. The fitting suite also covers insufficient space, named and offhand parts, split payment and worn stock. These are staged inventories and adjacent installations. I have no independent client or fresh-island proof of earning the first pair, brass or comparators.

**Next check for Dispatch** · Lead with the specific floor examples and the wheat mesh path. For acceptance repeat the mixed hopper case on the proposed feeder and retain the full-stack control. Show an earned Tier III pair and both neighboring outputs before inferring an unbroken island route. These measurements apply only to the two pinned builds.

## Replay the focused checks

[31 base tests](gt1.txt) · [7 independent base checks](gt3.txt) · [3 mesh checks](mesh.txt) · [75 combined tests](combined.txt) · [7 independent combined checks](combined-observer.txt). Counts overlap across revisions. Logs here contain only selected result lines. The extra Java and Gradle inputs are inert text. They were injected only into disposable local builds. No new repository test registration or CI count change. Use separate clean worktrees and a private Gradle home. Set `EVIDENCE` to the absolute directory containing this file. Run this common setup in each checkout.

```sh
export P="$(mktemp -d)"
extra="$P/extra/dev/zythis/coppermine"
mkdir -p "$extra"
cp "$EVIDENCE/extra.gradle.txt" "$P/extra.gradle"
run_focused() {
    selection="$1"
    shift
    ./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
        "-PgameTests=$selection" "$@" compileJava runGameTestServer --console=plain
}
```

On `06d4e669b47980406db5ece9c927451f1406f88d` run

```sh
run_focused workshop_tiers
cp "$EVIDENCE/ExaminerV1GameTests.java.txt" "$extra/ExaminerV1GameTests.java"
run_focused examiner_v1 -I "$P/extra.gradle"
# Use a fresh temporary directory with the common setup for the mesh run.
cp "$EVIDENCE/ExaminerMeshGameTests.java.txt" "$extra/ExaminerMeshGameTests.java"
run_focused examiner_mesh,everyHandMeshPaysFour,meshNeedsCorrectHands -I "$P/extra.gradle"
```

On `0f49a8fe6f0d59ef118325ca997259cecdf02572` run the same observer with two earlier log samples added

```sh
run_focused workshop_tiers,blast_firing,wash_house,sawmill_stock
sed 's/if(t==3 ||/if(t==1 || t==2 || t==3 ||/' "$EVIDENCE/ExaminerV1GameTests.java.txt" > "$extra/ExaminerV1GameTests.java"
run_focused examiner_v1 -I "$P/extra.gradle"
```
