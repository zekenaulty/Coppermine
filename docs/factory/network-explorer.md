# Exploring the network from a station

## Inspect a branch and edit one rule · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

From **Station → Item sides** on a placed table or refinery, select the tile for a conduit with an open arm connected to the station. Choose **Explore** with an empty cursor. **Back** or Esc returns to the same open menu. Belts and companions have no explorer.

- Drag to pan, right-drag to turn, scroll to zoom at the pointer. Double-click a block or press F to focus. Fit or Home restores the original view.
- Pick a block face or use the six world directions, including faces hidden behind other blocks. Gold strips mark physical connections. Use the block arrows or bracket keys to reach an obscured block. The copper outline marks the station exit.
- At **Partial · 32 blocks**, look for the **Edge** marker. Choose **Follow** (Page Down) to see the next section. If there are several ways forward, **Edge** (Shift + Page Down) cycles between them. Selecting a different marked edge conduit also changes which one you follow. The two sections share that conduit so the machine on the far side and its connection appear together.
- In a later section, **Start** (Page Up) returns to the station end. **Fit** frames only the visible section. **Back** still returns to Item sides. The header says **Partial** because earlier blocks are outside this view. The explorer stops at 64 physical hops, at a closed connection or where access or loading ends. If the link back to the station disappears, check the first section again.
- On a conduit-to-machine link, cycle the configured rules. **To** and **From** describe flow relative to the machine. The target face can differ from the physical contact. Color and filter summaries describe settings only. A configured rule can be idle or incompatible with the attached block. A plus sign warns that some rules were omitted.
- Each snapshot follows one physical branch, stops at machines and keeps covers visible. Blocks that need a block entity renderer appear as gray placeholders with their actual block names. Only loaded, player-tracked and permitted positions are eligible. An inaccessible boundary reveals no block details.
- Select a connected machine and its contact face. Cycle **Rule** to an active item or fluid rule. Check the machine coordinates, physical face, target face and rule number. **Edit** appears when you can change that connection. Inspection still works with use permission alone.
- Choose **To** for the insertion channel or **From** for the extraction channel. Each direction must already be enabled. Use **−** and **+** to compare the proposed color with the current one.
- With insertion enabled, choose **Priority** to change where this receiver stands among matching destinations. Use **−** or **+** from −99 through +99. Higher numbers go first. For example, raising a barrel from −1 to +1 puts it ahead of a barrel at 0. When the preferred barrel fills, the other can still receive. Filters, channels, stock and the source's transfer rate still apply. [Two-barrel trial](../evidence/explorer-priority-232/)
- With extraction enabled, choose **Routing** on the source. Click the **New** button to switch the preview between **Nearest first** and **Round robin**. Higher priorities still go first. Among receivers of equal priority, Nearest first favors the closer one and Round robin shares turns. An idle or blocked pull spends no turn. Nearest first keeps the saved position so Round robin can resume even after a restart. A world nozzle’s feed keeps its local routing controls. [Iron and water trial](../evidence/explorer-routing-232/)
- Switching fields resets the proposal. **Apply** saves one changed setting and rereads the server state. Reopen **Edit → Priority** to check the saved number. **Cancel**, changing the selection or leaving the screen discards the unsent proposal.
- For example, if the source extracts on yellow and a barrel accepts copper on light blue, change the barrel’s **To** channel to yellow. Check both inventories. The filter still applies and the source, reverse direction and other rules keep their settings.
- If the view changes, check the refreshed connection and propose the change again. Someone else may have edited a filter, replaced the machine or closed an arm. If a save is unconfirmed, check the current value before retrying. The server rechecks your station session, route, permissions, machine identity and settings on Apply.
- The viewer requests a refresh every 20 ticks. After 60 ticks without renewal the view and any unsent direct proposal expire. A [delayed read](../evidence/machine-33-232/README.md) can return to the same section after the server checks the path again. The server allows one ordinary scan per menu per 10 ticks and an additional check for a submitted view. Both share a budget of four scans per server tick. Each scene contains up to 32 blocks and 24 configured rules per conduit. The first scene includes the station. Each later scene also rechecks the hidden path to that station before displaying any blocks or accepting a change. Each complete packet is under 7 KiB. A partial branch is labeled.
- Use the local port controls to create rules, change filters or rates, or configure fittings. Wireless hops and measurement of other resources remain outside this view.

## Apply selected clipboard settings

Copy settings at a conduit and hold that Omni-Tool when you open the station. If you hold two tools, Explorer reads the one in your main hand. Select an existing item or fluid rule, then choose **Clipboard**.

