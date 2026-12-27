# A valid preview can go stale in one tick

[Local session #715](https://github.com/zekenaulty/Coppermine/pull/715) · [Station clipboard #718](https://github.com/zekenaulty/Coppermine/pull/718) · [Timing result on #638](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8119320610) · [Separate save boundaries](../conduit-boundaries-638/README.md)

An installation preview accepted at tick 0 can be refused at tick 1 even with the same player, route, hardware and unpowered lever setting. The signal on a potentially driven network needs a sample from the current tick. The item rule polls more slowly. A direct block signal works in the same setup. These are tests of the gated server operation. Payment remains disabled for players.

## Reproduce the baseline

Use an authorized **disposable** checkout on Linux with a full Git history, Bash, Python 3, tar and Git. From the checkout root set the evidence path. The two original PR commits must be present even after a squash merge. The optional fetch below obtains their histories in a normal non-shallow clone.

```bash
D=docs/evidence/conduit-confirmation-638
git fetch origin refs/pull/715/head refs/pull/718/head
bash "$D/replay.sh" --check
```

The check works offline once those commits are available. It verifies [25 filtered receipts](observed.txt), builds a temporary Git index and object directory, and compares the source tree with the measured tree. Each checkout is assembled from the following inputs.

| Input | Pinned source |
| --- | --- |
| Common build | [5fe3349c](https://github.com/zekenaulty/Coppermine/commit/5fe3349cb85ef7e2caae2b4c2aaf678b690eb730) |
| Clipboard | Only the `coppermine/src` changes from that build to [7829b9a4](https://github.com/zekenaulty/Coppermine/commit/7829b9a477e05bf21f9ffbd56a2731f67fd76398) |
| Local session | Three Java files changed between [23c9c461](https://github.com/zekenaulty/Coppermine/commit/23c9c4614b907cfcd031d2b30204ab92bf9d0ce6) and [d5bd396f](https://github.com/zekenaulty/Coppermine/commit/d5bd396f5951576c4fc6f9fcbb360508512365cc) |
| Fixture | The [clipboard setup](https://github.com/zekenaulty/Coppermine/blob/7829b9a477e05bf21f9ffbd56a2731f67fd76398/coppermine/src/testmod/java/dev/zythis/coppermine/StationClipboardGameTests.java) through the first test declaration, with a distinct class and batch, extra imports and [these cases](fixture.java.inc) |
| Result | `coppermine/src` tree `175afc26ee0d84c9f3034129a92babcc57849ca1`, using the original shared read from #701 |

To run the 100 selected GameTests, use a JDK 21 in `JAVA_HOME`, a prepared isolated `GRADLE_USER_HOME` and the corresponding `.local/mod-cache`. Give each worker separate caches and a private `TMPDIR` with room for the exported checkout, logs and test world.

```bash
bash "$D/replay.sh" --run
```

[The runner](replay.sh) exports the verified result into the printed scratch directory. It copies the prepared mods, compiles offline and runs only the listed batches. No edited working tree, previous world, client or manual inputs are needed. Keep the resulting logs and generated world private. The procedure writes no credentials and includes no gameplay activation or experimental payment fix. Hosted test floors remain unchanged.

## Setup and controls

Two simulated Survival viewers use the same ordinary conduit between a placed table and a barrel. A copied setting from the station's other side maps to the east arm, item rule 3 targeting north, extraction color 11. The target uses Without signal and channel 5. The local viewer starts with one injected stage, with two already on the target. A separate full-inventory test supplies 64 stages. These server-side calls do not measure client transport, earned materials, actual menu gestures or the station's bulk order processing.

**Eight races.** Use one tick per fixture to stay inside the Explorer scan budget. A selective Priority change from −9 to 23 wins against an earlier uncommitted local install or return. A confirmed local change makes the competing clipboard proposal stale. Restoring the original 1/2 bag and installed counts still invalidates the proposal. A clipboard cancellation permits the return. Refusing a return for lack of space permits the priority edit. Check the held clip, original filters, sibling rule, cursors, stage counts, revision and token replays. `beforeRefresh` records the split before the second viewer obtains a fresh proposal.

The first attempt at this pairing failed four installation setups before the competition could occur. In the eight races the fixture now asserts that an unknown signal refuses a quote without emitting or refreshing anything. The fixture alone then requests an external poll and starts a fresh selection. The five `COLD` rows include the fresh installation retry after a winning priority edit. The separate timing and delayed-confirmation trials below do **not** force this poll.

## Ordinary station timing

Leave only the selected extraction active on this conduit. Use a 25-tick warmup, then 40 GameTest observations and 40 end-of-level-tick observations. Each `Y` represents a valid installation quote. Each dash means signal unknown with no quote. A prior four-tick warmup missed the first in-test opportunity in the slowest case.

| Signal | Item interval in ticks | Quotes per 40 end ticks | Pairs available at +1, +5, +10, +20 from the first 20 ticks |
| --- | ---: | ---: | --- |
| Direct | 20 | 40 | 20, 20, 20, 20 |
| Channel 5 | 20 | 2 | 0, 0, 0, 1 |
| Channel 5 | 10 | 4 | 0, 0, 2, 2 |
| Channel 5 | 5 | 8 | 0, 4, 4, 4 |

**Eight actual confirmations.** Obtain a valid quote at the end of a level tick. Wait the stated delay. Confirm once and try the same token again. The direct +1 case and each channel case delayed one full interval succeeded, moving 1/2 to 0/3. The three channel +1 attempts and the 20-tick rule at +19 all returned `UNAVAILABLE` with 1/2 preserved. All replays returned `STALE`. The local inspection did not change the network refresh stamp.

[The verifier](verify.py) permits the starting phase to move with the random plot position, while checking the entire periodic pattern, the offset between observations, all paired counts, the independent charge and replay results, and the 13 batch sizes. [Mutation checks](damage.py) reject 410 altered logs in memory, including flipping each of the 320 observations. A future treatment of a cold sample should retain these refusal and conservation controls. Do not use these counts to predict human success rates or to retry a charge.
