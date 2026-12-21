# Installed automation as a graph

Owner review proposal for [#214](https://github.com/zekenaulty/Coppermine/issues/214). Start with a read-only view of actual wiring. Keep Panel for operation and Wiring for configuration at every stage.

## What is available

Audit of [77588aa](https://github.com/zekenaulty/Coppermine/tree/77588aa) with links into the source tree.

| Source | Reuse and boundary |
| --- | --- |
| [WorkshopPlanner](../coppermine/src/main/java/dev/zythis/coppermine/WorkshopPlanner.java) and [CoordinatorScreen](../coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java) | Producer and Step describe a recipe, demand and extras. The coordinator renders orders, variants and crew. I found no standalone dependency graph renderer on this revision. Reuse item rendering, focus, filters and order identity where available. A recipe dependency explains a material requirement. It cannot acknowledge a completed machine cycle. |
| [SurveySignals](../coppermine/src/main/java/dev/zythis/coppermine/SurveySignals.java) | Borrow bounded validation, missing input checks and cycle diagnostics. Its authored puzzle operations and effects are unrelated to paid factory components. |
| [StationControls](../coppermine/src/main/java/dev/zythis/coppermine/StationControls.java), [RefineryComponents](../coppermine/src/main/java/dev/zythis/coppermine/RefineryComponents.java) | Installation pays for one module per part or switch socket. Reuse its transition, period, saved state and ejection. Existing control IDs are scoped to a live station and can be reassigned on reload. |
| [StationSignals](../coppermine/src/main/java/dev/zythis/coppermine/StationSignals.java), [StationChannels](../coppermine/src/main/java/dev/zythis/coppermine/StationChannels.java), [ConduitRedstone](../coppermine/src/main/java/dev/zythis/coppermine/ConduitRedstone.java) | #162 and #171 already expose built-in roles, relative faces, other-source observations and strongest-source arbitration. A station does not read its own writes on the conduit bus. |
| [StationChannelsMenu](../coppermine/src/main/java/dev/zythis/coppermine/StationChannelsMenu.java) and [StationChannelsScreen](../coppermine/src/main/java/dev/zythis/coppermine/client/StationChannelsScreen.java) | Extend the authorized menu snapshot with a generation and revision. Reuse named controls, dye numbers, live values, endpoint validation and access checks. Keep each view's pan, zoom, focus and return target separate per #233. |

## A batch with a real completion input

Example target for the **third** stage. It requires a detector that actually indicates one completed operation and an actuator that stops on loss of power. A normal stock sensor may already be high or may count unrelated goods.

```
 [Request button #2] → [former ↑] → [gate AND] → SET [latch #1] → Front / 4 → external run enable
                                        ↑                ↑ RESET
                                   Idle permission       │
 Rear / 4 ← external done detector → [former ↑] ─────────┘
                                      └───────→ [counter, limit 8] → Top / 6 → batch lamp
```

Front and rear color 4 must be on **different** networks. Idle permission comes from an installed gate or a separately wired enable. A new request sets the latch only while idle. A fresh done edge while busy resets the latch and increments the counter once. Ignore stale done levels and additional starts. In the actual build gate the done event with the prior busy state and give reset priority. A paid state cell can bound run time and request an alarm. Timeout, loss of a required connection or an ambiguous acknowledgment means stop and require an operator check. Never retry blindly. No automatic queue submission or generic machine-finished output exists here. An external latch or actuator can stay on after a station unloads, so verify a physical fail-safe before arming.

## Nodes and connections

* Address a placed host by dimension, position and a generation invalidated on replacement, reload or rotation. Translate its visible world direction using its current front. Store the machine-relative face and dye index 0–15. Six faces yield 96 distinct addresses. A label is display text. A node key also contains installed instance ID, pin direction and slot. Persist stable instance IDs before persisting inter-module links.
* Channel readers expose observed **level** 0–15. Channel writers accept one bound output per endpoint. Show the driven value separately. A digital pin accepts **high** when level exceeds zero and drives 15 or 0. A pulse is a bounded high window. Only edge-sensitive modules convert transitions into events. Show width, rearm rule and remaining ticks. No free conversion that generates a pulse, remembers a value or inverts a signal.
* Buttons and levers expose their installed source. A timer takes hold. Latches take set/reset or toggle. Repeaters and extenders take one input. #180–186 and #240 add edge, two-input Boolean, count/reset, run/done and clock/reset with four indexed outputs. Offer only installed pins. Expose pause and the actual statuses offered by the host, including drawer full, and where supported running, output held, needs fluids, kiln cold or no drive. No FE, mechanical shaft or item movement on logic edges.
* A wire between two drawn external pins indicates known physical continuity only. Mark unverified topology unknown. Two faces on the same network can observe the same external source. Never merge them by color. A cross-face route requires an explicit installed component and binding. Preserve strongest-source arbitration and report competing drivers. Hide unbound endpoints by default.

## Delivery and execution contract

1. **Inspect.** Project the installed bank and signal roles into a graph. Select a pin to focus Wiring, show face, dye number, binding, source and last loaded sample. Select a known physical endpoint to open #232. Collapse disconnected components and list them on narrow screens. Support keyboard focus, text status beside colors, reset view, and return to the prior selection. Use a bounded change-only snapshot, with a short optional trace for the currently viewed host. No transitions occur when a view opens.
2. **Edit existing bindings.** Submit one proposed binding change with expected generation, revision, old pin and affected component IDs. The server checks current menu, distance, ownership, permission, installed cost, pin types, role availability and all displaced bindings. Preview displacement. Apply atomically or refresh on conflict. Store only existing station configuration. Dropping an item onto the canvas must never install it. Ejection removes its edges and withdraws output. Continue to require physical wiring for communication between parts.
3. **Consider local links after approval.** This step adds semantics. Version and bound the locally stored pin references, reject dangling, duplicate and incompatible inputs, and validate the entire edit before commit. Draw local links separately from conduit observations. Keep a single station evaluator shared with the manual UI. A local link carries a value within a host. Bridging to another face still needs an explicit output binding.

For step 3, cap the graph at the installed socket limits, 96 external bindings and one incoming link per input. At admission, cut only edges that consume prior-tick state, then topologically sort combinational dependencies. Reject any residual cycle with the pin path. A gate alone never breaks a cycle. Check known external aliases on edit and topology change. Refuse newly ambiguous automatic starts. Unknown or external loops cannot all be detected statically.

Each loaded tick snapshots all inputs and prior registered outputs. Evaluate gates in validated order, then step each stateful part once in stable ID order with reset precedence. Publish changes together. External updates wait for another snapshot. Coalesce duplicate notifications and bound evaluation by nodes plus edges. Avoid recursion, catch-up timers and unbounded event lists. Rebaseline edges on attach and reconnect. Save remaining duration, stable pin IDs, version, revision and component state. Keep configuration and durable counts while carried, release transient outputs, disconnect and suspend execution. Require rearming safety-critical actions on replacement. Reject corrupt or incompatible links without destroying paid parts.

## Review gates

* Compare graph and manual displays against server traces on both placed hosts, including two isolated networks on one color, a shared network, an opposing driver and a disappearing chunk.
* Replay duplicate edits, stale sessions, ejection, denied access, simultaneous reset and count, held-high reload and a packed belt. Check conservation of components and zero duplicate pulses.
* Verify cycle-path errors, delayed feedback, unknown topology, graph limits and a full synchronized bank. Measure tick cost, packet size, hover latency and compact client behavior before enabling edits.
* Decide whether explicit local links, actuator safety policy and stable cross-load module IDs belong in a follow-up. No workflow runtime is enabled by this proposal.
