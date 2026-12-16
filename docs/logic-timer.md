# Interval timer

Proposal for #180. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## Schedule a periodic check

Use Create's Pulse Timer directly for a free-running world clock. This part adapts it for a pausable station schedule. An armed binding can check a saved order once per period. A refused request waits for the next period. It never accumulates missed requests.

| Pin | Local face | Default | Behavior |
| --- | --- | --- | --- |
| Hold | Back | Red | High freezes the countdown and forces output low |
| Restart | Left | White | A rising edge clears the pulse and reloads a full interval |
| Tick | Front | Orange | Periodic high output |

Set period P to 4–72000 game ticks, initially 40. Set pulse width W to 1–min(20, P−1), initially 2. Use integer game ticks internally. Show seconds and ticks in the menu. Starting at tick zero schedules the first rising edge at P. High lasts from P through P+W−1. Schedule each next rise from the previous rise, never from its falling edge.

Restart wins over Hold. Hold during a pulse cancels its remainder and freezes the time until the next rise. Releasing Hold resumes that countdown. A period edit restarts the interval. Reject invalid period/width pairs together. Keep one scheduled event for the next rise or fall. Persist countdown, remaining pulse, bindings and held state. A chunk unload freezes time. Sleep, clock commands and offline time cannot advance it.

## Build and read

Use one Create Pulse Timer, two red alloy wires and one copper sheet at the Project Table. Place a sweep hand over a ring with a cutout marking the high interval. A stationary hand and two vertical bars indicate Hold. Mirror the dial, next event and Restart control in Equipment. Clients interpolate between server transitions.

## Acceptance

* P=8, W=2, start at 0. Expect high at 8–9, 16–17 and 24–25. Exactly three rising events reach a ready queue.
* Hold at 5 with three ticks left. Release at 25. First rise is 28. Restart while held instead and verify the first rise is 33.
* Hold at 9 during the first high. Drop immediately, release at 20 and wait seven ticks for the next rise.
* Save one tick before a rise, reload after a day and observe one pulse after one loaded tick. A persisted high resumes without issuing a second order. Reject W=P.