1. Check the machine, conduit arm, target face, channel colors and rule number. A single-face copy turns to match the selected arm. A copy of several faces keeps their original directions. Both must match the transport, target face and rule number.
2. Compare **Current**, **Copied** and **Proposed**. Nothing starts checked. Choose **Priority** for insertion, or **Routing**, **Self-feed** and **Control** for extraction. A setting must differ and its direction must be enabled on both rules. For example, check only **Priority** to serve a barrel sooner while keeping the existing redstone condition.
3. Choose **Apply** once, review the result and go **Back** to refresh the page. **Cancel** leaves the connection unchanged. The station keeps the preview for up to 1,200 server ticks, about a minute at 20 TPS. If the tool, connection or access changes, reopen the comparison. If the result is unconfirmed, check the refreshed rule before trying again.

Channels, signal source, filters, speed, installed hardware and neighboring rules stay in place. The station never creates a rule from the clipboard. You can still inspect a connection with use permission alone.

## Check an item supply

Pick a machine with an item input, select its connected face and cycle **Rule** to the input you want to check. Choose **Supply**. You can do this with inspection permission alone. The right side shows the selected input and the sum of deliveries from the listed sources. Use **Source** on the left to check each pull rule. Its coordinates identify the conduit. Its arm points to the source machine, and the target is the face the conduit asks for items.

When a source appears, wait for **100 ticks · Done**. If the input is inactive, check its settings. If no source is listed, check the route and visible channels. If observers are busy, try **Again** later. The panel counts complete game ticks, about five seconds at 20 TPS. **Counts** shows individual checks and offers. One stack can be offered repeatedly. Only committed items count as delivered. **Again** starts a fresh window. Use **Settings** to return to the same rule, compare a proposed channel with the live one, and apply it if appropriate. After changing settings, take a new reading.

| What you see | What to check |
| --- | --- |
| Channel mismatch | Compare the source’s **From** color with this input’s **To** color. The colors must agree for this pair. |
| No extractable input | Check the stock and output face. A machine may hold items it cannot release here. |
| Redstone blocked or a filter held items back | Check the signal mode, allowed items, reserves and input stock limits. |
| Receiver refused offers | Check for free space and whether this face accepts the offered items. |
| Shared pull deferred | This rule missed at least one turn. Check other colors and duplicate rules on the same arm. A deferred turn reveals nothing about the available stock. |
| Delivered elsewhere | Another input took some or all of the pull. Check priorities and round robin. |
| Every pull spent its budget | Check whether stock, room and demand all remain. The budget is the allowance this rule actually received. A full pull alone cannot tell you whether a faster connection would help. |
| Full pulls but one product never arrives | Count that product at both ends. Give it a separate filtered extraction rule on the same arm and color, then repeat the order. Both rules still share the same allowance. |
| No route, no scheduled checks or no listed sources | Check open arms and loading. Repeat under load. Zero deliveries alone cannot identify a bottleneck. |

**Before buying hardware**, compare the mix of items delivered with the order. In a [mixed factory run](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8113617715), one minute after a blockage produced no more tracks. A separate track rule on the same arm delivered 80 in the repeat. The total transfer allowance stayed the same. **Supply** combines item types delivered to the selected rule by the listed sources, so check individual products in the receiving inventory.

**Coverage.** The panel follows up to 16 eligible item extraction rules in the current section and on earlier conduits along the path to it. It excludes extraction from the selected machine itself. The count can miss side branches, clipped rules, untracked blocks and other routes outside that view. A partial result always describes the listed sources only. Changing permissions, replacing a machine, losing the link or a slow refresh can end a reading. Check the refreshed location and open **Supply** again. If the server is busy, wait and choose **Again**.

[Two-viewer walkthrough and measured examples](../evidence/machine-33-232/supply.md) · [How the counters work](../evidence/conduit-observation-638/README.md)

## Original design and API review

