# Three cold receivers and 3 kJ left

[Operator guide and two replays](../../compact-reactor.md#read-a-service-stop) · [#148](https://github.com/zekenaulty/Coppermine/issues/148#issuecomment-8112129223) · [McBotty](../../../tools/mcbotty/scenarios/reactor_service.py) · [Seven server tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ReactorServiceGameTests.java)

![A waiting cartridge, 64 spent shells and a prompt to clear Spent](spent.png)

## Which trip should I make?

The [original gauges](before.png) reported **Waiting for heat demand** with three cold receivers attached. Now I can tell whether to [bring a spare](fuel.png) or take the shells back. The four slots stay where they were. Both repairs [lit the line](resumed.png).

| Bay | Before | Player action | First ten ticks | After Disable |
| --- | --- | --- | --- | --- |
| [X = 4](fuel.json) | 1 shell, no spare | Shift-click one cartridge into Fuel | Kindled, 2 shells, 11,989,500 J | Cold, same balance |
| [X = 10](spent.json) | 64 shells, 1 spare | Shift-click the shells into inventory | Kindled, 1 shell, 11,989,500 J | Cold, same balance |
| X = 16, control | 1 shell, no spare | Power the east receiver from the east | The other two could spend the last 3,000 J | One completion, no new shell |

One English survival client on a private flat server, seed 681, Normal industry, Peaceful, 1296 × 960 at GUI scale 2. Operator-supplied machines, shells, cartridges, time controls and positioning. All three started with **zero** internal credit and one cartridge to burn. X = 10 had an additional cartridge and 63 shells. The first opening produced a shell in every bay. The operator supplied the replacement for X = 4 separately. The X = 10 inventory check counted all 64 collected shells. One completion, one newly opened cartridge, no spare left in either repaired reactor. The gauge rounds 11,989,500 J up to 11,990 kJ.

* [Original](https://github.com/zekenaulty/Coppermine/commit/5893985fb1bad7d5b60f5539783f07bb0684bb6e) · play JAR SHA-256 `ecea2b3c9451faca7ea605a03768866e7e89b607fc2b531f501896149d99a917`. At 8,880 ticks the three bays had 12,000 J apiece at Kindled. Twenty further ticks left 3,000 J at Smouldering. The next full step could not be paid. The gauges were still waiting under sustained demand.
* [Revised gauges](https://github.com/zekenaulty/Coppermine/commit/03d2290128d5b26d930005f5bfff2ab57a46ff55) · `335291dfbcbfc2d77d4890aa0f0060469c780f91027648b4cf8c9615e89cb5d0`. The second sprint stopped at 8,879 ticks. The first fixture assumed 8,880 and restored normal ticking on the failed time assertion. We let the same machines run, checked all three actual balances and inventories, then took the measurements above. The ledgers measure exact ten-tick windows starting from each verified stall. Use game time to check a sprint.
* [Signal follow-up](https://github.com/zekenaulty/Coppermine/commit/4c4d8c8fed97630df9ebfc928882895eb3cae13e) · play JAR SHA-256 `6c96b81892dbca59d144411c66994e04558fd5e13b639d78506e3d7237511974`. Repeated both repairs from the quick setup in a fresh flat world. The first attempt deliberately opened the Jacket subview. The driver refused before freezing the server or moving an item. On the gauges both ledgers matched the original repairs exactly after subtracting the initial game time. Running on the final paid step has separate server test coverage. Check actual gauge wording and layout visually in the frames.

The follow-up build also showed two other stops with operator-supplied credit. A reactor with six completions, the seventh open and a spare waiting held onto 3,000 J and [asked to clear Bonus](bonus-full.png) when 64 flecks occupied that slot. A fresh base controller with 30,000 J facing 17 active receivers [asked for more heat or fewer loads](limit.png). Their 51 kW minimum exceeded its 48 kW rating. Neither consumed the remaining credit.

## Find the failed route

A fourth rig separated a full destination from a bad channel. This time the operator supplied an existing level-one controller with its seventh cartridge nearly finished. The eighth owes a bonus. These are prepared conditions for a service exercise. No new filters, controls or items are required.

At Y = −60, place the following on an empty patch. All directions refer to the conduit in the center. The barrels face south. The table faces south, so the conduit is on its right.

```text
                 Receiver
      Receiver   Reactor   Receiver
      Table      Conduit   Return
                 Supply
```

First place the machines and barrels. Leave the gap for the conduit.

```mcfunction
setblock 27 -60 -8 coppermine:solar_heat_receiver
setblock 29 -60 -8 coppermine:solar_heat_receiver
setblock 28 -60 -9 coppermine:solar_heat_receiver
setblock 28 -60 -8 coppermine:compact_reactor[facing=south]{Enabled:1b,Completed:6,Cycle:3,Credit:3000,Slot2:{id:"coppermine:spent_verdant_cartridge",count:64}}
setblock 27 -60 -7 coppermine:project_table[facing=south]
setblock 29 -60 -7 minecraft:barrel[facing=south]
setblock 28 -60 -6 minecraft:barrel[facing=south]
```

**Fill the return barrel at (29, −60, −7) with 27 stacks of cobblestone before connecting the conduit.** Otherwise the shells will leave as soon as it connects. Keep the supply barrel empty. Now connect the four paths in one step.

```mcfunction
setblock 28 -60 -7 coppermine:copperline_conduit{Ports:{item:{west:{Insert:1b,InsertChannel:12b},north:{Insert:1b,InsertChannel:5b,Extract:1b,ExtractChannel:4b,RoundRobin:0b},south:{Extract:1b,ExtractChannel:5b},east:{Insert:1b,InsertChannel:4b,InsertFilter:{Items:[{id:"coppermine:spent_verdant_cartridge",count:1,Slot:0b},{id:"coppermine:uranium_fleck",count:1,Slot:1b}]}}}}}
```

1. Put one Verdant Cartridge in the supply barrel through its inventory. The spare reached Fuel over lime. With matching yellow returns and a full barrel, 64 shells and 3,000 J stayed in the reactor.
2. Open the table with an empty cursor. Use **Station → More… → Item sides** if needed, then **Right E → Explore**. The north face extracts on yellow. On **E** use **Edit → To → − → Apply** to switch the return to light blue. Take three stacks out of the barrel. Wait at least 40 ticks. Space alone did nothing. The same spare, shells and 3,000 J remained.
3. Go back to the table and [restore yellow](restore.png) with **E → Edit → To → + → Apply**. Use the buttons beside the color, away from the zoom controls. Only the active destination color changed. Check speed and filters at the physical port.
4. The [server readings](explorer.json) start immediately before Apply. Ten ticks later, 64 shells were in the barrel. Ten more ticks opened cartridge eight with 12,589,500 J left. Ten more delivered the new shell and bonus. The [player saw 65 shells and one fleck](return.png). The other 24 stacks stayed in place. The north and south item channels and both entries in the filter survived the edit.

The controller spent 13,500 J per paid step after the repair. We resumed the clock before visiting the barrel. Disabling later left 11,455,500 J and seven completions. The conduit schedule can shift the first transfer relative to the heat step. Check the order of events, the fuel debit and the inventory totals. The [Explorer guide](../../factory/network-explorer.md) covers the limits of connected editing.

## Repeat with shared extraction scheduling

On [4a7aa13b](https://github.com/zekenaulty/Coppermine/commit/4a7aa13b5060e154b16d9aea2e2d7e5c276b5ba8), apply the changes from [the service branch](https://github.com/zekenaulty/Coppermine/compare/8e9125e3...69f7d63aaf7ca13c3df4e05cf3bf7751e3bbf5b4) to `CompactReactorEntity.java`, `SolarThermalNetwork.java` and `en_us.json`. That disposable pairing included [the shared arm scheduler](https://github.com/zekenaulty/Coppermine/pull/685). The offline client and server used the same JAR, SHA-256 `74225fddd14c4f9663ac5a7817affbc59ef7da259286a14b0665072bb01e053d`. Fresh Normal flat server, seed 681, one survival player and the same staged barrels, three receivers and 3,000 J fixture as above.

The spare moved over lime. The reactor kept it and all 64 shells with a full return. Freeing three slots on light blue still left the reactor stopped. After restoring yellow in Explorer, [the second log](explorer-pair.json) showed the first 64 shells by +20 ticks, 12,589,500 J and seven completions by +30, then [65 shells and one fleck](return-pair.png) by +40. At +70, 12,535,500 J remained with the same payout. All 24 untouched stacks, both filter entries and the other routes survived.

These are ten-tick samples. The second run held the starting balance for one more sample. Every subsequent sample agreed with the first log one interval earlier. The different clock phases prevent attributing this delay to the scheduler alone.
