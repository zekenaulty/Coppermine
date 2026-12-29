# When zero tiles cannot settle the next claim

[K3 #824](https://github.com/zekenaulty/Coppermine/issues/824) · [base 4db271fa](https://github.com/zekenaulty/Coppermine/tree/4db271fa12df34a16554373fd1d469ec1b3fadad/scripts/k2) · [predictions pinned before reading the interface](https://github.com/zekenaulty/Coppermine/blob/ea164f37742b6300e49b3c56910555df91bf9e14/docs/evidence/consumer-cuts-824/expectations.py)

An interrupted consumer can show zero tiles while an old command can still place twelve. Westgate can reuse the entitlement only after that command has been excluded. The strongest test sends it again **after cancellation but before a competitor spends**. Waiting for the next spend to block it would miss the gap.

## Reproduce

Run on Linux with standard-library Python 3.11+ and SQLite. Each test creates private temporary files. The specialist checks ran locally for the handoff, with no separate PR or CI reservation. The first command works on the evidence branch alone. For the second, put this directory into a disposable export of [Foundry’s f46fa01b](https://github.com/zekenaulty/Coppermine/tree/f46fa01b913309c8c72db7a5b623e75490209b40/scripts/k3) or use an integrated tree. Run from the repository root.

```sh
python3 -B -m unittest discover -s docs/evidence/consumer-cuts-824 -v
python3 -B -m unittest discover -s docs/evidence/consumer-cuts-824 -p probe_trial.py -v
```

[Independent controls](test_independent.py) · [K3 probe](probe_trial.py) · [Expected rows](expectations.py). Six independent tests and eight integrated probes passed on the pinned sources. The two split-writer exits in the independent tests and 23 exits in the K3 probes are stops of private Python child processes via `os._exit`. The K3 total is four exits around the consumer commit, eight in the four two-exit repair trials, six to prepare the competing orders, four around cancellation and one between two debits.

## Observations

The lot has units 0–15 and one Westgate beneficiary. A and B claim 0–11 under distinct keys. D claims 10–13. C claims 12–15. For K3, count actual tile rows on a separate connection by lot, unit, beneficiary, terminal generation and key. Compare the multiset with the independent expectations. Count replies separately. No tiles are derived from the displayed balance or the requested amount.

| Challenge | Observed result |
| --- | --- |
| Equal counts, different units | K2 produced byte-identical files after 12 + 4 in both controls. A + D labels only 14 distinct units, repeating 10 and 11. A + C covers all 16. K3 refused D at the current revision and a demand for eight yielded C once. |
| Commit and lost reply | A second connection saw zero tiles during insertion and all 12 after commit. A retry returned a cached result with no new tiles. Local repair restored four available and 12 spaces, preserving the timely 16. |
| Interrupt repair again | Stop after each of the four K2 publications in separate trials. The first three stayed sealed and refused even C. The fourth lost only the reply. All four finished with A’s exact 12 placements. |
| Old delivery, cancellation, B | In all six serialized orders the earlier of A’s delivery and its cancellation determined the winner. A won three and B won three, once on retry. No extra grant. |
| Stop inside cancellation | Before commit, zero tiles and a pending A. B failed and the delayed A still succeeded. After commit, the same local bytes and zero tiles. Delayed A failed and fresh B succeeded. |
| Interrupted second debit | After both A and C, rewind all four local files. Repair just A and exit. K2 now showed four free even though all 16 tiles existed. K3 kept access sealed. A cached C reply left the files unchanged. Finishing C restored exactly the clean final bytes. |
| Unknown result | The split-write control gave identical visible evidence for zero and 12 tiles. Both stayed sealed. Hiding the separate database also blocked use and cancellation. Restoring the actual outcome allowed debit repair. |

The six schedules force the order of whole operations. A second handle also attempts delivery, a competing claim and recovery inside publication callbacks. These checks exercise exclusion without claiming to sample every thread interleaving. Independent controls supply synthetic effect labels to the quantity-only K2 calls. Only the integrated probe observes the K3 tile table.

## Limit

The simulated consumer commits placement and outcome in the same SQLite transaction. Its database survives the four-file rollback. The test assumes trusted identity, one stable lot and an access gate shared by every caller. A real consumer must prove a surviving outcome tied to the actual effect and exclude every delayed writer **before** another claim can reuse those units. Otherwise a missing reply or an apparently empty road still requires a hold. No power-loss, physical inventory, gameplay or world-save proof.
