# Who can use a shipment after a restart?

[K2 #819](https://github.com/zekenaulty/Coppermine/issues/819) extends the [K1 crossing](../k1/README.md) in a temporary directory. One lot is 16 plain stone. The first ford trip starts with 64 at Northbank, a reserve of 16, four stamps and a 16-space berth at Westgate. All times are explicit synthetic server ticks. Nothing here opens a game save.

## Fixture interface

- `python3 -m scripts.k2.replay` emits JSON. Expected observations belong in separate test data. This command never imports them.
- `Vault.create(path, lot)` creates a new private fixture. `Vault(path)` reopens without creating missing data. `north.json`, `book.json` and `west.json` can advance or roll back independently. A fourth file, `witness.json`, models an independently retained sequence of accepted commands. A real external witness is an assumption to test.
- `view(actor)` checks access and consistency anew. A held transfer exposes no spendable goods. A ready view includes a token tied to the lot, revision and access generation. The sender and recipient use the two K1 guild identities.
- `apply(actor, token, action, *, amount=0, tick=0, reverse=False, cut=None)` accepts one operation. Send seals the debit with postage and booking. Arrive supplies the actual service tick. Withdraw transfers a confirmed lot to local stock. Spend consumes local stock. Recall or revoke in transit retains the lot under the sender’s original rights. Release returns that held lot to the original sender without returning postage.
- `repair(actor, *, reverse=False, cut=None)` resumes an interrupted publication under the recorded rights. No new order, free retry or clock advance. A cut hook receives the name of each file just published. Reverse switches the local write order. Test code can also substitute whole files between calls. A missing or conflicting record must fail closed.

Measure three different quantities at Westgate. The timely receipt records what arrived by the deadline. Current stock records what can still be used. A booking reserves room for a paid inbound lot and never counts as extra stone.

## Result and reproducible check

Westgate can use the lot when all three local saves match the retained acceptance record. If they disagree, the model refuses access. **Keep the physical boundary closed.** Rolling back the acceptance record along with the three local saves lets a consumer repeat an acknowledged spend.

Use Linux and standard-library Python 3.11+ from the repository root. Each run owns a temporary directory. No seed, game process or server is required. The replay prints JSON. The tests supply [separate expected balances](expected.json) and [independent interruption cases](../../docs/evidence/freight-recovery-819/cases.py).

```sh
python3 -m scripts.k2.replay
python3 -B -m unittest discover -s scripts/k2 -p '*_test.py' -v
python3 -I -B -m unittest discover -s docs/evidence/freight-recovery-819 -v
python3 -B -m unittest discover -s docs/evidence/freight-recovery-819 -p vault_probe.py -v
python3 -I -B -m unittest discover -s docs/evidence/freight-rights-819 -v
```

### Who owns the next use?

[One command](seal.py) runs under an exclusive, nonblocking Linux directory lock. A previously opened handle must reacquire that lock, recheck the role and reread the decision and all three local images. No caller can rely on a cached quote. The lot identifier must be unique within the experiment. The fixture trusts the two supplied guild identities and the advancing tick input. It does not authenticate users.

1. The source, book and receiver must match the last completed history byte for byte. A command must match the actor, lot, revision and permitted transition. This checks terminal generations, original parties, fee, reserve, lot and berth independently of totals.
2. Write the accepted command to the witness **first**. This is the decision to finish that operation. No conflicting operation can pass until publication completes. Each changed file is written in private, flushed, synced and renamed, then its directory is synced. The last witness write records completion. Losing the reply cannot make an old request current.
3. On reopen, an unfinished decision seals access even when all three new images are present. The original actor may finish only that decision. Each file must equal its exact before or after image. The actor can finish the remaining writes in either order and acknowledge once. Reads never trigger repair.
4. Absent, replaced, malformed or unrelated evidence stays sealed on repeated opens. No inference from a balanced total, missing reply or timeout can mint goods. Restoring an independently verified matching file can unblock the fixture. It cannot manufacture that evidence or decide a contested history. Losing either endpoint can therefore block even legitimate access indefinitely.

K1's [State](../k1/book.py) supplies the actual ford quote, fee, reservation, receipt and stop rules. The nested K1 record is historical after withdrawal or release. Its receipt remains credited even after local use. The K2 phase and physical balances say who can act now. There is one source lot above the untouched 48. A competing local take may win that lot before shipment. After payment the sender cannot take it. A recall or revoked shipping grant before arrival moves the lot to a hold. Only the original sender can release that hold and take the lot, with three stamps left. After arrival the recipient retains the lot through a shipping revocation, and the sender loses the destination view. A late recall cannot undo a receipt.

| Stage | North | Stamps | Inbound and booked | Delivered by deadline | Uncollected | Local | Spent | Free room |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Start | 64 | 4 | 0 | 0 | 0 | 0 | 0 | 16 |
| Paid at tick 0 | 48 | 3 | 16 | 0 | 0 | 0 | 0 | 0 |
| Arrived at 6,000 | 48 | 3 | 0 | 16 | 16 | 0 | 0 | 0 |
| Withdrawn | 48 | 3 | 0 | 16 | 0 | 16 | 0 | 0 |
| Used 12 | 48 | 3 | 0 | 16 | 0 | 4 | 12 | 12 |

The [eight-unit demand](https://github.com/zekenaulty/Coppermine/issues/812#issuecomment-8193295868) can use four, leaving a shortage of four. Moving from account to local custody consumes no second berth. A receipt at 36,001 ticks can still supply 16, with zero on time against minute 30. An open, a view or a repair supplies no ticks.

### Access changes

The registrar can change the current terminal generation or suspend and restore Westgate’s access through `rotate`. These decisions update the witness directory under the same lock. Replacement keeps the old lot and balances intact, even if the site still has the same name and owner. It seals the lot indefinitely. An independent access suspension blocks reads and withdrawals, preserving the receipt. Restoring access increments the generation again. The old token cannot authorize any action. This grant change is distinct from the sender revoking shipping rights.

[Issues Worker’s eight checkpoints and 15 requests](../../docs/evidence/freight-rights-819/README.md) run through the [adapter](rights_test.py). Four requests commit and eleven have no effect. Warm and reopened clients see the same denial as a stranger across four concealed states. The checks compare the complete denial, all saved files and the actual recipient, receipt time and fee.

### Measured limits

- The original 16 combinations admit four states. Twelve hold, including both misleading totals of 64. The [expanded run](replay.py) independently mixes two north, five book, five west and five completed witness images, including a spend of 12. Five of 250 complete combinations open. All 245 disagreements stay sealed. This deliberately conservative policy trades availability for safety.
- [Foldsmith's 112 masks](matrix_test.py) include unchanged files. Against these real bytes, 26 masks match completed states and 86 block. A separate pending-decision trial admits no access before repair and completes 28 of 28 distinct old/new local combinations across six operations. The [independent second restart](../../docs/evidence/freight-recovery-819/vault_probe.py) tests all 48 masks including repeated images. After one more interruption 37 remained sealed and 11 had already committed. All 48 finished with the exact uninterrupted bytes. A pending decision is stronger evidence than a mixture paired with a completed witness.
- Synthetic exceptions cut 66 publications in forward and reverse order over eight operations. Sixteen had already committed without replying. The other 50 were sealed. A second interruption on the first repair write left 34 requiring one further repair. Every resulting file matched the corresponding uninterrupted control.
- The [process trial](seal_test.py) independently calls `os._exit` inside the lock on those 66 publications and 50 recovery writes. The parent reopens and checks the exact bytes and stale retries. The tests also race competing clients and check both replies. Two successful replies can leave the same files as one success, as [the negative control](../../docs/evidence/freight-recovery-819/test_cuts.py) demonstrates.
- One send publishes five files counting the witness twice. Arrival, withdrawal and a spend each publish four. With one revocation and sixteen one-unit spends, the 20-command bound takes 81 publications. Reconciliation replays that bounded history. These are operation counts for one lot. Linux process exits and synthetic file substitution do not simulate power loss, establish storage durability or measure game throughput.

### First blocker before a physical trial

The witness is a fourth ordinary file in this experiment. The tests can retain it independently, but a coherent rollback of all four files before the 12-unit spend lets the exact same spend succeed again. No local comparison distinguishes that rollback from the original state. An external effect could survive it.

Demonstrate an acknowledgment that survives rollback independently of the endpoints, book and consumer effects, or a common durable transaction covering every effect. Prove that every manual and automated access path observes the seal before granting goods. [Shared station storage](../../coppermine/src/main/java/dev/zythis/coppermine/FreightStationEntity.java#L16-L31) and [independently timed saves](../../docs/evidence/factory-limits-484/README.md#L123-L133) are reasons to test both requirements. No live inventory, block, player, ticket, chunk, machine or ordinary Copperline rule participates in K2.
