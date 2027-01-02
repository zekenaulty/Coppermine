# Wash House V across a clean GameTest server restart

For the newer shared kiln arm and Exchanger, use the [fired-stock restart](fired.md). The controls below are pinned to the earlier layout.

For [#971](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8283382078). Production sources at `2fdf0f96f4c9df8677c93374ce2b154f7cc9567d`. The [test source](WashBootGameTests.java.txt) is outside the mod. The [init script](wash-boot.gradle) includes it only for this two-process replay.

Use a private checkout with JDK 21 and Bash. Run from the repository root. Each replay creates its own disposable directory. The first server must exit successfully and save before the second starts. Leave both logs in the printed directory until you have checked the results. If either phase fails, inspect its log and start a fresh pair.

```bash
set -euo pipefail
fixture=docs/evidence/wash-house-971
mkdir -p runs
WASH_RUN=$(mktemp -d "$PWD/runs/qa-server-wash971-XXXXXXXX")
export WASH_RUN
echo "$WASH_RUN"
cp "$fixture/WashBootGameTests.java.txt" "$WASH_RUN/WashBootGameTests.java"
wash_boot() {
    bash gradlew --no-daemon --max-workers=3 -I "$fixture/wash-boot.gradle" \
        -Pcoppermine -PcopperTests -PgameTests=wash_boot "$@" runGameTestServer
}
wash_boot -PwashBoot=first >"$WASH_RUN/first.log" 2>&1
grep 'All 1 required tests passed' "$WASH_RUN/first.log"
site=$(sed -n 's/.*WASH_BOOT before id=\([0-9a-f-]*\) .*/\1/p' "$WASH_RUN/first.log")
test "${#site}" -eq 36
wash_boot -PwashBoot=second -PwashSite="$site" >"$WASH_RUN/second.log" 2>&1
grep 'All 1 required tests passed' "$WASH_RUN/second.log"
grep WASH_BOOT "$WASH_RUN"/{first,second}.log
```

The local run used a warm dependency cache with `--offline` and skipped regeneration of the existing quest files with `-x compileCopperlineQuests`. A fresh checkout should generate them.

## What to look for

The two `phase` lines should show separate JVMs. The test room can move. The staged shop occupies the same empty space in the loaded spawn area. The fixture checks that the surrounding chunks are already present. It issues no commands to load chunks.

1. The fixture stages a registered north-facing V, two upright catches, a 64 RPM drive, 1,000 mB of water and one charcoal. It commissions each outstanding route and chooses the piles order. With charge extraction disabled, the top barrel supplies two iron fines piles and retains a stick. The Chamber produces six wet piles. The first server leaves the charge stopped and saves normally.
2. The second server reads the saved blocks and registration. It receives only the first site UUID as an assertion. Look for `job=wash_piles learned=10`, six wet piles, one stick, zero fired ingots, water and `stop=NEVER`. With the drive and specialist active the six must wait another 42 ticks. Reopen just the charge connection. Six iron ingots must reach the lower barrel and remain there for 60 more ticks with no paid work left in the Chamber or kiln.

This tests a clean stop and restart from a disposable GameTest save. It does not simulate a crash, mixed saves or an unassisted Survival build. The separate `wash_setup` regression checks the covered split, neighboring lot, returned plan and automatic filing. See the timing comparison below for the separate five-tick reference.

## Observed on the packaged replay

Both phases passed on 2027-01-01. The separate processes loaded the same registered shop. Its reloaded order had all ten learned connections. Two inputs had left the top barrel. One unrelated stick remained. All six washed piles stayed behind the closed charge connection. After opening it, the lower barrel held six ingots and the line had zero pending. The total held through the final 60 ticks.

## Four industrial profiles

Use a fresh, separate disposable GameTest directory per mode. Before the first world open put `{"schema":1,"active":"easy","history":[]}` in the new `world/coppermine-industrial.json`, substituting `normal`, `expert` or `extreme` as needed. Use the ordinary test sources without the restart fixture.

```bash
bash gradlew -Pcoppermine -PcopperTests \
    -PgameTests=washhouseturnsfinesintograinbyhand,directworkshopwash,private_wash_house,wash_setup,checkedmanualupgradecannotbetakenorchargedbyaconstructionworker \
    runGameTestServer
```

The initial Easy run on `6c35dd2c` threw `ArrayIndexOutOfBoundsException` in `firstChamber`. The drawing leaves the upper-left slot empty. The corrected fixture builds each expected grid independently. The Project Table refused a complete grid before reading the plate and three fans after reading it. Four fans and the remaining parts paid for one Chamber. The two grains came from the hand-cranked fan.

An Expert run also reported the Tier III print locked. The disposable save still recorded Tier I and one returned Hand Crank on the Depot. The direct fixture now collects the real crank drop before refitting. The separate covered-site check puts a crank on the Depot deliberately, verifies the paste refusal and collects it through the item handler before continuing.

Each profile passed the same 13 checks on the corrected fixtures.

```text
WASH971 Chamber profile=easy corner=0 minecraft:air fans=4 grain=2 paid=1
WASH971 Chamber profile=normal corner=1 minecraft:glass fans=4 grain=2 paid=1
WASH971 Chamber profile=expert corner=1 coppermine:ceramic_seal fans=4 grain=2 paid=1
WASH971 Chamber profile=extreme corner=1 coppermine:thermal_regulator fans=4 grain=2 paid=1
```

The five private registrations, four direct builds, manual upgrade restriction, starter and two setup tests use staged lots and materials. Direct and upgraded installations matched at 78, 140, 196 and 211 positions respectively. These counts exclude the work of crafting the parts.

In [the direct tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/DirectMillGameTests.java#L292-L355), the fixture placed the clicked corner first. At II and IV the Builder paid for the other 19 floor positions from drawer stock, resumed after print recovery and left a supplied machine untouched. At III and V the print stayed with the player. The fixture installed the remaining blocks at all four tiers. No count here represents a complete hand build. Commissioning is separate. A fresh II, III, IV or V has 2, 3, 7 or 10 conduit targets. A player upgrading an existing shop fits the missing blocks and pastes only outstanding connections.

## What it costs to stop handling each load

The registered builds used the illustrated substitutions. Compare the `ASSAY_BILL` entries with `DirectMillGameTests` and the print preview. These are fitted positions. A filled bucket supplies one source, and an upgrade from I returns the crank. The figures omit working stock, external connections, optional catches, charcoal and another bucket to prime the Chamber. They do not estimate mining or crafting time.

| Stage | Direct | Parts added to the preceding stage |
| --- | ---: | --- |
| I | 59 | 23 stone bricks, 20 spruce slabs, 12 cobblestone, Depot, fan, crank, water |
| II | 78 | 8 cobblestone, 3 barrels, 2 conduits, 2 shafts, 2 cogwheels, gearbox, wheel, water. Remove the crank. |
| III | 140 | Barrel, conduit, 6 glass, 23 prismarine, 3 prismarine bricks, 4 prismarine brick stairs, 12 prismarine stairs, 2 shroomlights, 2 stone bricks, 6 stripped spruce logs, 2 waxed copper grates |
| IV | 196 | Chamber, Advanced Compact Water Mill, 4 barrels, 4 conduits, 13 ladders, 8 cobblestone, 2 glass, 8 prismarine, 5 prismarine bricks, 2 shroomlights, 8 stone bricks |
| V | 211 | Integrated Kiln, 2 barrels, 3 conduits, 4 glass, 4 prismarine, prismarine bricks × 1 |

The following local observations used staged equipment and stock. The installed machines and ports moved and processed the goods.

* **II → III.** With the same 8 RPM, 16 SU fan and two Iron Fines, the fire delivered four nuggets in 834 ticks at II and four more in 836 ticks at III. One grain remained reserved through both loads. The existing four-conduit link survived. In a separate full-catch comparison II held flint on the Depot and III cleared it through the relief barrel. A mixed run of 32 zinc and eight iron piles with sand and gravel sent eight flint, nine clay, nine tin fines, four gold fines, three iron nuggets and nine gunpowder to relief. These are individual rolls.
* **Early Chamber.** Beside II, the standard mill at 64 RPM supplied 512 of 1,024 SU to the stand-alone Chamber. A 32-pile batch yielded 64 wet piles in 81 ticks including flow start, with direct port handling. The simultaneous fan delivered its own 64 in 332 ticks by barrel. At IV with the same RPM, 32 already queued piles yielded 64 in the wet barrel in 85 ticks after adding water. A second batch brought that to 128 while the front fan delivered two more separately.
* **Two lots or one.** In a separate temporary comparison, stage two north-facing II sites at (5,1,12) and (14,1,12) in a fresh `works_lot`. In another plot use one north-facing IV at (12,1,12), mill set to 256 RPM. Use the installed `wash_piles` settings and wait 110 ticks. Give each II 32 iron piles at the rear. Give IV one bucket at the Chamber and 64 piles at the top. Both II street barrels held 64 each by tick 315 after stocking (8 RPM and 16 SU per fan). IV held all 128 at the wet barrel by tick 191 with 1,000 mB left. The rear drive drew 2,048 of 4,096 SU in addition to the separate fan. Both tests checked sources and loose drops. This compares two cheap fans with a stocked tower at its earned setting. Start phases and power differ.
* **V sorting.** A rolled 64 gravel and 64 sand yielded 24 tin fines, nine gold fines, 15 iron nuggets, 12 flint and 11 clay. A staged refeed fired 72 tin and 27 gold nuggets, with three iron ingots from an extra iron pile. Separately, the commissioned return moved a fixed two tin and one gold fine back unaided, delivered six and three nuggets, and left three iron nuggets and four spare fines untouched. See `WashAssayGameTests` for the rewash, stop and catch checks. A specialist result requires a working site. An observed arrival alone awards nothing.

## Where a faster rear mill helps

A separate four-plot check on the #984 base used the same paid load at 64 and 256 RPM. Compare within a tier. Both runs at IV delivered 128 wet piles. Both at V delivered 192 ingots. Each retained 1,000 mB of water. The rear mill supplied 512 SU at 64 RPM and 2,048 SU at 256 RPM. These figures exclude the 16 SU front fan.

| Stage | Rear RPM | First wet stack in Chamber | Cumulative count and tick at the receiving barrel |
| --- | ---: | ---: | --- |
| IV | 64 | 152 | 64 at 163, 128 at 183 |
| IV | 256 | 152 | 64 at 163, 128 at 183 |
| V | 64 | 17 | 64 at 25, 128 at 45, 192 at 65 |
| V | 256 | 5 | 64 at 25, 128 at 45, 192 at 65 |

**Replay.** In a fresh `works_lot` per row, use the east-facing `WashOrderGameTests.Line` and `WashTowerGameTests.chamber` at the indicated tier and gearing. Fill once. At V fit both upright catches. Use `WashCommissionGameTests.Site` to teach the installed connections after 90 ticks and select `wash_piles`. Verify a ready, empty site. Leave all four V extracts at their ordinary settings. To give each plot the same phase, wait until `floorMod(gameTime + lot.local(1, 6, 6).asLong(), 20) == 19`. At that point put 64 iron fines piles in the top barrel and, at V, eight charcoal in the fuel barrel. No clock, machine or conduit was advanced by the fixture.

All four intakes emptied on tick 1. Sample the Chamber’s down port and the IV wet or V fired barrel each tick. Check the source, Chamber, kiln, front barrel, loose drops, water, drive and final count again 41 ticks after delivery. Both V runs consumed three charcoal. The full V load washed 12 ticks sooner at 256 RPM but both washes caught the same charge turn. IV’s processing rate stays fixed. The [Chamber calculation](../../../coppermine/src/main/java/dev/zythis/coppermine/HydraulicWashingChamberEntity.java) applies the RPM bonus only to working specialists. These results concern one cold load on default connections. The sustained comparison below used different supply and shipping conditions.

## Five ticks, scheduled turns and recovery

[The earlier hopper](../wash-house-784/README.md#integrated-upper-feed) at [f3739694](https://github.com/zekenaulty/Coppermine/commit/f37396946ae6c901315744702e04b8a7d7e2d61f) won in three ticks on 525 burn ticks. [The first conduit run failed that comparison](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8284806384). Under the [revised decision](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8286184659), `historicalEqualTimeWin` still evaluates the same predicate. The required assertions now cover the reference deadline and every eligible transfer of the commissioned line.

Use a fresh GameTest directory with `-PgameTests=wash_house,wash_clock,wash_service,wash_permission`. Inspect `ASSAY_FIVE`, `ASSAY_CLOCK`, `ASSAY_MIXED`, `WASH_EXTERNAL` and `WASH_SERVICE`. Feed three iron piles after the block tick at game time G and four copper piles one tick later. The 256 RPM hot 32× control must have six iron and eight copper by tick five. The test records both inventories then and at the actual reference finish.

For interval I the first eligible inlet pull is P = I − floorMod(G + packed inlet position, I). A phase match at stocking has already passed. Copper gets the next turn P + I. For these charges at 256 RPM the Chamber washes in one tick. The charge and collection extractors each sit two blocks lower than the previous one. Charge moves at pull + 2, metal fires at +3 and collection is due at +4. The last collection is P + I + 4, giving 25–44 ticks at default and 10–14 at fastest. The earlier 29–32 follows from P = 5–8, and 12 from P = 3. The regression derives each turn from its position and interval, checks the intermediate stacks every tick and latches the first mismatch. A negative control inhibits one eligible outlet turn with space. Its trace fails the predicate and recovers exactly one turn later.

| Both catches | Iron pull / charge / collected | Copper pull / charge / collected | At reference finish and tick 5 | At drain | Burn ticks |
| --- | --- | --- | --- | --- | ---: |
| Default, 64 every 20 ticks | 17 / 19 / 21 | 37 / 39 / 41 | 0 + 0 | 9 + 12 | 545 |
| Fastest, 64 every 5 ticks | 2 / 4 / 6 | 7 / 9 / 11 | 0 + 0 | 9 + 12 | 530 |

Both lost the race. Both supplied two sale lots against zero, with 1,000 mB water left. An earlier local fastest run landed on P = 1. The inlet pulled at 1 and 6, the charge moved at 3 and 8, and collection happened at 5 and 10. The reference saw nine iron and zero copper at tick five. An empty barrel at tick five would be the wrong invariant. The other controls finished at 38 ticks for direct Chamber input, 137 for the top barrel without catches and 127 for a hopper feeding the barrel. The old inline hopper socket now carries the inlet conduit, so the independent real hopper feeds from the rear. Its lock check includes one pile in the hopper and two in the barrel.

The repeated 3 + 4 orders used external supply with a gold sentinel and a receiver with 26 stacks of stone and one iron ingot. The line added 18 iron and held all 24 copper inside until a stone slot was cleared. After another 41 ticks the receiver held 19 iron and 24 copper. The sentinel remained, no charge remained and one charcoal supplied 1,171 burn ticks through the observation.

The [22-plot study](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8286079607) and [independent comparison](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8286105567) are separate earlier runs. At 12,000 ticks the 2,064 SU Wash line delivered 34,842 ingots on default settings (546 charcoal) or 72,493 at fastest (1,134 charcoal) into ample external storage. It beat 4× and trailed 8× at both rates. The first minute depended on layout. With equal stock of 420 piles, final yields were 1,260 and 840. No worker, new rate or extrapolation from seven piles was used.

## Service at player height

Directed offline client on [cfd69cab](https://github.com/zekenaulty/Coppermine/commit/cfd69cabb5a70931bd05d5b957973b065714459a), McBotty 1.1.8+drag1, seed 971421, UI scale 2. Use a new disposable flat world. The fixture installed a south-facing V with both catches at (−7, −59, 3), selected 64 RPM, filled the Chamber, provided charcoal and applied the plan through individual server actions. It staged the stock, obstruction, collection, lock and altered channel. The player opened the [plaque at the front](frontClear.webp) and used the actual Service controls. The [rear view](rear.webp) shows the tower. No discovery or manual building claim. These are original frames encoded losslessly. C is 854 × 480 and W is 1280 × 720.

1. [Choose the pile order](chooseW.webp). Fill the fired barrel with stone. Feed one iron pile. [Blocked](blockedC.webp) names the ingot and barrel. One line can repeat under the next action. The server test also refused a job change with the charge still held.
2. Remove one stack. [Three were accepted](reliefW.webp) at (−8, −58, 9). Earlier refusals remain visible in that partial check. [After collecting and refreshing](afterC.webp), zero new arrivals. The receipt covers at most 200 complete ticks and excludes the current partial tick.
3. Wait for clear work, switch to dough and give the tower one flour. [One dough arrived](doughC.webp) at (−8, −55, 8). [Locking the receiver](lockW.webp) hid the count. Unlock it before proceeding.
4. Change the north send rule of the Chamber split to channel #14. [Status](faultW.webp) flags the change. [Repair](repairC.webp) identifies the north face. [Preview](preview.webp) and confirm just that face. [Another flour delivered one](restoredC.webp), with two held. Repeat the change, [preview all defaults](restoreW.webp) and confirm the return to #6. [One new arrival](defaultW.webp) brought the held total to three. The pile choice took multiple pages to review. The UI checks use the existing presentation.
5. Two earlier scratch starts were discarded after an isolation problem and a rebuilt class directory during play. The replacement used its own launch with builds kept separate until clean shutdown.

The Wash plan still has a dedicated lower outlet. On the upper split’s down arm, the primary sends to the kiln top on internal channel 5. An additional take from the bottom on 6 can resolve a handler. The current single-rule plan cannot own both. `WashServiceGameTests` verifies that change, repair and restore preserve the unowned rule. The [shared commissioning dependency](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8286719672) precedes reclaiming the lower cell. No exchanger comparison is included.

### Focused validation

The local selection covered the changed fixtures and shared routes, without the scratch client or comparison code. On the #984 base all 286 cases across 33 selected batches passed. Use disposable GameTest storage for each replay.

```bash
bash gradlew -Pcoppermine -PcopperTests \
    -PgameTests=wash_,mixedassay,workshop_tiers,workshop_shafts,workshop_storage,mill_upgrade,workshop_upgrades,private_workshops,workshop_turns,workshop_drives,starter_workshops,direct_workshops,crushing_starter,conduit_space,conduit_precision,conduit_schedule,conduit_observation,workshop_connections,workshop_directory,workshop_plan_return,workshop_commission \
    runGameTestServer
```

### Recheck after conduit route reuse

On [#985](https://github.com/zekenaulty/Coppermine/pull/985) the combined selection above plus `conduit_routes,conduit_turns,conduit_discovery,conduit_traffic,conduit_outlet,conduit_world,conduit_pool,conduit_reconnect,conduit_signal` passed 358/358 across 45 batches. The 32× reference reached 6 + 8 by tick five. At that point default Wash held 0 + 0 and fastest held 9 + 0. First inlet pulls at 10 and 1 led to final collections at 34 and 10. Both supplied 9 + 12. The repeat external and Service controls still passed.

For a separate local probe, start with the [turning catch fixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/WorkshopCallbackGameTests.java#L90-L132). Instead of calling transfer directly, let the installed inlet take its ordinary 20-tick turns. Watch channel 4 from the upper take to the lower send for 48 ticks. Record the global route walk count before stocking and on each side of the second pull in this isolated plot. The first debit turned the catch at tick 82. All eight piles stayed at source and the inlet stayed empty. The next eligible pull at 102 left seven in stock and one in the inlet. Walk counts went 6 → 7 on the refusal and stayed at 7 through the retry. Two observed turns, one refusal, one accepted and zero elsewhere. The kept address did not preserve the former stack allowance.
