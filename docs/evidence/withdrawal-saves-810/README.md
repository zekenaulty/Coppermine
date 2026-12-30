# Can the fourth brick leave once?

[Assignment](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8206304652) · [design question](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8205851314) · [38 recorded cases](results.tsv)

**Yes while each side keeps its acknowledged writes.** Debit first and retry the same delivery ID. The recipient must retain that ID after use. When its history may have silently gone backwards, two identical records can require opposite actions.

## Scope and starting point

Base [#836, 19674555](https://github.com/zekenaulty/Coppermine/commit/196745556e1b8bc4983dbc78ac030bf7dcb91bbf). The [menu](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableMenu.java#L851-L861) draws and then moves an item. A [draw](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java#L437-L442) marks the table changed. The [counted group](../../../coppermine/src/main/java/dev/zythis/coppermine/CountedTableDrawer.java#L237-L250) stores slot, type and quantity. This says nothing about which record saves first. The [previous model](https://github.com/zekenaulty/Coppermine/blob/b5a49e801c01a9b3230ed318cfa694555abeb734/docs/evidence/paving-unit-810/paving.py#L123-L133) committed the output and its consumption together.

Here the helper has paid privately and the original paving attempt is definitively cancelled. T has 68 bricks with [64 protected from automation](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java#L390-L411). D is one of four free. A and B are different requests for that **same** D. No deposits, other operations on the remaining 67, reassignment, real inventory or game execution. Unit identity and an exclusive right to debit it are assumptions added by this test.

## Replay offline

From this branch on Linux, use Python 3.11+ with the standard library. Scratch needs directory locks and atomic same-directory replacement.

```sh
cd docs/evidence/withdrawal-saves-810
python3 -B -m unittest -v
python3 -B replay.py | diff -u results.tsv -
```

[replay.py](replay.py) creates fresh temporary directories and starts a new Python interpreter per request. The parent [counts changes in actual usable output](replay.py#L37-L56) after each step including a child exit. A step can add or consume but never both. Delivery increases the cumulative benefit count. Use reduces output without erasing that benefit. Neither a success reply nor an ID counts as a benefit. The two counters live only in the parent. No counter, previous history or oracle file goes to [recovery](withdrawal.py#L107-L115). Record loss is injected only after output has been used, so it cannot manufacture an observed use.

The two sides have separate JSON records, directories and writer locks. The writer rechecks the current record under its own lock, stages and syncs a file, replaces the record and syncs its directory. No lock spans both sides. Before/after [cuts](withdrawal.py#L19-L49) exit the fixture child immediately before publication or after directory sync. Staged files have no authority. The delay cases pause a **live** writer before publication while other processes attempt both takes. This tests process interruption on Linux tmpfs. It provides no power-loss, torn-write or Minecraft save guarantee.

## What the records mean

1. [Table debit](withdrawal.py#L52-L61) publishes 67 and the pending ID together. The ID binds table installation, item, unit generation, take and recipient. Once published it excludes B even if A has no reply.
2. [Recipient delivery](withdrawal.py#L74-L93) publishes the ID and one output together. Repeating the same ID returns confirmation, even after the separate use write reduces output to zero.
3. [Settlement](withdrawal.py#L96-L115) records completion against the same T debit, retaining the ID. A lost delivery reply leaves T pending. Repeating A finishes that work without a second debit or credit.

In the TSV, `at_cut` gives quantity / table take / status / recipient IDs / usable output before the probes. AB and BA give probe order. `sealed` refuses that attempt. `settled` can acknowledge a prior success. Count `delivered` once and check `output + used` against it.

| Cases | Observed result |
| --- | --- |
| 8 output-first controls | Output survived with T still free after delivery and before table settlement. B first then delivered a second brick against one debit in both cuts. Retrying A first concealed the fault. |
| 16 debit-first cases | Before and after debit, delivery, settlement and use, each in AB and BA order. Exactly one delivered and T ended at 67 every time. Only B arriving first before A's debit could win. |
| 2 lost replies | B refused. A received two confirmations for one delivery. After use the recipient still had zero output. |
| 4 delayed writes | Both probes refused during the delay. After publication A finished, B remained excluded and one brick had been delivered. |
| 4 missing / returned rows | With a declared loss of either side's acknowledged history, both probes refused. Reinstating the exact retained current record allowed A to settle after use with no new output. |
| 4 indistinguishable-history rows | Two histories, each checked under uncertain continuity and then under the same assumption of stable storage. Trusting the stale recipient granted a second benefit. |

## First unavoidable ambiguity

[Compare both files byte for byte](replay.py#L145-L164) after these histories.

- A's debit committed, then the process stopped before sending. No benefit.
- A's debit committed, delivery committed, the reply was lost and the recipient used the brick. Lose the acknowledged recipient history back to its initial record. One benefit.

Both show T at 67 pending A and an empty recipient with no ID. With uncertain continuity, seal D. With reliable continuity, an authoritative absence permits retry of A. Falsely assuming continuity after rollback makes that same retry deliver twice. A timeout or an empty inventory cannot distinguish these histories.

**Minimum guarantee.** The debit must survive as the exclusive owner of D. The recipient must retain non-regressing evidence of accepting A atomically with making output usable, through use and every possible replay. A matching retained record can confirm delivery. A complete current record proving absence allows another attempt under the same ID and serialized check. If either side cannot establish that history, keep D sealed. The continuity input states a storage premise shared by both histories. The fixture cannot detect silent loss or reconstruct erased evidence.
