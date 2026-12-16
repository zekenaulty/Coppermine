# Four-step sequencer

Proposal for #181. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## Select one destination at a time

Use four outputs to alternate between bays or to light a process display. Create's Sequenced Gearshift remains the choice for a shaft program. This selector produces signal levels and does not measure craft completion. Use a completion-driven counter instead when a jam must stop advancement.

| Local face | Pin | Default color |
| --- | --- | --- |
| Front / right / back / left | A / B / C / D | White / orange / yellow / lime |
| Top | Hold | Red |
| Bottom | Reset | Blue |

Configure dwell from 2 to 1200 game ticks per step, initially 20. Choose clockwise A→B→C→D or reverse A→D→C→B. Keep the output bindings fixed when changing direction. Distinct output colors are required. On enable begin A for a full dwell. Publish a single vector at each deadline with exactly one output at 15. Release the old drive and set the new one in the same publication. Never tick four independent clocks.

Hold freezes the remaining dwell and blanks all outputs. Resume the same step with its remaining duration. Reset takes precedence, blanks the outputs and selects A for a full dwell on release. While both inputs remain high stay blank. Changing direction or duration takes effect at the next boundary. Save index, remaining ticks, held/reset state, direction, duration and step sequence. Restore without advancing unloaded time.

Only actual advances may request work. An initial selection, rebind, resume or reset must not dispatch an order. Deduplicate by step sequence rather than letter, since A recurs. A refused order shows a missed step and never queues catch-up work. External redstone consumers will see a new rising level after Hold. Use the station event binding for exactly-once requests.

## Build and read

Combine one Create Pulse Timer, one small cogwheel, a brass sheet and four red alloy wires at the Project Table. A four-sector dial points at the driven face. Equipment shows four labeled color selectors, a direction arrow, dwell time and a marker at the next sector. Draw the hand by interpolation. Keep the pin labels readable without color.

## Acceptance

* Dwell 3, enable at 0. Sample at 0, 3, 6, 9, 12 for A, B, C, D, A. Repeat in reverse. At every transition verify a single active output.
* Hold at tick 4 and release at 14. Resume B for two ticks, advance to C at 16. Reset during Hold and release both to restart at A.
* Save halfway through D and restore after a day. Finish that dwell once. Do not dispatch D again. Reversing during D selects C next.
* Reject duplicate outputs or a feedback binding to Reset. Rotate the block through all four orientations and compare local pins against the station trace.
