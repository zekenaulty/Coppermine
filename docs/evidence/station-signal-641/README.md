# Signal timing at a placed station · [#641](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8119773908)

**Keep purchases disabled.** Even a channel that will be sampled every tick can be unknown during an earlier player menu broadcast. A survey and quote are useful checks. Neither establishes that the reading will be available when a particular key is charged.

## Reproduction

This is a disposable test branch only. [Fixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/StationSignalProbe.java) at [41d1edeb](https://github.com/zekenaulty/Coppermine/commit/41d1edebc343c220111be21b00ca7e067694e4be) adds six isolated cases to the unmodified [#714 candidate](https://github.com/zekenaulty/Coppermine/commit/e83248a2e38b9047ee63eba002a9b02da3e416ab). Keep its network gate closed. Run in an isolated checkout with the project's Java 21 environment. Use the narrow filter to separate the timing probe from unrelated plots.

```sh
./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer -PgameTests=station_signal_ --console=plain > trial.log 2>&1
python3 -B docs/evidence/station-signal-641/verify.py trial.log
python3 -B docs/evidence/station-signal-641/verify.py docs/evidence/station-signal-641/run*.csv
```

Use a new log stem for each new run. The first command writes Gradle output locally. The second extracts only the trial rows. The third checks the two included traces. Earlier exploratory run [0e1b731c](https://github.com/zekenaulty/Coppermine/commit/0e1b731c258ecf527b09c0d93e9ad7bb483f6696) registered separate callbacks for a confirmation and broadcast at the same offset. All six failed. [20602d8f](https://github.com/zekenaulty/Coppermine/commit/20602d8fe72233efc5bb1ac7db06836e97daeb5a) grouped same-tick actions deterministically and passed six. A player event observer did not isolate the exchange. The final fixture uses the existing tracking predicate to record the first validation of each running step.

## What was measured

One Survival server actor, a placed Project Table, two conduits, empty barrel sources, three gear stages in the bag. Each order selects three item keys, lower north colors 3 and 11, then upper north color 3. Only the first or last key has **Without signal**. Other keys stay **Always**. The controlled key pulls up to 64 per attempt at speed indices 5, 6 and 7. Only the interval changes. The probe calls the order service on the server with the normal menu, survey, selection, confirm and broadcast logic. The tracking stand-in sees all fixture positions. No live client, packet delay, transport patch or payment activation.

- Warm up for 25 ticks before each 40-tick observation. Direct was usable 40/40. With the station present and no external redstone ports, channel 5 had fresh zero at 2/40, 4/40 and 8/40 respectively. Every fresh tick matched the controlled pipe’s natural position phase. Reads used `sampledLevel` and `refreshedAt` and did not ask for a refresh.
- An unknown survey remained ineligible even when the quote would fall on a sampled tick. A fresh survey followed by an unknown quote, or a fresh quote followed by an unknown confirmation one tick later, also refused. Bag 3, fitted 0, no active order. Replaying a refused confirmation returned stale. Separate direct and channel changes from 0 to 15 after quoting refused without a port edit.
- For the ordered comparison, align survey, preview and confirmation one natural interval apart. A same-tick call explicitly invokes the first broadcast after confirmation. The deferred case waits for the player's next regular broadcast. In both, subsequent rows advance on regular broadcasts. Table entries give completed / skipped / unattempted, then bag / fitted. Results agreed at all three speeds.

| Control | First key controlled | Last key controlled |
| --- | --- | --- |
| Direct, consecutive requests | 3/0/0, 0/3 | 3/0/0, 0/3 |
| Quiet channel, first exchange explicitly on sample | 3/0/0, 0/3 | 2/1/0, 1/2 |
| Quiet channel, next normal broadcast | 0/1/2, 3/0 | 2/1/0, 1/2 |
| Active redstone input off, next normal broadcast | 0/1/2, 3/0 | 2/1/0, 1/2 |

The final control enabled a physical redstone input with an unpowered switch. In all six trials the pertinent automatic step read **unknown** during validation and **0** at the later GameTest callback on the same tick. This distinguishes a missing observation from an actually powered source. A separate single-key purchase on a natural sample and refund during an unknown phase succeeded for both addresses.

[Run 1](run1.csv) and [run 2](run2.csv) each have 525 records, 51 paid exchanges, 51 matching returns and 15 skipped exchanges. Every balance includes the bag and three fitted keys. The fixture checks plain-stage eligibility, cursor and nearby drops. Refusal before an order starts does not count as an attempted exchange. Never assume a partial order rolled back its completed keys.

## Trace fields

Each trial uses ticks relative to construction. `callback_signal` is the later reading. On a `.sample` row, `result` gives the **earlier** reading at the first tracked-path validation and whether the channel stamp matched that tick. A direct input does not require a channel stamp. −1 means unknown. `.auto` means the ordinary player menu had already advanced the order before the test broadcast. `.call` means that broadcast advanced it. The receipt gives verdict / completed / skipped / unattempted. Bag and mask are taken after the exchange. Bits 1, 2 and 4 indicate the respective keys. Phase is the tick plus the controlled pipe's packed position modulo its interval. The last column is the age of the channel stamp at the GameTest callback.

For a future shared read design, qualify the actual player phase, including active writers. Recheck permission, source, settings and stock on each exchange. Preserve unknown as a refusal and recovery as a separate action. Do not wake an output, guess zero, automatically resubmit or charge ahead. These tests cannot establish arbitrary writer behavior, live packet timing or interrupted storage guarantees.
