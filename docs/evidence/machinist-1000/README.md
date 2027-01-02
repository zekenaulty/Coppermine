# Assigned work while away · #1000

[Decision and limits](https://github.com/zekenaulty/Coppermine/issues/1000) · [player checks](../../mobile-golems.md#working-while-away) · [server samples](dedicated.txt) · [pack samples](archive.txt) · [optional staging code](../../../tools/mcbotty/fixtures/golemsaway/)

## What was exercised

One private loopback dedicated server at a time, Java 21, NeoForge 21.1.268, FTB Chunks 2101.1.24 and Teams 2101.1.12. Flat Overworld, seed 10001000, peaceful Survival, simulation distance 6, view distance 8, empty ticking (`pause-when-empty-seconds=-1`). Real client sessions with local test identities. I scripted movement, FTB commands and disconnects. Sites are far from spawn. Equipment, stock, prints and links were staged. The server ran the work and protection checks. No simulated time, ticking command loop, added mod tickets, ranks or rewards. These are directed tests. They measure neither discovery nor the experience of crafting the initial kit.

### Separate the two failures

* On `d0d3183f2c3f8aecbba6fc981fcd0c050b803ddf`, the single forge and the mixed forge/crank advanced from 3/3 at tick 700 near the owner to 13/11 by 1000 with the owner in the Nether. After last logout the site stopped ticking at 1100 and 1200.
* Restarting the same server with the diagnostic world override `always` got both workers ticking before anyone joined. Through 781 ticks the cuts stayed at 15/14 with both workers paused. A vanilla furnace advanced. I had to set its cook duration to 200 after staging. The pack control below starts with the proper duration.
* With the autonomous work changes recorded in `7c147c70671d9c36079a55790791bca82e91c53a`, same save, selections, links and equipment, no login, ticks 2180–2500 gave 15→25 and 14→21. Both Forging and Honing, cobblestone, wear, tool Mining XP and practice advanced together during these early strokes. The mixed crank reached 32 RPM. The development world kept the diagnostic override.

### Pack without the observer

I built that first candidate locally, checked and staged the ZIP with `scripts/check_demo_export.py` and launched the exported JAR (SHA-256 `4e6f4f444cfbfa549e2716cb38ae0ed8378f8fad77864dbc723ee0b4cca9ef2a`) on a fresh server. No probe classes, manual enabling or permission grants. The generated server config had `always`. Limits remained 500 claims and 25 forced chunks. I did not exhaust these limits or enter folded space.

| World tick | Players | Forge cuts | Stone from furnace in forced chunk | Claimed-only furnace |
| --- | ---: | ---: | ---: | --- |
| 3515 | 1 | 10 | 1 | 0 |
| 3621 | 0 | 13 | 2 | outside loaded check |
| 3736 frozen | 0 | 17 | 2 | outside loaded check |
| 3894 after restart | 0 | 21 | 3 | outside loaded check |
| 4181 frozen | 0 | 31 | 4 | outside loaded check |
| 4353 and 4579 after override to never | 0 | unavailable | unavailable | unavailable |
| 4736 after login | 1 | 33 | 5 | 0 |
| 4941 after logout | 0 | unavailable | unavailable | unavailable |

Queries run sequentially. Only the frozen rows give a simultaneous comparison. The two frozen rows have respectively 17 and 31 wear and cobblestone, plus the same four iron nuggets. Independent claim and load selections survived restart. A missing result from `execute if loaded` establishes unavailability to that check. It gives no chest count and does not by itself prove a chunk was evicted.

To repeat, use a new disposable server with an accepted EULA and the pack defaults. Join with one Survival client. Visit (1655, -60, 1603) and claim radius zero there. At (1607, -60, 1603) claim radius zero and explicitly force-load that chunk. In the client use the claims screen or execute `ftbchunks claim 0` and `ftbchunks load 0` as and at the player. Give each furnace 64 cobblestone and 8 coal. Link an equipped Companion at (1605, -60, 1607) to the Cobbleforge immediately north. The archive run staged the Companion by summon with the connected player's operator UUID, a plain Omni-Tool and that single worksite. Check all three before leaving.

Use the console's `list` and `time query gametime`. Guard block reads with e.g. `execute if loaded 1607 -60 1603 run data get block 1607 -60 1603 Items`. Check the forge's Progress and the Companion's Workshop.Gear and Workshop.Cargo using entity data. Capture after logout, stop cleanly, start without a client and sample again. While stopped, change just `force_loading.force_load_mode` in the world's `serverconfig/ftbchunks-world.snbt` to `"never"`, repeat, join and leave. A server which pauses when empty is a separate control.

## Paid construction, claims and boundaries

Development server with staged observers. The construction and claim series used the changes captured by `98f3d5a8`, also the revision for the boundary test. Four simultaneous lanes, one each for stationary Table, stationary Refinery, mobile Table and mobile Refinery. Staged creative drives supply 128 RPM. Mobile Spring Cells start at 24,000 drive units. For each lane an assigned personal survey has four stone-brick cells and the real drawer receives six stone bricks once. The observer supplied no additional material after the initial six. In [the trace](dedicated.txt), /0 through /3 follow that order. Each tuple is drawer, carried, placed, live bodies, drive units, RPM, assignment and status. Compare before redocking because the drive rewinds the spring.

| Run | First observed withdrawal | Static pair | Mobile pair | Final state per lane |
| --- | --- | --- | --- | --- |
| Owner present | 3190 | 1 placed, then 4 by 3220 | 4 loaded, 4 placed by 3300 at 23,780 | 3400 · 2 drawer, 4 placed, no body, no load |
| Owner disconnected before supplying drawers | 4040 | 1 placed, then 4 by 4070 | 4 loaded, 4 placed by 4150 at 23,780 | 4230 · same |
| Restart while paid, owner still absent | Freeze at 4380 | 3 placed, 3 drawer | 4 loaded, one body per mobile, 23,960 | stop normally and restart |
| Before first login on restart | 4400 | 4 placed, 2 drawer | 4 still loaded, one body each, 23,940. At 4460 one brick left to place per mobile | 4590 · same final state |
| Reconnect | 4790 | unchanged | unchanged | 0 outstanding plots, 0 building marks, 0 player XP |

The save before restart held four pending completions. After finishing the interrupted lanes there were eight. After reconnect and save there were none. Each lane consumed exactly four. No bodies or cargo remained at 5090. I used clean server stops. A crash between independent file writes remains untested. Inspection or collecting a commission reward remains a player action.

* **Dimension and storage.** At 3860 and 3880 the owner was in the Nether. At 3960 there were no players, with 78 and 54 cuts and a 32 RPM mixed crank. At 5200–5500 the full single worker stayed at 128 cobble, 104 wear, 135 tool XP and 128 practice. Mixed cuts went from 82 to 88. Later wear and XP can differ from cut count as the installed tool progresses and mends.
* **Denial and recovery.** With the owner offline I stopped the server, set the world machine policy `fake_players.fake_players` to `deny`, restarted and moved 64 cobble per worker to separate barrels. At 5540–5720 both showed FORBIDDEN, 0 crank RPM, unchanged stone, wear, XP and practice while the furnace moved 18→19. Restoring `check` and restarting without relinking produced 132/96 cuts, 68/32 in cargo plus 64 each in storage at 6120. Actual policy change is separate from the automated team/claim revocation test.
* **Boundary.** A third Companion started beside a forge at (1603, -60, 1613) with a crank 21 blocks south. I froze at 7366 for staging and disconnected before resuming. At 7380–7700 with zero players the crank chunk was loaded but neither block nor entity ticking. Near forge 0→10. The probe skips a non-ticking crank, so the dash means unmeasured. At 7720 block ticking came back before entity ticking. At 7860 both were true and the same worker turned it at 32 RPM. On leaving again the near forge reached 15 by 8160. The earlier inactive-link label retained the last action. Read ticking fields, live counter and actual speed. The refreshed version marks a skipped link UNLOADED.

### Refresh after #1001

Product revision `9e40c3eae9fe1b5d7bbc406ba655684ecea6d68c` on `7d18502d7ff27c94c825f4379f89c69fe2b36d35`. On restart with the guarded probe and no login, the boundary Companion went 16→20 cuts over 8220–8340 with the far link UNLOADED. The owner remained disconnected for the entire run. A different client connected at spawn over 2,000 blocks away. Ticks 11080→11140 showed 126→128 cuts and then full storage. At tick 11374 I froze the server and used console data commands to move a stack of 64 from the third Companion to an empty barrel. After resuming, 129→136 cuts at 11380–11540 with that distant client, then 137→139 at 11560–11720 with zero clients. At 11725 frozen I counted 75 in cargo and 64 in the barrel. The mixed worker's crank continued at 32 RPM. Read the [last section of the trace](dedicated.txt) for the two independent workers and the boundary worker.

I rebuilt and staged the archive. JAR SHA-256 `84703e9c2f2d0eff72537a43250d20c9e19d3b4853f06961e8311815d83383d6`. On a fresh installation I copied only the stopped disposable pack world, omitting its deliberate `never` override to test the shipped default. No re-selection, probe or login. The inherited job at 5425→5640 advanced 41→48 cuts, 41→48 cobble, 40→47 wear, 6→7 furnace output, claimed-only furnace still unavailable. Both readings frozen. See [archive samples](archive.txt). This is a local build and upgrade check. Verification of a published build is separate.

### Courier at a full drawer

A returned fetch was spending 2 drive units per tick after reaching a full drawer. My first fixture filled the iron group and still admitted gold. I corrected it to fill the gold group with 256 while the 16 gold were on their way back, then verified simulated insertion refused all 16. The corrected assertion failed on `9e40c3ea`. The fix retries unloading at the dock without paying for more walking. The same return now survives a second save/load at the full drawer and 45 ticks with unchanged charge and cargo. Removing the staged 256 lets exactly 16 arrive with the source empty. The spring report shows 0 DU/t while waiting. Dock and workstation access are rechecked before the port visit.

Product revision `bcb6bf82aacdafa82ba924112ed61ca40432a6de`. The same 208 selected GameTests passed including this stronger check. The local ZIP built and staged again. JAR SHA-256 `bb2d9af00ffbc6f49a728a59a945fdb292fe0173da248ed04a6cdb4b22824231`. I checked the JAR excludes all three observer classes and the GameTests. The courier change was tested in GameTests. The live archive comparisons above are on their stated earlier revisions.

### Inactive step between ticking endpoints

On `22abfd5b` I extended `clearingAnOrderRecallsItsAutomaticFetchWithoutTakingSupplies` to move only the next node of a real outbound path outside the ticking area. The active dock and source stayed in place. The charge dropped from 23,918 to 23,908 DU over six ticks. Stopping navigation lost the blocked node, so the next tick admitted another paid attempt.

In `509697a76f6eaab58a6ea53b03478f87cf088063` the worker remembers that node until it ticks again or the destination changes. The same test held charge for all six ticks, showed 0 DU/t and accepted recall when the order was cleared. After docking and 85 more ticks, the source still had all 16 iron ingots and the drawer had none. This is a staged navigation check. The real boundary observation above is a separate Companion run.

All 208 selected tests below passed through shutdown again, including 21 in the mobile batch. Registration delta zero. The rebuilt local ZIP staged successfully. JAR SHA-256 `a1ff809cccf4cf23fe95e25858ec5ff187ee37858ac3e523112067533a7bb847`, no QA observers or GameTests. The live server sessions remain pinned to the earlier revisions above.

### Unchanged order across a pause on each leg

[Follow-up request](https://github.com/zekenaulty/Coppermine/issues/1000#issuecomment-8300943595) · [tick samples](route.txt) · [observer and fixture](../../../tools/mcbotty/fixtures/golemsaway/RouteQA.java)

Dedicated loopback, same disposable development world, after refreshing on #1004. The first run on `f631ae3b` resumed automatically, but charged for 40 ticks before moving on *each* restart. The outbound step became active at 12270 and the first movement was at 12310. Returning, it was 12430 and 12470. Stopping vertical movement had cleared ground contact, so native navigation waited through a path retry. That trip spent 516 DU.

In `2a183c49bca0a5da5e510cd2fef1502e1c9dbabe` the stopped walker keeps its vertical motion so gravity maintains contact. The flight hold is unchanged. I used two parallel flat lanes, each with one unpowered Artisan, 24,000 DU, an empty Project Table, a barrel of 16 iron ingots and one Fetch sample. The owner was offline throughout. The fixture used the existing Companion owner's identity to stage the configuration. It did not replay a player opening the menu. One other client stayed connected. No login, request change, relink, recall, charger or new force-load selection during the measurement.

Only the test lane had its next native path node replaced, once outbound and once returning. The node was deliberately distant. Its chunk actually changed from inactive to ticking when the fixture moved the observer. The test never moved the worker or changed the endpoints. This isolates the missing-step check and automatic replan. The distant steps were synthetic. The control went straight through.

| Server ticks | Test lane | DU | Source / carried / drawer |
| --- | --- | ---: | --- |
| 12866 | Both departed | 24000 | 16 / 0 / 0 |
| 12908–13016 | Keep route and destination ticking, 109 samples at travel tick 41 | 23918 | 16 / 0 / 0 |
| 13017 | First active tick, X 1602.561 → 1602.623 | 23916 | 16 / 0 / 0 |
| 13086 | Picked up once | 23778 | 0 / 16 / 0 |
| 13088–13133 | Same wait with cargo, 46 samples at travel tick 112 | 23776 | 0 / 16 / 0 |
| 13134 | First active tick, X 1611.916 → 1611.855 | 23774 | 0 / 16 / 0 |
| 13199–13299 | Docked and stayed put | 23644 | 0 / 0 / 16 |

I checked 435 consecutive end-of-tick samples. Each moving body's charge was 24000 minus twice its travel ticks. X, stock, charge and travel ticks held throughout both pauses. Each lane had exactly two stock transitions. The control picked up at 12977, docked at 13045 and spent 358 DU. The interrupted trip spent 356 DU, one fewer paid tick. Both counts include ordinary launch time before walking. The 155 paused ticks added no charge or catch-up. In the samples, `control` is DU followed by the same three counts. The first failed path is at initial launch, before staging. Both resumed paths had zero failures.

To repeat after the single forge setup below, leave its owner disconnected. Start the opt-in development server with `route-action` absent or set to `watch`. Leave room above the original site, Y −49 to −46. Join with one other disposable Overworld client. Write `route` to `route-action` once and leave the client connected until 101 consecutive `ROUTE1000` samples show the second leg docked. Restore `watch` before disconnecting and stopping. Use a fresh site for another run. Observer movement is scripted, and chunk activation latency can vary. The replay checks the same worker, trip, port and sample throughout. Compare ticks between changes in `active`, `phase`, `stock` and `status`.

Both ordinary outbound and home legs share this navigation with item delivery, fluids, remote gardening and village delivery. Their inventory actions differ. The full drawer retry and recall have separate GameTests. Construction uses BuilderMotion and Companion rounds use their own travel path. The paired fetch gives neither separate path additional coverage.

## Family coverage and remaining presence requirements

| Work | Entry point, supplies and result | Evidence |
| --- | --- | --- |
| Companion rounds | `CompanionGolem.serverStep → CompanionRounds → CompanionWork` resolves the assigning owner. Linked forge, pot, crank and table/refinery delivery use actual site permissions. Storage blocks a stroke without rerolling its find. | Real forge, mixed, claim policy, storage and boundary runs above. Automated link migration, pocket, claim, wilderness, pot, tool and unloading checks. |
| Portable Companion | `workshopStep → CompanionWorkshop.tick → CompanionProduction` uses its own supplies, compression, tools, charge and output. Heat, solar exposure and Exchange pause stay with the kit. | Scheduler trace and Companion production tests. No separate live crafting session. |
| Press, Mixer and Mechanical Assembly | `AbstractMechanicalGolemEntity` checks the loaded lease and station job, `ProcessGolemEntity` and `AssemblyGolemEntity` advance using mechanical power, ingredients, paid buffers and actual output room. The recipe tick already worked without a player. | WorkerProduction and Assembly tests include two presses sharing a deficit, mixer and assembly refill and a blocked paid batch. |
| Artisan, Gardener and shared supply | Artisan crafting and tooling, Gardener crop and tree care use their own inventories and drive. Nearby item and fluid ports must tick. `WorkshopCoordinator` and `RequestedIngredientSmelting` resolve the active building request before payment. `ProductionMastery` records the eligible maker at payment. | Artisan, Gardener, GolemReach, coordinator, manufacture and mastery tests. No new credit for a player's own tool use. |
| Mobile projection | `GolemMobility` retains trip and cargo at the dock. `MobileGolem` checks route and destination before spending. Fetch, delivery, fluid and garden use registered faces and actual storage. One shipment and village dispatch resolve the original operator. Village totals follow project and worker, inspection remains manual. | Mobile tests cover changed targets, full and protected stock, Spring, Gardener and paid village delivery. The village test is an online control. Masonry Once moves the owner 150 blocks vertically before pickup. At 592 ticks one trip left 4 placed, 4 received, home and floor 64, 0 cargo, free or pending. |
| Stationary and mobile construction | `ArtisanGolemEntity → ConstructionJob` and `BuilderTrip → BuilderMotion` check installation, copy, assignment, ticking lot and access before work. Placement hooks still see the transaction. Only matching assignments retire, only actual change is returned. | Live Table and Refinery lanes above. Automated protections include invalid identity, stale assignment, repeated login, paid veto, protected stock, replacement, assisted completion and mobile reload. |
| Personal interactions | Following, rotor escort, exploration around a player, defense, aimed mining and the optional garden sweep use a live target or player position. Belt workshops and inventory radio access require the worn or held kit. Recovery, inspection, new orders, plan issue or filing an issued physical commissioning plan and upgrade confirmation require actual player input or inventory. | Code paths inspected. No offline proxy clicks, simulated hands, catch-up or policy change. |

The tests exercise mechanics with different harnesses. Only the rows described as live above used actual disconnects. No independent Survival discovery, every-recipe disconnect matrix, crash recovery, large population performance or visual screen review is claimed.

## Optional disposable replay

Use a new checkout and [McBotty's rules](../../../tools/mcbotty/README.md). Never point this at a played world. Prepare `away1000` once with the operator's accepted EULA, seed above, flat terrain and loopback. Use a different name for the client. The probe is included **only** by this explicit Gradle invocation. The normal package and test registration exclude it.

```sh
bash gradlew --offline --project-cache-dir .gradle/away1000 \
  -I tools/mcbotty/fixtures/golemsaway/server.gradle \
  -Pcoppermine -PqaServer=away1000 -PqaHeap=2350M runServer
```

Use one local Survival identity for assignment. Operate in `runs/qa-server-away1000` with the server running. Write a single word into the named file, wait for the sample, then replace it with `watch` before the next action or shutdown. Startup refuses outstanding staging commands. Do not prepare the same directory again on restart.

1. Visit (1607, -60, 1609), claim and explicitly load that chunk. Stage the furnaces as above. Write `setup` to `action` once. Compare `QA1000` with the owner nearby, in the Nether and disconnected. Record total players, nearby players, block ticking and entity ticking separately. Use `free` once after full cargo to move one stack from each to separate empty barrels. Use a server stop for policy changes.
2. Visit X = 1623, 1639 and 1671, Y = -60, Z = 1609. At each visit claim and explicitly load just that chunk and write `build1616`, `build1632` or `build1664` respectively into `build-action`. Use `pay1616` while present. Stage the last two before logout but supply with `pay1632` and `pay1664` only after logout. Watch `BUILD1000`. Freeze and stop the last group during transit. Restart without joining and check both station and actual placed stock. Compare the owner ledger on login. The replays use the real assignment and placement functions with staged printed tickets.
3. Freeze with the owner at (1605, -60, 1613). Write `edge` to `edge-action`, check the two links, restore `watch`, disconnect and unfreeze. Do not force-load the south crank. Watch `EDGE1000`, then reconnect. Leave again when the worker is back at its forge. For the remote-control case connect a different local player at distant spawn and disconnect that player too. The observer reads only ticking block entities and never creates a ticket.

The targeted Java 21 GameTest run on the refreshed code was local for the disposable server investigation and its adjacent registration-independent regressions while CI was serialized. Selected method names and batches are below. The log ended with **208 required tests passed** and a successful shutdown. Earlier overlapping runs (218 and 190) are separate checks. The release override assertion passed in isolation. Full CI, required counts, independent review and automated review still belong to the PR.

```sh
t=coppermine/src/testmod/java/dev/zythis/coppermine
names=$(rg -o --no-filename 'public static void \w+' "$t"/{CompanionWork,CompanionCrank,CompanionLogistics,CompanionProduction,WorkerProduction,DispatchAvailability,WorkshopRequest,Coordinator,AssemblyGolem,ArtisanGolem,WorkshopProcess,ProductionMastery,GolemReach,MobileGolem,GolemDockDrive}GameTests.java|awk '{print $4}'|paste -sd ,)
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -PgameTests="$names,specialistDispatchMovesPaidCargoToTheVillageBarrel,construction_golem,mobile_construction,masonry_reversal,masonry_choice,trip_choice,gardener,golem_dividends,construction_manufacturing" runGameTestServer
```

On `2a183c49` the same selection passed all 208 through shutdown after the unchanged-order replay. The recall control also checks that the paused body retains ground contact. The strict McBotty index checked 146 files with no missing entries. The refreshed local ZIP staged successfully, JAR SHA-256 `e00e68f0b34bbadfc7f02c03a7e27c2ea68394b06153b4a2a7365caf0250e9cb`. No GameTests or any of the four opt-in observers were in it. The earlier live archive checks remain on their recorded builds. On the #1004 base I also ran the two release controls together.

```sh
PYTHONPATH=scripts python3 -m unittest \
  coppermine_release_test.CoppermineReleaseTests.test_controls_search_finds_every_coppermine_key \
  coppermine_release_test.CoppermineReleaseTests.test_journeymap_pin_configs_and_keybindings_do_not_conflict
```

### Out-of-range saved ports

[The first PR run](https://github.com/zekenaulty/Coppermine/actions/runs/53269171764/job/164965548839) on `a2b8193419ef` failed two of 3,080. I reproduced both together on that head using the command above with `-PgameTests=coldSavedLinkCannotLoadItsChunkToSpend,coldSavedPortReturnsWithoutLoadingAChunk`. Both withdraw four bricks, then move the saved port and destination 4,096 blocks away. The ticking check waited forever on a port already outside the registration radius.

The corrected preflight checks distance before looking up the port. The courier turns back with its cargo and checks the return path for ticking before paying for travel. An inactive step on a valid trip still pauses the trip. Both original tests kept their unloaded-chunk, cargo and settlement checks. I added `,courier_pickup,courier_returns` to the local selection above to diagnose and verify the fix before sending it back to CI. All 236 passed through shutdown, including 12 pickup, 16 return and 21 mobile cases. The corrected ZIP staged with runtime JAR SHA-256 `687bceae92eaa0ed31ec26927cfb93ff5c37813d4a9d9f85875a805af6e7f421`. This check used GameTests. The separate valid-route server replay above remains on its recorded build.
