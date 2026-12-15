# Conduit controls and casing verification

[Player guide](../../conduits.md) · [Issue #99](https://github.com/zekenaulty/Coppermine/issues/99)

## Native client

Minecraft 1.21.1 and NeoForge 21.1.268 ran in an integrated client with software rendering. The optional review world and the camera and inventory setup commands belong to the test profile. The controls were exercised with mouse and keyboard input.

![Conduit controls showing both directions and a three-item filter](menu.png)

The [compact screen](compact.png) keeps the FTB sidebar clear of the face buttons. The [fluid](fluids.png), [energy](energy.png) and [signal](signal.png) views use the same controls. Across ten [screen observations](ui.json) at 640×400, 427×267 and 320×240 GUI units, the visible controls stayed in bounds and clear of one another and all 36 palette slots. Client and server agreed on port data. Inventory stacks stayed unchanged and the cursor remained empty. Samples included a diamond and iron ingot copied from inventory, an oak log dragged from JEI, and a water bucket supplying 1,000 mB. Closing and reopening the west face removed and restored its connection.

## Movement and conservation

![Clear casing with moving ingots](clearA.png)

[Second frame](clearB.png) · [Return to copper](copperAgain.png) · [Server inventory counts and client traces](motion.json)

Shift-use with the Create Wrench switched all 13 segments to clear. Shift-use with the Omni Tool restored copper. The source and two receivers held a total of 1,728 ingots at each observation. The client showed two traces in each clear frame and zero in the copper frames. A saved 13-segment network also retained its setting across a client restart. These checks cover correctness in the test world. Multiplayer load and frame rates on other hardware remain unmeasured.

## Regression and build

All 21 [selected native GameTests](tests.json) passed in a fresh disposable world. Use a distinct plot for each case. The solar fixture expands an elevated array beyond the test room and reusing its plot can affect the starting heat. The traffic test uses separate callbacks for each batch because GameTestInfo schedules callbacks by object identity. The four batches delivered 36 items in addition to two earlier transfers and respected the 24-sample viewer budget.

The ordinary release build used `bash gradlew -Pdemo -PcopperRelease build --offline` with the pinned dependencies available locally. [Archive inspection](release.json) matched all 1,131 production classes to the native build byte for byte, checked the five changed resources, verified ZIP integrity and found no test classes or test resources.
