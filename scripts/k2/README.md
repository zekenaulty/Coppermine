# Who can use a shipment after a restart?

[K2 #819](https://github.com/zekenaulty/Coppermine/issues/819) extends the [K1 crossing](../k1/README.md) in a temporary directory. One lot is 16 plain stone. The first ford trip starts with 64 at Northbank, a reserve of 16, four stamps and a 16-space berth at Westgate. All times are explicit synthetic server ticks. Nothing here opens a game save.

## Fixture interface

- `python3 -m scripts.k2.replay` emits JSON. Expected observations belong in separate test data. This command never imports them.
- `Vault.create(path, lot)` creates a new private fixture. `Vault(path)` reopens without creating missing data. `north.json`, `book.json` and `west.json` can advance or roll back independently. A fourth file, `witness.json`, models an independently retained sequence of accepted commands. A real external witness is an assumption to test.
- `view(actor)` checks access and consistency anew. A held transfer exposes no spendable goods. A ready view includes a token tied to the lot and revision. The sender and recipient use the two K1 guild identities.
- `apply(actor, token, action, *, amount=0, tick=0, reverse=False, cut=None)` accepts one operation. Send seals the debit with postage and booking. Arrive supplies the actual service tick. Withdraw transfers a confirmed lot to local stock. Spend consumes local stock. Recall or revoke in transit retains the lot under the sender’s original rights. Release returns that held lot to the original sender without returning postage.
- `repair(actor, *, reverse=False, cut=None)` resumes an interrupted publication under the recorded rights. No new order, free retry or clock advance. A cut hook receives the name of each file just published. Reverse switches the local write order. Test code can also substitute whole files between calls. A missing or conflicting record must fail closed.

Measure three different quantities at Westgate. The timely receipt records what arrived by the deadline. Current stock records what can still be used. A booking reserves room for a paid inbound lot and never counts as extra stone.
