# One arm, several workshop routes

[Decision and scope](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8286719672) · [Initial control](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8287041738)

## What the player does

Hold the current Commissioning Plans. Use the plan on a marked conduit or in air for Connections, including a conduit behind a cover. Apply one outstanding connection at a time. The settings for its authored rules travel together. Skip ready connections. After filing, use Service at the plaque to inspect the job, repair one rule or review a restore of all authored defaults.

To diagnose a port, use the Omni Tool on the conduit. Pick the neighboring **block** on the port map, then **Configure block** (**Faces** in compact mode). Choose the machine face, Items and the numbered rule. Match Take or Send, color and samples. Check the machine's own side settings too. A port can exist while refusing that operation. If an extra active rule shares the arm, check its purpose before moving or disabling it. Service leaves it alone.

## Design check

One `WorkshopRoutes.Target` identifies a physical conduit. Resolve the arm and machine face in the installed orientation. The arm locates the neighbor. The machine face can be any of that neighbor's sides. A second rule can share a face. Use a stable key per conduit, and include all owned addresses in every job, including parked rules. The short `Face(arm, settings)` with ordinary unaddressed settings keeps the touching face and first rule.

For a conduit **above** a kiln, the test drawing uses these entries on one target.

| Arm | Machine face | Rule in the plan | Flow | Channel index | Player swatch |
|---|---|---:|---|---:|---|
| Down | Up | 0 | Send raw iron | 5 | Lime #6 |
| Down | Down | 0 | Take iron ingots | 6 | Pink #7 |

The UI numbers both rules and swatches from one. Both entries above are rule 1 on their respective faces. The cell below the kiln is free. This fixture makes no heat or throughput comparison.

Keep the physical address with the rule when inspecting, staging, saving, matching and repairing. Include the channel when observing a transfer. Learned addresses survive row reordering. A pending menu confirmation needs the original row order too.

## Directed local checks

Use a disposable checkout with the test cache and JDK 21. For the focused reproduction authorized by #971, run from the repository root.

```sh
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  compileJava runGameTestServer \
  -PgameTests=workshop_faces,workshop_plan_return,workshop_connections,workshop_commission,mixing_ledger,mixing_orders,sawmill_orders,conduit_routes,conduit_turns,wash_access,wash_assay,wash_bulk,wash_clock,wash_house,wash_link,wash_orders,wash_permission,wash_service,wash_setup,independent_projects
```

[WorkshopFaceGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/WorkshopFaceGameTests.java) uses staged fixtures and the real server. These checks do not measure unaided discovery.

| Check | Observation |
|---|---|
| Before the change | On `60ed23fbe1c6`, the first three tests from `451c0b15aa5f` failed. Both kiln faces and two rules on one face hit the extra-rule guard. A lone remote Take wrote to the touching intake. |
| After bringing in Wash | On `ccf6a7a2` with the new assertions, the first paste stopped at “Check work station” and two Repair entries described the same rule. The revised tests check both failures through Service data and server actions. |
| Addressing and safety | The three cases pass. A non-null intake used for Take, fuel input offered ore, duplicate address, unowned active rule and competing receiver all refuse. Inspection leaves absent routes unallocated. |
| Persistence | A block entity save and reload retains both rules. A paused copy stays off. Editing its secondary channel invalidates progress. Reordering the same addresses invalidates the indexed confirmation. |
| Paid smelt | One guided paste sets the covered connection and files the plan. After a conduit save and reload the normal scheduler, kiln and shipment observer run the test. With all 27 slots full, one raw iron and one charcoal yield one ingot held in the kiln. No delivery credit accrues. A job change refuses. Freeing slot 7 delivers exactly one there, leaves 26 full stone stacks and clears the pending delivery. A fresh preview and confirmation switch both kiln faces to copper without moving the delivered iron. |
| In flight | A two-copper, one-iron order through a secondary rule fits only the copper. After reloading the conduit, the iron stays paid and bound to the same receiver. Repair, restore and job change must leave the saved pipe untouched. Freeing slot 7 delivers the iron and permits a switch. |
| Refit | A test drawing splits a Pressing House II barrel across two faces. The server actions cover one paste per conduit, reissue after loss, filing, Copper to Gold, permission loss, individual repair, re-paste preserving a working rate, and confirmed restore. An unrelated dormant rule and the cover survive. Two copper ingots return as two Copper Sheets. The next job delivers one Golden Sheet before the repair and one after restore, leaving three available copper ingots untouched. |

The kiln fixture places a test-authored line at local (−1, 8, 6) on an east-facing Blast House III shell. It uses real ore, fuel and firing. The shell’s drive is idle. This does not qualify a production family layout or heat choice. Both fixtures supply their own site and job drawings, call the server actions and confirm after preview. Existing commissioning tests cover live menu requests and stale tickets on installed plans. These checks reload block entities within one process. They do not establish a cold restart or independent discovery.

## What Service shows

[The earlier review](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8289275340) caught a misleading direction. The return rule inherited the whole connection’s “Take ingots” heading. On `2eecdacb` the new heading and outlet context assertions both failed. Repair now leads with the planned action, identifies stored filters as off, and uses the same detail for review and confirmation. The server checks cover both the Take and Send rules.

The disposable client replayed server menus from the two fixtures above. A temporary server hook called `WorkshopService.open` before the first paste, after the channel change and with an extra rule active, saving each returned tag. A temporary client hook passed those tags to the normal `WorkshopServiceScreen` on an isolated title screen. McBotty selected Connections or Repair and paged through the details at 1280 × 720, GUI scales 2 and 3. This checks layout and navigation. No paste, confirmation, locator or network request was driven from that client.

| View | Check |
|---|---|
| Covered kiln, compact [first page](kiln-1.png) and [second page](kiln-2.png) | One connection lists the feed, both faces of the same kiln below and the finished barrel. The outlet repeats the kiln name on page two. |
| [Port map guidance](guidance.png) | Configure block and its compact label Faces both appear. |
| [Ordinary repair](repair.png) and [compact repair](repair-compact.png) | The heading names Golden Sheet and the receiving barrel. Down face rule 2 shows light gray #9 and proposed orange #2. The [whole connection](connection.png) is labeled separately. |
| [Extra rule](conflict.png) | The screen identifies rule 3, keeps the neighbor visible and disables the repair. |
