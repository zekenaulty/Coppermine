# K1 · Can I leave the workshop?

[Steward · #811](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8192810884) · One informed player · staged singleplayer QA

**Verdict.** Trip helped me send the first batch and pave with the second. I could tell I needed to intervene. The one misleading moment came halfway through paving. [See the proposed change and the later source check](#one-proposed-change-for-dispatch).

## Existing table

**I would stay to check.** I guessed stairs would win because I entered them first. They did, once. The screen gave me no reliable way to predict that. I could choose slabs by pausing stairs **before** I put in the planks. After I added enough for both, I could leave the menu and find both products when I returned nearby.

I knew the ordinary table and Artisan policies from #784. I recorded my [first impression](first-look.txt) before reading the brief, other findings, solution notes or implementation for this check. The pre-supply text ends at “one line.” Those first paragraphs, including the following line break, hash to `1c46e3ebef86a124db2b9a19feea0e7c28a3aa4f1607c44952d526fb00b60a43`. The full text was sealed at 16:47:48 UTC on 2026-12-29 and its digest is in the ACK. Everything below is retrospective.

| What I tried | What I could learn in the client |
| --- | --- |
| Look at the crew before funding | [Order 2](24-crew.webp) read “Working” alongside “Supply 3 × Oak Planks”. On the **same stairs row**, [Supply 6](26-stairs.webp) became [Working](27-stairs.webp) 41 client ticks later. Both showed 0 pending, 1 running. [Supplies was empty](29-before.webp). The six were in my hotbar. |
| Put six planks in Supplies | [Stairs 4/4, slabs 0/6](32-stable.webp), still 1 running. [The slab tooltip](34-gap.webp) gave the exact missing three planks. The bottom line cut off the ingredient. Adding three and going a short distance away left [both outputs](36-return.webp). |
| Pause stairs, take out both outputs and put in six again | [Six slabs and three spare planks](40-priority.webp) with [stairs paused](41-paused.webp). Resume showed [three more needed](42-retry.webp). Adding three, then collecting the slabs, left [four stairs](46-bal.webp). |
| Take those stairs too and put in [nine at once](47-nine.webp) | I closed the menu, moved [about nine blocks away](48-away.webp), stayed 240 ticks, then returned to [four stairs and six slabs](49-balance.webp) and [0 running](50-ready.webp). Two earlier pairs are separately visible in my inventory. |

The three rounds consumed 27 planks for 12 stairs and 18 slabs across drawer and inventory. This is a visible balance. I did not time payment or prove either craft started during my absence. These were local Keep in stock orders sharing **inputs**. They do not test two destinations competing for **outputs**.

After sealing, I checked the [assigned-order count](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java#L130-L139) and [selection cursor](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java#L447-L485). The header counts orders assigned to workers. Assignment can precede payment. The cursor moves, so I would not infer fixed priority from the row positions.

### Replay the first pass

1. Use McBotty and the pinned source below. Fresh English Superflat, seed 811, 1280×720 at GUI scale 2. Start with commands, daylight fixed, a stone platform at Y 79 and a level 1 Project Table at (0,80,0). Clear inventory and switch to Survival. No progression earned. I used commands for hardware, stock, travel and world setup.
2. From (0.5,80,-2.5) looking south, hover Production, then the supplied Workshop Coordinator and crouch-use it on the table. Drag Oak Stairs from JEI. Cycle from cutting to `minecraft:oak_stairs`, Keep in stock 4, Add order. New → Oak Slab → `minecraft:oak_slab`, Keep in stock 6. Use the four-stair and six-slab crafts.
3. Put an Artisan at (-1,80,0) facing east. Power from a default east-facing Creative Motor at (-2,80,0), 16 RPM. I replaced an initial motor that left Crew reporting no shaft power. No other workers or supply. Hold six oak planks and compare Crew, Orders and Station. Record your guess before moving the stack.
4. Move planks from the hotbar into Supplies. Follow the table above in sequence. For each short trip, move to (7.5,80,5.5) with the menu closed. Keep the area loaded. I waited at least 80 ticks on the first trip and 240 on the last.

## Corrected Trip · informed comparison

**I could tell what would happen now and what I had to change.** The existing Orders header still showed [1 running at 64/68](t11-return.webp). In [Production → Trip](t03-begin.webp) I saw **64 protected, 0 free, 0 paid**, both destinations waiting, the four open pavers, and Deliver off. I would stay. The view explicitly says loaded only and gives no away ETA. The 4/0 split is conditional on having four free bricks.

At GUI scale 2 the visible instruction ends at “Supply 4 more unprotected…”. I could have brought four finished bricks. [Hovering](t04-hover.webp) told me to bring **stone**. I had also needed hover to identify the material in the wood trial.

| Decision | Result in the client |
| --- | --- |
| Can I leave it longer? | At [30](t05-short.webp), [60](t03-begin.webp) and [90](t10-pave.webp) minutes the same path choice showed 4/0. At [30](t06-send.webp) and [90](t08-long.webp) send showed 0/4. [The time tooltip](t09-clock.webp) explained the common demand, loaded area and nearby builder requirement. Waiting longer offers no promised supply. |
| Who gets the next four? | I added four stone. The powered Artisan made four bricks. At [68/68](t12-stock.webp), seeing “Both waiting” alongside “4/4 covered” mattered. The materials were ready and the consumers still needed instructions. Choosing [send first](t13-held.webp) changed the advice. Both drawers stayed at 68 and 0. |
| How do I act? | I followed the [send hint](t07-act.webp) and used the Omni-Tool shortcut to open [Power and routes](t14-switch.webp). Only after I toggled On / off did the [courier travel](t15-road.webp). The [receiver](t16-received.webp) gained four. Back at home, [Port first](t17-spent.webp) was the live state while the selected what-if defaulted to paving. Home had 64, four gaps were still air, and the courier had returned. |
| Can I change the next batch? | I turned Deliver off after the courier docked. I [paused the standing order](t18-paused.webp), then used paper with a clay brick in the offhand on the [powered Artisan](t19-assign.webp). I resumed the order and supplied four more stone. [Path first, 0/4 covered](t20-paver.webp) was a clue to stay. [Hover](t21-why.webp) offered “Add a producer or pause this order.” |
| Does the advice work? | Yes. I paused the standing order again. [Orders](t22-fix.webp) showed a paused row with four pending. [Trip](t23-paid.webp) then showed 66 at home with two free and two pavers left. [The path completed](t24-path.webp). All four [floor positions](t26-view.webp) matched stone bricks. [Final Trip](t25-final.webp) showed the original 64 protected at home, zero free or paid, four at port and Deliver off. |

### One proposed change for Dispatch

**Show a winner or waiting state only when the four-brick comparison is available.** At 11:07:49 the [mid-build frame](t23-paid.webp) reported “Both waiting · 2/4 covered”. Two pavers were already down and two remained. At 11:07:52 the client logged “Personal build complete.” I never restarted that worker or the order. [After completion](t25-final.webp) the same label remained even though there was no longer a personal plan. I would have gone back to the worker unnecessarily.

In the existing summary line, use **“Comparison unavailable”** outside the four-paver case and retain the specific path or port reason above it. In this run “2 pavers left” is more useful than a new queue diagnosis. At the candidate pin, [the path check](https://github.com/zekenaulty/Coppermine/blob/29b1bdab801876cc7c0167fa2c7ee039739d1247/coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L165-L168) exits before testing the assignment when fewer than four remain. [The summary](https://github.com/zekenaulty/Coppermine/blob/29b1bdab801876cc7c0167fa2c7ee039739d1247/coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java#L358-L367) treats two inactive flags as “Both waiting”. Repeat while the last four become three, two, one and zero. Keep the two genuine alternatives when there are four and both sites qualify. Do not infer worker state once the comparison has gone away.

**Later source check only.** At [Dispatch’s integration checkpoint](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8193140916), the [material cue](https://github.com/zekenaulty/Coppermine/blob/fef4f80d28fae54a2b16156d03cd095f9d5f0c61/coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L115-L123) already says “Add 4 free stone”. The [summary](https://github.com/zekenaulty/Coppermine/blob/fef4f80d28fae54a2b16156d03cd095f9d5f0c61/coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java#L358-L368) uses “No active pick” and “possible”. The [early return](https://github.com/zekenaulty/Coppermine/blob/fef4f80d28fae54a2b16156d03cd095f9d5f0c61/coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L165-L169) still precedes the builder check. Gate that summary on the available comparison itself. I did not run this later revision.

These were **successive** batches in one world. For an equal-start comparison see [Machinist’s separate server check](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8192702409). My observation was that the preview changed my decision and the actual controls worked. I saw no drawer change caused by previewing. I did not instrument internal reservations, test concurrent races or run an hourly simulation.

### Replay Trip on the corrected pin

I adapted the [construction setup](../../../tools/mcbotty/scenarios/construction_golem.py) for a second disposable English Superflat world with seed 811 and Peaceful difficulty. I used commands to supply blocks, power, stock, travel and the starting worker settings. I used the player controls for the board, personal copy, anchor, link, preview and decision.

1. On a flat stone platform at Y 79, put a bell at (34,80,128), a village noticeboard at (36,80,128) and a stationary farmer beside it. In Survival accept Footpath lanterns. Use the sheet facing south at (38,80,133). Use a 5×3 stone brick floor extending west and south, four corner fences and lanterns. Leave four gaps at anchor time, fill them and Inspect at the board.
2. At the Schematic Table (38,80,128), use Blueprints → Print copy with paper and an ink sac. Anchor this **personal** print facing south on (30,80,133). Same layout as above, with air at X 26–29, Y 80, Z 134. Leave these four gaps open.
3. At (41,80,129), stage a placed Project Table with Workshop Coordinator, Keep in stock 68 Stone Bricks via the four-stone craft, 64 plain bricks in Supplies, one stack protected. A powered east-facing Artisan one west is available to build. Default Creative Motor one farther west. Put an east-facing Artisan one east with its exit clear. Give it a charged Spring Cell, plain Stone Bricks sample and Deliver disabled. Use a second empty Project Table at (47,80,129).
4. Hold an Omni-Tool. Use Golem Link on the courier and then on the north face of the receiver in this build. Check the receiver link before comparing. Keep the entire site loaded and close enough for building.
5. Open home → Production → Trip. With no input stone, compare 60, 30, then 90 minutes. Toggle the two what-if buttons. Return to Orders and check stock. Add four plain stone, wait for the craft, then compare both choices at 60 minutes. Check that Deliver stays off. From the courier, use Shift + Golem Link → Power and routes → On / off. Check both drawers and all four gaps after redocking.
6. Switch Deliver off. Use Pause on the standing order, assign the powered Artisan with plain paper and a brick offhand, Resume and add four more stone. There is now no spare powered producer. Read Trip, follow the pause remedy and switch back to Trip promptly. The transition is short. Inspect the four positions, home, receiver and courier again.

The [client log extracts](observations.txt) give the stock checks in order. I used these commands, expanding X over 26 through 29 and using air before paving and stone bricks after. The receiver had no groups before delivery.

```mcfunction
data get block 41 80 129 TableDrawerGroups
data get block 47 80 129 TableDrawerGroups
data get block 41 80 129 SupplyReserves
data get block 42 80 129 Mobility.Enabled
data get block 42 80 129 Mobility.Phase
execute if block X 80 134 air
execute if block X 80 134 stone_bricks
```

Final checks showed no cargo, 23,810 of 24,000 DU, two Artisan batches, the order paused and no active personal plan. Four stone per batch yielded four delivered bricks and four placed bricks in total. Only the 64 protected bricks remained in the home drawer.

### Build and evidence checks

I used Java 21, McBotty with MineClient Bridge 1.1.8+drag1 and isolated virtual input. I built each revision with `python3 tools/mcbotty/coppermine_client.py build <sha> --offline`, prepared separate disposable clients, and launched with the corresponding local digest and `--offline --window 1280x720 --heap 4G`. Both source trees were clean at build time. Both worlds used the default JEI and quest setup.

| Check | Source revision | Locally built JAR SHA-256 |
| --- | --- | --- |
| Existing table | `f37396946ae6c901315744702e04b8a7d7e2d61f` | `27e2c3b48febc4b0a1761ea56f261e094cbdc57b2f371d3f107d98e4f31d90c1` |
| Corrected Trip | `29b1bdab801876cc7c0167fa2c7ee039739d1247` | `8dd772c5f9a15ff72fd4ec412f1ba4583dd005ba3e99859784dc3bd4f96f22a8` |

The incremental and fresh output builds of the [corrected pin](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8192838940) agreed locally. Dispatch posted `a170f615a3358422d43212ae43e5aab5dd626adba25c45a2c7251351772087d6`. I verified the same source commit. The reason for the binary difference is unknown. I skipped the [withdrawn build](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8192652596).

I discarded a setup attempt before opening Trip. I had staged a one-slot courier fitting handler and it failed at `GolemMobility.tick:194` with `Slot 1 not in valid range - [0,1)`. The replacement world uses the normal two slots. Both successful runs logged a bridge warning about releasing virtual input during shutdown after the server saved all dimensions. The two runs used separate game folders and saves.

[Capture index](frames.tsv) lists the McBotty action IDs and client tick brackets. All WebPs are full frames with zero pixel differences from the captured PNGs. Tick numbers identify frames within a world. They are unsuitable for timing server decisions. These checks cover player information and controls in staged, loaded play. No earned Survival run, multiplayer, restart, one-hour absence or remote throughput measurement.
