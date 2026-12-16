# Pulse Former

Proposal for #184. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## One request per transition

Use this to start one order when a stock sensor first goes high. Create's Pulse Repeater is the starting component. Keep that block for delayed pulses. This variant selects an edge and limits its width, including on a station channel.

| Pin | Face | Default | Meaning |
| --- | --- | --- | --- |
| Sense | Back | White | Sample once per changed input |
| Pulse | Front | Orange | One bounded high interval |

Choose rising, falling or either edge and a width of 1–20 ticks, initially rising and 2 ticks. A transition entirely above zero is not an edge. On a matching change at tick T, publish high through T + width − 1. At T + width publish low. Ignore changes during the pulse and on that release tick, but always update the previous input. Require at least one low output tick before another pulse. Never buffer suppressed edges.

Persist mode, width, previous input and remaining high ticks. Baseline a restored input without firing. Apply width edits to the next pulse only. Switching edge mode re-arms from the current input. One scheduled release suffices. Queue requests consume the leading edge of Pulse only.

## Build and read

At the Project Table combine one Create Pulse Repeater, one copper sheet and two red alloy wires for one part. A copper trace narrows into a bright slash on the output end. Mirror the slash in Equipment with an arrow showing the selected edge, a width stepper and a read-only input lamp. The slash stays lit exactly while Pulse is high.

## Acceptance traces

Run every row against the block and module with the same tick samples.

| Case | Input or action | Expected |
| --- | --- | --- |
| Default | 0, 9, 15, 15, 0, 1 | Output 0, 15, 15, 0, 0, 15 |
| Either edge | 0, 1, 0, 1, 0 | Output 0, 15, 15, 0, 15 |
| Falling, width 1 | 15 on attach, then 0, 0 | Output 0, 15, 0 |
| Reload | Save with one tick left and Sense high | Finish once, no new request until another valid edge |
| Bounds | Send widths 0 and 21 or alias both colors | Refuse the edit and retain the previous settings |
