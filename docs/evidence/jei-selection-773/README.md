# JEI selection under delayed delivery · #773

Before edits on `925ce05f08179ceca9c523019a44812f87b9643d`, the [#773 fixture](https://github.com/zekenaulty/Coppermine/tree/c3d03463636f2dd0ab72712d311123c9dc781442/docs/evidence/jei-intent-773) still printed `stock=SUCCESS center=gold peer=iron result=empty`. The archived [#587 trial](https://github.com/zekenaulty/Coppermine/tree/263fc77f3da723d9f378f3414e1f237d44057947/docs/evidence/jei-stale-587) has the original two-client failure, relay and setup.

## Dedicated replay

McBotty built `d20a70df1d3728fdc9bfe72ebeeb279a3328ea5c` with jar SHA-256 `1795c6151514e8d4b06182c4f283aefdc6180170a5791d4e19a793974239efa9`. JEI 19.76.1.484, two non-op Survival clients, 960 × 720 at GUI scale 2, fresh loopback server, flat seed 232, no observer. Use the #587 plain setup and its delivery relay, pausing only updates to Delta. Run the unchanged and withdrawal controls first. Return the iron, transfer again, then recover the ingredients with Shift clicks. Give Echo one gold. Repeat with Echo swapping and banking the iron. Require an unchanged grid on refusal. Reopen, disconnect both players, rejoin, reverse the swap and deliberately click again. No crafting or output collection.

| Step | Observed |
| --- | --- |
| Unchanged at tick 4490 | Iron moved from the first cell to the center. Piston preview survived reopen. |
| Echo removed iron, 7.000 s hold | Enabled at 5455. Grid stayed empty. After restoration a separate click at 5938 worked. |
| [Echo swapped gold](swap-withdrawn.png), 5.110 s hold | [Enabled piston button](swap-press.png) at 6943. Only gold in cell 1 after refusal and [after rejoining](after-rejoin.png). Echo retained the iron. |
| Restored iron after rejoin | [New click](fresh-success.png) at 8106 produced the intended grid. The [stopped save](jei773-save.json) held nine ingredients and the bags held one lookup piston and one gold. |

Both refusals produced the change message on Delta. The checks sampled both views, server cells, bags, cursors, other storage and drops. The initial shutdown command rejected the fixture's symlinked path after the final audit. The same McBotty helper verified the resolved disposable path, empty server, completed saves and lock release. All three launches exited zero. No click was repeated during shutdown.

Run `python3 -B docs/evidence/jei-selection-773/verify.py` from the checkout. It checks [timing](timing.jsonl), [observations](trial.jsonl) and saved stock. The holds exercise ordering and do not measure normal incidence. The later compatibility changes for generated JEI examples and raw Integration Plans have focused server coverage. The dedicated captures above predate those changes.
