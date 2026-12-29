# Can Westgate use the last four?

[K3 #824](https://github.com/zekenaulty/Coppermine/issues/824) starts from [K2](../k2/README.md) after withdrawal. A simulated road crew at Westgate lays one tile per stone. Tiles and a retained consumer decision live outside the four-file rewind. No game world participates.

## Case and consumer contract

Use `python3 -m scripts.k3.replay` from the repository root. Input vocabulary lives in [contract.py](contract.py). Independent expectations belong outside the implementation. A request object can omit the initial revision (0), grant (1), terminal generation (1), lot (`ford`) and beneficiary (`Westgate guild`).

```json
{"key":"A","units":[0,1,2,3,4,5,6,7,8,9,10,11]}
```

- `Trial.create(path)` in `scripts.k3.trial` provisions the withdrawn 16. `Trial(path)` reopens. Save or replace only `trial.local` using K2's `snapshot` and `substitute`. The sibling consumer database survives. A trusted test observer counts actual tiles with `trial.effects()` independently of visible stock, decisions and replies.
- `trial.view(actor)` reports ready stock, remaining exact units, free room and the original timely receipt. A hold returns only `{"status":"sealed"}`. Permission denial raises K1 `Refused`. The original actor is K1 `RECEIVER`.
- `trial.submit(actor, req, cut=None)` attempts a bound request. `trial.recover(actor, cut=None)` reconciles without issuing a benefit. Cut callbacks receive a stage name, including `intent`, `effect` (inside the transaction), `committed`, `local:<name>` for each K2 publication and `reply` before return. Capture requests before interruption. Reuse A unchanged and give B the same units under a different key. On a fresh revision try an overlap and the remaining four.
- The consumer must commit the exact claim, terminal outcome and actual tile placement together. Fencing a pending attempt must exclude late execution. Splitting the placement and terminal outcome is an unsafe control. The consumer may have an unavailable or contradictory history. Those cases must block use until independently resolved.

## Result

**Westgate can use exactly the last four in this model.** An independent, surviving consumer must be able to prove the effect and prevent any late use of a cancelled claim. Keep live freight closed until a real consumer can meet both conditions.

| Observation | Actual road tiles | Local stone | Safe to use | Free spaces |
| --- | ---: | ---: | ---: | ---: |
| Withdrawn at Westgate | 0 | 16 | 16 | 0 |
| A used 0–11, reply lost | 12 | 4 | 4 | 12 |
| Four local files rewound | 12 | 16 | sealed | sealed |
| A retried, B asked for the same units | 12 | 16 | sealed | sealed |
| Finish A’s debit after a second interruption | 12 | 4 | 4 | 12 |
| D asked for 10–13 at the current revision | 12 | 4 | 4 | 12 |
| C requested eight and received 12–15 | 16 | 0 | 0 | 16 |

The confirmed receipt stays **16 at tick 6,000**. That is the original on-time arrival. Only four of the eight requested are covered. K2 keeps Northbank at 48 with three stamps left. The booking and uncollected credit are both zero. Retrying C gives its cached answer and zero new tiles.

### Reproduce

Use Linux and standard-library Python 3.11+ with SQLite. The [runner](replay.py) uses fresh temporary directories. Neither the consumer nor the runner imports an expected answer. The tests read the separate [interruption predictions](../../docs/evidence/consumer-cuts-824/expectations.py) and [rights cases](../../docs/evidence/freight-rights-824/cases.py).

```sh
python3 -m scripts.k3.replay
python3 -B -m unittest discover -s scripts/k3 -p '*_test.py' -v
python3 -B -m unittest discover -s docs/evidence/consumer-cuts-824 -v
python3 -B -m unittest discover -s docs/evidence/consumer-cuts-824 -p probe_trial.py -v
python3 -I -B -m unittest discover -s docs/evidence/freight-rights-824 -v
python3 -B -m unittest discover -s docs/evidence/freight-rights-824 -p trial_probe.py -v
```

The JSON lists each observed placement as lot, unit, beneficiary, terminal generation and request key. The test observer opens another connection to count rows in the road itself. It does not count replies or derive effects from the number of debits.

### What the consumer guarantees

[The separate database](consumer.py) models one authority outside the rewind. It retains the terminal and access generation, ordered attempts and actual tiles. The test trusts the identities and the registrar. All clients must use [the K3 gate](trial.py) under the same exclusive directory lock, including after a restart. Direct K2 access, an independently acting machine or a consumer that forgets an accepted operation would break this premise.

1. Check the original guild, current terminal, grant generation, lot, revision and exact unspent units. A key identifies the complete request, including beneficiary. Record an intent first. While it is pending no other claim can spend the lot.
2. A conditional change from pending to granted and insertion of every tile share **one SQLite transaction**. Each lot/unit pair has one place in the road. A second connection sees no placement before commit and all twelve after it. An exact authorized retry returns cached success. A changed payload, a different key claiming spent units or a partial overlap fails.
3. A pending attempt means a delayed delivery might still execute. Zero visible tiles alone proves nothing. A competing cancellation must commit a conditional change of that same pending row to a terminal refusal. Delivery and cancellation cannot both win. A new request may proceed on a fresh revision only after that refusal. Restoring a suspended grant also requires a new access generation.
4. Recheck the claimant and compare committed effects with the exact outcome history. Require the K2 files to match an accepted prefix or a provable intermediate publication. Finish only missing local debits, in order, using K2's own publication mechanism. Check again on every open. A missing database is never recreated. An unknown, contradictory or replaced outcome, an unrecognized local image or conflicting terminal can block progress indefinitely.

The K2 record supplies the shipment history. The separately retained consumer supplies current permissions and identifies the exact spent units. Suspending and restoring access advances its generation from 1 through 2 to 3 even if all four local files rewind. The fixed original terminal must still match. The registrar can change permissions but cannot consume or recover on behalf of Westgate.

### Counterexamples and measurements

- **Request IDs alone.** The [K2 control](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8199240678) gives a cached reply for A, then grants B on the same 12 units. The independent road has 24 tiles while K2 displays four. Even 16 tiles can be wrong. A followed by D covers only 14 distinct units.
- **Split writes.** Before and after an unrecorded placement the four files, visible attempt and authority fields are identical. The observer sees zero tiles or twelve. Recovery cannot safely decide either case. Both hold. This intentionally unsafe control denies the reconciler an independent way to determine what the effect did.
- **Interruption.** [The lead tests](trial_test.py) force 20 child exits inside the transaction, around cancellation, at local file publications and before replies. [Foldsmith’s separate controls](../../docs/evidence/consumer-cuts-824/README.md) add two private writer exits and 23 K3 child exits. The six callback, cancellation and competitor orders yield one winner each, three A and three B. When both A and C survived, K2 briefly displayed four after repairing A alone. K3 withheld access until C’s debit also matched.
- **Rights.** [Issues Worker’s controls](../../docs/evidence/freight-rights-824/README.md) compare complete public denials and independently check beneficiaries and stock at 12 checkpoints. Of 19 requests, 15 are refused, two return cached success and two legitimately use the last four on separate histories. A missing consumer store, before or after a grant, gives the same sealed view. Restoring matching evidence enables recovery.
- **Bound.** One lot has 16 units. This fixture retains up to 32 attempts, including terminal cancellations. Sixteen cancellations interleaved with sixteen single-unit grants replayed all 16 debits in 64 local file publications. Exhausting the attempt budget with stock left seals the remainder. There is no compaction or automatic override.

Synthetic file substitutions and cut exceptions test protocol states. Linux child exits test process interruption with the kernel still running. Neither establishes disk behavior on power loss, independent durability on one machine, authenticated player access or real-time server cost. The SQLite file lives beside the K2 directory for convenience. The experiment deliberately excludes it from each local rollback.

**Before physical work**, identify an actual consumer that can commit its irreversible effect, exact entitlement and terminal outcome together, retain them across the relevant rollback, and exclude delayed execution and all competing withdrawals. A separate log written before or after a machine, player or world change leaves the split-write ambiguity. No gameplay, inventory, ticket or world-save path uses this fixture.
