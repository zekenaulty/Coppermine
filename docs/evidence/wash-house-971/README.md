# Wash House V across a clean GameTest server restart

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

This tests a clean stop and restart from a disposable GameTest save. It does not simulate a crash, mixed saves or an unassisted Survival build. The separate `wash_setup` regression checks the covered split, neighboring lot, returned plan and automatic filing. The equal-time comparison in `wash_house` is a separate requirement.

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

The five private registrations, four direct builds, manual upgrade restriction, starter and two setup tests use staged lots and materials. II and IV exercised a Builder paying for shell floors. III and V used the player path. Direct and upgraded installations matched at 78, 140, 196 and 211 placements respectively. These counts exclude the work of crafting the parts. The tests do not price a full Survival build or cover every combination of worker and tier.
