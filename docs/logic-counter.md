# Batch counter

Proposal for #183. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## Stop after a known number of batches

A Create Content Observer reports an inventory condition. This part remembers distinct pulse edges. Bind Count to an acknowledged completion pulse when the number must represent completed orders. A continuously high stock sensor is only one event.

| Pin | Local face | Default color |
| --- | --- | --- |
| Count | Back | White |
| Subtract | Left | Yellow |
| Reset | Right | Red |
| At limit | Front | Lime |

Start at zero, limit 16, step 1. Allow limits from 1 to 9999 and steps from 1 through the limit. High Reset wins and forces zero. Otherwise a rising Count adds one step, a rising Subtract removes one step, and simultaneous edges cancel. Clamp to [0, limit]. Keep tracking both inputs during Reset. Held inputs never repeat. No periodic tick is needed.

At limit stays high while count equals limit. Only a real upward crossing can submit an armed order. Further pulses at saturation have no effect. Lowering the limit clamps the current value after a preview and confirmation. Never submit work from configuration edits. Raising the limit retains the count. Persist limit, step, count, previous inputs and acknowledgment sequence. Restore the level without emitting a new crossing.

## Build and read

Combine one Create Content Observer, a comparator, one small cogwheel and two red alloy wires at the Project Table. A mechanical number drum shows the count. An amber flag pops up at the limit. The GUI and Equipment share a count/limit display, step control, confirmed reset and indicators for both input edges. Update the drum only on count changes.

## Acceptance

* Limit 5, step 2. Four distinct rising Count edges produce 2, 4, 5, 5 and only one crossing. Subtract once and count again for exactly one new crossing.
* Both edges at count 4 leave 4. Reset with both edges produces 0. Holding Count through Reset release stays at 0 until a new rise.
* Lower limit from 10 to 4 at count 7. Confirm the preview, observe 4 and a high output but no order. Reject zero steps and limits above 9999.
* Reload at saturation with Count held. No second crossing. Pack and reinstall at count 3 and verify that 3 survives exactly once.
