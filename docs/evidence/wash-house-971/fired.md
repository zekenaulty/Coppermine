# Wash V · one arm for the kiln

[Assignment](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8291507139) · [Player setup](../../wash-house.md) · [Earlier controls](README.md)

These are directed local checks on a changed drawing from `c212d85bbcaa`. The earlier lower barrel, timing and sustained-load data describe the previous drawing. No sustained comparison was repeated.

## What changed

From IV, add the Integrated Kiln, Thermal Exchanger facing the door, a second Advanced Compact Water Mill with its axle across the shop, two conduits, a side barrel and nine building blocks. The illustrated bills count 196 positions at IV and 211 at V. The optional upright catches and bucket fills are extra. Compared with the old V, the Exchanger and mill replace the lower conduit and barrel. The side charcoal line stays available because it can fire a small specialist charge in one tick. The Exchanger uses a longer batch cycle with a reusable bucket of lava.

In local right, height, depth coordinates, the split at (1,4,6) points down at the kiln. Send to Up and Take from Down, rule 1 on each face. The internal channels are 5 for washed material and 6 for fired goods. On the dough order both kiln rules park. Both jobs use (1,4,5) on their respective channels. Stock already there stays put. The street barrel still takes the front fan’s wet goods. The lower heat source sits at (1,2,6), driven from (0,2,6).

## Replay the restart

Use Java 21 and a fresh disposable directory. The launcher compiles into that directory so the restart test stays out of ordinary runs. This [opt-in source](WashFiredBootGameTests.java.txt) uses the existing [disposable replay launcher](wash-boot.gradle). Start from the repository root. The first process must exit normally before the second starts. If a check fails, inspect the logs and start a new pair in a new directory. Do not point it at another world.

```bash
set -euo pipefail
fixture=docs/evidence/wash-house-971
mkdir -p runs
WASH_RUN=$(mktemp -d "$PWD/runs/qa-server-wash971-XXXXXXXX")
export WASH_RUN
echo "$WASH_RUN"
cp "$fixture/WashFiredBootGameTests.java.txt" "$WASH_RUN/WashBootGameTests.java"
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
cmp <(grep 'WASH_BOOT before' "$WASH_RUN/first.log" | grep -oE 'operator=[0-9a-f-]+') \
    <(grep 'WASH_BOOT read' "$WASH_RUN/second.log" | grep -oE 'operator=[0-9a-f-]+')
```

The local replay used cached dependencies with `--offline` and existing generated quest files with `-x compileCopperlineQuests`. The fixture stages hardware, registration, two catches, fluids and a Survival operator at the naturally loaded spawn area. It uses the site plan, a real piles order and a stopped collection rule. It checks the building ID, rule pair, saved stop, job, fluids, paid stock and operator proof. The second JVM releases just the collection rule and feeds another two piles. No forced chunks, mid-process interruption or edits to the saved world.

| Server observation | Top | Kiln | Barrel | Operator proof |
| --- | --- | ---: | ---: | ---: |
| First, 44 ticks after firing | 1 stick | 6 | 0 | 0 |
| Second, after reload and 42 more ticks stopped | 1 stick | 6 | 0 | 0 |
| Reopened | 1 stick | 0 | 6 | 1 |
| Repeat load, stable 60 ticks | 1 stick | 0 | 12 | 1 |

The first pair ran in processes 173009 and 173244. The same registered shop and operator returned with nine connections learned, both fluids and the Take rule still set to Never. This is a clean save and restart. It does not establish crash recovery.

## Why the outlet turn moved

The charcoal control uses a 256 RPM Chamber, both upright catches and a free fired barrel. The inlet at (1,6,6) and the split two blocks below use the same interval. For interval *I* the first inlet pull is *P* = *I* − floorMod(game time + packed inlet position, *I*). Washing takes one tick. Both kiln directions now use the same block clock. Charge first becomes eligible at *P* + 2. Firing takes one tick on this fuel route. The earliest collection is the split’s next turn, *P* + 2 + *I*. That turn can also charge the second metal. Its collection is due at *P* + 2 + 2 × *I*. The test checks custody on every tick. A deliberately closed outlet for one eligible turn must be detected even though there is room.

