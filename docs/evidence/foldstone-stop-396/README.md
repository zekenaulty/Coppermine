# Can the last order finish after you leave? · #396

**Yes.** The player left with two turns of the server clock still owed on a paid order. By the second tick away, the workshop's collector held all 32 conduits. At the same time the loading plan had no sponsor and the pickup latch still reported `STOPPING` internally.

Keep the entrance in place. Tell the player **“Waiting for the workshop to stop”** while closing admissions and checking every source. If the wait expires, leave the workshop installed with the paid order intact. A visitor already inside must always be able to leave. Don't promise that each machine froze at the moment the player crossed the threshold.

## Same draw, two departures

One Survival operator used the [Hall inside the advanced workshop](../foldstone-hall-396/) on two fresh flat servers. Each used 64 RPM, a Solar Hearth, one seated bedplate and one console-supplied bill of 14 copper sheets, eight andesite alloy, four redstone, four shafts and four fluid pipes. The operator seated the plate, formed the Hall and clicked Draw 32 once. Repeat was off. The drawer was empty at departure. All four line segments belonged to the rig.

[Paid draw](paid.webp) · [Transfer controls](controls.webp) · [Recovered order](collected.webp)

| Observation in server game ticks | Pending pickup only | Pause Hall and lock inlet |
| --- | ---: | ---: |
| Sole visitor leaves with 32 paid at 4,672/4,800 | 1754 | 2648 |
| Next tick, same 32 in the lot | 4,736 | 4,672 |
| First 32 in the barrel | 1756 | Empty through unload |
| First reported non-ticking | 1766 | 2658 |
| First absent from the immediate chunk lookup | 1794 | 3351 |
| Unload callback | 1802 | 4122 |
| Post-tick checks with empty plan, latch waiting and no save request | 49 | 1,475 |
| Stopped chunk and level times | 1802 / 1934 | 4122 / 4303 |

The QA server moved the sole visitor from the right support to previously visited flat ground more than 300 blocks away on each axis. In the second run it placed redstone blocks against the Hall's normal pause input and the neighboring feeder just before moving the player in that same server callback. The player stayed online. This withdrew the only **modeled visit**, without revoking the player's actual land rights. No FTB ticket was needed. See the [separate reservation and ticket trial](../foldstone-loading-396/) for those paths.

### The receiver was locked in both rooms

Each of three hopper paths began with 64 items. The probe released the two sources at 4,160 travel, eight working ticks before departure. Normal hopper cooldown placed the next transfer one tick after departure. Counts below cover the departure through the unload callback. Both stopped files agreed with those callbacks.

| Path | At departure | Pending only | Local stops |
| --- | --- | --- | --- |
| Unlocked hopper into barrel | 63 cobblestone above, 1 below | 61 / 3 | 61 / 3 |
| Locked hopper into barrel | 64 granite above, 0 below | 64 / 0 | 64 / 0 |
| Side feeder into locked hopper | 63 diorite beside, 1 inside | 61 / 3 | 63 / 1 |

The third barrel under the receiver stayed empty. The receiver's own work stopped, yet a neighbor could write to it. The two additional pushes occurred at 1755 and 1763. In the paused run the free control transferred at 2649 and 2657. The local stops held even while that control could still work.

### Cold return

![The player returns to the paused Hall with the redstone block still against the center.](paused.webp)

The pending trial returned to 32 in the collector. On the other server, the paid lot still read 32 at 4,672 when the player came back. The controller sampled the same lot again after at least 100 more ticks with the drawer and collector empty (observation window 5063–5168). The receiver held one diorite. Removing the two local signals let the Hall finish and the remaining diorite move.

In each world a shift-click moved the 32 conduits to the player's pack. After both final stops the paid lot, grid, drawer and two Hall barrels were empty. One plate remained seated. The control barrel held 64 cobblestone, the locked source held 64 granite and the locked receiver held 64 diorite. There were no loose items in the room chunk. All four stopped reads matched when repeated after the server process exited.

## What a future move must prove

A pending pickup veto prevents the handoff. It cannot stop vanilla hoppers, modded work or new writes from adjacent machines. Powering each known controller is an inadequate boundary for a portable factory. Close external writes, independently verify the entire affected subtree has no other sponsor or visitor and wait for actual quiescence. Invalidate stale receipts on any intervening work or reload. Require a verified durable save and fresh confirmation. If whole-subtree isolation cannot be guaranteed, refuse the move. **Never let a carried workshop keep producing.**

The trial covers one Overworld chunk. The instrument used the [loading planner](../../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLoading.java) on actual player presence and ticking observations, with one synthetic placed room. It ran the [latch](../../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLatch.java) with isolation and complete stop deliberately unproven throughout. It created no tickets or item. No real doorway, dimension, independent returner, nested move, permission change, power loss or transaction across saves was exercised.

## Evidence and limits

[Pending trace](pending.json) · [Paused trace](pause.json) · [Replay instructions](../../../tools/mcbotty/fixtures/foldstop/) · [Scenario](../../../tools/mcbotty/scenarios/foldroom_stop.py)

- The trace records changes at the end of server ticks. Its first row follows departure. A missing stock field means no immediately available chunk. The JSON fields `free / out`, `locked / under` and `feeder / receiver / below` follow the three hopper paths in table order. The probe reads the existing block entity map through a non-loading lookup and takes an independent final sample in the unload callback. Matching endpoints leave a gap when the chunk is inaccessible. They cannot prove a lack of transient changes between reads.
- The instrument checks the grid separately from the counted drawer, the paid lot and the barrel. It checks whether each sampled hopper is enabled. The post-tick counters include both endpoints. The QA timeout is 1,600 ticks from arming. The paused trial used 1,563. A slower unload can exhaust that budget. Reject an incomplete observation and start over in a fresh world. The paused trial overlapped local compilation, the server logged lag and a movement warning, and every post-tick server position check placed the sole player at the remote landing. Neither result defines a safe delay.
- An early probe read the grid as the drawer and failed to account for an intermediate delivery. A setup trip caught a transitioning chunk. Another world contained a loose raw chicken at shutdown. The measured pair used fresh worlds after correcting the drawer read, waiting out setup travel and checking the animal-free enclosure. No loose-item exemptions.
- [Release source 193f4e46](https://github.com/zekenaulty/Coppermine/commit/193f4e46b1355ce51cab5cad6a9d8aa831cf5095) · SHA-256 `a4610587d2dbb2c34b49abf7c3b7969c376cf5162a970efdc09106eb25cc23e3` · [fixture 031c54e8](https://github.com/zekenaulty/Coppermine/tree/031c54e84daf0719ca672d879b5f593cddff3ba8/tools/mcbotty/fixtures/foldstop/). Later transport changes were outside these measurements. The instrument compiles the same dormant types in its own server-only package. The production pack contains no probe.
