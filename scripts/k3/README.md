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
