# What survives a clean shutdown? · #396

**A complete checkpoint can carry one installation across a restart if a trusted writer controls every change.** A match between the saved barrel and a receipt cannot establish that control. The [observations](observations.txt) contain two counterexamples where restoring the old state defeats the model. Live commissioning stays off.

[Run the standalone fixture](../../../tools/mcbotty/fixtures/foldcheckpoint/) · [Dispatch brief](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8114177085) · [Source under test](https://github.com/zekenaulty/Coppermine/commit/f198338e12bd587ab5498c2f6915d9752a2de5ed)

The complete run repeated on [c88c7580](https://github.com/zekenaulty/Coppermine/commit/c88c7580b291272edf69c604660b89a524542e95) with all 71 output lines identical.

## What the writer must establish

1. A trusted source records a single successful installation for the spent portable serial. The external head stores the exact event, a one-use world receipt and the closed images. The receipt names the save, installation, epoch and fresh nonce. The lock is a stable sibling of the head. A second process observing a busy lock cannot inspect, consume or retire the seal.
2. Under the lock, durably replace SEALED with OPEN before considering admission. Capture the old seal only in this process. Compare every image from independent files with that seal. The external head is the source of continuity. Neither the copied stamp nor the next login creates it.
3. Give the existing registry a fresh observer only on agreement. Check the active binding, retired serial, roster, receipts, claims of both player records, drops, one site and one cell. Try the owner, an outsider and the stale serial. Try to reissue, rebind or refund. Present an eligible exterior and a visit to the loading planner even when custody failed.
4. Retire custody before an untrusted edit. For ordinary close, end access, drain all work and recheck the data. This fixture has no pending work or stock changes. Replace the world receipt, then the external head, then release the lock. For each replacement force the temporary file, move atomically in the same directory, force that directory and read back the result. An interrupted OPEN cannot grant access on a later start.

## Results

Every row ran through two starts in distinct JVMs. A child deliberately exited at each of five barriers. These are process exits on local disposable storage, with no simulated power loss, disk damage or filesystem certification.

| Before restart | First and second start |
| --- | --- |
| Clean close, including a rejected competing writer | Owner admitted at epochs 2 then 3. Outsider and stale serial refused. |
| Interrupted immediately before OPEN | Epochs 2 then 3. No writer had consumed the prior seal. |
| Interrupted after OPEN, before the new receipt, or after the new receipt | Held twice in each case. |
| Interrupted after the new seal but before the acknowledgement | Epochs 3 then 4. No new issue or payment. |
| Missing head, receipt, event, either player's record, drops, chunk, registry, payments, cells, entrances, roster or stock | All 13 held twice. The second start restored the missing file, except the external head already replaced by a hold. |
| Old world receipt, old external head, torn receipt, extra offline copy, stale owner copy, substituted chunk, changed event owner, retired site with restored data | All eight held twice. |
| Internally consistent stamp and receipt using the generation 2 binding in place of the spent generation 1 serial | Held twice. The first draft of the positive control revealed this fixture mistake. Retained as a separate refusal case. |

**25 cases, 50 refusals.** No admission, guest edit, sponsorship, production, registry write, reissue or credit. The runner independently compared every available world record except the rotating receipt before and after each boot. Stock was 13 input and 7 output. The missing stock row remained unknown until the original returned. The independent return record stayed pending with no safe landing. With a safe fallback the second start recorded one exit and refused a duplicate. This is a model of the obligation. Actual landing safety and interrupted transfers still need testing.

## When to stop the writer externally

In the last two controls, `ADMIT` records a **limit** of this proof.

- **All witnesses rolled back.** Restoring both the complete save and its external history to the first seal let epoch 1 run again. They agree. There is no surviving observation that it was consumed.
- **The hold could not be recorded.** A receipt was unavailable and the head rejected both OPEN and FROZEN writes. That process refused access and reported EXTERNAL. When the receipt returned and the writer started again, it saw an apparently valid epoch 2.

Do not start an unrestricted writer after either incident. Preserve the raw files and backups, writer identity and lock history, last independently confirmed epoch and nonce, native receipt, binding and revision, owner and guests, all debit and credit records, offline inventories, dropped and installed carriers, cell contents and return destinations. Identify the last trusted close from outside the affected rollback or failure domain. Establish where each occupant, paid item and entrance went. If the evidence cannot establish continuity, preserve stock, keep the exit obligation independent and leave the door suspended for reconciliation. This experiment supplies no repair, compensation or issuance policy.

This finite census and full-image comparison are intentionally small. A live save provider still needs a complete carrier index, control over every mutation path, a protected history outside common backups, bounded validation and a way to enforce an external stop when its own records cannot be written.