On the other heat path, the Exchanger drives the whole batch for the configured fan time plus three ticks. The test checks charge, progress, completion and the next eligible collection turn after space returns. The 64 RPM lower drive draws 128 SU. With both rear drives at 256 RPM the measured total, including the front fan, was 2,576 SU even in the dry charcoal control.

## Run the focused checks

Use a fresh disposable GameTest workspace for each run. Keep the restart launcher separate. The ordinary test selection is

```text
wash_,mixedassay,workshop_tiers,workshop_faces,workshop_commission,workshop_upgrades,direct_workshops,workshop_basin,workshop_shafts,workshop_connections,workshop_plan_return,theintegratedkilnsigns,afullhopper,builder_builds_wash_house_5,builder_upgrades_wash_house_5
```

- `WashAccessGameTests` stages an east-facing site and player positions. It checks outline hits from supported positions and two successful Survival bucket uses. The water fill is from atop the output barrel. The lava fill is from local (3,1,3). The fixture does not prove unaided navigation.
- `WashServiceGameTests` uses the live plan and Service actions, the kiln menu-open handler for two synthetic Survival players and actual machine ticks. Starting with 64 iron and every other slot blocked, the test requires nine newly fired ingots, no credit on simulation or on same-tick return, then exactly nine new receipts after one slot opens. A second paid load brings stock to 82. The recorded operator earns the proof once. The visitor and builder earn none. The simulated players have no network transport.
- In a separate diagnostic with the same full receiver, one real removal was kept out of the barrel. The operator gained proof while Service still showed zero accepted. Eight reached the barrel when space returned, then nine from another charge. That run establishes the extraction boundary only. The required case uses only the conduit for final delivery.
- The changed arm keeps both known rules through individual repair and rejects an active extra rule. The switch test refuses a change over live metal, then parks the kiln and adds dough alongside three held ingots. The lock test hides the reading. The recovery controls include an injected rare roll followed by actual rewash and firing. The mixed wash exercises live side rolls separately.

## What appeared in the client

McBotty drove one disposable Survival client on seed `971421`. A local fixture staged the registered south-facing V, uprights, filled Chamber, stock, charcoal, obstruction and player positions. It called site plan supply and one normal paste action per connection. The client opened the kiln in the world, opened the plaque and used Service, Jobs, job confirmation and individual repair. These are directed observations of a completed site. They do not establish Builder placement, automatic manufacture of shortages, navigation or independent discovery.

1. Preview **Washed piles** before choosing it. Check the [water and drive page at 1280×720](heat-wide.png) and the [heat and receiver page at 854×480](heat-small.png). Both identify the same job. This preview is inside Service, after construction.
2. Open the unclaimed kiln. With a dry Exchanger, one iron pile upstairs and the receiver full of stone, three ingots stayed in the kiln. The operator had no kiln proof. Clearing one stone slot let the conduit deliver all three. [Service counted three accepted](receipt.png) and retained the earlier blockage in the same 200-tick window. Fieldwork awarded the operator one proof. A second pile brought the barrel to six and the proof count stayed at one. The fixture collected the stack and locked the barrel. The reading became unavailable.
3. Unlock, choose **Dough from Wheat Flour** and confirm. One flour produced one dough in the same barrel. The fixture then changed the front outlet to green #14. The [single repair preview](repair.png) identified that rule and the proposed lime #6. Confirming returned the site from 8/9 to 9/9. The second flour brought stock to two dough with the same single kiln proof. Stock counts here come from the server. A fresh Status page can still say “No reading yet”.

## Focused result on the joined arm

All 166 selected GameTests in 23 batches passed on the normal classpath. An earlier combined run discovered the opt-in restart class left in Gradle output and correctly refused that case outside its two-process launcher. Isolate that launcher as above. No registered checks were removed.

| Charcoal interval | Iron pull / charge / collect | Copper pull / charge / collect | Burn ticks spent at finish |
| --- | --- | --- | ---: |
| 20 | 12 / 14 / 34 | 32 / 34 / 54 | 563 |
| 5 | 4 / 6 / 11 | 9 / 11 / 16 | 533 |

