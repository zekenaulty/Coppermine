# Can a stopped quarry drive keep its last stroke?

[Trial scope](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8137697250) · [Quarry comparison](../steam-quarry-681/README.md) · [Reserve](../steam-reserve-681/README.md) · [Six required cases](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamCheckpointGameTests.java)

The test starts with an isolated, reinforced cell containing exactly 12,000 J. Buy one 400 mB batch with 400 mB of ordinary water at 30 J/mB. The cell and water balance both reach zero before delivery. Use the existing test marker, actual paired conduit scheduler and a Create shaft. The original one-placement drive and native boiler stay available as controls. Only a commissioned test drive can retain its prepaid balance.

## Replay and check the ledger

Use the [normal GameTest workflow](../../../.agents/skills/copperline-verify/SKILL.md) on a PR. Check the tested head, the `steam_checkpoint:0` batch (six required), the earlier steam batches and the complete required-test count. Look for `STEAM_CHECKPOINT` in the server log. The expected split is 39 mB before replacement, 361 mB after, 400 mB spent and 400 mB vented.

| Checkpoint | Upstream mB | Inlet mB | Spent mB | Captured mB | Vented mB |
| --- | ---: | ---: | ---: | ---: | ---: |
| Closed, just paid | 400 | 0 | 0 | 0 | 0 |
| Limit a 125 mB offer to 39 | 361 | 39 | 0 | 0 | 0 |
| One 64 RPM tick, stop and reload | 361 | 19 | 20 | 20 | 0 |
| Admit one more mB and vent 19 | 360 | 20 | 20 | 1 | 19 |
| Vent one more and tick once | 360 | 0 | 40 | 20 | 20 |
| Finish, stop and empty exhaust | 0 | 0 | 400 | 0 | 400 |

Upstream + inlet + spent must equal 400 at every checkpoint. Captured + vented must equal spent. The test will refuse disassembly with stock or exhaust and release the empty stopped controller once. It checks shaft speed directly. A closed valve alone does not demonstrate that a shaft stopped.

## What survives replacement

Save the stopped drive with full metadata, reconstruct it with `BlockEntity.loadStatic`, remove the original block entity and install the replacement in the same block. Keep references to the old drive, payment record and both handlers. The new drive owns the only spendable balances. It starts disarmed with a closed inlet. Reattach only if the original cell and four line parts are loaded, their lot IDs agree, the empty cell still holds the exact receipt, the pair is reciprocal and both original fluid handlers still identify the same retired line. A receipt records the counters for comparison. It cannot fund another withdrawal.

Swap only the fluid handlers on the two retained endpoints. Reopen both unrelated capabilities through the world and check the original copper ingot and 75 FE. Replacing the entire test attachment would lose them even with an exact steam ledger.

Try an old image, an invalid balance, a moved record, missing fields, a broken pair, a substituted cell and a new endpoint handler at the same coordinates. A broken pair drops the arm. Restoring the pair requires a deliberate restart. A valid earlier save cannot overrule a later receipt. A missing or inconsistent receipt leaves the line stopped for investigation.

This is a stopped controller replacement with a retained world. It does not prove atomic multi-chunk writes, power-loss recovery, whole-world rollback detection, production break and drop behavior or a running restart. The test does not introduce placeable steam, publish a new fluid capability in production, change progression or justify replacing an ordinary shaft or sealed mill.
