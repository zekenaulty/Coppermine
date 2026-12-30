# Milling House · one roof cell

Informed author example for #784. Keep this directory and its links away from blind trials.

**A brick slab can be an example. The current roof rule cannot demand one.** Try the [five cases](example.txt) from the root of this evidence checkout with Python 3.11+ and no packages, network or game.

```sh
p=docs/evidence/machinist-784-roof-preview
python3 -B "$p/preview.py" demo
python3 -B "$p/check_preview.py"
```

For one decision, run `python3 -B "$p/preview.py" edited --intent example`. Replace `example` with `require-brick` or omit the entire `--intent` option to see a refusal. Both return exit code 2 and leave the future sheet unchanged. The demonstration returns 0 after displaying all outcomes.

| Case | Simulated next board sheet or new learned print | Spending |
| --- | --- | --- |
| Original | Spruce slab | Flexible |
| Example only | Brick slab | Same choices |
| Require one brick slab | Declined, stays spruce | Cannot enforce brick |
| Missing intent | Declined, stays spruce | No inferred cost |
| Revert after issuing a brick example | Spruce slab | Existing brick example stays issued |

## Why the charge is declined

The single [input row](roof.tsv) is the front corner at right 0, up 4, forward 0 from the [layout 2 readback](https://github.com/zekenaulty/Coppermine/blob/29167001f7b84af7ab00faeb7823e7eb136e3fc2/docs/evidence/machinist-784-layout2-offline/cells.tsv). Only the sample changes, from a dry bottom spruce slab to a dry bottom brick slab. All 15 other roof positions keep their drawing.

- **Player.** The [roof rule](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L210-L223) accepts planks, slabs and stairs. A spruce slab still passes even under the brick example.
- **Automatic builder.** [Eligible stock](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L252-L275) is limited here to safe vanilla planks and slabs. A stair can pass manual inspection but cannot be supplied automatically. The builder [skips matching work](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L147-L160) and [spends one item per successful placement](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L284-L305). A matching corner costs zero. A brick picture creates no mandatory brick debit.
- **Scope.** [The public works preset](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionPlan.java#L90-L100) uses the [shared roof sample](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L175-L196). Editing that sample globally would affect other roofs. The separate exact slab symbol `J` represents stone brick, a different block from `minecraft:brick_slab`.

The [preview](preview.py) checks the input and six Java files against hashes from [#836](https://github.com/zekenaulty/Coppermine/commit/196745556e1b8bc4983dbc78ac030bf7dcb91bbf) and the earlier evidence. It reads the two roof tag lists from the Java sources. It simulates an isolated change to future drawings in memory. No existing one-cell publication mechanism or live payment is assumed. [Board reissues](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L330-L341) retain the layout choice. [Unversioned and v1](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopLot.java#L26-L33) remain raised. Only new mill sheets and [fresh learned prints](../../../coppermine/src/main/java/dev/zythis/coppermine/SchematicShelf.java#L98-L105) use the floor layout. The test freezes prior examples, issues a simulated brick sheet, then checks that a revert changes only the next issue. These snapshots are test data, with no new production format.

**One choice for Zeke and Dispatch** — Should a spruce slab still pass at this corner on future sheets? A yes keeps the change illustrative. A no needs an explicit rule for both inspection and automatic building before adopting the charge.
