# Timed state cell

Proposal for #182. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## Open a process window

A fill valve should run for one interval and then tell a drain to start. A plain Create Pulse Extender is sufficient if no completion or abort signal is needed. The cell provides both.

| Pin | Local face | Default |
| --- | --- | --- |
| Trigger | Back | White |
| Reset | Left | Red |
| Active | Front | Lime |
| Done | Right | Orange |

Choose duration D from 2 to 72000 game ticks, initially 100. On an idle rising Trigger at T, assert Active for [T, T+D). At expiry release Active and assert Done for exactly two ticks. Return to idle at T+D+2. Ignore triggers while busy including the release tick, tracking input levels throughout. A held Trigger never starts a second run. Queue events may bind to Done for successful elapsed time only. This does not certify that a machine delivered product.

A high Reset clears both outputs, cancels the scheduled event and suppresses Trigger. Reset wins even on the expiry tick. On release require a fresh Trigger rise. Editing D while busy changes only the next run. Store the current phase, remaining loaded ticks, latched duration and previous trigger. Only the next phase boundary needs a deadline. Persist an in-progress Done without replaying its leading edge.

## Build and read

At a Project Table use one Create Pulse Extender, a comparator, one copper sheet and two red alloy wires. A sliding copper shutter reveals a shrinking lime scale. At completion a separate orange flag flips for two ticks. In Equipment show remaining ticks, next duration, the two labeled outputs and an Abort button that takes the Reset path.

## Acceptance

* D=4, rising Trigger at tick 1. Expect Active on 1–4, Done on 5–6 and neither at 7. A second rise at 3 does not extend the interval.
* Reset at 5 suppresses Done. Releasing Reset while Trigger remains high leaves the cell idle.
* Save with two ticks remaining. After a long unload, run exactly two more loaded ticks and emit one Done. Reload during Done and verify no duplicate request.
* Change duration to 20 during a four-tick run. The current run still ends on schedule. Reject Active and Done on the same channel.
