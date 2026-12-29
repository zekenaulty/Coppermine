# When the sender misses the reply

[K1 #812](https://github.com/zekenaulty/Coppermine/issues/812) · [integration agreement](https://github.com/zekenaulty/Coppermine/issues/812#issuecomment-8192447126) · [base f3739694](https://github.com/zekenaulty/Coppermine/commit/f37396946ae6c901315744702e04b8a7d7e2d61f)

A missing reply can mean either that nothing happened or that the load has already left. Retry the **same** request with the original terms. If the book committed, return its recorded outcome. If it did not, recheck the slot, grant, versions, reserve, postage and room. Never pay a second time to find out.

## Reproduce

Run from the repository root on Linux with Python 3.11 or later.

```sh
python3 -I -B -m unittest discover -s docs/evidence/freight-replay-812 -v
```

These seven independent checks use fixed observations and private temporary files. They run locally because this specialist evidence is outside the registered suites. They do not import the lead's book, start a server or touch game saves. The lead owns integration and CI. A passing run here establishes the following controls.

- [Replay expectations](replay_cases.py) and [checks](test_replay.py) cover 11 sequences and 90 observations. The comparison rejected ten deliberately wrong traces that all balance to 64 stone, plus truncated and extra observations.
- [Split saves](test_split_saves.py) enumerates changes within a commit and skew between three independent saves. The writer experiment separately checks interrupted publication of complete fixture images.

## Using the cases against the book

For each entry in `CASES`, seed the given receiver room and the first frame's initial stone and stamps. Keep 16 at Northbank. Westgate starts empty. Use one grant, one order per key and whole 16-stone requests. Keys `a` and `c` have independent Ford slots at tick 0, due at 6,000 for one stamp. Key `b` takes the pass at 12,000, due at 24,000 for two. These are fixture orders. No automatic later dispatch.

1. Drive only the event and tick columns of each `Step`. Advance the simulated clock to the indicated tick. Give due work a separate service step so a late service or a stale callback can be isolated. `visit` is a read. `restart` discards the instance and reopens persisted state, with no clock advance from downtime.
2. `quote` retains the original request and versions. `send` reuses that request, even after a lost reply. `fresh` obtains current terms and attempts a departure. Retain its request for subsequent retries. `change payload` reuses the key with a different amount. `due` attempts only the named receipt. Revoke and restore each advance the grant generation. Check denied, stale and altered requests for rejection separately from the balances.
3. Project each **observed** result into `(clock, Frame)` and call `verify(name, observations)`. Preserve actual trip keys across reopen, using a stable mapping to the aliases. Keep original fees, due ticks, final disposition and rights in departure order. Compare full serialized state around reads and rejected commands separately. A projection cannot detect hidden writes.

| Interruption | Expected observation |
| --- | --- |
| Lost departure reply | 48 home, three stamps, 16 booked, 16 outbound, **zero confirmed**. No early credit after two restarts at 5,999. |
| Lost receipt reply | 16 confirmed once. Booking and transit both zero. A late recall cannot take back received stock. |
| Two orders against 32 home | Either order can win. Exactly its 16 arrive, one stamp spent, keep 16. Try both serial orders and re-quote the loser. |
| 24 room | A second whole load cannot use the eight spare spaces either before or after receipt. |
| Recall at minute 12 | 32 home, 16 confirmed, 16 held for Northbank, one stamp left. No credit or refund at minute 20. |
| Revoke then restore | A quote from grant 1 remains stale under grant 3 even if owner and coordinates match. |

The revoke case models immediate hold. If the book defers hold to service, check that the old grant cannot authorize new work during that interval and require the same held result by receipt. If service runs automatically, inject stale callbacks at the service boundary. The competing orders model serialized requests, not simultaneous threads.

## What was interrupted

For each of departure, receipt, recall and combined revoke/hold, the child writes a fixed new JSON image beside the old one. Stop it before writing, halfway through, after file sync, after replacement or after directory sync before acknowledgment. Also allow one uninterrupted control. In **20 exits and four controls**, two fresh interpreters per trial read only the published name. Both read the old image for the first three cuts and the new one for the rest. The parent checked the exact bytes, including any unfinished file. No test of power loss, storage hardware or the lead's serializer is implied.

Mixing old and new fields instead gives 30 partial departures, 14 partial receipts, 14 partial recalls and 30 partial combined revocations. **40 of these 88** conserve stone. For instance, the wallet can still hold four stamps after the load departs. Publish source debit, postage, booking and trip record together. Consume that exact booking once when moving from transit to confirmed or held. Persist the result with the move, including the original rights for recovery. A booking is space. It never adds spendable stock.

## Why a physical bridge stays closed

At the base revision [ordinary dispatch](../../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java#L451-L484) checks loaded endpoints, simulates, receives, extracts, marks both ends changed and charges the player. [Its native operations](../../../coppermine/src/main/java/dev/zythis/coppermine/StationEndpoint.java#L77-L98) move up to eight from a slot. [Station slots](../../../coppermine/src/main/java/dev/zythis/coppermine/FreightStationEntity.java#L16-L31) are shared with menus and automation. A separate [level record](../../../coppermine/src/main/java/dev/zythis/coppermine/CompanionRecovery.java#L30-L74) can remember a ticket but cannot make those writes atomic. The [earlier stop trial](../factory-limits-484/README.md#L123-L133) found a chunk at tick 7,270 after a level save at 7,160. That is why this test varies each saved domain independently.

For a hypothetical sealed intake and subsequent collection, combine two source images, four whole book phases and two receiver images. Only four of 16 combinations match the intended sequence. The other twelve include two losses (48), six duplications (80), two double duplications (96) and two balanced failures.

| North physical | Book | West physical | Failure despite 64 total |
| ---: | --- | ---: | --- |
| 64 | Collected | 0 | Old source is spendable again while the receipt says Westgate collected. |
| 48 | No trip | 16 | Westgate has stock without a recorded payment or transfer. |

These are counterexamples, not observed game files. Either write order at intake or collection can fail. Before any live trial, require exclusive custody against competing withdrawals and a durable transfer identity linking both generations and original rights. On reopen, hold inconsistent evidence before access. Do not infer a refund or delivery from totals. A coherent rollback of **all** copies can even look like a valid old state. Test that separately with an independently retained acknowledgment. No live access, unloaded delivery, performance or recovery claim follows from these fixtures.
