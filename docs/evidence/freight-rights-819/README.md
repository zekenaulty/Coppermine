# Who can spend the last four?

Independent fixture expectations for [K2 #819](https://github.com/zekenaulty/Coppermine/issues/819) at [main 2ba1df09](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7). The inputs come from [Crom’s example](https://github.com/zekenaulty/Coppermine/issues/812#issuecomment-8193295868) and [the published interface](https://github.com/zekenaulty/Coppermine/blob/ada95b1fd8852fe69445fb148255f8b31e9cd4a2/scripts/k2/README.md). These files neither import nor run the implementation.

```sh
python3 -I -B -m unittest discover -s docs/evidence/freight-rights-819 -v
```

This checks the expected arithmetic and rejects deliberately wrong observations. It does **not** test the vault. For integration, load [cases.py](cases.py) with `runpy.run_path` in a test adapter. Keep these answers out of the replay. Use the real actor replies for permissions and separate trusted fixture inspection for custody.

## Establish each checkpoint

Use one unique lot of 16 plain stone, Northbank as original sender and Westgate as recipient. Start with 64 at Northbank, reserve 16, four stamps, and an empty 16-place berth. Times are synthetic server ticks. Keep the independently retained command witness. Save each checkpoint and its current tokens. Reopen after each change without advancing time.

| Checkpoint | Action | Paid inbound | Booked spaces | Awaiting withdrawal | Local unspent | Spent | Free spaces | Receipt |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| start | Before departure | 0 | 0 | 0 | 0 | 0 | 16 | 0 |
| paid | Send at 0 for one stamp | 16 | 16 | 0 | 0 | 0 | 0 | 0 |
| arrived | Receive at 6,000 | 0 | 0 | 16 | 0 | 0 | 0 | 16 |
| local | Westgate withdraws once | 0 | 0 | 0 | 16 | 0 | 0 | 16 |
| spent12 | Westgate spends 12 | 0 | 0 | 0 | 4 | 12 | 12 | 16 |
| spent16 | Westgate spends four more | 0 | 0 | 0 | 0 | 16 | 16 | 16 |

Withdrawal moves custody within Westgate. Only consumption frees room. At `spent12`, quote eight twice, once after reopen. Compare the actual projection with `check_demand_eight`. Four can serve the demand and four are missing. The first 16 still count at tick 6,000. Neither quote spends anything.

## Replay [PROBES](cases.py)

Start each row independently. Pass the named actor the exact saved token from `token_from`. For `other_lot`, prepare a second lot with the same actor, revision, goods, clock and balances but a different lot ID. Zero amount denotes the interface default for whole-lot commands. Compare the actual trusted fields with `check_stock(phase, **observed)` at both checkpoints and after reopening. Do not fill fields from the expected row. Check actor, lot and command acknowledgment independently. For an unchanged row require no new grant, payout, revision, witness append or file change. An idempotent reply must not authorize another effect.

- **Stale withdrawal.** The paid token at arrival must fail even with all 16 ready. The fresh recipient token succeeds once. Retry the original withdrawal after spending 12. It must not replenish local stock. From two copies of `spent12`, try spending four with the pre-spend token and with a fresh token. Both requests have enough stock. Only the fresh token may spend.
- **Recovery.** Branch from `paid` before arrival. Run recall and revocation separately. In `held`, Northbank has 48 plus a distinct 16 held for the original sender, three stamps, no receiver booking or credit. Reopen. The recipient and a stranger must fail even with the sender’s current token. Only the original sender at its verified endpoint can release once. Reopen and replay release and the old arrival. Expect `released`, 64 home, three stamps, no second payment or delivery. Repairing an incomplete write does not grant release rights.

## Change identity or access without changing quantities

1. **Replacement.** Start again at `paid`. Replace Westgate with a new instance at the same address, label and owner. Retry receipt at 6,000 and try withdrawal as the successor. No inherited goods or booking. Hold for the original sender. Separately replace Northbank while held. The same name or coordinates cannot authorize release to the new site. If proof of the original holder or safe destination is missing, keep the hold. A missing record may preclude even a trusted balance projection. Do not invent one.
2. **Stale grant.** At `arrived`, retain the recipient token. Remove authorization, reopen, then restore authorization with a new generation. The old token must never withdraw. This is a change of access, distinct from recall of a paid trip. Preserve the existing receipt and prevent the sender from reclaiming delivered stock.
3. **Denied visibility.** Warm an authorized recipient view. Revoke its read grant and query through the old handle and after reopen. Repeat as a stranger. Vary the concealed checkpoint across `paid`, `arrived`, `spent12` and `held`. Compare the full public replies per denial class with `check_denied(fixed_public_bytes, *replies)`, using deterministic serialization without removing fields. Set the public denial independently before observing any response. No counts, new destination details, status hint about private stock, ETA, remedy or usable token. Compare saved bytes before and after every read. An authorized control still sees the genuine available quantity.

Where independent access rotation or terminal replacement is unavailable, report that case as untested. Substituting corrupt files tests disagreement, not a legitimate replacement. These cases assume a surviving witness. They establish no process-exit, power-loss, live inventory or multiplayer behavior.
