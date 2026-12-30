# Milling House · floor prototype · #784

Builder evidence for [LC-001](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8204956351). Keep separate from the independent starter observation.

**Walk right up to the Millstone, look into the opening and press Drop.** Hold use on the rear crank and take the flour from the mill with an empty hand. After the water upgrade, use the same opening and collection point. In both layouts of the drive, the player stayed under the finished roof. Stepping back far enough to see more of the mill made it possible to hit the front and miss twice.

[Turning the crank](frames/two-turn.png) · [Three wheat inside](frames/batch.png) · [Rear drive](frames/power.png) · [Water trial proven](frames/pass.png)

## What ran

- Base `a24a4f520cbf5f30526d557dd630aa750b84b1db`. Client commit `7d405651c03352f26314688ceccd6b36fb3cf916`, jar SHA-256 `570eeaa29b367b7b5ffa639a12b3fde133609771168246de3ee12c67901d61b7`. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. McBotty, 1280 × 720, GUI scale 2. Disposable single-player QA profile `works780`, local clock December 29, 2026. Informed operator. No blind, elapsed-time or comparative ease claim.
- Existing Survival character, level 43, learned `mill_house`, no need to earn it again. One book, twelve wheat, two paper, two ink sacs and a Create wrench supplied for the test. Cleared main inventory, empty offhand, existing equipped belt. Auto-jump off. No jump, teleport, pose command, scaffolding, flying, remote power or direct machine inventory write. Relative looks and ordinary movement, Drop and use keys. A normal walk into the front edge stepped from Y 87 to 87.375 on Create's collision shape. No pitch or timing requirement was set.
- Staged level cobblestone ground, light, room and Schematic Table. Manually printed the learned design for one paper and one ink sac, walked to the site and used the sheet facing north on ground (180, 86, −19). [Bill](frames/millcatalog.png) and [More](frames/bill.png) give 16 floors, 12 posts, 16 roof blocks, one Millstone, one upward Hand Crank and one small vertical-axis Cogwheel. Clearance cells cost nothing. [Guide](frames/outline.png) and [personal completion](frames/shell.png). The floor fill in the second frame changed zero blocks because the room already had the floor.
- Staged the complete drawing with block commands, including all posts and the roof. I used the wrench to [recover](frames/recover.png) the [crank](frames/wrench.png) through normal crouch-use. Staged the replacement drive, banks and water. All processing, drops, collections, guide interactions and sign-off used game inputs. The [control record](controls.tsv) includes setup and readbacks. It is a record of one disposable run, **do not replay its commands on an existing world**.
- The default software renderer left some moving parts invisible on the first pass. Jade still identified the crank and Create turned. Switched this QA session to Flywheel instancing before the first pickup, as in [#299](../wheel-preview-299/README.md). Use the later captures to judge visibility.

## First-person checks

| Sequence | Observed result |
| --- | --- |
| One wheat from level ground, then walk closer and repeat | [First wheat](frames/d1.png). Two completed grinds at −32 RPM during use. Empty-hand pickup after each, [two flour in hand inventory](frames/collected2.png). |
| Take a step back | [Wheat hit the front](frames/third-in.png). [A second attempt aimed at the opening](frames/miss.png) also fell short. Both wheat returned to inventory. The retry reading still shows ten wheat, two flour and two grinds. |
| Walk into the rim and vary the view | [One wheat](frames/close-in.png), then [three consecutive drops](frames/batch.png). The book opened during the third pickup attempt. Those two flour stayed in the machine until the next pickup. Resumed cranking for the last wheat. [Full](frames/full.png) and [empty](frames/take.png). Six hand grinds, three successful pickups, nine flour collected. |
| Open the book, Guide all, change the rear drive | [Preview](frames/plan2.png) for ba3b7e09 showed 78 keep, 10 add, 1 swap, 0 blocked on this solid floor. No old flour counted. Rear cog and original Millstone stayed in place. One ordinary wheel over the two-cell channel turned the same mill at +8 RPM. |
| Three fresh drops with a pickup after each | [First load](frames/firstwater.png), [third result](frames/waterflour3.png), [third pickup](frames/waterpickup3.png). Bag flour went 9 → 10 → 13 → 16. Book showed [89 keep and Proven](frames/pass.png). Finish opened Tier III on the next book use with the same ID. |
| Walk away, return, drop three more | [Three inside](frames/triplet.png). Collected once while still running. Final reading totals 12 grinds, 17 flour collected, three flour and one seed left in the mill. Six water grinds produced eleven flour. |
| Check future clearance | [Eight occupied gable cells](frames/next.png) at the room ceiling. Removing only the staged stone at Y 93 over the gable gave [86 keep, 56 add, 0 swap, 0 blocked](frames/arch.png). The starter roof at Y 90 stayed intact. Tier III delivery was tested separately on the GameTest server. |

[Machine and bag samples](mill.tsv) are ordered server readbacks in the client log. Grinds and the production stamp refer to the same block entity. The inventory read follows the machine read, so a still-turning machine can advance between observations. [Frame index](frames.tsv) records McBotty action IDs, ticks and SHA-256. [Control trace](controls.tsv) includes all tick-stamped actions, including frames omitted from this packet. Run `python3 tools/mcbotty/scenarios/mill_access.py` from the repository root to check the saved hashes, keys and wheat balance offline.

## Fit, materials and compatibility

Local coordinates are right, up and depth from the ground corner. The floor Millstone at (1,1,2) meshes with the cog at (1,1,3). The crank at (1,2,3) becomes the Vertical Gearbox. The link and wheel remain at (1,2,4) and (1,2,5). The top feed opening and front approach stay clear. The original 4×4 frame and 9×9×16 lot stay fixed. Tier III ports and both barrels move down with the stone on new drawings only.

| Create standard recipe inputs | Raised drawing | Floor drawing |
| --- | --- | --- |
| Starter beyond the common shell, Millstone and crank | None | One cog made from one shaft and one plank |
| Upgrade beyond the working starter | Eight shafts, fourteen planks, one Andesite Casing | Six shafts, twelve planks, one Andesite Casing |
| Total beyond common parts | Eight shafts, fourteen planks, one casing | Seven shafts, thirteen planks, one casing |

Both require a water bucket, six banks and up to two trough bottoms. Recipe arithmetic uses the locked Create jar. [Island budgets](../../workshop-tiers.md) are estimates for this drawing. The [raised starter](../784-mill-commission/README.md) and [raised water replay](../784-island-water-commission/README.md) remain the historical controls. No new island resource run or alteration to earned progress.

The actual board key is `mill_house`, family `VillageBlueprint.MILL_HOUSE`. New job sheets and learned reprints select `LayoutVersion=2`. Old unversioned sheets, reissues of old jobs, legacy paperless commissions, saved version 1 lots and old attempts retain the raised geometry. This branch does not convert a lot or change its rewards. A personal print proves the client path only. The actual noticeboard, resident and pay path ran in GameTests. This evidence does not establish a Proving Ground round trip or a change to village generation.

## Verification boundary

Java and GameTest pin `6205cc382373fefe330cad4aa8383ed282aa6d0b`. After the client run, the board and water instructions gained explicit drop guidance, and the paid-footprint check now selects the recorded layout. The two drawings cover the same ordered positions. The final wording compiled and the server exercised guide creation. Only the earlier build was captured in the client.

Focused offline run because the prototype has no PR or hosted CI and needs real Create kinetics and saved commission checks. Java 21, `bash gradlew --offline -Pcoppermine -PcopperTests compileJava`, then in an isolated copy `bash gradlew --offline -Pcoppermine -PcopperTests runGameTestServer -PgameTests=mill_upgrade,starter_workshops,workshop_tiers,construction_blueprints`. The first lost-paper fixture read BuildingId before anchoring. Corrected the fixture to check both losses and identity after anchoring. Final server summary follows.

```text
mill_upgrade:0             12
construction_blueprints:0   5
workshop_tiers:0           49
starter_workshops:0         8
All 74 required tests passed :)
```

Includes a wrong-axis cog and blocked opening rejected at inspection, one paid job, legacy sheet replacement, adjacent personal copies, all four rotations, the water retrofit beside a working raised mill, saved record reload, and Create delivery through the lowered Tier III ports. Both tower routes retain earlier working cells through V in the geometry checks. No fresh live IV/V production, multiplayer session, full suite, played install or integration. LC-001 owns the decision on adoption after independent observation.
