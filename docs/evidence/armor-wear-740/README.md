# The hit that wears a chestplate out

[Dispatch question](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8147018306) · [#740](https://github.com/zekenaulty/Coppermine/issues/740) · [#764](https://github.com/zekenaulty/Coppermine/pull/764) · [Inputs, procedure and field guide](method.md)

**The last usable hit still protects and trains the chestplate.** The item becomes worn during the hit. The wearer's previous attributes remain visible as damage returns and are gone by the first subsequent player tick. On both [baseline](receipts/baseline/1.rows) and [candidate](receipts/candidate/1.rows), applied armor fell from 7, 6 or 5 to zero. No residual toughness or knockback resistance remained. This distinction matters when checking the live player immediately after a hit.

## One chestplate at a time

The table reports actual HP lost for the same 3 HP incoming mob attack in two isolated worlds. Each build has one actor, three tracked items and three separately saved combat rounds. The [baseline](receipts/baseline/0.json) is `9660cf3e`. The [candidate](receipts/candidate/0.json) is `a607e383`. Both are instrumented exports. The setup and attacker are synthetic. All hits used server damage handling with no immunity or absorption, and each repair used the equipped server menu with one injected matching ingot.

| Case | Last usable hit | First worn hit | First hit after repair | Protection XP across stops |
|---|---:|---:|---:|---|
| Mixed 32 vs saturated 227 | 2.304 | 3 | 2.304 | 2304 → 2308 → 2308 → 2313 |
| Saved #426, netherite with fittings | 2.432381 | 3 | 2.432381 | 2304 → 2309 → 2309 → 2314 |
| Copper, one hit from rank 1 | 2.58 | 3 | 2.58 | 15 → 20 → 20 → 25 |

The first row compares equal remaining service and capped armor/toughness bonuses. Their lifetime budgets differ. Mixed 32 costs 60 loose equivalents and the candidate route reaches 227 for 1,233. They start at 1297/1299 and 2772/2774 damage respectively. The old path stops at the shared limit. The new path stops when a full pass of 14 offers adds nothing. See [baseline inputs](receipts/baseline/0.rows) and [candidate inputs](receipts/candidate/0.rows). This is one purchase order and one damage source. It cannot establish a general economic optimum or explain another player's armor.

The archived control has the same original netherite step on both builds. The candidate carries one additional paid gold credit, increasing enchantability from 12 to 16 without changing protection. The copper control reaches rank 1 on the final usable hit, increasing capacity from 320 to 332. Its damage advances from 318 to 331, so the capacity gain does not make worn armor usable. After repair its 5.05 armor still floors to 5.

## Recovery and custody

* The first hit after reloading worn armor cost all 3 HP. It credited six Defense marks per hit to the player. It left every piece's Protection XP, wear and earned bonuses unchanged. [Baseline](receipts/baseline/2.rows) and [candidate](receipts/candidate/2.rows) include all three hits and the real server quotes.
* Compare each worn inventory ([old](receipts/baseline/1.json), [new](receipts/candidate/1.json)) with the repaired one ([old](receipts/baseline/2.json), [new](receipts/candidate/2.json)). Each of the six stacks differs by exactly 80 less damage and nothing else. The server accepted one core ingot, returned no change and rejected the spent quote token. All IDs, paid history, credit intervals, fittings, practice, rank bonuses and slots survived. Pending recovery stayed zero. This checks retention through ordinary stops, without simulating a crash or exercising an outstanding recovery claim.
* [Baseline](receipts/baseline/3.rows) and [candidate](receipts/candidate/3.rows) cover the first post-repair hit. On each lined piece, the last usable hit raised the saved wear fraction from 0.8 to 0.9. Worn hits and repair left it untouched. The post-repair hit brought the saved fraction to a whole point, so it consumed zero wear. The unlined piece took one point. The exact stopped [baseline](receipts/baseline/3.json) and [candidate](receipts/candidate/3.json) records corroborate the live results.

## Offline verification

In a Git checkout containing this evidence and the original [material model](../armor-candidate-740/route.py), use Python 3.11 or newer. The model checks the locked material map locally or reads it from the original Git object. No game, bridge, account or world is needed.

```sh
cd docs/evidence/armor-wear-740
sha256sum -c SHA256SUMS
python3 -B verify.py
python3 -B -m unittest test_verify
```

The verifier computes loss from the floored armor and toughness, reproduces float health debits and fractional practice, checks timing at both player ticks and validates each stopped stack independently of the live assertions. The negative tests alter copies in memory.

## Measured fixture cost

[Eight intervals](costs.csv) totaled **831 seconds** from each server launch through stopped verification, with two clients used in sequence. Initial launches took 159 and 149 seconds including client startup and staging. The six restarts took 75–120 seconds each, including the difficulty correction on the first restart. Final server profiles measured 27,152 and 23,680 KiB. Compiling the two instrumented jars took 32 and 46 seconds separately, with the second build overlapping baseline staging. These are local timings with cached dependencies. They do not compare the performance of the two revisions. All clients and servers exited successfully. The three private listeners and isolated display were gone before disposal.
