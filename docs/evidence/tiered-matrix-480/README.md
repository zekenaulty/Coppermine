# Storage Matrix fittings on a dedicated server

[Issue #480](https://github.com/zekenaulty/Coppermine/issues/480) · [#761](https://github.com/zekenaulty/Coppermine/pull/761) · 28 December 2026 UTC

Build `6440bfa9708a7da93be4796a8aa4398df1d111a7` on the [slot model](https://github.com/zekenaulty/Coppermine/pull/759).
McBotty SHA-256 `59c7e1d86e8603c0d097ba4c67b0fe94cbbdc3835feea395c6de6a2a3a429a22`.
Each trial used a new disposable loopback server, flat seed 480, Peaceful mobs, Normal industry,
2 GB server and 4 GB client heaps, English, 1280 × 720 and one non-operator Survival player.

## What the player did

The fixture supplied two ordinary Gold containers, copper, diamonds, five basic matrices,
one Andesite matrix, two Diamond kits and an axe. The server positioned the player and read
block data and item counts. Fitting, upgrading, searching, sorting, withdrawals, refunds and
breaking used player input. The fixture did not write counted storage.

| Check | Chest | Barrel |
|---|---|---|
| Crouch-use and then upgrade in place | Four basic matrices and one Andesite, 41 stacks per slot | One basic matrix, five stacks per slot |
| Find before sorting | Three diamonds in the original slot 80, counting from zero | Same address and count |
| Sort | 1,152 copper in slot 1 of the screen, capacity 2,624 | 128 copper in slot 1, capacity 320 |
| Use the axe, then request a refund | Both refused. The smaller depth would hold 1,088 copper | Both refused. The last matrix needs empty storage |
| Right-click, return, then Shift-click | 32 out and back, 64 out and back, 64 out again | 32 out and back, 64 out twice, then all three diamonds out |
| Eject and close | Andesite matrix back, four basic remain | Last basic matrix back, screen closed, same axe recovered one empty Diamond barrel |

## Accounting

At shutdown the Diamond chest held 1,088 copper and three diamonds. The player held 192 copper,
three diamonds, one basic matrix, the Andesite matrix, the empty barrel and the axe. Both kits
became installed Diamond upgrades. Totals were 1,280 copper, six diamonds and six matrices.
The saved chest contained only one inventory. No loose item remained in the fixture chunk.

After a cold restart, the chest opened at 1,088 of 1,088. A click took 64 and left 1,024.
The next click returned the same stack, restoring 1,088. The second stopped save matched the
first for both the chest and the player. The JSON keeps the live cell and fitting checks,
the two stopped snapshots and each save's chunk and level times. An item's inner count is the
size of its exemplar. The outer cell count is the quantity held.

## Captures and receipts

| GUI scale | Live and stopped counts | Original frames |
|---|---|---|
| 2 | [Both saves](scale2.json) | [Barrel depth](barrel-depth-scale2.png) · [Last fitting blocked](barrel-eject-refused-scale2.png) · [Chest reopened](reopened-scale2.png) |
| 3 | [Both saves](scale3.json) | [Find](chest-find-scale3.png) · [Chest depth](chest-depth-scale3.png) · [Blocked refund](chest-eject-refused-scale3.png) · [Jade and break refusal](chest-break-refused-scale3.png) |

Earlier trials exposed a misleading single-stack crosshair preview and a refund tooltip behind the
FTB controls. The fitted hint now directs the player to the menu. The scale 3 frames show the full
Find query and the refusal clear of those controls. One earlier launch failed before play with a
missing Jade setting label and a 3 GB client heap exhaustion during recipe loading. Both final
pairs used the corrected translation and standard heaps.

## Repeating the check

Use [the scenario](../../../tools/mcbotty/scenarios/tiered_matrix.py) with a new disposable pair for
each scale. Start at the title screen. For scale 2 use `matrix480`. For scale 3 use `matrix480s3`.
Use fresh evidence directories. Wait for the server launcher to exit before each offline read.
For the cold restart relaunch the same server and client against the same build and world.

```sh
driver=tools/mcbotty/scenarios/tiered_matrix.py
python3 "$driver" run --pair matrix480 --scale 2 --evidence .local/first
python3 "$driver" verify --pair matrix480 --scale 2 --evidence .local/first
# Relaunch both after the first verification.
python3 "$driver" restart --pair matrix480 --scale 2 --previous .local/first --evidence .local/second
python3 "$driver" verify --pair matrix480 --scale 2 --evidence .local/second
```

These trials cover normal shutdown. They do not establish crash recovery, multi-user permission
changes, administrative block replacement, container portability or interoperability with every
third-party handler. The running belt, hopper, precision and batch tests are separate GameTests.
