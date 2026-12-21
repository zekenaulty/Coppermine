# Transfer and Request on the workbench

[Issue #376, playtest follow-up](https://github.com/zekenaulty/Coppermine/issues/376#issuecomment-7922685647) · [How to reach Request](../../workshop-production.md#request-items-from-the-workbench)

## Transfer alignment

The Project Table and Work Belt gained an eight-pixel scrollbar gutter. Both menus still positioned the real slot at x = 186 while their screens drew it at x = 194. The table also painted the slot a second time. The menu, inventory and screen now use the same width. The shared card draws one slot and uses its native coordinates for the empty-slot tooltip and mouse handling.

| Screen and GUI scale | Before | After |
| --- | --- | --- |
| Level 4 Project Table, 2 | [Empty](before-2.png) · [Occupied](before-occupied-2.png) | [Empty](after-2.png) · [Occupied](after-occupied-2.png) |
| Level 4 Project Table, 3 | [Empty](before-3.png) · [Occupied](before-occupied-3.png) | [Empty](after-3.png) · [Occupied](after-occupied-3.png) |
| Work Belt, 3 | [Occupied](before-belt.png) | [Occupied](after-belt.png) |

The slot and its bevel cover 18 × 18 GUI pixels. The table showed **Supplies** throughout. These mouse checks use physical screen pixels at 1440 × 900.

| Scale | Slot bounds, inclusive | Click just outside kept the carrier on the cursor | Click on the corner inserted it |
| --- | --- | --- | --- |
| 2 | x 894–929, y 252–287 | (930, 270) | (894, 252) |
| 3 | x 981–1034, y 153–206 | (980, 180) | (1034, 206) |

At scale 3 the empty-slot tooltip was absent at (980, 180) and [appeared at (981, 180)](after-hover-3.png). At both scales, inserting a packed table left the station's three iron ingots untouched. Clicking **Transfer** in **Import** mode [added 17 copper ingots](after-import-2.png) and left the carrier in its slot. At scale 2, switching to **Export** and clicking **Transfer** moved all 20 ingots into the carrier. Importing again restored exactly 17 copper and three iron. The Work Belt also imported 17 copper at scale 3.

## Request and delivery

1. An Advanced Refinery with a Workshop Coordinator [showed Supplies without crew](request-first.png). Adding a Press Golem facing the refinery with a motor behind it at 128 RPM [revealed Request](request-crew.png) on the open workbench. Opening Filters hid the target until Done. Picking up a carrier disabled the target until the cursor cleared.
2. Clicking **Request** opened the request view. Dragging **Iron Sheet** from JEI into its outlined square produced a ready plan. Returning to the station and [dragging onto the Request button](request-button-drag.png) also opened a preselected Iron Sheet plan.
3. In a repeat run, [Import moved 17 copper with Request visible](request-with-import.png). With three iron ingots, [five sheets needed two more ingots](request-short.png). Clicking the disabled button queued nothing. The [three-sheet plan](request-ready.png) consumed nothing during preview. Submitting once [queued one finite order](request-queued.png).
4. Both runs spent three iron ingots and [delivered three Iron Sheets](request-fulfilled.png). The server's order count returned to zero. The unrelated 17 copper remained in the second run. Removing the only Press and its motor [restored Supplies](request-crew-removed.png) without closing the workbench.

The existing Request gates worked throughout. No separate request or fulfillment defect was reproduced.

## Verification scope

- Native Minecraft 1.21.1 screenshots, NeoForge 21.1.268, Java 21, JEI, integrated server, 1440 × 900. Before revision `46c592fd`. After verification used the `demo/` Git tree `76dca00ac5469719e815649e20aa4d3d54917d5d`.
- Ran `bash gradlew --offline --max-workers=2 --project-cache-dir .gradle/industrial -Pdemo -PcopperTests runClient` twice with a disposable copy of Station Inventory Review. A temporary test fixture set up the level, stock and machines, changed GUI scale, recorded server state and took screenshots. Mouse and keyboard input exercised the actual widgets and JEI. The fixture is excluded from the commit.
- Both `-Pdemo` and `-Pdemo -PcopperTests` passed `compileJava processResources` after removing the fixture. The extended GameTests cover alignment with the worn gear column and loss of the last crew member. Their execution belongs to the PR's GitHub Actions run. Dedicated multiplayer and belt-mounted requests were outside this client check.
