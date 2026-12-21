# Project Table logic

For the implemented controls and differences from these proposals, see [installed logic](installed-logic.md).

Research and design for #173. All controls and timing below are proposals. No ProjectRed dependency or runtime change is required by this document.

## What to keep and what to reuse

The historical references are community documentation. [ProjectRed Integration](https://www.projectredwiki.com/wiki/Integration) is a successor reference, not evidence of exact RedPower 2 timings. Where the older sources are incomplete, the proposed behavior below is a Coppermine decision.

| Part | Reference behavior | Coppermine proposal and existing alternative |
| --- | --- | --- |
| Timer #180 | [RedPower timer](https://tekkitwiki.com/wiki/Timer) repeats a pulse and accepts inhibition. World time changes can affect it. | Use Create's Pulse Timer for a plain clock. An installed timer requests one queue step per period and pauses on hold. Count loaded game ticks. |
| Sequencer #181 | [RedPower sequencer](https://tekkitlite.fandom.com/wiki/Sequencer) rotates through four sides. [ProjectRed](https://projectredwiki.com/wiki/Sequencer) supports reversing the order. | Select one of four dye outputs at a time, with reset. Keep Create's Sequenced Gearshift for physical shaft programs. |
| State Cell #182 | [RedPower state cell](https://www.tekkitwiki.com/wiki/State_Cell) holds an output for an interval and pulses on completion. | Give a filling line a run window and a separate done event. Create's Pulse Extender remains useful for a simple stretched high. |
| Counter #183 | [RedPower counter](https://www.tekkitwiki.com/wiki/Counter) supports configurable steps and limits. | Count confirmed batches, saturate at a threshold and reset explicitly. Keep Create's Content Observer for detecting inventory conditions. |
| Pulse Former #184 | The [successor's circuit](https://www.projectredwiki.com/wiki/Pulse_Former) produces one short pulse on a rising edge and needs a low to rearm. | Select which edge requests work. Keep Create's Pulse Repeater for ordinary delayed pulses. |
| Latch #185 | [ProjectRed memory gates](https://www.projectredwiki.com/wiki/Integration) distinguish set/reset from toggling. | Use separate set and reset colors. Reuse Create's Powered Latch as the core. A Powered Toggle Latch has different semantics. |
| Logic Gates #186 | [RedPower OR](https://tekkitwiki.com/wiki/OR_Gate) combines independent inputs. The successor also offers inverted gates and XOR. | One configurable Boolean part can gate a request on availability and safety. Leave analog comparison to vanilla comparators. |

The pinned Create 6.0.10 jar contains recipes for pulse_timer, pulse_extender, pulse_repeater, powered_latch, powered_toggle_latch, sequenced_gearshift, content_observer and redstone_link. Check these recipe IDs again on dependency updates. Create's Redstone Link already carries remote signals. Do not add a second radio or assume that a radio pulse proves a remote order succeeded.

## Electrical and station boundaries

* [ConduitRedstone](../coppermine/src/main/java/dev/zythis/coppermine/ConduitRedstone.java) already samples a bounded loaded network at most once per game tick. Each of 16 colors takes the strongest input, with output faces excluded from reads. [ConduitPort](../coppermine/src/main/java/dev/zythis/coppermine/ConduitPort.java) stores channel and control preferences. [Red alloy wire](../coppermine/src/main/java/dev/zythis/coppermine/RedAlloyWireBlock.java) is a physical wire, not sixteen independent station registers.
* For #171 the station owns its bindings. Map each named pin to an input or output color and an optional external face. Show both name and dye swatch. A freestanding part uses local faces by default, with a conduit port translating a face to a color. For #162 use the same controls in the refinery's embedded table. Logic is available at Project Table tier. No refinery, FE inventory or energy conversion is needed.
* One placeable item can be installed in Equipment and ejected with its settings. Both hosts call the same server transition function with configuration, prior state, immutable input levels and elapsed loaded ticks. A station exposes the same pins internally. Draw the face diagram in the block menu and a channel list in the station. Show live pin values, reason for pause and next event. Validate ownership, range, revision and bounds on the server. Refuse ejection without space, withdraw outputs before removal and never materialize two copies.
* In each tick, snapshot inputs, evaluate dirty or due parts once, then publish the changed outputs together. The next snapshot observes those changes. Never recurse from a neighbor callback. Disallow input/output aliasing and duplicate local writers. Detect cycles among local combinational parts and reject the edit with the loop path. External loops cannot be fully predicted. Coalesce notifications and limit each part to one transition per tick. Rewire and unload withdraw stale drives.
* Use levels 0 through 15. High means above zero. Digital output is 15 or 0. Pulse width and durations below use game ticks, with 20 per second at normal speed. Store versioned bindings, remaining ticks, state and edge history. Resume a saved active pulse only for its remaining time. On first connection or restored input, baseline the current level before accepting new edges. Never simulate missed time. Inactive parts need no polling beyond host input changes. Schedule one deadline per active part and invalidate old events on reconfiguration.

## Example and delivery order

Start with a pulse former on a stock sensor. White rises when stock is low. Orange pulses once to request a saved order. A latch holds busy until a completion signal arrives. A counter on confirmed completions drives red at the batch limit. A gate inhibits more requests while busy or full. A timer may retry the **condition** after a cooldown. It must never blindly repeat an accepted order.

Use [ProjectTableEntity](../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableEntity.java) for authoritative inventory operations. Only an explicitly armed queue binding may submit work. Store an event sequence and the last acknowledged request per station and slot. Commit the request ID with queue admission. A full queue returns a visible refusal, without accumulating a backlog. A remote destination must already be loaded, authorized and reachable. Reconcile unknown acknowledgments by ID before retry. No forced chunks, cross-team writes or item creation from a pulse.

Prototype pulse former and latch first, then gates, timer and counter. Add state cell and sequencer once deadline handling passes parity tests. For every part replay identical traces on both hosts, including held inputs, simultaneous edges, active save/load, replacement, rotate, pack/eject, lost power source, stale UI packets, network split and rejoin. Verify identical outputs and at most one accepted work order per event. Benchmark a loaded idle bank and a synchronized burst against the same station count without parts.
