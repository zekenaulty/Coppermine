# Compact Reactor

The Compact Reactor is the first playable step of [#148](https://github.com/zekenaulty/Coppermine/issues/148). It supplies the same heat network as a Solar Thermal Panel. Pick one to keep an underground foundry running, or add one to cover a panel array at night.

## First light

1. Mine natural emerald ore with a suitable pickaxe, without Silk Touch. The ordinary ore gives one Uranium Fleck and the deepslate variant gives four. Placed ore, creative mining and fake players do not earn flecks. For a steady supply, sift gravel with a Diamond or Netherite Mesh. The extra roll is 2% per recipe. JEI shows it alongside the other products.
2. Craft a Compact Reactor from four sturdy sheets, two electron tubes, a brass casing, a precision mechanism and a diamond. A new Verdant Cartridge takes four flecks, two brass sheets and one amethyst shard. Check JEI for both patterns.
3. Connect a Solar Heat Receiver, an Insulated Thermal Cell or a Coppermine Conduit to any face. A receiver heats the work above it. Use its wrench limit to save fuel when the work needs less heat. An unpaused receiver draws its set heat even when the basin is empty.
4. Open the window, put cartridges in **Fuel** and click **Enable**. The glass lights when heat flows. The orange gauge shows delivery and the green gauge shows fuel left in the open cartridge. **Waiting for heat demand** means no additional heat can be sent. Try an empty cell or another receiver.
5. Remove shells from **Spent**. Recycling a shell takes two flecks and one amethyst shard. Route cartridges in and shells and bonus flecks out with hoppers or item conduits on any side. Fit an optional Cog Core by hand. Clear product slots when full so the next cartridge can open.
6. Click **Disable** to stop. A redstone signal pauses an enabled reactor. Removing that signal releases the pause. A comparator reads 15 during delivery and 0 at rest. Mined reactors retain supplies, fitted core, fuel and mastery. They return disabled when placed. A normal world reload preserves the local switch and checks power again.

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
| Level 4 ceiling | 16 completed cartridges, 14,400 kJ of internal fuel credit and 104 kW with an Industrial core |

The [controller](../coppermine/src/main/java/dev/zythis/coppermine/CompactReactorEntity.java) owns one open cartridge. Its bounded credit is the reactor's only internal energy store. The shell leaves as the cartridge opens. Recycling cannot recreate the already-paid credit. A shell or bonus with no room prevents opening another cartridge. A partially used cartridge finishes before the next one pays the rest of that step. Mastery changes apply at the boundary, so installing a core or moving the block cannot refill it.

The [thermal solver](../coppermine/src/main/java/dev/zythis/coppermine/SolarThermalNetwork.java) runs at 10-tick intervals. Each traversal claims up to 2,048 loaded nodes once per step, including remote conduit links. It quotes enabled reactors, chooses receiver levels, settles cell transfers, then debits only the remaining load after renewables. A partial cell accepting 777 J costs 777 J of credit when the reactor is the only source. At a fractional joule boundary the debit rounds up. A full cell, disconnected port or inspection opens no cartridge. Redstone holds take effect by the next simulation step. If a neighboring signal might cross an unloaded chunk, the reactor pauses until the area is loaded again. Shutdown is protective and has no destructive mode.

## Integration and later stages

The compact step leaves the broader issue open. Each subsequent stage needs its own review and tests.

* **Station controls.** The reactor, Project Table and refinery workbench now share [StationSignalHost](../coppermine/src/main/java/dev/zythis/coppermine/StationSignalHost.java), channel routing, signal bindings and the Wiring screen. The compact controller has no control sockets. Review fuel availability and shutdown as potential additional outputs. Test two clients, unloading and restoring the remote panel chunk, and mixed button and switch networks before extending the controls. Physical logic sockets and a master panel remain separate work.
* **Industrial multiblocks.** Build a reusable bounded membership validator for casing, viewing glass, assemblies, controls and ports. Run it on formation and structural changes. A member resolves an exclusive controller identity and delegates access. Only the controller owns simulation, energy, inventory, configuration and mastery. Suspend invalid or partly unloaded structures, distinguish chunk sleep from removal, reject overlapping claims and preserve paid state through expansion. Test structural edits, competing controllers, partial unload, packing and one simulation tick per structure. Advanced and master designs should reward component choice and efficiency. Geometry, recipes and rates await demand measurements.
* **Steam and turbines.** Open a separate discovery review of the installed fluid registry, Create boiler behavior, available steam producers and sinks, rotational stress rules and FE demand. Compare a heat-to-steam path with native compatibility before committing to a working fluid. A future animated multiblock turbine could use Create's wheel visual language. Require a single metered input budget across shaft and FE outputs, including stalled shafts, partial acceptance and closed loops. Keep the compact controller heat-only. Defer maintenance golems, new high-demand consumers and optional difficulty settings until the base loop has playtest evidence.

[CompactReactorGameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/CompactReactorGameTests.java) exercise recipes, mesh gating, automation, redstone, storage, conduit integration, mixed generation, mastery, persistence and concurrent menu access. [Channel tests](../coppermine/src/testmod/java/dev/zythis/coppermine/CompactReactorSignalGameTests.java) cover switches, buttons, isolated and shared networks, closed faces, blocked outputs, packing and concurrent wiring edits. Client checks still include all four placed orientations, idle and lit glass, held items, gauge and tooltip visibility, and two real clients sharing the menu.
