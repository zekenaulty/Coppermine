# Compact Reactor

The Compact Reactor is the first playable step of [#148](https://github.com/zekenaulty/Coppermine/issues/148). It supplies the same heat network as a Solar Thermal Panel. Pick one to keep an underground foundry running, or add one to cover a panel array at night.

## First light

1. Mine natural emerald ore with a suitable pickaxe, without Silk Touch. The ordinary ore gives one Uranium Fleck and the deepslate variant gives four. Placed ore, creative mining and fake players do not earn flecks. For a steady supply, sift gravel with a Diamond or Netherite Mesh. The extra roll is 2% per recipe. JEI shows it alongside the other products.
2. Craft a Compact Reactor from four sturdy sheets, two electron tubes, a brass casing, a precision mechanism and a diamond. A new Verdant Cartridge takes four flecks, two brass sheets and one amethyst shard. Check JEI for both patterns.
3. Connect a Solar Heat Receiver, an Insulated Thermal Cell or a Coppermine Conduit to any face. A receiver heats the work above it. Use its wrench limit to save fuel when the work needs less heat. An unpaused receiver draws its set heat even when the basin is empty.
4. Open the window, put cartridges in **Fuel** and click **Enable**. The glass lights when heat flows. The orange gauge shows delivery and the green gauge shows fuel left in the open cartridge. **Waiting for heat demand** means no additional heat can be sent. Try an empty cell or another receiver.
5. Remove shells from **Spent**. Recycling a shell takes two flecks and one amethyst shard. Route cartridges in and shells and bonus flecks out with hoppers or item conduits on any side. Fit an optional Cog Core by hand. Clear product slots when full so the next cartridge can open.
6. Click **Disable** to stop. A redstone signal pauses an enabled reactor. Removing that signal releases the pause. A comparator reads 15 during delivery and 0 at rest. Mined reactors retain supplies, fitted core, fuel and mastery. They return disabled when placed. A normal world reload preserves the local switch and checks power again.

If part of the line unloads, the controller can stop delivering heat while its comparator is asleep. That reader can still store 15 on disk. When its chunk can tick again, a connected comparator checks the current output. You can read the controller directly or through one solid block. A comparator that has been turned away or separated by a gap no longer reads that controller. An observer pulses on a change to the controller block. Use a comparator for a sustained running signal.

See the [shutdown and restart checks](evidence/reactor-signals-148/) for timing and limits at a chunk boundary.

## Read a service stop

An enabled reactor can have fuel left and still need help. At the lowest setting each receiver needs 1,500 J every half second. Three receivers need at least 4,500 J together. With only 3,000 J left in the open cartridge and no other heat, all three go cold. The fuel stays in the reactor. Pause one receiver to finish the cartridge on the other two, or service the line.

| Gauges | What to check |
| --- | --- |
| Load a cartridge | Put a spare in **Fuel** or follow the supply barrel's route. Check Spent and Bonus again once a spare arrives. |
| Clear the Spent slot | Collect the shells or make room at the return. Check that its filter accepts spent cartridges. |
| Clear the Bonus slot | This opening owes a Uranium Fleck. Make room for flecks on the same route or collect them separately. A full Bonus slot is harmless between returns. |
| Add heat or pause a load | Even the offered heat cannot run the whole line at its lowest setting. Stop a receiver or connect another source. |
| Waiting for heat demand | The last settlement needed no heat from this reactor. Check for paused receivers, a full cell or another source doing the work. |

A stop or an incomplete fitted jacket takes priority. Clear it before checking the service message. The gauges round remaining fuel up to whole kJ. The network spends the exact credit. A smaller load or a cell with room can still use it. The next cartridge covers only the difference. With three unrestricted receivers back at Kindled, one step takes 13,500 J. Starting at 3,000 J and opening one ordinary cartridge leaves 11,989,500 J.

For an automatic return, give the supply and products separate item channels. The fuel line should only carry Verdant Cartridges. Let the return accept both Spent Verdant Cartridges and Uranium Flecks. Leave room for both in your barrel. From a Project Table connected to the same conduit, use **Item sides → Explore** to compare the reactor's **From** channel with the barrel's **To** channel. [See the three repair cases and the route](evidence/reactor-service-148/README.md).

## Fit an industrial jacket

When two receivers run hot but a third cools the whole line, keep the reactor and expand sideways. One bank adds 24 kW. Fit either side or both. Leave the front clear for the operator. Move any occupied side connections first, including **Pause**. Try the rear for heat, the top for fuel and the bottom for shell collection. A 3 wide × 3 deep × 3 high service bay allows one rear connection, the two banks, a front aisle and one block above the reactor. Allow extra space for pipe bends and collection underneath.

```text
Facing the controls       left              right
upper row                 Fin       ·       Fin
floor                     Header → Reactor ← Header
```

1. **Disable** the reactor. Check JEI for **Reactor Header** and **Reactor Fin**. Sneak-place the header against a side of the reactor so its wide pipe meets the casing. Place the fin directly on the header.
2. Open **Jacket**. Hover a row for the next position. If it says **Turn Header**, mine that header and sneak-place it against the reactor again. The side names are from the front, regardless of where you stand.
3. Select **Fit left** or **Fit right**. Look for the latch joining the bank to the reactor. Return to **Gauges** and **Enable**. The orange sight glass moves during heat delivery. A full cell stops consumption. Keep connecting loads to the controller.
4. A missing fitted part, sleeping chunk or lost building permission holds the **whole** jacket at the next heat step. The local switch stays set. **Disable before repairs** to avoid a restart when conditions recover. Restore the indicated part, load the area or ask the installer to return. An offline installer can work only on open land. On claimed land an authorized player can disable, free and refit the side.
5. **Free left** or **Free right** forgets the binding and leaves both blocks in the world. Use a pickaxe to reclaim them. Mining the reactor leaves the banks where they stand. Refit after placement. Unfinished credit survives both operations.

### What is the extra heat worth?

Demand model at level zero, no core, no other heat or storage. The solver picks the highest common tier supported by the entire load. Four unrestricted receivers on a 72 kW reactor settle at Kindled, 4 × 9 kW. Pause or disconnect one to restore Seething on the other three. Even a Smouldering cap still draws 3 kW. Fit a second bank for all four.

| Installation | Rating | Seething receivers | One cartridge at full rating |
| --- | ---: | ---: | ---: |
| Existing compact | 48 kW | 2 | 250 s |
| One side | 72 kW | 3 | 166⅔ s |
| Both sides | 96 kW | 4 | 125 s |
| Two separate compacts | 96 kW | 4 | 250 s for two cartridges |
| Four separate compacts | 192 kW | 8 | 250 s for four cartridges |

Each bank costs two sturdy sheets, two fluid pipes, a brass casing, an electron tube, four copper sheets, two iron sheets, two iron bars and a copper block. Both sides save the second mechanism and diamond at the cost of extra plumbing materials, floor space and a shared stop. There is **no fuel payback** per joule. At equal load, fresh cartridges still yield 12,000 kJ each. The benefit is an extra receiver per bank and one supply line to service. For a narrow room an Industrial Cog Core adds 48 kW in the existing block. For sustained high demand with room for a hearth, compare its continuous free supply before buying fuel. All four profiles use the same optional recipes and existing Quarryworks hint. No task or reward is needed.

## Wiring a remote stop

1. Connect a Coppermine Conduit to the reactor. Leave the conduit side facing the reactor open. The same connection can carry heat.
2. Put a Channel Switch on the conduit network. Set that switch's conduit port to **From block**. Choose red on the switch.
3. Open **Channels** on the reactor. Select the face touching the conduit, then the red square. Click the signal button until it reads **In · Pause**. A green bar marks a linked face. Name the square if desired.
4. Use **‹ Reactor** and **Enable**. With demand and fuel available, the reactor heats while the switch is off. Flip it on to pause. A Channel Button provides a one-second stop. **Disable** always wins. No channel can arm the reactor.

The reactor keeps its ordinary block redstone stop even when **Pause** has a binding. If the selected face loses its adjacent conduit, the display says **Reconnect pause conduit**. Restore that link or clear the binding to resume. A break farther along the line can remove a distant signal while the local conduit remains connected. Use **Disable** before rewiring. Avoid sending a status back as ordinary block power with a **To block** port.

| Signal | Behavior |
| --- | --- |
| Pause | A high external input holds heat and fuel. A missing local link also holds a bound input. |
| Paused | Lights while a stop is asserted, including a missing local link. |
| Running | Lights while the enabled reactor delivers heat. |
| Output held | Lights when a product slot must be cleared before the next available cartridge can open. |

Each output drives 15 or 0 on one face and dye channel. A second conduit network stays isolated, even with the same colour. A reactor never samples its own channel output as a stop. Bindings and labels turn with the front of the block and travel with it. Live levels are sampled again on load. A packed reactor still requires local enabling after placement.

On the last paid step, **Running** stays lit for the delivered heat. **Output held** can light at the same time to warn about the next cartridge. The following cold step turns Running off.

## Balance and accounting

These are first-pass game values. The [energy audit](audits/energy-demand-216.md) measured a 24 kW Seething receiver, 64 kW Master Solar Panel in full sun and a continuous 640 kW Master Solar Hearth. A single base reactor serves two Seething receivers and works without sky access. Solar and hearth output remain free and receive priority. There is no solar crafting prerequisite.

| Resource or upgrade | Effect |
| --- | --- |
| Base cartridge | 12,000 kJ, 250 seconds at 48 kW, 500 seconds for one Seething receiver |
| Four fresh flecks | 200 Diamond Mesh gravel rolls on average before recycling |
| Recycled cartridge | 100 rolls on average before mastery returns |
| Drive / Compound / Precision / Industrial Cog Core | +6 / +12 / +24 / +48 kW while fitted |
| Each four fully used cartridges | One mastery level, +2 kW and +600 kJ per future cartridge |
| Level 1 onward | One bonus fleck on each fourth shell, starting at shell eight |
| Level 4 ceiling | 16 completed cartridges, 14,400 kJ of internal fuel credit and 104 kW with an Industrial core, 152 kW with that core and both banks |

The [controller](../coppermine/src/main/java/dev/zythis/coppermine/CompactReactorEntity.java) owns one open cartridge. Its bounded credit is the reactor's only internal energy store. The shell leaves as the cartridge opens. Recycling cannot recreate the already-paid credit. A shell or bonus with no room prevents opening another cartridge. A partially used cartridge finishes before the next one pays the rest of that step. Mastery changes apply at the boundary, so installing a core or moving the block cannot refill it.

The [thermal solver](../coppermine/src/main/java/dev/zythis/coppermine/SolarThermalNetwork.java) runs at 10-tick intervals. Each traversal claims up to 2,048 loaded nodes once per step, including remote conduit links. It quotes enabled reactors, chooses receiver levels, settles cell transfers, then debits only the remaining load after renewables. A partial cell accepting 777 J costs 777 J of credit when the reactor is the only source. At a fractional joule boundary the debit rounds up. A full cell, disconnected port or inspection opens no cartridge. Redstone holds take effect by the next simulation step. If a neighboring signal might cross an unloaded chunk, the reactor pauses until the area is loaded again. Shutdown is protective and has no destructive mode.

## Replay a service stop

Use a disposable McBotty flat server with a single English survival client on the same build, no connected storage, other heat or redstone. For a quick replay, start the two bays below on clear ground with the server ticking. The operator supplies the remaining credit, the open cartridge's shell and the second bay's spare and backlog. These values reproduce the end of the first cartridge. For a full run, omit `Credit` and `Cycle`, use one fresh cartridge and no shells in the first bay, two fresh and 63 shells in the second. Wait 8,900 ticks for the three loads to exhaust the usable heat.

```mcfunction
setblock 3 -60 -8 coppermine:solar_heat_receiver
setblock 5 -60 -8 coppermine:solar_heat_receiver
setblock 4 -60 -7 coppermine:solar_heat_receiver
setblock 4 -60 -8 coppermine:compact_reactor[facing=north]{Enabled:1b,Cycle:1,Credit:3000,Slot2:{id:"coppermine:spent_verdant_cartridge",count:1}}
setblock 9 -60 -8 coppermine:solar_heat_receiver
setblock 11 -60 -8 coppermine:solar_heat_receiver
setblock 10 -60 -7 coppermine:solar_heat_receiver
setblock 10 -60 -8 coppermine:compact_reactor[facing=north]{Enabled:1b,Cycle:1,Credit:3000,Slot0:{id:"coppermine:verdant_cartridge",count:1},Slot2:{id:"coppermine:spent_verdant_cartridge",count:64}}
```

Stand two or three blocks north of each controller in turn. Empty your cursor and put away any old shells. For X = 4 carry exactly one Verdant Cartridge. For X = 10 leave room for a full stack and carry no fresh cartridge. Open the gauges and run the corresponding line from the repository root. Use new evidence paths each time.

```sh
python3 tools/mcbotty/scenarios/reactor_service.py --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --case fuel --evidence .local/service-fuel
python3 tools/mcbotty/scenarios/reactor_service.py --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --case spent --evidence .local/service-spent
```

Inspect the stalled and resumed frames. Compare the messages with the table above. Each `ledger.json` should show no charge on the shift-click, one paid interval at Kindled and no charge after **Disable**. Expect two shells at X = 4 and one at X = 10 plus 64 in your inventory.

## Replay the four-receiver test

[View the commissioning photos and fuel readings](evidence/industrial-jacket-148/README.md), including separate runs with one, two and four compact reactors.

Use a new disposable McBotty flat server and one English survival client with the same play JAR. Leave the server ticking normally, with no other sources, cells or redstone. The coordinates below assume the flat grass at Y = −61.

* Place a fresh Compact Reactor at (8, −60, 8), front facing north. Stand on its north side. Sneak-place inward headers at X = 9 and 7 in that row and a fin directly above each. Keep both sides unfitted.
* At Y = −60 place four Coppermine Conduits across X = 7 through 10 at Z = 9. Put one unrestricted Solar Heat Receiver behind each, at Z = 10.
* Open the reactor and put two Verdant Cartridges in Fuel. Leave the gauges open and the cursor empty. Keep the switch disabled. From the repository root run the following command with your prepared run names.

```sh
python3 tools/mcbotty/scenarios/reactor_jacket.py --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --evidence .local/jacket-check
```

The driver clicks the controls and steps the disposable server in ten-tick intervals, replacing one fin between steps. Expect 11,952,000 J after first delivery, no change with the fin missing, then 11,904,000 J after repair and no change on disable. Check `ledger.json`, the repair tooltip and the two bank buttons. One unused cartridge and one spent shell should remain. Repeat with a fresh unit at the other GUI scale.

## Integration and later stages

[ReactorJacket](../coppermine/src/main/java/dev/zythis/coppermine/ReactorJacket.java) checks a maximum of four members before each paid quote. A fin has only one block below and a header points to exactly one coordinate. Each bank binds its own installer. [IndustrialAccess](../coppermine/src/main/java/dev/zythis/coppermine/IndustrialAccess.java) applies the Foundry's worksite rules. The controller owns all paid state. The visible latches are a client mirror. [Jacket GameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/ReactorJacketGameTests.java) cover the two loads, claims, inspection, lost parts, competing controllers, reload and removal.

This increment leaves the broader issue open. Each subsequent stage needs its own review and tests.

* **Station controls.** The reactor, Project Table and refinery workbench now share [StationSignalHost](../coppermine/src/main/java/dev/zythis/coppermine/StationSignalHost.java), channel routing, signal bindings and the Wiring screen. The compact controller has no control sockets. Review fuel availability and shutdown as potential additional outputs. Test two clients, unloading and restoring the remote panel chunk, and mixed button and switch networks before extending the controls. Physical logic sockets and a master panel remain separate work.
* **Industrial multiblocks.** Build a reusable bounded membership validator for casing, viewing glass, assemblies, controls and ports. Run it on formation and structural changes. A member resolves an exclusive controller identity and delegates access. Only the controller owns simulation, energy, inventory, configuration and mastery. Suspend invalid or partly unloaded structures, distinguish chunk sleep from removal, reject overlapping claims and preserve paid state through expansion. Test structural edits, competing controllers, partial unload, packing and one simulation tick per structure. Advanced and master designs should reward component choice and efficiency. Geometry, recipes and rates await demand measurements.
* **Steam and turbines.** Start with the [working boiler and copper press](steam-audit.md). Four tanks and one engine gave 64 RPM at Kindled. A larger boiler and two engines could use the extra heat. Neither boiler exported fluid. Compare a future remote turbine against these shafts and count the heat once, including when a load stalls or a receiver fills. Keep the compact controller heat-only.

[CompactReactorGameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/CompactReactorGameTests.java) exercise recipes, mesh gating, automation, redstone, storage, conduit integration, mixed generation, mastery, persistence and concurrent menu access. [Channel tests](../coppermine/src/testmod/java/dev/zythis/coppermine/CompactReactorSignalGameTests.java) cover switches, buttons, isolated and shared networks, closed faces, blocked outputs, packing and concurrent wiring edits. Client checks still include all four placed orientations, idle and lit glass, held items, gauge and tooltip visibility, and two real clients sharing the menu.