The two cold starts used three iron piles and four copper piles one tick later. At tick five the hot 32× control had 6 + 8. Wash had 0 + 0. Both Wash runs drained to 9 + 12 with two sale lots. The timing bounds above give ticks 43–62 or 13–17 depending on the first eligible turn. Fuel pays 21 × 25 burn ticks for the charges plus 2 × *I* − 2 other burning ticks before the last collection. The extra interval comes from using the same conduit for both directions. The missed-turn negative still catches one suppressed pickup. A separate repeat load held 24 copper at the blocked outlet, then put 18 iron and 24 copper into external storage on one charcoal, spending 1,189 ticks of heat. The 64-pile charcoal control produced 192 ingots at 2,576 SU with three charcoal.

The thermal check charged at tick 110, finished at 263, and recovered at 290 after space returned. Six piles over two loads produced 18 new ingots on 1,000 mB of retained lava and zero charcoal.

**Two upright catches at V.** With both spares full, a staged gunpowder item waited for 45 ticks. Opening one slot in the side spare released it. Eight zinc piles then made 24 ingots and rolled five gunpowder. The spare ended with six gunpowder, the other spare stayed full and the catches stayed empty. The test compares the Chamber production count with the final inventories, including on a zero roll.

The separate Tier III fan run with 16 zinc piles, four iron piles, 32 gravel and 32 sand delivered 32 washed zinc piles and eight washed iron piles to the street barrel. It sent eight flint, seven clay, four tin fines, five gold fines, five iron nuggets and five gunpowder to relief. These are observed rolls. The repeatable rewash case injected two tin fines and one gold fine. The installed return, Chamber and kiln made six tin and three gold nuggets, leaving three iron nuggets and four top fines in place.

## Builder and print on the placement release

