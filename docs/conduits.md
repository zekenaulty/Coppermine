# Coppermine Conduits

One Coppermine Conduit carries heat, items, fluids, FE, redstone and optional Create rotation. See [Running a shaft through a conduit](conduit-shafts.md). Items, fluids, FE and redstone have independent settings on each face. Heat shares the open network automatically. Ordinary connections and filters are free. Only [world fittings](#sending-a-packet-into-the-world) need a Dropper or Hopper.

Create boilers accept water and heat and drive steam engines. This pack has no registered steam fluid. Route water to a boiler and take rotation from its engine. A fluid pipe can only move a fluid exposed by a compatible tank.

At a connected Project Table or Advanced Refinery, open **Station → Item sides → Explore** to [inspect a branch and change one channel](factory/network-explorer.md). Select a machine and its connected face, cycle to an active item or fluid rule and choose **Edit**. Compare **To** or **From** with the proposed color before pressing **Apply**.

## Reading the four corners

Two miniature Create cogwheels on the free sides of straight runs and planar junctions show item movement. The gears turn in opposite directions and stop between deliveries. A slim brass and teal mount stays fixed in both casing modes. The end socket stays open. Four colored channels run along fixed corners around a hollow, square 4 × 4 shaft. Clear mode keeps a ⅛-pixel copper edge on each corner of the moving glass. Idle channels stay dim. The glow is part of the model and does not light nearby blocks.

| Corner color | Reading |
| --- | --- |
| Orange | Four slowly pulsing embers grow wider and hotter in color up to 24 kW |
| Cyan | Paired cyan pulses expand from the center after the network delivers FE |
| Blue | The fluid texture scrolls toward the receiving tank. A bright glint leads a smaller bubble |
| Red | Five steady windows show the strongest of the 16 redstone channels. Each window holds three signal levels |

Gold bands mark engaged shaft ends. Only the inner tube rotates at the local Create shaft speed. It stops when the drive stops or overloads. The gears still show item traffic. At a bend or junction the fixed copper union holds hollow bevel gears. Switch to clear mode to see them turn. Three-axis unions leave all sockets free of cargo cogs. The port map always uses world directions.

FE and fluid brightness scale with the size of a recent delivery. At a fork the current shows the latest accepted route. A wireless hop has no visible stream between its endpoints. FE and heat describe the connected network. Use the port controls for precise channel settings and rates.

Earlier casing reference · [Copper casing](evidence/conduit-bundle/copper.png) · [Clear casing in use](evidence/conduit-bundle/clear.png) · [Vertical junction](evidence/conduit-bundle/junction.png) · [Powered pipes](evidence/conduit-bundle/powered.png)

## Linking distant ends

Craft two **Ender Conduits** with two Coppermine Conduits on either side of an ender pearl, a brass ingot above and an amethyst shard below. For two **Ender Cogs**, use two Create cogwheels in place of the conduits. Combine an Ender Cog with a brass casing to make an **Ender Drive**. This enclosed version accepts the same shaft power as an exposed cog.

1. Place two conduits or two rotational ends in one dimension. A drive and a cog work together. Keep both chunks loaded.
2. Crouch-use the Omni Tool on the first end and then the second. Select the same block twice to cancel.
3. Repeat the two clicks on a linked pair to disconnect it. To move a link, disconnect it first.

An Ender Conduit joins two networks for heat, items, fluids, FE and redstone. Use the Omni Tool normally to open each end’s port map. Set extraction on the source and insertion at the destination as usual. Use the screen controls for face closures and casing on these blocks. Clear casing skips item animations on routes with a wireless jump.

![Ender Conduits bridging two disconnected runs](evidence/ender-links/paired.png)

An Ender Cog joins shafts at a 1:1 ratio. Connect a powered shaft to one cog and the load to the other. They share Create’s speed and stress network, so the drive must be able to power the entire load. A disconnected or unloaded link cannot supply rotation.

![Ender Drive powered by a Create motor on the right, driving the exposed cog and shaft on the left](evidence/ender-links/drive.gif)

## Opening a face

Use an **Omni Tool** on a conduit, in any mode. The port screen opens on the face under the crosshair. Aim at an arm to pick that side. Aiming at the core picks the face you are looking at.

**Crouch-use** a conduit with the Omni Tool or Create Wrench. What you aim at decides what happens.

| Aim at | Result |
| --- | --- |
| The part of an arm that would retract | Disconnects that face. It stops carrying everything, including heat. Between two conduits both ends close together. |
| The exposed end facing a gap | Reconnects. It never changes the casing. |
| The center that stays when an arm retracts | Switches the connected network between copper and clear casing. It never connects or disconnects anything. |

On a straight run the center is a short section in the middle of the block. Everything past it is arm.

An end counts as a gap when its connection is closed and there is a conduit, compatible machine, shaft or fitting to rejoin. Either end works and you need access to both blocks. If the block beyond isn't loaded, move closer first. Check that any live drives agree on speed and direction. Create can break a block if you join opposing drives.

If you changed the casing on one half while the run was split, each half keeps its own look after you reconnect. The next casing change applies to the whole network. For a closed face with nothing beside it, use the Omni Tool normally, select the face and click **Reopen**, or use a Create Wrench on that side without crouching.

On a covered conduit each side of the cover stands for its arm. Change the casing with the **Copper / Clear** control at the top of the port screen.

Without crouching, the Create Wrench works arms and gaps the same way and leaves the casing alone.

An empty hand does nothing to a conduit. Engineer's Goggles show each face's ports and the heat network's reading. Opening the screen also reads the heat network.

The screen has six illustrated face selectors and four icon tabs: **Items**, **Fluids**, **Energy** and **Signal**. A green mark identifies an attached arm; a red mark identifies a closed face. The selected direction and its neighboring block appear in the header.

The **Port map** shows the conduit in the center with its six immediate neighbors spaced apart. Click a block or an empty position to select its face. Hover to see its direction, name and current setting. Gold brackets follow the selection. The map uses the block models from your world. Blocks without a visible model get a direction marker.

![Selecting adjacent blocks and configuring their ports](evidence/conduit-inspector/ports.gif)

On narrow screens the map shares space with the details and inventory. **Details** shows the current settings. Opening a filter brings up **Samples**. Use **Map** to see your neighbors again.

**Take from** pulls from the selected neighbor into the conduit. **Send into** delivers to that neighbor. Each switch shows its own ON or OFF state. You can use both on a shared barrel, or turn both off while you set up. **Close** disconnects the entire face, including heat.

Gold pulses travel toward the neighbor and mint pulses travel toward the conduit. They show the configured directions even when no resources are moving. To watch actual item traffic, switch the casing to **Clear** and look at the network in the world.

Watch the cog on the extracting face to see when an item, fluid or energy pull succeeds. Each batch turns the cog until the next scheduled pull. An empty source, a full destination or a redstone pause lets it come to rest. This works with both copper and clear casing and in the port map.

Channel swatches show both their color and a number. Circular arrows mean round robin; the return-arrow control means self-feed. Hover an icon for its name, current setting and explanation. The same descriptions are available to the screen narrator.

The **Heat: Shared** badge explains automatic heat sharing and shows the available heat-network reading. Closing a whole face disconnects heat as well as the other domains.

Choose **Take filter** for what leaves the neighbor or **Send filter** for what goes into it. This opens samples without switching flow. Check the direction, selected face or rule and slot number before clicking an inventory item or dragging a sample from JEI. A sample costs nothing. **Done** returns to the routing controls. Changing flow, face, tab or rule ends sample editing and preserves both filters.

The filter buttons show the first sample in each direction. On a shared barrel, open **Take filter**, select the copper ingot already in the row and click iron in your inventory to replace it. The copper sheet on **Send filter** stays put. Check the highlighted slot before copying another sample. It advances after an inventory click.

## Sending a packet into the world

Use a **nozzle** where an item needs to float in a stream or pass through a fan current. Use an **intake** where the product stops. A chute, depot, belt or working crushing wheel gap can already take items directly. Give those blocks ordinary ports. A full machine never selects a nozzle as a fallback.

1. Put a vanilla **barrel** behind a conduit. Open the Omni Tool's **Items** tab, select the barrel and turn on **Send into**. Choose the colour that supplies this barrel. Keep stock for other jobs in a different container.
2. Hold a plain **Dropper** in your off hand. Open **Items**, select the opposite arm facing air or water and click **Fit out**. It takes one Dropper and starts switched off at **Never**. Set the same colour as the barrel. Put a sample of the feed in **Eject filter**. Choose **Exact** to match a name or other components.
3. At the end of the lane, hold a plain **Hopper** in your off hand. Pick the arm facing the last cell and click **Fit in**. Set **Intake filter** to the finished product. Set an ordinary **Send into** port to the intake's colour on the receiving storage. Use a separate return channel. An intake skips nozzle supply barrels.
4. Change **Never** on each fitting to the desired signal rule. Then click **Collect** on the intake and **Eject** on the nozzle, in that order. The separate switch keeps the lane off while cycling through signal rules. Hover **Nozzle** or **Intake** for the last result. Shift-click that button to remove the part and switch the arm off. Breaking the conduit also returns its fittings. Settings on fitted arms and nozzle feeds are protected from clipboard paste.

Try four iron fines in a washing fan's current. Stop the items over a solid floor at the downstream intake and allow only washed iron grains there. For a stream, aim both arms down into the water at different points and wall off the far end. Test with one packet before starting the supply. Use a redstone interlock for long runs. The nozzle senses congestion at its mouth only. Items already in the world follow ordinary movement, pickup and despawn rules.

| If a fitting waits | Check |
| --- | --- |
| Filter or direction | Both fittings require a nonempty Allow list. The nozzle uses Insert settings, the intake uses Extract. Stock sets a ceiling for release or leaves a reserve for pickup. |
| Nozzle | Use water or air over a sturdy floor. Clear obstructions. Four loose stacks or 16 items at the mouth stop release. The opposite arm and barrel must be accessible, unlocked and on the same colour. |
| Intake | It samples up to eight loose stacks in one adjacent cell. The item's center must be inside. Player-thrown, reserved, delayed and still-processing items wait. A packet must leave its release cell. A partial delivery leaves the rest on the ground. |
| Power or rate | The signal rule reads direct redstone or a signal channel. Select 1, 4 or 8 items/s. At 8, one packet of up to four moves every ten game ticks. Busy worlds can run slower. |
| Access | The installer must be online in this dimension. Keep the working cells loaded. After a claim changes or the conduit moves, remove and refit the part to renew access. Only the installer can edit the fitting. |

## One conduit, six machine faces

Select the machine on the **Port map** and click **Configure block** (**Faces** on a narrow screen). The initial selection is the face touching the conduit. Click a face on the model or use any of the six direction labels, including covered faces. The arrows rotate only the preview. The header shows the machine face in world coordinates. The footer identifies where the machine sits relative to the conduit.

For example, put one conduit above a furnace. Choose **Items** and set up three routes.

| Furnace face | Flow | Sample filter | Channel |
| --- | --- | --- | --- |
| Up | Send into | Raw iron | White |
| North | Send into | Oak log | Magenta |
| Down | Take from | Iron ingot | Orange |

Match those colors at the other ends. On the bottom face choose **Take filter** before copying the iron ingot. Use **Send filter** for the ore and fuel on their respective faces. To run multiple colors through the same face, left-click or right-click **Rule** to cycle through 16 independent item or fluid rules. Each remembers both filters. All enabled rules run together. Hover **Rule** for a summary.

[North face fuel filter](evidence/conduit-faces/conduit-furnacefuel.png) · [Bottom extraction on a narrow screen](evidence/conduit-faces/conduit-compactout.png)

**Energy** and **Signal** also work per face. Extra faces start off. Machines still decide what each face accepts. Signal outputs use the world's directional redstone queries. Heat remains shared across the open network. Return to **Port map** and close the arm to pause all routes to that block.

Aim the Omni Tool at the conduit to see exposed machine faces. Gold marks insertion and teal marks extraction. On machine **Item sides** panels, left and right are as seen while looking straight at the front. For a north-facing machine, left is east and right is west. Project Tables and Advanced Refineries can also move items with their neighbours directly, using **To block** for Send and **From block** for Take; see [station item sides](station-item-sides.md).

## Items and fluids

Each face has these settings:

- **Send into** delivers into the block on this face. **Take from** pulls from it.
- **Channels:** each direction has one of 16 colors. An extracting face feeds only inserting faces of its color. Left-click a swatch to advance; right-click to step back.
- **Extraction redstone rule:** **Always**, **With signal**, **Without signal** or **Never**. The default is **Without signal**, so a signal pauses extraction. Its separate signal-source swatch selects **Direct**, which reads redstone at this conduit, or one of the network's color channels.
- **Rate:** items offer 1, 4, 8, 16, 32, 64 (the default), 128 or 256 a second. Fluids offer 25, 50, 100 (the default), 250, 500, 1,000 or 4,000 mB a tick.
- **Priority:** from -99 to 99. Higher-priority receivers are served first.
- **Round robin:** receivers of the same priority take turns. When it is off, the nearest is always served first. It is on by default.
- **Self-feed:** allows delivery back into the block this face pulls from.

A face's settings are its own. The receiving face's priority, channel and insert filter decide what it accepts. The extracting face's channel, rate, redstone control and extract filter decide what leaves.

Faces begin with items and fluids off, so laying conduit beside a chest or tank moves nothing until you turn a face on. Ordinary transfers first check what the receiver can accept and return rejected items to the source. A [counted order](#counted-orders) can hold parts for its chosen receiver across interruptions.

An item rule checks once a second, or every 10 or 5 ticks at 128 and 256 a second. A fluid rule checks every 5 ticks. A slot or tank that no receiver accepts is skipped, so one unwanted item does not block the rest.

### Sharing an extraction arm

One physical arm can pull **up to 64 items and 20,000 mB every five ticks**. Item and fluid capacity are separate. Choosing another side of the attached machine changes which slots you reach. It still uses the same arm. A second physical connection adds its own capacity.

Each color gets a turn. For example, if two colors can both send full stacks, each gets half the turns. If one can send only 12 items this time, another can use the remaining 52. A blocked color spends nothing. Within one color, different extraction rules take turns on successful pulls. Copies of the same rule share a turn. Round robin remembers the next receiver separately for each color, even across a restart.

Existing setups with several fast rules on one arm may now move less stock. Keep the rules for filtering and sorting. Before adding another connection, check for stock above the reserve, a matching color and room at the destination. Extra rules, copied settings and longer pipe runs cannot raise the arm's limit.

### Extraction hardware

A plain **Mill Gear Stage** fitted to an item arm makes each pull bigger. At the top rate of 64 items every 5 ticks, each stage adds up to 64 more items to the same pull, for its own color. An arm takes up to four per color, so one color can move 320 items per pull. Pulls don't come more often. Stages do nothing at slower rates.

With several colors on one arm, the normal shared pull goes first. Extra turns follow only when that pull used its whole 64 items. Split the colors over separate arms if one still waits too long. Recipe ratios stay whole and a pulse still sends one order.

To fit stages, open a placed station's **Item sides**, explore the connected branch and choose **Gear stages**. Pick rows, **Preview** the cost and **Confirm**. Parts come from your inventory. **Recover** in the same screen returns them. Check **Supply** first, because a better filter split is free. Only item extraction accepts stages. Fluid and FE arms have no stage service, so the station won't sell you one there.

A stage belongs to one physical arm and color, numbered 0–15. Editing a label, changing a route or disconnecting the machine leaves it on the original arm. A stage with no usable rule is dormant and can still be recovered. Copying settings leaves both installations alone.

Existing worlds start with no stages. A full block entity save records them separately from the rules. Replacing or mining a conduit releases the parts once as loose items under normal block drop rules. Changing its appearance, inspecting loot or unloading the chunk does not refund anything. Remote Conduits can travel on Create contraptions and are ineligible for installation. A station that manages a conduit never owns its parts.

The [restart exercise](evidence/conduit-recovery-638/README.md) uses a single-use quote for one plain stage from the hotbar or main inventory. The server checks the same viewer, menu, arm and access again before payment. Replacing the source requires a new installation quote. For a double chest, both halves must be loaded and accessible. A return needs room for the complete part. It needs access to the conduit and the adjacent position even when the machine has gone. A refused return leaves the stage fitted.

### Filters

Each face has two filters: one on what it inserts and one on what it extracts. Choose the matching filter button beneath the direction switches. Each filter has nine sample slots.

- **An empty ordinary filter passes everything.** World fittings need an Allow sample.
- **Allow** passes only the samples. **Deny** passes everything but them.
- **Any** compares only the item or fluid. **Exact** also compares damage, enchantments and other data.
- **Keep** leaves the sample amount behind in the source. **Cap** fills the destination up to that level. Both control stock levels independently of how much moves per batch. **Deny** pauses stock limits and remembers the saved levels. Set the amount of the selected sample with **-** and **+**. Hold Shift to change it by 8 items or 1,000 mB.

Right-click a sample to remove it. On the fluid tab, clicking a bucket or tank item copies its fluid as the sample. Fluid samples begin at one bucket. The clear icon resets all nine samples and settings in the selected filter.

### Counted orders

On an ordinary **Items** connection, choose **Batch** next to the filters. It controls **Take** from this neighbor. You can set it up while Take is off. The receiver still needs **Send** on the matching channel.

- **First match** uses the first eligible stack. **Rotate slots** gives each source slot a turn. **Rotate items** gives each distinct item a turn even when it occupies several slots. Set the maximum per turn with **−** and **+**. The extraction rate still limits throughput.
- **Recipe ratio** uses the **Take filter** in **Allow** mode. Put one ingredient in each sample slot in delivery order. Open **Batch**, select each sample and set its recipe count. For eight Coal Dust and one Flint, set the counts here to 8 and 1. **Keep** in the filter sets what stays behind. Leave it off if the last eight should be used.
- **Wait for all** waits for a full recipe. **Stream parts** sends the ingredients in order as stock arrives. A started order keeps its receiver. If it stalls, check the message in **Batch**, the supply above reserve and room at that receiver. Finish the order before changing the Take channel, samples or counts.
- **Batch cap** limits how many of each item the receiver holds. **Per pulse** starts one order on a rising edge from the chosen signal source. Switch back to **Signal rule** to use the usual extraction control.

**Done** returns to routing. Switch **Take** off to pause. Cycling the order back to **Off** resets its batch settings.

### Copying settings

**Copy** and **Paste** at the top of the port screen move settings between conduits on your Omni-Tool (#231). Each Omni-Tool holds one copy, shown in its tooltip, so several tools can carry different setups.

- **Copy** takes the selected face's settings for the open tab. Hold **Shift** for every kind on that face, **Ctrl** for that kind on every face, or both for the whole conduit. The button's tooltip names what it will copy.
- **Paste** previews the destination faces and kinds. **Back** or Escape cancels. **Apply both directions** replaces the settings for both Take and Send together, even if you opened it from one filter. A one-face copy turns to match the selected face, so a rule for the top of a furnace beside the north face becomes a rule for the top of a furnace beside the east face. A copy of every face pastes face for face. The tooltip says how many settings will change.
- Copied: insert and extract, channels, redstone control and signal, priority, round robin, self-feed, rate, invert and strong output, filters with their samples, and block-face rules. Sample filters are free, so copying them costs nothing.
- Never copied: items, signals, round-robin positions, covers, casing, open or closed faces, remote links and which domains a conduit carries. A paste never changes which networks exist.
- Settings outside the copy stay as they were. Block-face rules paste only where you may use the block beside the face, as when you edit them, and the message says how many were left out. Anyone who may use a conduit may copy or paste on it.

## Energy

Energy works without any setup, as before. A generator or battery touching a conduit sends FE through it to every machine and light on an open face. Batteries take what is left. Each face has:

- **Send into** starts on for the contact face and off for extra faces. Turn it off to stop delivery through the selected face. FE still crosses the face from a generator that pushes into the conduit.
- **Take from** pulls FE from storage that does not push by itself, such as another mod's battery or machine buffer. FE pulled from a Coppermine battery serves only machines and lights, so batteries never trade charge.
- The redstone rule and signal source control extraction, as for items.
- The available rates are 64, 256, 1,024 (the default), 4,096, 16,384 or 65,536 FE a tick.
- All extraction rules on a physical arm share one uncolored FE allowance of up to 327,680 FE per five ticks. A signal channel controls when a rule can run. It adds no capacity. Generators can still push power directly.

## Redstone

Every conduit network has 16 redstone channels.

- **Read signal** reads the signal of the block beside the face into the face's channel. A channel's level is the strongest of its inputs.
- **Send signal** gives the channel's level to the block beside the face.
- **Invert** outputs 15 while the channel is off and nothing while it is on.
- **Strong** powers the block beside the face strongly, so that block powers what touches it, as a repeater does.

A face that outputs does not also read, so it cannot latch on its own signal. Outputs never go into another conduit. Use channels with the **Signal** setting of item, fluid and energy faces to switch extraction from far away. For example, a lever at the base can start the ore line across the island.

## Channel switches

A **Channel Switch** is a lever that drives one of the 16 channels. Craft one from a lever above red alloy wire above a copper ingot. Mount it on a wall, floor or ceiling, or straight onto a conduit.

- **Use** flips it. Lit switches glow and their copper handle moves to the top of the cell.
- **Use a dye** to set the switch's channel. Dye never flips a switch and is not used up.
- **Use another Channel Switch** on it to add a switch, up to 16 in a 4 × 4 panel. A plain switch takes a color the panel does not use yet. A switch you took from a panel keeps its color and position. Empty sockets stay visible as dark pads.
- **Crouch-use** a switch with an empty hand to take it back. The last switch stays until you mine the block. Mining a panel keeps every switch, color and position on the item.

Set the conduit face beside the panel to **Read signal** to read every switch on it at once. The face's own channel swatch is not used for a panel. Switches that share a channel combine like other inputs: the channel is on while any of them is on.

Covered red alloy wire takes only the switches of its own color, so one panel can feed several covered runs. Bare wire, lamps and other redstone see the strongest switch, as from a lever. A switch never powers the block it is mounted on, so a channel cannot leak through a wall into the wire behind it.

### Channel buttons

A **Channel Button** is the momentary partner of the switch. Craft one from a stone button above red alloy wire above a copper ingot. It mounts, takes dyes, grows into a 16-button panel and connects exactly as a switch does.

A press drives the button's channel for 20 ticks, as long as a stone button, then releases by itself. Use it to request one production cycle or start a Create sequence without turning a lever back off. The dye cap sinks and glows while it is down.

- Pressing a button that is still down does nothing, so a pulse is never stretched. Press again after it releases.
- Buttons on different channels pulse independently. A button never cancels another source on its channel; the channel stays on while any source drives it.
- Mining a panel or taking a button back keeps its color but always returns it released. A button that was down when its chunk unloaded releases when the chunk loads again, or at the end of its pulse if that is still ahead.

## Station channels

A placed **Project Table**, **Advanced Refinery** or **Compact Reactor** connects to channels directly. Each of its six faces has its own 16 channels, so a station has 96 channel endpoints, one for each face and channel.

- **Linking.** A face links to the network of the conduit beside it, as long as that conduit's side toward the station is open. No port setting is needed. A **Send into** setting on that side still sends ordinary redstone into the station, which pauses it while its pause is unbound (see [built-in signals](#built-in-signals)).
- **No bridging.** Faces on different networks stay separate. Orange on the left face and orange on the right face are different channels unless both faces reach the same network. The station never connects two networks itself; only installed logic may route a signal between faces.
- **Strongest source wins.** A channel's level is the strongest of its switches, buttons, Read signal inputs and stations. A station counts as one source on a network, however many of its faces touch it.
- **No echo.** On every face, a station sees the strongest source *other than itself*. Its own output never comes back as input, even through a second face on the same network.
- **What drives a station's channels.** Its [built-in signals](#built-in-signals) and [installed controls](#installed-controls) drive them, and only on endpoints they are bound to. A fresh station drives nothing.
- **Placed stations only.** A packed table, a Work Belt workshop or a companion station neither drives nor reads channels. It keeps its labels.

For reactors, open **Channels** next to Mastery. See [reactor wiring](compact-reactor.md#wiring-a-remote-stop) for its four signals and independent block stop.

On tables and refineries, open the **Channels** view from the station's rail, under **More…**. It has two modes; the button at the top right switches between them (#213).

**Panel** operates the station. It lists the [installed controls](#installed-controls) by kind, 14 to a page, each under its output channel's label (for example *Start press*) or as **Lever 1**, **Timer 2** and so on. A lamp lights while a control drives and turns gold while a timer is held. Levers, buttons and latches have a button: **Turn on**, **Turn off**, **Press** or **Flip**. Timers, extenders and repeaters show their timing and run by themselves. Hover a row for where it drives. A control that is not on a channel is greyed. Panel opens first once a station has controls.

**Wiring** edits the station. Nothing is operated here, so setting up never sets off a machine:
- The six face tabs show a green bar on faces linked to a network.
- The grid shows the selected face's 16 channels. A cell lights while its channel is on and shows a gold corner while this station drives it.
- Hover a cell for the network level, what other sources drive and what this station drives.
- Select a cell to give it a label of up to 24 characters, which is saved with the station. Save an empty label to clear it.
- The **signal button** under the grid puts one of the station's built-in signals on the selected cell. Click it for the next signal, right-click for the previous one. It also lists the station's [installed controls](#installed-controls) and their inputs. A cell shows a blue foot for an input, a copper foot for a station output and a green foot for a control. Its name replaces the colour name until you label the cell.
- For a timer, extender or repeater, **-** and **+** beside the signal button set its timing.

On a Work Belt or a companion, the Channels view still opens, so controls can be bound, timed and labelled before the station is placed. It says the station is carried, and its Panel buttons are disabled until the station is placed.

A station reads each linked face's network once a tick and never loads chunks. An unloaded neighbour counts as unlinked. A network with no redstone ports, no station driving and nothing switched on is not read at all, so an idle station beside a long item or fluid line adds no redstone work.

### Built-in signals

Each station comes with a pause input and some status outputs. Put each on any face and channel from the Channels view. An endpoint carries one signal, and each signal has one endpoint. Choosing a signal that is already elsewhere moves it. Bindings are saved with the station, kept when it is packed or carried on a belt, and cleared by a machine reset.

The table below covers the Project Table and Advanced Refinery.

| Signal | Station | Meaning |
| --- | --- | --- |
| **Pause** (input) | Both | Holds the station while its channel is on from another source. A table holds its [face transfers](station-item-sides.md). A refinery also holds its plant, crafting grid, kiln and installed hearth. |
| **Paused** | Both | On while the pause holds the station. |
| **Drawer full** | Both | On while every drawer group holds an item, so a new kind of item has nowhere to go. |
| **Running** | Refinery | On while the plant turns with full reservoirs and a line switched on, and no output is held. |
| **Output held** | Refinery | On while finished output waits for room. See Refine → Overflow. |
| **Needs fluids** | Refinery | On while water or lava is below 1,000 mB. |
| **No drive** | Refinery | On while no shaft turns the refinery, or it is overstressed. |
| **Kiln cold** | Refinery | On while the kiln lacks Kindled heat. |

Outputs drive their channel at 15 or 0, and update once a tick.

**On tables and refineries the pause moves when you bind it.** Unbound, the pause reads block redstone as stations always have: any signal into the block pauses it, including a conduit side set to **Send into**. Bound to a channel, it reads only that channel, and block redstone beside the station no longer pauses it. Clear the binding to go back to block redstone.

**No self-pause.** The pause reads only *other* sources on its channel, so a station's own outputs never pause it, even when an output and the pause share one network. A loop through other machines, or back into the station as block redstone while the pause is unbound, is up to the builder. These signals come with the station. Installed controls such as levers and buttons are separate; see [installed controls](#installed-controls).

### Installed controls

Install **Channel Switches**, **Channel Buttons** and Create's brass redstone parts (**Pulse Timers**, **Powered Latches**, **Powered Toggle Latches**, **Pulse Extenders** and **Pulse Repeaters**) in a Project Table or an Advanced Refinery from **Components** to operate a factory from the station itself (#212). Each socket of a panel item becomes one control, and each Create part one control, up to 16 of each kind per station. Ejecting returns them one at a time: switches and buttons as single-switch items keeping their colour and position, Create parts as plain items, as a broken one drops. Each part runs its block's own logic.

- **Bind.** In the Channels view's **Wiring**, select a cell and step the signal button to **Ctrl · Lever 1** or **Ctrl · Button 1**. A control on a cell drives that face's channel and takes its colour. The cell shows a green foot. Label the cell to name the control on the Panel. An endpoint carries one source: binding a control replaces a built-in signal there, and the reverse.
- **Operate.** On the **Panel**, a control's button reads **Turn on**, **Turn off**, **Press** or, for a latch, **Flip**. A lever stays on until switched off. A button drives for one second (20 ticks); pressing it again while it is down does nothing. A latch flips by hand, as the block does when used. Anyone who can use the station can operate its controls, as with a lever. Binding needs edit rights.
- **Inputs.** A part's inputs bind to endpoints of their own, shown as **In · Latch 1 set** and so on, with a blue foot. An input reads only *other* sources on its channel, never the station's own outputs, so the station cannot loop on itself. To chain parts, go through another station or outside logic.
- **Timers.** A timer runs the Pulse Timer's own logic: a 2-tick pulse at the start of every period (one tick at the shortest), from 2 ticks to 1 hour, default 1 second. Set the period with **-** and **+** beside the signal button; Shift steps ten times as far. A timer also has an optional **hold** input (**In · Timer 1 hold**) on an endpoint of its own. While another source drives that channel, the timer stops, and when it is released it starts its period again, as a powered Pulse Timer does. Each timer is a separate item, so different intervals need different timers. Changing a period needs edit rights.
- **Latches.** A Powered Latch turns on when its **set** input turns on and off when its **reset** input turns on. When one input turns off while the other is still on, the other takes effect, as on the block. A Powered Toggle Latch flips each time its input turns on. Both keep their state when saved, packed or carried.
- **Extenders and repeaters.** A Pulse Extender is on while its input is on and for its period after the input turns off. A Pulse Repeater waits its period after its input turns on, then pulses for two ticks, and fires again only after the input has turned off. Both default to 2 ticks and use the timer's **-** and **+**.
- **Placed stations only.** On a Work Belt or a companion, controls keep their bindings, positions and periods but drive nothing. Timers stop at the start of their period, extenders and repeaters stop, and a pressed button releases at once. A station packed into its item and placed again starts the same way, so nothing counted before it was picked up fires late. A chunk that unloads and loads again keeps each part where it was in its count, as the blocks do. A button's pulse is not saved, so a station that unloads mid-pulse comes back with the button released.
- **No old edges.** For two ticks after loading or placement, latches, toggles, extenders and repeaters only read their inputs. An input that was already on does not count as turning on, so a repeater whose input is on waits for it to turn off.
- **Not an input.** A station's controls are part of its own output, so they never pause the station itself. Use them for other machines.

## Clear casing and moving items

The hollow copper sleeve runs continuously along straight sections and meets a bearing at each branch. Clear casing exposes the moving items through the middle, with a thinner rim on the far side. Transported blocks appear at twice their previous scale. Ordinary items such as ingots keep their original size. Switching casings preserves the conduit dimensions, collision shape and connection fittings.

[Before](evidence/conduit-borders/before.png) · [Clear casing](evidence/conduit-borders/after.png) · [Solid copper](evidence/conduit-borders/solid.png) · [Bends and branches](evidence/conduit-borders/bend.png)

![Diamond block traveling through a clear conduit](evidence/conduit-borders/block.png)

[Ordinary diamonds traveling along the same line](evidence/conduit-borders/item.png)

The casing choice applies across open conduit-to-conduit connections. A closed face separates networks; a machine between two conduits does not join their appearance settings. Each explicit choice has a saved revision, so the most recent choice wins when networks are joined. New segments inherit the connected network's choice. Unloaded segments reconcile when their chunks load; toggling never loads chunks itself. Large networks update progressively, processing at most 256 queued positions per server tick.

Item pictures represent **successful, completed transfers**. The actual items still move directly between inventories under the existing transport rules. The pictures add no storage or delay. Ordinary item extraction and precision extraction both supply these visual samples. A sampled stack produces one picture, regardless of stack size. Samples carry the item type only, so a transferred container does not send its stored inventory or other item data for rendering.

The visualization deliberately samples busy networks. The client keeps at most 64 pictures, draws them only within 64 blocks and inside the visible camera area, and expires each within eight seconds. Server budgets cap captures and outgoing samples; only nearby players tracking part of the route receive them. Both casings use the same route samples to drive the gears. Only clear segments display item pictures. A casing change leaves the gears in motion. The corner effects draw directly on the shaft’s bevels and spawn no particles.

These limits bound the added work; they are not a promise of identical frame rates on every machine. Copper mode removes the moving-item visuals as the network updates, while using the same item transfer rules.

## Covering conduits

The **Cover Tool** hides a conduit inside an ordinary full block. Craft it from an iron ingot, a copper ingot and a stick on a diagonal. Hold a building block such as planks, stone or bricks in your other hand and use the tool on a conduit. One block is used and the tool loses one point of durability.

- The cover takes the orientation the block would have if you placed it against the clicked face, so logs, pillars and other rotating blocks line up with the wall around them.
- Using the tool with a different block swaps the covers and returns the old one. With an empty other hand, it removes the cover and gives it back.
- A covered conduit is a solid cube. Torches, levers, rails, Channel Switches and Channel Buttons can sit on it, and it plays the cover's footstep sounds.
- The conduit keeps all of its behavior: ports, face settings, links, channels, networks and its conduit menu. Machines and wire next to it connect as before. Only its appearance and shape change.
- The cover is decoration only. It does not block light, add blast resistance, conduct or emit redstone, or carry rotation. A lever on a cover does not power the blocks behind it.
- Only plain opaque full blocks qualify. Block entities such as chests and machines, glass, leaves, slabs, stairs, fluids and Create cogwheels are refused, and nothing is consumed.
- Breaking a covered conduit drops the cover as well. Removing the cover drops anything that needed it for support, such as a lever.
- The cover replaces the casing, the corner gears and any moving-item pictures. Uncover the conduit to see them again.

## Limits

Routes stay inside loaded chunks and never load them. A search visits at most 256 segments for items and fluids, and 1,024 for redstone. Items and fluids keep the last search until a conduit or a chunk along it changes. Destinations, filters and room are still checked on every pull. Rotation is not carried yet.

See also [precision extraction](precision-extraction.md) for ordered batches and [FE power](fe-power.md) for generators and batteries.

### Client captures

A disposable NeoForge 1.21.1 world ran the new renderer with Create motors. The [angled copper run](evidence/shafts/angled-copper.png), [junctions](evidence/shafts/junctions.png) and [covered section](evidence/shafts/covered.png) show the same fitting in different configurations. The [rotation clip](evidence/shafts/rotation.gif) and [cargo clip](evidence/shafts/in-transit.gif) use frames from the game client.

This fixture paired the initial shaft implementation from 489c823 with the artwork from 2db3c31 and glass supports from e50c91b. The two lines ran at +32 and −64 RPM and reversed to −32 and +64. Each straight line stayed in phase. Removing the drives stopped the rotation, with no change in the sampled shaft crop over 26 ticks. The capture harness and the temporary world are excluded from the mod.
