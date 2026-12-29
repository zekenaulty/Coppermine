# Can a loaded workshop send the first four while I’m away?

**Before pickup, standing too far away stopped the send even though the producer finished. After pickup, the same move let the courier deliver and come back empty.** In both cases paving waited for the owner. The useful distinction is four free at the workshop versus four already on the courier.

[K3 #825](https://github.com/zekenaulty/Coppermine/issues/825) · [shared case](https://github.com/zekenaulty/Coppermine/issues/825#issuecomment-8199982345) · informed physical comparison for Examiner

## When to leave

In **NEAR**, the owner stayed 11 blocks from the plan. The courier picked up at +17, the last brick went down at +67, the receiver got four at +98 and the courier docked at +136. All times below count game ticks from the choice and feeding.

Compare **HIGH** with **HIGH_CARGO** first. Both end the absence 160 blocks from the anchor with a ticking site, a docked empty courier, 68 bricks at home, 64 protected, four free, no pending work and four open pavers. Check the raw stone, Spring Cell and receiving drawer to tell them apart.

| At the end of the absence | HIGH · leave with four paid | HIGH_CARGO · leave with four aboard |
| --- | --- | --- |
| Stone still in home drawer | 4 | 0 |
| Once preference | Still set | Consumed |
| Receiver / new pavers | 0 / 0 | 4 / 0 |
| Spring Cell | 24,000 DU | 23,762 DU |
| What happens next | Pickup leaves 64 at home. The remaining stone funds paving. | The four free bricks can pave as soon as the owner is near. |

In HIGH the first four were free at +9 and still waiting at +401. Both workers had power at setup. The builder reported “return to the site” midway through each absence. In [ConstructionJob.advance](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L143) the 128-block check on the owner comes before the masonry call to [beforePaving](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java#L90) that attempts pickup. A running producer alone cannot execute that choice. In HIGH_CARGO, four were already outbound at +14. The owner was away when the receiver got four at +95 and the courier docked at +133. Paving began after +414.

### A decision for Dispatch

As an informed operator I expected the one-time choice to send the first batch and leave the next for the path. The [specific prediction before the cargo runs](https://github.com/zekenaulty/Coppermine/issues/825#issuecomment-8200196596) separated a ticking courier from a genuinely unloaded one. There is no independent player verdict here.

[Trip](../../../coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java#L371) says “loaded only”, “Port once · path waits for 4” and “Away · unknown output, no ETA”. Its path hover gives the builder’s range. At the paid cut the menu reported four paid, zero free, preference set and zero at the port. At the cargo cut the port row reported OUTBOUND with cargo four. The current counts can distinguish those states. The range rule’s effect on pickup is easy to miss.

Try one read-only hint while the existing one-time preference is still valid and visible. **“Stay within 128 blocks of the plan until pickup. Check for four aboard.”** Keep existing access checks, changed-trip warnings and unknowns. Once picked up, check actual port stock and return near the plan to finish paving. A late reading cannot date a delivery. No extra order, ticket, history or production change is needed for this test.

### Two identical finishes, opposite histories

In **HIGH_CARGO** the receiver had four and all holes were open before the owner descended. In **COLD_CARGO**, unloading at +17 and loading at +415 both showed four stone, 64 protected, zero free, zero pending, four outbound, 24,000 DU, an empty receiver and all holes open. The outgoing stack was still on the dock’s ledger. Walker position while absent is unknown.

After return, payment for the refill appeared at +418. All four holes filled between +435 and +465, **before** both probes read true at +474. The first Trip sample then said “Anchor a personal Footpath lanterns plan” with the courier still outbound. Deposit came at +554. Dating the paving from that menu alone would be unsafe. The two runs eventually gave the same Trip counts and the same physical result, including charge. Delivery finished first in HIGH_CARGO. Paving finished first in COLD_CARGO.

Every completed run recorded one pickup of four. Home stayed at or above 64. The receiver gained four with one matching walker by the face, zero cargo in RETURNING, then an empty redock. The builder used the refill to place four real blocks. The two batches cost eight stone and the round trip used 238 DU. No cargo was returned to home.

## Which observation counts?

The site starts outside the harness area with no visible holder. The only owner moves with normal player chunk tracking. The fixture requests no extra tickets and adds no second player. It samples the visible holder's ticket **level**, `getChunkNow` residency and full status, `isPositionTicking`, `isPositionEntityTicking` and the forced set. It reads already present block entities from that chunk's map. It checks that those signals match before and after the ledger read and that the site is never marked forced in those checks. The traces log changes, plus fixed checkpoints. This does not enumerate every ticket or establish who owns it.

- Stable level 31 with both probes true, actual stock changes and a builder status at the midpoint demonstrate work at range. A single `ENTITY_TICKING` label is insufficient. In COLD at +2 it was still present with both probes false. The chunk disappeared from the resident lookup at +5, before the actual unload. The server fired **Unload at +22**. The stock recorded at that event is the last known inventory while away. There is no inventory reading in the gap.
- Moving back is itself an intervention. In COLD at +401 the end-of-away sample has no holder. **Load #2** then supplies a complete map, corroborated in the same tick by a new table at level 33 FULL with both probes false. It matches the unload ledger including producer progress 0. Take that paired observation before any menu. The first progress seen was already 125/1000 at +403 with both probes still false. Neither probe is a counter of actual block entity updates.
- At +410 the first batch was free and at +413 cargo had left. The block probe first read true at +416. By the first joint true sample at +442 the refill had run and one paver was down. Trip then showed three pavers left and four outbound. The initial stall was already invisible.

### Does observing the workshop keep it awake?

**No hold observed.** Across the seven completed traces, 3,917 paired checks saw no change in the recorded holder, residency, ticking or forced flags around a stock read. COLD and COLD-repeat had 396 and 397 absent samples. QUIET skipped all 399 intervening per-tick samples and read no event inventories. It still counted load and unload events and sampled immediately before the return move. Its zero absent samples means unsampled.

COLD, COLD-repeat and QUIET all unloaded (+22, +73, +84), had no visible holder just before moving back, and showed the same four paid with progress zero at +401. All settled equally. The return move itself reloaded the site. Traces differ in unload latency and in how far work got before both probes became true, even between the two sampled runs. Fresh worlds and asynchronous loading limit timing comparisons. The quiet check addresses whether sampling kept the chunk resident or changed observed custody. It cannot rule out a timing effect.

### Where the owner stood

Each numeric pair gives **ticks / elapsed ms** since the choice. Distance is to the anchor. Last is the final check before moving back. First is the first complete `first-map` sample after the move. The load callback can see it a few milliseconds earlier in the same tick. Joint is the tick when both probes first read true at or after return. For NEAR the owner never moved.

| Trace | Blocks | Cut | Last | First | Joint tick | Final |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| [NEAR](NEAR.txt) | 11 | 1/66 | 401/1236 | 401/1237 | 401 | 486/1356 |
| [HIGH](HIGH.txt) | 160 | 1/94 | 401/1016 | 401/1018 | 401 | 615/1681 |
| [COLD](COLD.txt) | 652 | 1/97 | 401/1950 | 401/2059 | 442 | 645/4375 |
| [COLD-repeat](COLD-repeat.txt) | 647 | 1/93 | 401/1826 | 401/1938 | 471 | 674/4035 |
| [QUIET](QUIET.txt) | 641 | 1/81 | 401/1895 | 401/1968 | 458 | 677/3192 |
| [HIGH_CARGO](HIGH_CARGO.txt) | 160 | 14/601 | 414/1779 | 414/1781 | 414 | 539/2226 |
| [COLD_CARGO](COLD_CARGO.txt) | 648 | 15/240 | 415/2357 | 415/2450 | 474 | 677/3945 |

### What physically changed

First observed game ticks from the same origin. Each pair under a batch gives payment then free stock. The holes filled right to left. Receiver gives the tick of actual deposit and dock gives the first empty return to base. See the traces for elapsed times, progress, charge and the two table counts.

| Trace | First paid → free | Pickup | Refill paid → free | X13, X12, X11, X10 | Receiver | Dock |
| --- | ---: | ---: | ---: | --- | ---: | ---: |
| [NEAR](NEAR.txt) | 1 → 9 | 17 | 20 → 28 | 37, 47, 57, 67 | 98 | 136 |
| [HIGH](HIGH.txt) | 1 → 9 | 411 | 420 → 428 | 431, 441, 451, 461 | 492 | 530 |
| [COLD](COLD.txt) | 1 → 410 | 413 | 421 → 429 | 433, 443, 453, 463 | 522 | 560 |
| [COLD-repeat](COLD-repeat.txt) | 1 → 410 | 412 | 421 → 429 | 432, 442, 452, 462 | 551 | 589 |
| [QUIET](QUIET.txt) | 1 → 466 | 473 | 477 → 485 | 493, 503, 513, 523 | 554 | 592 |
| [HIGH_CARGO](HIGH_CARGO.txt) | 1 → 9 | 14 | 20 → 28 | 424, 434, 444, 454 | 95 | 133 |
| [COLD_CARGO](COLD_CARGO.txt) | 1 → 9 | 15 | 418 → 426 | 435, 445, 455, 465 | 554 | 592 |

## Checks and revisions

Java 21.0.13.1, NeoForge 21.1.268, Minecraft 1.21.1. Each launch was one required test in a separate fresh disposable world. Each pin passed `compileJava prepareGameTestServerRun`.

- [4c6b7eac](https://github.com/zekenaulty/Coppermine/commit/4c6b7eac184145bb4edd21c09a7398676d49b4d5) passed NEAR, HIGH, HIGH_CARGO and COLD, 1/1 each. [QUIET](QUIET-transient.txt) and [COLD_CARGO](COLD_CARGO-transient.txt) each recorded 0/1 passed at the probe’s “open Trip” assertion on return. The first FULL map unloaded again after two ticks. The probe held the table from that first map and [menu validation](../../../coppermine/src/main/java/dev/zythis/coppermine/CoordinatorMenu.java#L67) requires the current instance. Keep those two failures separate from the successful rows.
- [54a81574](https://github.com/zekenaulty/Coppermine/commit/54a81574c48967a042d5c5c7430db707dd07edd7) changes only the observer’s references if the table is replaced after return. Replayed all three unloading cases, QUIET, COLD_CARGO and COLD (labelled COLD-repeat), 1/1 each. No change to sampling during absence, normal tickets, validation or worker behavior. The first QUIET map at +401 and its replacement at +412 both showed four paid. Trip opened on the current table at +458.

The first complete map is evidence for that instant. Hold on to the values, reacquire the objects after a second load, and compare the unload and return ledgers before inferring continuity. If the first complete map already differs, mark the interval unknown.

## Replaying the comparison

The [fixture](DepartureGameTests.java.txt) is opt-in. Copy it into the disposable worktree as `coppermine/src/testmod/java/dev/zythis/coppermine/DepartureGameTests.java` or use the pinned evidence revision below. Use [54a81574](https://github.com/zekenaulty/Coppermine/commit/54a81574c48967a042d5c5c7430db707dd07edd7) with Java 21 and a [warmed test cache](../../handoff/engineering.md). It adds one GameTest with six modes to the [requested candidate](https://github.com/zekenaulty/Coppermine/commit/5cbced9c33c7b1edd8f4f269467157dc17c08fb7). The candidate and [landed #823](https://github.com/zekenaulty/Coppermine/commit/d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab) share tree `232cbec38a055e0ccfefeb81c943bb68f12cc880`. No production changes.

Use an isolated disposable worktree. Run the batch **alone** in a fresh world for each case. Never reuse a played world. This runs the paid, pre-pickup departure with unloading.

```sh
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain compileJava prepareGameTestServerRun
K3_CASE=COLD bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -PgameTests=departure_825 runGameTestServer
```

Repeat with `NEAR`, `HIGH`, `QUIET`, `HIGH_CARGO` and `COLD_CARGO`, moving the stopped disposable `runs/coppermine-gametest/world` aside between launches. Verify the mode in `K3_825` and the required count under `departure_825:0`. This focused local investigation needed control of player range, the world and the sampling interval. It used no CI slot.

### Shared setup

- Rebuild [Examiner’s street](../examiner-818/scene.md) in one chunk 40 chunks east of the GameTest player start. Use home at local (3, 4) in X, Z. The receiver is an empty Project Table nine south with its north face registered to the courier one south of home. The two opposed Artisans run at 256 RPM. The east one produces and the west one has the paper and brick masonry assignment. The shaftless courier starts at 24,000 DU with a plain stone brick sample and Deliver off.
- Put the south-facing personal Footpath lanterns anchor at (14, 5). Leave four holes on solid support, X 10 through 13, Z 6. Read the blocks directly in increasing X order. `.` means air and `X` means stone bricks. Read the second table’s exact stock as `there` and the dock's actual stack and phase as `cargo` and `phase`. At first receipt look for its matching mobile body in the box around the receiving face expanded two blocks on every side.
- Protect 64 plain stone bricks at home. Keep 68, release the builder and wait 20 ticks with no raw stock. Apply **Send 4 once** with the live Trip token at 64. Supply **eight** stone together. The second four pay for the refill automatically. No toggle, second choice, recall or later injection.
- Stage the items, plan, player, access, motors and crew. Use the server menu and native workers. This is informed server QA with a simulated owner, without a rendered client, interaction latency, Survival costs or an independent player prediction. Examiner owns the player account. Archivist owns restart evidence. These departures keep the same server running.

### Reading the traces

Each linked file retains the `K3_825` messages in order, except consecutive stock updates changing only charge, plus the batch and outcome lines. `tick` is server game time. At choice and feeding, `dt` starts at zero and `ms` resets to elapsed monotonic milliseconds. Ignore setup times at `dt=-1`. The GameTest server advances faster than real time. Use the sequence and custody for comparison. Latency varies, so use the recorded elapsed times directly.

Cut at the first paid four still pending, or at the first four in OUTBOUND cargo for the two cargo cases. The owner normally stands two north of home, about 11 blocks from the anchor. For HIGH move up 160 blocks in the same column with gravity off. For COLD and QUIET move to the template. The distance logged is rounded from the owner’s block position to the anchor. NEAR stays put. Read `away-end` before moving back exactly 400 game ticks after the cut. Treat `return-move` as a return observation even when its game tick is identical.

Every complete sampled ledger checks 64 protected, free equal to home less 64 and **raw + home + paid pending + cargo + receiver + newly placed = 72**. Here the recipe converts four stone to four bricks. Pending counts work on both Artisans. The phase and charge are separate from paid stock. At settlement the test requires one observed pickup, two producer batches, all four physical bricks at each destination, home 64, no cargo, pending work or preference, Deliver off and no XP or builder marks. The final check follows at least 85 ticks after seeing a completed plan and redocked courier on return.
