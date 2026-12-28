# Why can the valid confirmation be BUSY?

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8138443467) · [CI report](https://github.com/zekenaulty/Coppermine/issues/275#issuecomment-8138192360) · [Qualification](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8138577453)

**The three station fixtures can saturate a shared server budget.** Starting the original test bodies three ticks apart at most reproduced the exact serial 8 failure on a valid confirmation. The menu was ready and no execution slots were held. The first two surveys had already consumed both permitted reads. The rejecting server kept all three stages with the requesting actor.

The [original failure](https://github.com/zekenaulty/Coppermine/actions/runs/52215690756/job/161469645532) did not record clocks or counters. The [unchanged retry](https://github.com/zekenaulty/Coppermine/actions/runs/52215690756/attempts/2) passed. This identifies a reproducible cause for that signature. It cannot establish the schedule used in that job. No product payment failure demonstrated. Keep the limit, disabled entry points and strict expectations.

## Measurements

[StationUpgradeOrder](https://github.com/zekenaulty/Coppermine/blob/085d0abbc5b10e97e441df1a9a536a167f5dd150/coppermine/src/main/java/dev/zythis/coppermine/StationUpgradeOrder.java#L185-L310) reuses a confirmation serial for the same proposal. A malformed mask advances the menu deadline to the next **world** tick but leaves the proposal intact and skips shared admission. The next valid request must also fit the allowance for this **server** tick. A valid confirmation refused as busy discards that proposal. Four slots built with a local Budget in the test have no connection to this server's reservations.

| Scoped requests in [run 2](run2.txt) | World and server ticks for masked → valid | Counter on valid | Result | Carried / fitted / loose after two broadcasts |
| --- | --- | --- | --- | --- |
| Same callback | 395 → 395 | 0 → 0 | BUSY at menu, deadline 396 | 3 / 0 / 0 |
| Next tick | 463 → 464 | 0 → 1 | WORKING | 2 / 1 / 0 |
| One other survey ahead | 429 → 430 | 1 → 2 | WORKING | 2 / 1 / 0 |
| Two other surveys ahead | 56 → 57 | 2 → 3 | BUSY at shared budget | 3 / 0 / 0 |
| Target first, then two surveys | 361 → 362 | 0 → 1 | WORKING, second survey BUSY | 2 / 1 / 0 |

The post-increment counts a refused attempt too. A counter of three means two admissions. Both refused controls got STALE on the next-tick replay. On success, confirmation began with zero completed. The first broadcast installed one and a second broadcast in the same tick did not double spend. Competing viewers used the east refinery while the target used the west Project Table. Each viewer retained its one injected stage and had a distinct synthetic Survival identity and menu. Direct calls exercise server acceptance and live stock, without packet registration or purchases through a client.

**Original batch and aligned control.** In run 2 all 13 required cases passed, including the five original cases and three additional independent fixtures started together at 107. In the latter, the valid confirmation arrived at 120 and the other two surveys at 122 and 123. The original unforced batch had a valid confirmation at 498. A preliminary ten-case run without the aligned group also passed, and two tests reached world tick 255 at different relative ticks (0 and 15). Test-local delays are relative to each fixture's own start. See mapped 1.21.1 `GameTestInfo.tick`, `startExecution`, `tickInternal` and `GameTestHelper.runAfterDelay`.

**Deliberate collision.** [Run 3](run3.txt) started the intact stop, long-read and invalid-mask bodies at 47, 48 and 50 on separate rigs. At 62 the mask gave STALE, deadline 63, three still quoted. At 63 the stop case's second survey (+16) and long-read's first (+15) took the two reads before the valid confirmation (+13). Its counter changed 2 → 3, deadline 63 → 64, held slots 0 → 0, quoted 3 → 0. This negative control exited nonzero with one of three required tests failed at the original assertion.

```text
wrong confirmation Report[menuId=1, serial=8, state=BUSY, token=0, available=0, room=0, completed=0, skipped=0, remaining=0, survey=null]
```

The zero in the refusal report's available field is a placeholder. The independent balance was 3 / 0 / 0. The fixture never changes the budget, clock, order implementation or original assertion. Gate labels derive from the actual before and after counters, deadlines, live slots and result. Ordinary server slowdown alone does not demonstrate a collision. A focused follow-up could isolate the long-read case so each batch has at most two real order users.

## Recheck

Run `python3 -B verify.py` here to check the public traces. The optional directory argument selects a different pair of trace files. S641 records group, actor, relative tick, world and server. Q641 records label, all three clocks, operation, serial, mask, four before/after pairs (deadline, used this tick, held slots, quoted amount for this token), inferred gate, result, completed, running and carried/fitted/loose stages. Z641 records the post-broadcast clocks, balance, peer count and running flag. A dash means no reply. The reader compares this schedule. It does not prove that a suite passed or authenticate a recording. Check the actual server summaries separately.

The probe requires an isolated local testmod overlay and an intentional negative run that would fail routine CI. Keep it off ordinary branches and outside shared test discovery. Use a fresh disposable export with warmed offline dependencies, JDK 21, Minecraft 1.21.1, NeoForge 21.1.268 and the matching mod cache. The pinned commit and [#729 head](https://github.com/zekenaulty/Coppermine/commit/a84d2eeaee602f4a8059fc9f34e7399f816c67e9) share the same `coppermine/src` tree `fd889d76452fdc7439f52c6b3f1937ac79d2d1d4`. From a checkout with this evidence, set CACHE to the absolute mod-cache directory and run in Bash.

```bash
set -euo pipefail
umask 077
proof="$PWD/docs/evidence/station-refusal-641"
fresh=$(mktemp -d)
git archive 085d0abbc5b10e97e441df1a9a536a167f5dd150 -- . ':!art-and-assets' ':!docs/evidence' | tar xf - -C "$fresh"
cd "$fresh"
mkdir .local
cp -R "$CACHE" .local/mod-cache
git apply --check "$proof/admission.patch"
git apply "$proof/admission.patch"
export COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
g=(--offline --no-build-cache --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -q)
sh gradlew "${g[@]}" compileJava
sh gradlew "${g[@]}" runGameTestServer -PgameTests=station_upgrade_order,clock641,siblings641_aligned > positive.log 2>&1
grep 'All 13 required tests passed' positive.log
if sh gradlew "${g[@]}" runGameTestServer -PgameTests=siblings641_skew > negative.log 2>&1; then
    echo 'Expected collision missing'
    exit 1
fi
grep '1 required tests failed' negative.log
grep 'wrong confirmation Report\[menuId=1, serial=8, state=BUSY' negative.log
grep -E '^(Q|Z|S)641 ' positive.log > run2.txt
grep -E '^(Q|Z|S)641 ' negative.log > run3.txt
python3 -B "$proof/verify.py" .
```

The patched test source SHA-256 was `c1b0ef406f3d4528078541609e9c5847f67efc50bd6a9c60768ae467fbb10f44`. Verify the expected batch names and counts (5 original, 5 one-case controls, 3 aligned, then 3 skewed separately). Absolute timings and test order can vary. Preserve unexpected outcomes separately. Wait for shutdown, keep only sanitized facts and discard this job's export. No shared world, production activation or general client behavior was tested.
