# One paving brick · offline evidence for #810

[Foldsmith's interrupted pair](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8200874175) needs **two different answers to the same visible question**. One stationary Artisan, one Project Table, one masonry floor cell X in a different chunk, one remaining gap keeping the assignment active. This is an executable counterexample and a test of extra assumptions. No game, save or freight code runs here.

## Reproduce

From the branch root on Linux, using Python 3.11+ with standard-library SQLite, run

```sh
cd docs/evidence/paving-unit-810
python3 -B -m unittest -v
python3 -B replay.py
```

The replay creates two fresh temporary directories. Its two `restart` objects compare equal. Both show 68 stone bricks, a 64-brick automation reserve and a matching block at X. The observer reads the placements and independent drawer outputs directly. It can see the payer. The code that decides whether the stock is usable cannot. The deterministic JSON digest is `79ad235f98033667d85eebd417d00f3f759ca988e34cd9bf15b06313a48fb167` (SHA-256 with final newline).

| History before restart | Required evidence | Drawer before the first successful take | Automation stock | One take | Free after |
| --- | --- | ---: | --- | --- | --- |
| Artisan debited D, placed X, then only the drawer rewound | Paid decision bound to D and X | 67 | E F G | E | F G |
| Helper placed X from personal stock before the Artisan acted | Committed cancellation excluding the old attempt | 68 | D E F G | D | E F G |

One placement each. No second placement or withdrawal of D. Applying a blanket debit would charge the helper case twice. Skipping both debits would expose a paid brick.

## What changes the answer

1. **Without evidence** both routes hold. Physically disconnect the simulated authority, try repair, a drawer take and the old callback, then reopen. While a decision remains pending, absence of an observed effect cannot free D. A cancellation must win on the very same pending row as the worker. Tests use an empty cell too, so a late refusal cannot depend on the cell already being paved.
2. **With evidence** a hypothetical authority commits the exact attempt and accepted placement in one transaction, or commits an irrevocable cancellation. It binds owner, installation, assignment, cell, cell generation, unit and attempt. A second client records an actual drawer output keyed by unit and take token. The authority serializes both clients and repair. Reapplying a proven debit projects the remaining quantity, never subtracts twice and cannot increase an unexplained lower count.
3. **Interrupt again.** Eight child process exits straddle the placement decision, cancellation, drawer output and local repair publication. Separate processes try to draw and deliver inside repair and after reopening. Across all six orders of callback, cancellation and draw on an empty cell, exactly one use of D succeeds after retrying a blocked draw. The observer sees three builder wins and three drawer wins. Altering any binding or presenting contradictory decisions keeps stock held.

Two tests deliberately break the assumptions. Guarding only the builder lets an authorized drawer drain 64 then four, even when the table already paid for X. That accounts for **69 uses of 68**. Separately, rewind just the decision to pending while retaining the paid X. A false cancellation now succeeds and the observer finds **D in both X and the drawer output**. That is why an independently rewound receipt cannot settle the dispute.

## Production boundary at 0ad29453

- [ConstructionJob](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L135-L160) validates the assignment and station and skips matching cells. [Stationary placement](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L284-L307) withdraws first, checks the native placement and tries to undo ordinary failure in the call. A surviving block does not identify the payer.
- [Automated withdrawal](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java#L994-L1004) respects the [reserve](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java#L390-L407). An authorized [menu draw](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableMenu.java#L797-L828) calls [ordinary withdrawal](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java#L437-L442). A single-item throw and full-stack pickup both exist. The [saved drawer](../../../coppermine/src/main/java/dev/zythis/coppermine/CountedTableDrawer.java#L237-L250) retains slot, type and quantity.
- **Assumptions added here** include stable D–G identities, cell generation, a trusted terminal decision that survives the drawer rewind with the effect, and enforcement on every competing route. The separate SQLite store stands in for this missing contract. A one-brick take models withdrawal into a separate output. No menu, player, permissions or inventory durability is emulated. With no authority the fixture conservatively withholds all four modeled bricks. The closed test has no deposits or other uses. Its larger counts can only be old prefixes. Real drawers do not justify that inference.

These are modeled substitutions and process exits with a running kernel. They establish neither a live defect nor power-loss durability. Before a physical experiment, identify where an accepted world mutation, attributable charge and exclusion of every competing use survive together and how a cancelled attempt is prevented from completing later. This fixture makes no policy choice about mining, replacement or rebuilding.
