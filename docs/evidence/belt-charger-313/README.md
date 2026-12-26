# Winding a Spring Cell in Survival

The client and dedicated server ran local candidate `2806a8a3759e` with release jar SHA-256 `fbc78e6ee6d00c7d04d658e039576f9a01b107c6277307ecc43cd1168514cfe0`. This disposable Normal-profile flat world used Minecraft 1.21.1, NeoForge 21.1.268 and Curios. The later lock and drawer-cache changes are covered separately by [the GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/BeltChargerGameTests.java).

## Setup

1. Supply a Project Table, an unfitted Work Belt in the offhand, a Belt Charger in the main hand, an empty Spring Cell in the next hotbar slot and a base Battery with 100,000 FE. Crouch-use the Project Table. The fitting disappeared and the offhand belt gained an empty charger with zero switches and reserve.
2. For the worn trial, use the Curios command to equip a separate belt with that same empty charger state. Clear the offhand and give the player a Belt Terminal in the first hotbar slot. The two steps test fitting and charging separately. The test did not move the original belt through the Curios UI.
3. Use the terminal and click **Charger**. Pick up the Battery, insert it and increase the reserve once. Select **Wind**, **Hands** and turn the charger on. With the terminal in hand, [the other hotbar slot stayed empty of charge](on.png).
4. Close the panel and belt, select the Spring Cell and press **E** to reopen the belt. [The panel identified Hands](charging.png). Also enable **Hotbar** partway through. On the server, bracket each player inventory read with world time reads and retain samples with matching game ticks. Compare the Battery’s StoredEnergy in the worn belt with the Spring Cell’s DriveCharge.

## Observations

All [175 same-tick samples](winding.tsv) balanced exactly. **Stored FE + 4 × drive units = 100,000** throughout. The 161 intermediate samples all fit eight drive units per tick from a zero at world tick 9,185. The selected slot continued at that same rate with both switches enabled. At tick 12,181 the cell held 23,968 units and the Battery held 4,128 FE. At tick 12,187 the cell held 24,000 units and the Battery held 4,000 FE. This brackets the last payment and is consistent with 3,000 paid ticks. The last server sample averaged 29.6 ms per tick.

At tick 12,292 a fresh empty cell in the enabled hotbar and an empty Rotor Harness in the disabled Curios back slot left the Battery at its [4,000 FE reserve](reserve.png). The selected cell remained full.

## Restart and second target

Disconnect, stop the dedicated server cleanly, launch the same build on the saved world and rejoin. At world tick 13,260 the belt retained Power, Wind, Hands, Hotbar and the 4,000 FE reserve. The first cell held 24,000 units, the spare and harness were empty and the belt retained its identity. Clicking Eject and placing the Battery into the first main inventory slot returned one Battery with exactly 4,000 FE.

Reinsert it, turn off Hotbar, enable Curios and reduce the reserve to zero. The full selected cell had no room. The empty spare stayed untouched. The back slot was the only eligible recipient.

| Observation | Battery FE | Rotor Harness units | Unspent FE + four times units |
|---|---:|---:|---:|
| Before lowering reserve | 4,000 | 0 | 4,000 |
| During charging | 992 | 752 | 4,000 |
| Final | 0 | 1,000 | 4,000 |

The Battery item stayed installed when empty. The client disconnected and both processes stopped cleanly. This trial exercised one real player with Curios. The no-Curios chest fallback, two-player behavior, protected drawers and a generic FE tool were outside this live run.

## Separate run without Curios

Both processes launched with `-PcopperNoCurios` on [980ef15a](https://github.com/zekenaulty/Coppermine/commit/980ef15a9549e3dafab4353058653da55a83ddec), SHA-256 `9eb25b017d05a0f66b77c0517b7ded49f5678748cbe1a8e9f211812a3ba0b363`. In a fresh Survival world the player moved a prepared belt from the hotbar into the vanilla chest slot with the mouse. Hands and Wind were enabled. Selecting an empty Spring Cell took 4,320 FE down to the 4,000 reserve and added 80 units. **E** opened [the belt, showing the chest slot and unavailable Curios switch](fallback.png).

For a separate stock test, equip a prepared one-page belt with two empty Spring Cells in one counted group, a 4,032 FE Battery and 4,000 reserve. Enable only Power, Wind and Belt. The server recorded one empty unit in group 0 and one unit with eight drive units in group 1. The Battery retained 4,000 FE. The previously held cell stayed at 80.
