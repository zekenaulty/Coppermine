# Moving the workshop

## Connected survival check

The test used a private Minecraft 1.21.1 client, NeoForge 21.1.268 and a disposable survival world with commands disabled. One Project Table and one Integrated Kiln were placed for the test. Each started with an installed expansion and a named stack outside the first page of its inventory. The fixture staged the starting contents and positioned the avatar. The normal client mining, pickup, placement, container and crouch-use paths handled the move.

The player had no operator permissions. The release JAR was Copperline 0.10.0, SHA-256 `7b210874de1bc3e75e0ca187083a6cbfb07beaa6efb4b968ad1369d3cb002de0`.

| Survival action | Project Table | Integrated Kiln |
|---|---|---|
| Crouch-use with an empty hand while only a hidden page held stock | Refused. The pin, drawer and stock stayed in place. | Refused. The port setting, liner and stock stayed in place. |
| Mine and collect | An iron axe produced one packed table. | An iron pickaxe produced one packed kiln. |
| Place at a new location | The plank pattern remained pinned and the fitted drawer still provided 54 slots. | The liner still provided 59 slots per bay. The top port remained Off. |
| Retrieve the original stock through the menu | All seven named iron nuggets remained in slot 28 on drawer page two. | All three named copper ingots remained in output slot 59 on page three. |
| Crouch-use with an empty main hand and polished blackstone in the offhand after unloading | Placed the blackstone against the table. The drawer and pin stayed in place. | Placed the blackstone against the kiln. The liner and top port setting stayed in place. |
| Crouch-use with both hands empty after unloading | Returned one Barrel Drawer, removed the pin and restored the 27-slot drawer. | Returned one Kiln Liner, restored 32-slot bays and set the top port back to Intake. |

Each packed item had a maximum stack size of one. Neither break scattered loose contents or upgrades. Both inventory tooltips displayed the gold line **Packed · Place to restore your workshop.** Jade identified the relocated blocks in the world. A second reset produced no extra fittings. The kiln was idle for this client check.

![Packed Project Table tooltip on the survival inventory screen](packed-project-table.png)

[Packed kiln tooltip](packed-kiln.png) · [Jade on the relocated kiln](relocated-kiln.png) · [Recorded client and server results](packed-workshops-receipt.txt)

## Dedicated server coverage

The server tests also moved a hot kiln, verified all four furnace timers stayed unchanged in the player's inventory, resumed its interrupted smelt and paid the correct XP once. A fully expanded Project Table retained the item in its last physical slot, named fittings, a component-bearing Create item, the lock and the exact pinned pattern. An open menu and an automation connection to the old block could no longer take items after it was mined, including after a replacement was placed at the original coordinates.

The final regression passed all 51 tests in both the existing GameTest world and a fresh one. In an intermediate run, three quest commission fixtures reported a network codec error while setting up simulated players. The packing tests passed in that run as well. The connected survival client and packaged server checks used independent worlds.