On `9f12edaf7e04` (#991 plus #992) with the Wash changes, all 189 focused tests in 27 batches passed. The server saved all dimensions and exited cleanly. To repeat just the two stocked Builder cases select `wash_builder`. They use the production print and upgrade handlers and a stationary Builder.

| Path | Installed already | Builder placements | Heat supplied | New iron ingots | Other receiver stock |
| --- | ---: | ---: | --- | ---: | --- |
| Learned V on clear ground | 0 | 211 | 1,000 mB lava, all retained | 3 | Empty at start |
| IV to V | 196 | 15 | Dry Exchanger and one charcoal | 3 | Two diamonds preserved |

The fixture grants the earlier completion or stages a working IV, supplies the exact Style kit and assigns the Artisan. It compares the quote with the physical kit, including the generic rows resolved to the stocked samples. The 27 learned material rows represent 25 item types. The upgrade uses eight types. The worker draws parts from the table and installs them. The learned build took 2,102 ticks and the upgrade took 148. The test checks the empty supply, returned water buckets and original block entities. It sets the drives, performs the commissioning actions, supplies the fluids and feeds one iron pile. Both cases check 128 SU on the lower mill, three fired units and the receiver after another 60 ticks. The optional catches are outside this kit.

In a separate disposable Survival client the fixture staged the learned drawing, finished IV, table, paper and ink. It opened the real table and upgrade screens. On **Blueprints** the [first page](wash-print.png) fits six setup lines at 854×480 and 1280×720. The widest used 259 of 280 pixels. **More** leads to the parts. The [sixth page](wash-water.png) distinguishes the two installed water buckets from the Chamber fill. **Print copy** spent one paper and one ink sac for one blueprint. The [upgrade hover](wash-upgrade.png) shows the same heat choices and receivers before **Start upgrade**. **Island** offers four Stone Bricks and one Polished Andesite where **Style** lists four Prismarine and one block of Prismarine Bricks. Both views show 15 additions. The client checked the previews and print payment. The server fixtures paid for construction.

The standard and fast joined-arm runs finished at ticks 50 and 15. First pulls came at 8 and 3, giving 8 + 2 + 40 and 3 + 2 + 10. At tick five, the refinery had 6 + 8 and Wash had 0 + 0. Both Wash loads drained to 9 + 12. In the separate blocked-receiver test, charge, firing and recovery fell on ticks 99, 252 and 279. The repeat brought the receiver gain to 18 and proof counts to one for the operator and zero each for the visitor and builder.

## One barrel short on the manufacture release

The [registration handoff](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8299285679) put the same Wash drawing on `d0d3183f2c3f` (#999). To reproduce, select `wash_builder,wash_barrel` in the ordinary GameTest run and pair each `WASH_BUILD` with `WASH_PAID` by kit and upgrade flag. These ten directed cases passed in the focused run. Times below run from assignment through installation and exclude the subsequent wash.

| Kit | Station and Builder | Craft batches per build | Learned V ticks | IV → V ticks |
| --- | --- | ---: | ---: | ---: |
| Kit | Project Table, stationary, fully stocked | 0 | 2,105 | 150 |
| FixTab | Project Table, stationary | 1 | 2,118 | 158 |
| FixRef | Advanced Refinery, stationary | 1 | 2,118 | 158 |
| FlyTab | Project Table, mobile | 1 | 14,843 | 2,139 |
| FlyRef | Advanced Refinery, mobile | 1 | 14,848 | 2,143 |

**Bill and assignment.** In the shortage cases the learned kit supplied eight of nine barrels. The upgrade supplied zero of one. Both substituted six Oak Planks and two Oak Slabs for the missing barrel. Each used a single Survival paper interaction on the powered worker. Crouching bypassed the assignment in the first fixture, so the player stood up for the check. No separate crafting order or manual part placement was needed. The tested station drawer had no pending barrel, spare barrel, planks or slabs at completion or after delivery. The side barrel was installed at (2,3,5).

**What the player can check.** In a fresh client, both 854×480 and 1280×720 showed the six guidance lines and the upgrade hover above. The longest print line used 259 of 280 pixels. The sixth page separated installed water from the Chamber fill. One print consumed one paper and one ink sac. Island and Style both showed 15 additions, zero swaps and zero obstructions. The [preview](../../../coppermine/src/main/java/dev/zythis/coppermine/WaterMillPlan.java) counted 222 matching cells including clear spaces. The [Builder survey](../../../coppermine/src/testmod/java/dev/zythis/coppermine/WorkshopBuilderGameTests.java) counted 196 installed positions, skipping clearance and automatic cells. The preview and the construction bill agreed on the 15 additions. The server cases paid for Style.

**Paid output.** All five new builds set two drives and delivered three iron ingots on one pile with 1,000 mB lava retained. All five upgrades set one additional drive, burned one charcoal and delivered three iron alongside the two original diamonds. All ten held their counts for another 60 ticks. The checks used prepared sites, learned access or a finished IV, powered workers, travel equipment where needed and stocked drawers. The fixture performed commissioning, filled fluids, selected the job and put the load in the top barrel. The Builder handled the parts. The shop processed and transported the metal. This covers one missing component on the standard drawing. Whole-kit crafting, other profiles, private refits and independent discovery remain separate.

**Restart on this base.** Two fresh server processes (186602 and 186868) saved all dimensions cleanly and reproduced the table above. The site and operator IDs matched across the shutdown. The six held ingots earned no proof before release. Delivery and a second paid load left twelve ingots and one proof.

**Combined check after restart.** All 197 selected tests passed in 28 batches through clean shutdown with no restart test in the ordinary run. The ten builds repeated with the same parts, craft counts, fuel paths and deliveries. Assignment timing varied with the starting tick.

| Interval | Iron pull, charge, collect | Copper pull, charge, collect | Charcoal burn ticks |
| ---: | --- | --- | ---: |
| 20 | 4, 6, 26 | 24, 26, 46 | 563 |
| 5 | 5, 7, 12 | 10, 12, 17 | 533 |

On both starts the refinery had six iron and eight copper at tick five. Wash had zero of each then and finished with nine and twelve. The missed-turn control still detected the skipped collection. The repeat external run held 24 copper, then delivered 18 iron and 24 copper on one charcoal. In the thermal test the first charge entered on tick 104, finished on 257 and reached stock on 284 after space returned. Six paid piles added 18 iron in total. The kiln operator earned one proof, the visitor and Builder zero. Service saw zero receipts at the blocked exit, then three iron and, after the switch, one dough. A lock made the reading unavailable.

The two-catch run on eight zinc piles delivered 24 ingots. Relief received the one staged and one rolled gunpowder. On the separate rewash order, two staged tin fines and one gold fine went through the return to six tin and three gold nuggets. Three held iron nuggets and four top fines stayed in place.
