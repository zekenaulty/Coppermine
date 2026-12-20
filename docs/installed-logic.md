# Redstone circuits in the world and in stations

## Build and connect

Craft each circuit on a 3×3 grid. Face the desired output direction when placing the board. The double copper trace points to the front. Standing behind the board and looking along that trace, left and right are your left and right. Red pads are inputs. A bright output pad drives strength 15. Right-click the board to advance its setting, or sneak with an empty hand and right-click to go back.

| Board | Physical inputs | Physical outputs | Setting |
| --- | --- | --- | --- |
| Pulse Former | Rear sense | Front pulse | Rising by default, falling, or both |
| Logic Gate | Rear A, left B | Front result | AND by default, OR, XOR, NAND, NOR, XNOR, or NOT A |
| Batch Counter | Rear count, right reset | Front at limit | 1–9999, initially 16 |
| State Cell | Rear start, left reset | Front run, right done | 2–72000 game ticks, initially 100 |
| Signal Sequencer | Top hold, bottom reset | A, B, C, D clockwise from front | 2–1200 game ticks per position, initially 20 |

Alternatively, shift-click a circuit into **Components** on a Project Table or Advanced Refinery. A station accepts up to 16 of each kind. Each installed board owns its inputs, outputs, progress and settings. Open **Channels → Wiring**, choose a face and dye, then cycle the signal button to a pin. Right-click cycles back. Shift allows moving a pin from another endpoint. Use − and + on any pin to set the board. Shift steps by 10 and Ctrl by 100 on numeric settings.

Each pin occupies its own face and dye pair. Matching dyes on different faces remain independent unless connected externally. The station reads the previous observation of other sources, then publishes all outputs together. The station's own contributions are excluded. Wire the primary input before use. Gates require both inputs except in NOT mode. Reset and hold are optional. Sequencers run without inputs. A wired input that loses its conduit blanks the board and re-arms it on reconnect.

The small Wiring cells use short pin labels. S1 B means sequencer 1, output B. C1 Go and C1 OK mean state cell 1, Run and Done. Hover to read the full pin name. Name an output in Wiring to label its part on **Panel**. Hover for the addresses and settings. Panel displays count, phase or mode. Use a wired reset, hold or start signal for operation. Existing levers, buttons and latches retain their manual controls. For example, feed the counter with a pulse each time a mechanism acknowledges delivery and wire its at-limit output to a stop circuit. A sensor that stays high counts just once.

## Timing, storage and scope

- The former pulses for two ticks and ignores new edges during the pulse and release tick. Counter increments saturate. Reset wins over a simultaneous input. A held count or start through reset must fall and rise again.
- A state cell ignores triggers until its run and two-tick Done pulse finish. Reset cancels both. Done indicates elapsed time only. Each sequencer drives a single position. Hold blanks the outputs and freezes time remaining. Reset blanks and returns to A. Changed durations apply on the next run or position.
- Chunks save remaining loaded ticks. There is no catch-up. A placed board takes a fresh input sample after loading or rewiring. Stations hold saved outputs steady for three startup ticks while sampling their networks, including peers that tick in the opposite order. Packing or carrying a station clears pending pulses and runs, keeps wiring, counter progress and sequencer position, and suspends operation. Breaking a board or ejecting it preserves the durable settings and progress on its item. Ejection returns the last installed part of that kind. Make inventory room first.
- [Earlier designs](station-logic.md) describe options. Create 6.0.10 already supplies the installed timer, powered and toggle latches, pulse extender and repeater. Its Sequenced Gearshift controls shafts. Its Content Observer senses a condition. Neither supplies a four-output redstone sequencer or persistent edge counter. The new recipes reuse Create redstone parts, sheets and gears alongside red alloy wire.
- This first stage of #240 implements all five boards with one adjustable setting each. Reverse sequence, additional counter inputs and step sizes, pulse width, more gate inputs and analog thresholds, and dedicated local abort controls remain proposals. There is no automatic order submission or inferred machine completion. The [workflow proposal](station-workflows.md) treats these pins as installed capabilities and leaves execution with the server.

## Verification

`LogicCircuitGameTests` covers tick traces, held and simultaneous inputs, reload, physical gate direction, station isolation and packing, permission checks and independent settings. For a client check, place the boards, exercise their pads, wire multiple outputs on the station, name them and compare the Panel with Wiring. Confirm a carried station stays inactive and that a configured part returns intact on ejection.

## In Minecraft

These captures come from a disposable NeoForge 1.21.1 world with all five boards installed. See the [physical boards](evidence/logic/boards.png), [named Panel](evidence/logic/panel.png) and [Wiring pin labels](evidence/logic/wiring.png). The client changed a period from 20 to 21 ticks and observed the sequence advancing one output at a time. The two menu captures show JEI at 1280 × 800 after reserving the Worn Gear tray.

Wiring edits check the previous occupant of the selected endpoint and the previous location of the chosen pin. Reopen the selector after a concurrent edit. Clients and servers must both use the updated wiring and setting packets.
