# Can Westgate use a paid load before the player returns?

**Yes in this model. Keep the physical boundary closed.** At tick 12,000 on the funded crossing, Westgate can spend 16 stone. Another 16 are paid and in transit. The 16 spaces booked for them describe that same load. The last 16 have yet to leave Northbank. The forecast of 48 depends on the last stamp and the minute 20 departure. For [the Project Table preview](https://github.com/zekenaulty/Coppermine/issues/811), show the confirmed figure first. A paid load can explain a wait without satisfying a present request.

This is [K1 #812](https://github.com/zekenaulty/Coppermine/issues/812) from [the distance proposal](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8192285085). Everything here runs on synthetic numbers outside the mod. No world, inventory, tickets, machines, commission, unlock or reward participates.

## Replay

Use Python 3.11 or newer from the repository root with standard-library SQLite (3.38+ with JSON). Each run uses new temporary files. The first command prints the complete traces as JSON. The other two compare actual results and check the independent controls.

```sh
python3 -m scripts.k1.replay
python3 -m unittest discover -s scripts/k1 -p '*_test.py' -v
python3 -I -B -m unittest discover -s docs/evidence/freight-replay-812 -v
```

[Book](book.py) and [schedule](replay.py) never read [the reference answers](expected.json) or [Foldsmith's observations](../../docs/evidence/freight-replay-812/replay_cases.py). The tests compare each quiet run to a second run with forecast reads at each event and check identical saved state after reopening. The independent event adapter checks the actual clock, original fees, rights, booking, grant, lot identity and custodian after every step. Use `Book.snapshot()` only as trusted fixture inspection. An observer uses `forecast(book, actor)`, which checks visibility before returning figures and projects a detached copy.

## Crossing

Begin with 64 plain stone. Keep 16 at Northbank. Try one departure of up to 16 at each of minutes 0, 10 and 20. The ford takes five minutes and one stamp, closing from 8 inclusive to 18 exclusive. With the pass, use it when the ford is closed. It takes ten minutes and two stamps. Partial loads still pay full fare.

| Conditions | Actual Westgate receipts in modeled minutes | Home / West / held at 30 | Stamps spent | First remedy |
| --- | --- | --- | --- | --- |
| Pass, four stamps | 16 at 5, 20 and 25 | 16 / 48 / 0 | 4 | Target met |
| Wait for ford | 16 at 5 and 25 | 32 / 32 / 0 | 2 | Survey the pass before minute 10 |
| Pass, three stamps | 16 at 5 and 20 | 32 / 32 / 0 | 3 | Add one stamp before minute 20 |
| Pass, 24 room | 16 at 5, 8 at 20 | 40 / 24 / 0 | 3 | Reserve 24 more spaces before sending |
| Recall at 12 | 16 at 5 | 32 / 16 / 16 | 3 | Resolve the second trip under its original rights |

The flexible 24-room order uses eight spare spaces. [The independent interruption order](../../docs/evidence/freight-replay-812/README.md) requires an indivisible 16. It delivers only the first load whether the space for that load is booked or already filled. Neither policy silently discards a remainder.

## Deadlines

Northbank supplies three loads of 16 at 0, 30 and 60. Each leg takes five minutes and one stamp. The fixture mason converts four stone to four bricks per paid three-minute shift, then ships each full 16. This arithmetic is a timing control. No recipe, skill, energy or worker is simulated. The late control delays only final receipts until minute 90. It records the real service tick of each delayed load.

| Supply | Actual arrival minutes | Confirmed at 25 / 55 / 85 | West at 90 | Remaining with mason | Spent |
| --- | --- | --- | ---: | --- | --- |
| 12 shifts, six stamps | 22, 52, 82 | 16 / 32 / 48 | 48 | none | 6 |
| Same, deferred receipts | 90, 90, 90 | 0 / 0 / 0 | 48 | none | 6 |
| Ten shifts | 22, 52 | 16 / 32 / 32 | 32 | 8 stone and 8 bricks | 5 |
| Five stamps | 22, 52 | 16 / 32 / 32 | 32 | 16 bricks | 5 |

A late return first misses 16 at minute 25. Service must run while the player is away. The other shortages first miss 16 at minute 85. One needs two more shifts. The other needs one more stamp. Looking only at the final barrel would miss both distinctions.

## Boundaries and reproducibility

- **Clock.** One minute equals 1,200 advancing synthetic server ticks. Trip fields and blocked events use ticks. Receipts and deadlines in the report use minutes. The driver skips idle spans, visiting each departure, shift and receipt. The book rejects equal or decreasing ticks. It runs up to three due jobs on one advancing tick, in due time and key order. The finite journal holds at most six trips. Late work starts from actual service time. A missed slot is lost. A read, wall time, a change to world time and a restart supply no ticks. No simulated minute establishes actual throughput.
- **Payment.** A quote binds the fixture name, order and grant generations, both endpoint versions, rights, departure, goods, fee and due tick. The route identifies the single plain commodity for that leg. The plan name identifies one isolated fixture. A physical site would need its own durable identifier. SQLite serializes writers before rereading and validating every term. One transaction publishes the debits and unique trip. Each pending trip is its own booking. Receipt replaces transit with confirmed custody once. There is no independent booking counter to drift. Revisiting the same request cannot spend twice.
- **Recovery.** Refusals roll back. A recall, denial, dispute, replacement or revocation stops new work and keeps outstanding paid cargo held under the initial rights and original fee. Restoring a grant increments its generation and never unlocks an older payment. Recovery is an explicit hold with no refund action. Counts include material at the mason, in transit, received and held. The test checks the original 16 reserve, postage and every material balance together.
- **Evidence.** Two SQLite writers race for the last load. Separate processes exit after writing the row but before commit and just after commit without replying, at both dispatch and receipt. Fresh readers see the old or new complete record. This is a process-exit experiment on one database. It cannot establish power-loss behavior, crash consistency across saves, server cost, usable unloaded destinations or actual player permissions.

## Why ordinary Copperline stays separate

The [signed endpoint](../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java#L416-L429) checks the recorded dimension, position, accessible loaded footprint, owner and fitting. [Dispatch](../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java#L451-L484) checks attunement, both addresses and permission to operate before simulating capacity and performing the transfer. [Native storage](../../coppermine/src/main/java/dev/zythis/coppermine/StationEndpoint.java#L67-L98) checks access, locks and loot, takes at most **eight** from a slot and requires space for the full selected cargo. The synthetic 16 and stamp costs change none of those rules. A new block in the same place must never inherit a future paid trip just because the name, coordinates or operator match. Following [Issues Worker’s compatibility pass](https://github.com/zekenaulty/Coppermine/issues/812#issuecomment-8192434882), the [negative controls](book_test.py) warm a forecast, revoke access and compare denials across different private balances. The stored gate is evaluated before decoding stock. An authorized viewer can distinguish full capacity, an unknown reading and a replaced endpoint. A denied viewer gets no balance, remedy or ETA. The gate models visibility only. It does not implement player authentication.

The [earlier custody work](https://github.com/zekenaulty/Coppermine/issues/638) informs the replay checks. Verify who actually received a lot, what was paid and which rights and booking survived. A missing reply cannot establish a failed transfer.

[Independent save permutations](../../docs/evidence/freight-replay-812/README.md#why-a-physical-bridge-stays-closed) leave 12 inconsistent outcomes out of 16, including two with 64 total stone. Before any Survival proposal, prove exclusive intake against manual and automated withdrawals, durable identity and component matching through endpoint replacement, and a reconciliation hold **before access** on disagreement. Exercise both write orders at intake and collection, including a rollback of all local records against an independent acknowledgment. Only a later authorized test can measure two unloaded towns, ticket deltas, a receiving player, revocation, restart and reversed roles.
