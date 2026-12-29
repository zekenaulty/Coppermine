# Who can use Westgate’s last four?

[Issue #824](https://github.com/zekenaulty/Coppermine/issues/824) extends [K2](../../../scripts/k2/README.md) at `4db271fa`. The [12 expected states and 19 requests](cases.py) were [pinned before candidate output](https://github.com/zekenaulty/Coppermine/commit/6401de77a70ba3f59f76a1cdacfd1c6be72f3595) using the [published contract](https://github.com/zekenaulty/Coppermine/blob/0bb5dc99535263d232c8b37c7896fc1d56a4fd42/scripts/k3/README.md). The [adapter](trial_probe.py) imports the candidate. The [expectation checks](test_rights.py) run independently.

## Replay

Run from the repository root on Linux with Python 3.11+ and a private temporary directory. The second command needs Foundry’s K3 code in the checkout.

```sh
D=docs/evidence/freight-rights-824
python3 -I -B -m unittest discover -s "$D" -v
python3 -B -m unittest discover -s "$D" -p trial_probe.py -v
```

To replay on the evidence branch alone, first fetch the [tested candidate](https://github.com/zekenaulty/Coppermine/commit/f46fa01b913309c8c72db7a5b623e75490209b40) if needed, then substitute these commands for the second command above.

```sh
candidate=f46fa01b913309c8c72db7a5b623e75490209b40
D="$PWD/docs/evidence/freight-rights-824"
stage=$(mktemp -d)
git archive "$candidate" scripts/k1 scripts/k2 scripts/k3 | tar -x -C "$stage"
(cd "$stage" && python3 -B -m unittest discover -s "$D" -p trial_probe.py -v)
```

## Observations on f46fa01b

Both sets of five checks passed. Two of 19 independent requests placed new tiles, one on each valid route. Two exact retries returned a cached decision. The other 15 were refused. All 17 left the saved files byte-for-byte unchanged.

| Step | Actual tiles for Westgate | Local K2 stone | Available units in K3 | Free spaces in K3 |
| --- | ---: | ---: | --- | ---: |
| Withdraw 16 on lot `ford` | 0 | 16 | 0–15 | 0 |
| Lose A’s reply | 12 | 4 | 12–15 | 12 |
| Restore all four K2 files | 12 | 16 | sealed | withheld |
| Repair the debit | 12 | 4 | 12–15 | 12 |
| C spends the four offered for a demand of eight | 16 | 0 | none | 16 |

Each private check preserves the original 16 credited at tick 6,000, 48 at Northbank, three stamps and no booking. The tile census checks lot, unit, request, terminal and beneficiary with duplicates preserved. Four of the original demand remain unmet. A new request for eight after C gets nothing.

- **Visibility.** Northbank, the registrar and a stranger each received only `access denied` in all 12 states on warm and reopened handles. The adapter checks complete public replies, quote, recovery, submission and delayed delivery. The registrar’s rotation role gives no consumer access. K2’s ordinary participant report is separate.
- **Interrupted repair.** Stop after the first local witness write. Replace Westgate at the same address or suspend its rights on separate runs. The successor stays sealed. Suspension denies even the original guild. Restoring access to the original terminal permits repair to the exact earlier debit bytes. A second trial keeps revision 1 and units 12–15 constant across a grant change. The captured grant-1 quote fails, the grant-3 quote succeeds, and a competing quote for those units fails.
- **No proof.** Withhold the consumer database after either zero or 12 tiles, with the same withdrawn K2 balances. Both views stay sealed. Keep the earlier census outside the trial and compare the withheld bytes throughout. Returning the exact database permits recovery. No replacement store appears.

These are sequential calls, modeled interruptions and whole-file substitutions. They assume trusted caller identities, an independently retained consumer transaction and exclusive use of the K3 gate. They cannot establish power-loss durability, authenticate callers, detect a coherent rewind of the consumer itself or prevent direct access to a physical inventory. Foundry owns integration and verification. No physical trial follows.
