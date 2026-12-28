# Reading a reopened transfer

**Hold any disputed paid return.** The observed saves can locate stacks in a checked area. They cannot assign a particular paid installation to a recipient. A receipt saying that a spawn was canceled cannot settle that question either. Preserve unrestricted gifts, no binding to the maker, disabled purchases and no speculative retry.

[Dispatch scope](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8143430594) · [Gifting decision](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8136857848) · [Evidence revision](https://github.com/zekenaulty/Coppermine/commit/56e08900f3fded630d75123a1a8d1ae7bbd13421)

## Repeat the exercise

Run these from this directory in a clean checkout with Python 3.10+. No arguments, game process, save path or network. The first command reuses the three sibling verifiers and makes two fresh synthetic byte strings in memory. The second repeats the inspection in cold interpreters, exercises adverse copies and checks the evidence file names and bytes before and after.

```sh
python3 -I -B reopen.py
python3 -B test_reopen.py
```

The runs below are independent. Never add one run's counts to another. Keep three kinds of evidence separate.

| Evidence available | What it establishes | Where to stop |
|---|---|---|
| A quiescent stopped image | What was observed in each checked inventory, host and loose stack at that point | No inference of the route, missing items elsewhere or individual entitlement |
| Same-trial matched observations | Which source, inventory, host and remainder changed during a controlled action | An event, clock, team or entity identifier alone cannot identify a recipient |
| Independently observed completion associated with the same source and save generations | Which destination received credit for the recorded transaction, conditional on the witness | No authority to create, confiscate, repair or transfer anything |

### 1. Four crafted stages

[Break observations](../conduit-custody-638/observed.txt) came from isolated Survival test actors and compressed NBT observations. These are bounded live checks, separate from the stopped-world experiment below. In each case the maker split two from four, the recipient took them and installed both.

| Cut | Maker | Recipient | Fitted | Loose | Host |
|---|---:|---:|---:|---:|---|
| Gift received | 2 | 2 | 0 | 0 | Present |
| Break prevented | 2 | 0 | 2 | 0 | Present |
| Ordinary removal before pickup | 2 | 0 | 0 | 2 | Gone |
| Ordinary pickup complete | 4 | 0 | 0 | 0 | Gone |
| Successful redirection | 4 | 0 | 0 | 0 | Gone |
| Spawn prevented without a matching credit | 2 | 0 | 0 | 0 | Gone |

Five rows total four. The last two successful destinations even have identical complete counts. The [injected callback](../conduit-custody-638/probe.patch) and before/after observations show which route credited the maker. A replacement pair would duplicate that credit. In the last row two units are unaccounted for in the observed scope.

### 2. Four clean stops in the pickup trial

The [maker's veto and redirection](../conduit-pickup-638/receipts/A.rows) each attempted two units, canceled the join and refused stale replay. Only redirection raised the maker's bag from zero to two. The [first stop](../conduit-pickup-638/receipts/A.saved) retained those two with 68 loose. The other veto still leaves 70 of 72 accounted for at each stop. Keep that discrepancy open.

[The second stop](../conduit-pickup-638/receipts/B.saved) shows 2 with the maker, 64 with the recipient and 4 loose. Compare the [contact trace](../conduit-pickup-638/receipts/B.rows) with [the observer](../conduit-pickup-638/PickupTrial.java). The limited contact took one of two. A full retry left the same one and an unchanged serialized inventory. Both emitted Pre once and skipped Post. The -1 fields mean unavailable. The ending counts are the same after both contacts. Only their matched changes distinguish them.

After another slot opened, the recipient received the remaining single and later picked up three merged units. [C](../conduit-pickup-638/receipts/C.saved) and [D](../conduit-pickup-638/receipts/D.saved) retained 2 with the maker, 68 with the recipient and none loose. A gifted item's entity ID had already disappeared into a mined pair. The final stack does not label those contributions.

### 3. Two stages across different writes

[The player-only save](../conduit-player-save-638/storage-observed.txt) showed two in the player file while the chunk worker still reported one installed. [Clean stops](../conduit-player-save-638/recovery.csv) showed one plus one and then two plus zero. LastUpdate is a simulation tick. Do not treat that mixed read as a third stage or as proof of disk order. The [prior cut model](../conduit-custody-638/) also held 100 abrupt exits whose totals balanced.

## Synthetic paid instance

There is no paid delivery journal in those captures. For this exercise only, assign one synthetic debit to installation A and none to B. Start from the observed fitted pair. Suppose removal credits one unit to the maker and one to the recipient. The reopened copies are byte-for-byte identical, including generations, no pending work and stock (3, 1, 0, 0). Either assignment of the paid unit explains those bytes.

In this bounded example, **one independently witnessed destination** distinguishes the two possibilities once all context is fixed. Dropping that one field makes the records identical. This requires an observer that follows the paid leg before commingling. A planned destination, an event-only observer or a new label assigned after a merge cannot supply that missing observation.

* Bind the observation to the world and transfer, stage type, host revision and distinct installation, the one debit and payer, the opening balances and all terminal generations. The one in the debit denotes quantity. It sets no price.
* Require a completed and independently retained outcome outside the rollback set. It must agree with the complete quiescent view and have no contradictory or outstanding claim. The script treats the supplied outside bytes as trusted **by assumption**. Substituting the reference changes the answer. A record in the restored directory cannot establish its own independence.
* The two positive controls report the historical credit only. They cannot identify which fungible unit someone now holds after further gifts. The 28 negative controls include missing fields, a different source, same-total misdirection, partial saves, conflicting records, a local substitute and pending work. Every one returns HOLD.

This is a fixed exercise for two distinct return legs and one debit. A real multi-party journal, exclusivity across actual save writers, crash safety and recovery operations remain outside its scope.
