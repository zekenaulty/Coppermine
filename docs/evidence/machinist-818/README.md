# The second load at the Project Table

[K2 #818](https://github.com/zekenaulty/Coppermine/issues/818) · [fixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/MasonryReversalGameTests.java) · [server readings](observations.txt) · [K1 layout](../machinist-811/README.md#rebuild-the-street)

On the [K2 candidate](#candidate-comparison-for-dispatch), **Send 4 once** sent the first batch and the second batch paved the path. Undo during production kept the paid work intact and gave the first batch to the path. Ordinary Deliver, left on, sent both batches. Every case kept the protected stack.

## Manual baseline from a clean start

The baseline is an informed, staged server comparison of [K1 main 2ba1df09](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7). Use [the tested fixture at fa31b55a](https://github.com/zekenaulty/Coppermine/commit/fa31b55a82fb0261b901b698d0927411ee7a45e7) with Java 21 and a warmed [test cache](../../handoff/engineering.md). Use a fresh disposable worktree and world. These focused local checks capture physical changes before Dispatch’s integrated PR.

```sh
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain compileJava prepareGameTestServerRun
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -PgameTests=masonry_reversal,masonry_choice runGameTestServer
```

Look for `masonry_reversal:0` (seven new required tests), `masonry_choice:0` (three existing tests) and the server’s required count. To isolate the late reversal, filter the log for `K2_STREET FourFree `. The fixture has its own holder. No shared test floor or production files changed.

1. Use the K1 street, east +X, south +Z, origin at the home Project Table. **Slow the east producer to 16 RPM** for a visible interval between payment and deposit. Keep the west builder at 256 RPM with its floor lever on. Both are Artisans. Give a separate south-facing courier a full 24,000 DU Spring Cell and no shaft. Register only the north face of a fresh empty Project Table at (0, 0, +9). Set Deliver with a plain stone brick filter and leave it off.
2. Make one personal Footpath lanterns plan facing south from (+11, 0, +1). Finish eleven pavers, four posts and four lanterns. Leave the row at X +7 through +10, Y 0, Z +2 empty over support blocks. Assign with paper and a clay brick offhand. Keep the builder nearby and the owner online. Keep both workshops loaded.
3. Protect **64 plain stone bricks** with a one-stack reserve. Save one active Keep 68 order for `minecraft:stone_bricks` in Production. Release the builder, leave Deliver off and let the crew tick for 20 ticks with no stone. Open Trip and check that the assigned builder is running and all four pavers remain. Record the predicted winner before touching the controls.
4. Start fresh for each row. Pave leaves both controls alone. For Send, brake the builder and turn Deliver on. Supply four stone. Tick 0 is the first feeding. For a reversal stop the current consumer first, then enable the other. The automated pending reversal uses ticks 20 and 40 after feeding. For the later reversal wait until four are free **and the dock is still empty of cargo**. If the worker departs, record a missed window. Never recall a paid load to simulate a reversal.
5. Inspect both destinations after completion or redocking. After 85 stable ticks supply just four more stone to the **same** table. Change controls only in the two switch rows, before refilling. Keep the same receiver, order, plan, power, reserve and remaining charge. Wait through the second result and two more 40-tick courier scans.

## Predicted and observed

The expectations below are engineering predictions encoded before each test run. They carry no evidence of what a new player would predict. The server log on the tested revision reports **10/10 required passed**. In the observation columns, the three numbers are **new pavers / bricks in the second drawer / spendable bricks at home**, cumulative. There were always 64 more protected at home. Every settled reading has zero stone, pending work and cargo.

| Trace | Expected with these controls | Observed first | Observed after refill | Trips |
| --- | --- | --- | --- | ---: |
| Pave | Finish path, leave refill in drawer | 4 / 0 / 0 | 4 / 0 / 4 | 0 |
| Send | Deliver twice, builder still braked | 0 / 4 / 0 | 0 / 8 / 0 | 2 |
| ToPave | Send → Pave while paid, leave refill at home | 4 / 0 / 0 | 4 / 0 / 4 | 0 |
| ToSend | Pave → Send while paid, repeat delivery | 0 / 4 / 0 | 0 / 8 / 0 | 2 |
| FourFree | Turn Deliver off with four free, then pave | 4 / 0 / 0 | 4 / 0 / 4 | 0 |
| PaveSend | Finish, then switch Deliver on | 4 / 0 / 0 | 4 / 4 / 0 | 1 |
| SendPave | Redock, switch Deliver off, then release builder | 0 / 4 / 0 | 4 / 4 / 0 | 1 |

### What the server saw

- At tick 1 the east Artisan paid the four stone. Through the two reversal actions at 20 and 40 the home drawer held 64 protected and zero spendable, with four pending. Neither destination gained anything. At 129 the drawer held 68, four spendable.
- **Pave** placed one block at a time at 136, 146, 156 and 166. **FourFree** stopped Deliver at 129, held both until 149 and filled the holes at 157, 167, 177 and 187. The receiver stayed empty. In the matched **Send** run pickup came at 161. The 32 ticks between deposit and pickup here depend on the scan phase. Make the choice early.
- **Send** showed four in cargo and zero received at 161. At 242 the matching walker reached the north face, the drawer gained four and the returning courier held zero. At 280 the courier was home. With another four stone and no other change it took four at 520, delivered at 601 and redocked at 639. The unfinished assignment remained active behind the brake. Each trip used 238 drive units. The second cost another four stone and another trip while all four holes waited.
- After paving, the west Artisan became available for production. In **Pave** it took the refill at 252 and completed it at 260 running at 256 RPM. In **Send** the 16 RPM east Artisan took the refill at 366 and finished at 493. The inputs match, but the eligible crew changes. Times depend on the loaded simulation and worker availability.
- One action enabled delivery after paving. Going from delivery to paving took two actions after return. Leaving the controls unchanged never gave the other job the next four. Ordinary Deliver can carry up to 16. Four was the available surplus.

The fixture reads the four world blocks and verifies the rest of the print. It checks live table identity, exact drawer stock, counted items, the same order and the matching mobile body at receipt. For this four-for-four recipe, stone + home stock + pending + cargo + received + new pavers must equal 68 before the refill and 72 afterward. Free is included in home stock. Player pickups, dropped stock, marks and XP are checked at settlement.

## Candidate comparison for Dispatch

The integrated test file already includes all nine cases. The patch below reproduces the original experiment from its pinned baseline. See the [client comparison](../trip-818/README.md) for the barrel and signal lamp.

The [agreed action](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196503485) offers the next four to the empty receiver once. On [Dispatch’s first candidate f3689fcf](https://github.com/zekenaulty/Coppermine/commit/f3689fcfc98e3561829bf488ff439d0ecc83dfaa), use the baseline fixture with [candidate.patch](candidate.patch). It adds two tests against the new server menu actions. Keep the extra tests separate until that menu exists.

From a clean disposable checkout of the candidate, run these commands with the warmed cache. The expected patched Java blob is `d4a6d7cff55f5aea5546e3844a353ea2361591e6`.

```sh
fixture=coppermine/src/testmod/java/dev/zythis/coppermine/MasonryReversalGameTests.java
git fetch origin machinist/issue-818-masonry-reversal
git restore --source=40b826e5f72e75059df1effc0dd61696c3d7904b --worktree -- "$fixture" docs/evidence/machinist-818/candidate.patch
git apply --check docs/evidence/machinist-818/candidate.patch
git apply docs/evidence/machinist-818/candidate.patch
git hash-object "$fixture"
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain compileJava prepareGameTestServerRun
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -PgameTests=masonry_reversal,masonry_choice runGameTestServer
```

**Predictions before the run.** The opening state is the same as Pave. In Trip, use **Send 4 once** before adding stone. Keep the builder running and ordinary Deliver off. For Undo, reopen Trip and undo the preference while the producer has four pending. Leave both workers alone throughout the refill.

| Trace | Predicted first | Predicted after refill | Observed first | Observed after refill |
| --- | --- | --- | --- | --- |
| Once | Deliver four | Fill four holes | 0 / 4 / 0 | 4 / 4 / 0 |
| Undo | Fill four holes | Keep refill at home | 4 / 0 / 0 | 4 / 0 / 4 |

**Observed on the candidate.** [Server readings](candidate.txt) show **12/12 required passed**. The two new cases opened the placed table’s Trip view, used the fresh Choice token with `CoordinatorMenu.apply` and closed the menu. Both checked the ordinary controls every tick and confirmed that the preference cleared. All seven manual cases matched both baseline settlements. The three existing K1 tests also passed.

- **Once** left the dock at tick 135 with four in cargo and zero at the receiver. At 216 the live receiving drawer held four. At 254 the courier was back with 23,762 DU. The four gaps remained. The refill at 339 yielded new pavers at 475, 485, 495 and 505. The receiving count stayed four and the courier stayed docked.
- **Undo** at tick 20 cleared the preference with four pending and zero spendable. The same production finished at 129. At 168 all four gaps had stone bricks. There was no trip. After the refill, 68 remained at home, four free.
- With an empty receiver, the one-batch instruction saved the return to the two workers. It did not supply the missing stone. To get both results the player still needs eight stone in total and the settlement must keep ticking.

### Reproducing the client check

For a client replay, hide the HUD with F1 and use the same viewpoint over the four holes before and after each load. Capture the walker approaching the second table. A Project Table’s outside does not show its contents. Keep the HUD hidden for the world view and pair the capture with a live drawer read. For a disposable server, these optional read-only console checks use the home table’s actual integer coordinates in place of X Y Z.

```text
execute positioned X Y Z run data get block ~ ~ ~ SupplyReserves
execute positioned X Y Z run data get block ~ ~ ~ TableDrawerGroups
execute positioned X Y Z run data get block ~ ~ ~9 TableDrawerGroups
execute positioned X Y Z if block ~7 ~ ~2 minecraft:stone_bricks if block ~8 ~ ~2 minecraft:stone_bricks if block ~9 ~ ~2 minecraft:stone_bricks if block ~10 ~ ~2 minecraft:stone_bricks
```

Read the plain stone brick group’s `Quantity`. The saved group list is absent on an empty table. Confirm the receiving block is the correct loaded table before treating an absent group as empty. Also check the row with `minecraft:air` or inspect all four blocks separately for a split. Pair those readings with the matching order, pending work and cargo. A menu count alone cannot settle the outcome.

The server harness stages the floor, remaining build, issued personal sheet, server player and position, equipment, charge, station module, motors, link, filter, reserve and raw inputs. It exercises personal placement, paper use, the placed Coordinator menu and real worker ticks. No rendered HUD-hidden capture, blind finding, earned Survival, networked button click, unloaded work, restart or ETA is claimed here.