The sections below describe the proposed stages. Source references are relative to [77588aa](https://github.com/zekenaulty/Coppermine/tree/77588aa4de83a607f0c9b416a8b8cec015a6dd25).

**First useful release.** Open **Station → Item sides** on a placed Project Table or Advanced Refinery. Selecting a connected neighbor enables **Explore**. The station stays pinned, an arrow shows its selected world face, and the first segment is selected. The explorer opens read-only on that branch. Inspecting a different resource keeps the camera and selection. If the selected machine has no such port, explain that in place. **Back** restores the station task, face and page. A belt or companion gets no world view. An unrelated adjacent inventory stays in the existing local inspector.

## What the installed APIs actually offer

I inspected the archives from the pack's mod cache. These are reproducible checks against the binaries we ship, independent of API changes on upstream main.

| Artifact | SHA-256 |
| --- | --- |
| create-1.21.1-6.0.10.jar | `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a` |
| META-INF/jarjar/ponder-neoforge-1.0.82+mc1.21.1.jar | `0cf4611ad853042b689ac386184c5bbe02950efcffddb49e5f604e82baddb0dc` |

From the mod cache, using JDK 21 and a disposable output directory, run the following.

```sh
c=create-1.21.1-6.0.10.jar
p=$(mktemp -d)/ponder.jar
unzip -p "$c" META-INF/jarjar/ponder-neoforge-1.0.82+mc1.21.1.jar > "$p"
sha256sum "$c" "$p"
unzip -p "$c" LICENSE.md_create-1.21.1
unzip -p "$p" LICENSE_Ponder
javap -protected -classpath "$p" net.createmod.ponder.api.scene.SceneBuilder \
 net.createmod.ponder.api.level.PonderLevel net.createmod.ponder.foundation.PonderScene \
 net.createmod.ponder.foundation.ui.PonderUI
```

- [Ponder](https://github.com/Creators-of-Create/Ponder) exposes `SceneBuilder.world()`, `overlay()`, `addInstruction`, `scaleSceneView` and `rotateCameraY`. These are a good fit for a scripted introduction. `PonderLevel(BlockPos, Level)` provides masking, block mutation, restoration, particles and entity rendering. Feeding player-selected world NBT into it would expose unrelated state and run arbitrary render paths.
- `foundation.PonderScene` takes storyboard metadata and exposes time, reset and scene rendering. Its `rayTraceScene` returns an item and position, insufficient for a face plus port rule. `foundation.ui.PonderUI` has a protected list-of-scenes constructor and protected rendering hooks. Building gameplay interaction around these internals would couple our lifecycle to playback and the current version.
- The nested `LICENSE_Ponder` says MIT, copyright 2022 The Create Team. Retain its notice and permission text if incorporating substantial code. [Create](https://github.com/Creators-of-Create/Create)'s bundled license distinguishes MIT code and all-rights-reserved assets. Use the installed game's model dispatcher and Coppermine artwork. Do not redistribute Create art, storyboards or a second Ponder jar.
- **Recommendation** — copy the interaction vocabulary of orbit, cutaway and focus. Implement a Coppermine viewport inside a station screen. Keep Ponder optional for an authored tutorial. Keep all client rendering classes behind the client boundary. No fake server level, local block simulation, replay clock or world writes.

## Reuse and limits

| Source | Consequence |
| --- | --- |
| [StationNeighbourView](../../coppermine/src/main/java/dev/zythis/coppermine/client/StationNeighbourView.java) and [ConduitScene](../../coppermine/src/main/java/dev/zythis/coppermine/client/ConduitScene.java) | Preserve #159's six direct-transfer tiles. Gold means to the block, mint means from it. Their pulses show intent. Reuse miniature rendering, axis projection and local ray tests. A single rotated unit cube needs a depth-sorted broad phase for many blocks. |
| [ConduitFacade](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitFacade.java) and [ConduitFacadeModel](../../coppermine/src/main/java/dev/zythis/coppermine/client/ConduitFacadeModel.java) | Respect covers by default. An authorized **Show inside** toggle changes only this projection. Never turn on global clear casing. [ConduitVisualization](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitVisualization.java)'s revision orders appearance changes and cannot prove reachability. |
| [ConduitRoutes](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitRoutes.java) and [ConduitTransfer](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitTransfer.java) | Item/fluid receiver search has a 256-node bound, remote peers, excluded positions, channel matching and target-specific rules. Its filtered receivers and single parent path omit branches and loops. Inspect actual adjacency before filtering. Treat the physical exit, neighboring position and target capability face as separate fields. |
| [ConduitTraffic](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitTraffic.java) | Samples positive committed item movements, suppresses discontinuous paths and limits viewers by range and chunk tracking. Caps include 8 events/tick, 48/second and 24/player/second. Use only observed, permitted, in-snapshot segments. Never widen recipients. A missing sample says nothing about throughput. |
| [StationChannels](../../coppermine/src/main/java/dev/zythis/coppermine/StationChannels.java), [StationSignals](../../coppermine/src/main/java/dev/zythis/coppermine/StationSignals.java) and [StationChannelsMenu](../../coppermine/src/main/java/dev/zythis/coppermine/StationChannelsMenu.java) | #212/#213 already have a station authority, labels and controls. Navigate to that screen to operate controls. Preserve face isolation and own-source exclusion. A refinery's channels live on its embedded table. |
| [ConduitMenu](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitMenu.java) and [ConduitClipboard](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitClipboard.java) | Local menu requires reach, identity and player access. Paste supports preview and rotation. Its neighbor predicate guards extra rules, yet a primary port can still change. Non-primary rules for domains other than items/fluids can be skipped. Remote authorization must cover **every actual change**, including clearing an old extra rule. |

## The scene contract

1. On the server thread open a session for the current player, menu, dimension, exact placed host, selected station face and domain. Validate the live table, distance, lock, permission and physical connection. Require a loaded, open, permitted first neighbor. Record actual world directions and the host facing. Convert station-relative faces with [MachineItemSides](../../coppermine/src/main/java/dev/zythis/coppermine/MachineItemSides.java). Facing north means the player looking at its front sees east to their left.
2. Start at the adjacent segment. Never join branches by traversing **through** the station. Visit each loaded authorized node once per domain and enumerate each real edge even at a previously visited node. Test both ends, use current domain predicates, and retain exit and ingress directions. Record endpoint machines as leaves unless they explicitly carry that domain. Do not probe arbitrary inventories for context. Offer one ring of permitted, tracked, non-air neighbors as optional inert silhouettes within the same budget.
3. Check build height, border and chunk presence before every state, entity or capability lookup. Never request a chunk ticket. Stop opaque at denied positions without disclosing type, route or distance beyond. Distinguish a permitted unloaded boundary, an uninspectable boundary and an exhausted budget. Group reciprocal, loaded [RemotePair](../../coppermine/src/main/java/dev/zythis/coppermine/RemotePair.java) ends as separate islands with a jump badge. Verify access at both ends. Omit a peer outside the visibility policy, including its coordinates. Do not draw an invented line of physical blocks.
4. Return a per-viewer dictionary of short session node IDs and safe model states, relative positions per island, typed edges, visible ports, boundary flags, generation and sample tick. Use allowlisted state properties and bounded plain text. Exclude block entity tags, inventory contents, private labels, full filter components and arbitrary item data. Publish selected-face detail separately after validation. Send filter mode, sample count, stock limit and permitted item/fluid names, using a generic exact-match badge for private component data. No capabilities or authoritative route registry live on the client.
5. Render from the immutable snapshot. Cache static baked geometry by model state, neighbor mask and resource reload generation. Use a silhouette and label for invisible, dynamic-only or unsupported models. Clip to a scissor, flush before and after, restore pose, depth and lighting. No remote block entity renderer receives a real or synthetic ticking entity. Show isolated machines at their actual positions, simplify straight spans into selectable runs, preserve junctions, boundaries, selected endpoints and jumps. A run expands to its member handles on focus.
6. Zoom around the cursor with wheel, pan by dragging, orbit by secondary drag or quarter-turn buttons, and focus by double-click or **F**. **Home** fits the branch. Invert the same orthographic view and projection used for rendering. Test nearest positive ray hit against visible pick boxes with deterministic tie-breaking. Intersect a local face only after selecting the block. A six-direction strip lets players choose hidden faces without clicking through geometry. Rotation never transforms saved settings. Keep an axis compass, filters and selection visible. Provide keyboard traversal, button zoom and a list fallback. On small screens replace inspector sidebars with a details sheet.

### Evidence shown per layer

| Layer | Solid evidence and permitted inference |
| --- | --- |
| Items and fluids | Show configured arrows, actual target face, independent rule numbers, channel names and direction-specific filter summary. Separate committed item samples from configured flow. Show fluid identity and recent activity only if exposed by [the segment](../../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitEntity.java). Do not convert brightness into mB/t. |
| FE | Follow [FeNetwork](../../coppermine/src/main/java/dev/zythis/coppermine/FeNetwork.java)'s carrier, wire intersection and sided endpoint rules. Its 2,048-carrier budget does not raise the viewer budget. Show active connections and recent delivery evidence. A power sample on a network does not prove delivery at one consumer. |
| Heat | Use [SolarThermalNetwork.thermallyLinked](../../coppermine/src/main/java/dev/zythis/coppermine/SolarThermalNetwork.java) on both sides. Show existing network summaries with scope and age. Never attribute pooled heat to one path. |
| Redstone | Use [ConduitRedstone](../../coppermine/src/main/java/dev/zythis/coppermine/ConduitRedstone.java) membership, including paired ends and wire channel acceptance. Show face + dye with separate local drive, strongest external observation, network level and linked status. Distinguish a disconnected face from linked zero. Same dye on isolated faces never implies a bridge. |
| Mechanical | Pending #223. Only show verified native shaft edges and reported signed RPM, axis, stress and overload. Omit dye controls. A turning extractor cog does not prove kinetic connectivity. Never infer power from a visible neighboring shaft. |

**Suggested starting caps for profiling**, independent of production limits. Allow one session/player with a 20-tick heartbeat and 100-tick expiry. Scan at most 32 nodes or 192 face probes per session/tick, 256 nodes and 512 edges per snapshot including context, 128 nodes/tick globally with fair rotation and a measured time budget. Stop before admitting the next excess node, edge or byte. Keep queued work bounded, drop superseded requests, and expose a partial result. Limit a snapshot to 64 KiB encoded and 16 KiB per part, with bounded counts checked before allocation. Apply only complete matching generations, discard out-of-order deltas and request a throttled refresh after a gap. Coalesce telemetry to at most one 4 KiB delta per viewer per ten ticks. Deltas do not extend edit validity. Target at most 96 detailed models, with remaining runs and machines drawn as simple geometry. Sample actual frame and tick costs before setting release defaults.

## Separate gate for remote edits

Opening the explorer cannot grant arbitrary remote block menus. Keep the existing local reach requirement. Factor common port mutations out of the local menu into a server operation with two distinct callers. The remote caller proves station reach and a live authorized route. Only explicitly supported conduit operations should be reachable. A generic external machine stays inspect-only. A projected machine face configures **the conduit rule accessing it**. A true machine-side edit needs its own validated adapter.

- Keep an opaque session nonce, topology generation, target incarnation and per-target configuration revision. None of these exists as a complete contract in the pinned build. Include closures, peer changes, attachment, host rotation, replacement and chunk unload in invalidation. Recheck visited state before finishing a multi-tick scan. Refresh at a bounded interval for missed events. Never accept an old view just because the block ID still matches.
- Accept a typed operation with menu ID, session nonce, request ID, expected revisions, node handle, arm, target face, domain, rule and bounded value. No client position, NBT or supplied route. Allow one outstanding request and retain a bounded replay result per session. A duplicate returns the prior result. Reject old sequence numbers even after cache eviction.
- On commit, check server player, active menu and exact placed station, alive, non-spectator, empty cursor, station reach, lock, dimension, host facing and revisions. Revalidate a server-held path including all hops and both sides of each edit. Use [Copperline.canUse](../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java) for read permission plus host restrictions, and [IntegrationContent.mayModify](../../coppermine/src/main/java/dev/zythis/coppermine/IntegrationContent.java) and any machine owner policy for every mutated position and affected face neighbor. Cap commit paths at 64 hops. Longer or unverifiable paths stay read-only. Reject a changed path and refresh rather than searching indefinitely.
- For clipboard operations read the actual held Omni-Tool and its clip server-side. Default to **this face + this domain**. Preview a subset of the original scope with changed, cleared and skipped rule counts. Narrow the server copy before calling paste. Validate all transformed targets and reject unsupported replacement semantics, especially FE and signal extras. Any denied arm blocks the selected operation. Recheck tool, clip, revisions and targets at confirmation. Apply a validated plan atomically on the level thread, invalidate caches through the normal mutation path, and send a new snapshot. Cancel or conflict changes nothing. Never copy stock, cursor position, peer links, covers or machine contents.

## Acceptance sequence

| Gate | Test and required evidence |
| --- | --- |
| Owner review here | Approve the read-only scope, visibility beyond tracked chunks, supported adapters and starting budgets. Default to tracked chunks and authorized faces only. |
| Local read-only viewport | Native client on a dedicated server, table and refinery, both compact and wide GUI. Verify six face picks after camera turns, covered and asymmetric machines, zoom anchor, keyboard navigation, focus, reset and return. Compare F3 positions. Include screenshots. |
| Loaded network and overlays | GameTests with split loops, closed arms, remote peers, mixed domains, aliased station channels and unloaded boundaries. Assert visited sets, no new tickets, bounded work, partial status, privacy and samples only after committed transfers. Profile 1, 96, 256 and 2,048 segments and multiple viewers. Record p95 server time, client frame time and bytes per viewer. |
| Edit prototype after explicit approval | Two players edit one rule. Exactly one commit wins. Reuse stale IDs after replacement, change team rights, rotate, close a mid-path arm, remove a peer, unload, pack the host and disconnect during paste. Compare all ports and inventories before/after. Test rejected oversized packets before allocation. Verify local editing still requires proximity. |

The binary audit establishes only API and license facts. [StationExplorerGameTests](../../coppermine/src/testmod/java/dev/zythis/coppermine/StationExplorerGameTests.java) covers the first view’s server and camera behavior. The full acceptance sequence also requires a dedicated server and client.
