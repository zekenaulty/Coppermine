# Clockwork in a compact factory

When a player replaces a water-driven production line with one block, they lose the sight of the shaft turning, the wheels biting and material travelling between stages. Choose one piece of the original operation that is worth watching. Give it room in the casing and let the player see what drives it. On the Lava Well, a pin on the rotating wheel slides sideways in a copper yoke. The yoke drives a steel cutter down toward the melt pot. A player can follow the motion from the gearbox to the stone.

![The Lava Well running from a gearbox in Minecraft](evidence/clockwork-factory/lava-well.webp)

## Drawing a machine

- **Start at the connection.** Sketch the machine from the side where a player would connect a shaft. Center the socket on that face, set the bearing into the casing, and leave the shaft end visible when the neighbor is removed. Use the block’s real connection rule for every orientation and for handed parts. The Advanced Refinery takes a shaft on four sides and underneath. Its top is a work surface and item intake.
- **Frame the motion.** Put a dark plate behind the moving part, with enough clearance to see teeth, a pin, or a blade through its whole turn. Attach the plate to a stay or a case. Keep the adjacent shaft, fluid port and item outlet visible. A good inspection angle is one the player can actually stand at after the factory is built.
- **Give each cue one meaning.** The shaft and gearing follow signed RPM. A sight glass follows stored fluid. The hearth opening follows the active heat state. A turning shaft can coexist with an empty tank or a blocked outlet. The gauges should let the player see that difference.
- **Match Create at the joint.** For a variant of an existing Create fitting, keep its casing outline, center height, end grain and item silhouette. A small enamel mark can identify a Copperline fitting on a crowded belt. Check transparent frame textures with the cutout render layer. In the item model, use Create’s item parent so the exposed shafts also appear in JEI.
- **Give stationary equipment its own vocabulary.** A kiln needs an open flue and a shadow behind the intake louvers. A workbench vise needs a handle the player can imagine turning. A dispatch clip needs a board to hold paper against. Solar collector clips, temperature indicators and guards make heat equipment legible without adding a rotary drive.
- **Budget the moving parts.** Bake housings, irons and brackets into the block. Reuse cached Create geometry for moving shafts, cogs and millstones. Read the block entity’s existing client state for motion and tank levels. The mill keeps its Flywheel shaft rendering. The shared detail renderer uses a 32-block view distance.

## The reference machines

| Family | What to look for |
| --- | --- |
| Inverted Gearshift and the horizontal and vertical shifting gearboxes | The stock gearshift or gearbox silhouette, exposed shaft ends, native red bands and a small enamel index. The inline drive has a clear shaft face through its full turn. |
| Milling Column and Quarry Refinery | The column carries its side cogs on an inspection plate. The refinery uses individual bearing arms and an open rear frame. Look past the large rear wheel and its two pinions to see the stones and rolls. |
| Paired Roll Crusher | Each roll has a large front gear on its axle. The two roll gears counter-rotate and both reverse when the drive reverses. A smaller pinion below the first roll turns twice per roll revolution. Each legacy half shows one roll gear and its pinion. |
| Washing Chamber and Thermal Exchanger | The rear service opening shows four wash fans or one circulation fan. The sides carry the drive, and the fluid connection remains visible on the front. |
| Cobble Crucible and Lava Well | The crucible exposes its drill gantry. The well has a guided percussion cutter, a refractory heat opening and a tank sight glass at the foot. |
| Advanced Refinery | A moving millstone inside the open frame, a bolted bearing at the input, a separate front gear train and a lava gauge. The gauge below was filled to 3,000 mB in the test world. |
| Water mills and solar equipment | The mills retain the exposed through-shaft, gear window and external water installation. Hearth tiers share collector retaining clips. Their existing core and heat-state materials distinguish tiers and output. |
| Project Table, Freight Station and Integrated Kiln | A vise with a sliding handle, a dispatch board with a clamped manifest, and a separate flue lip and louver backplate. |

![Native and Copperline transmission faces](evidence/clockwork-factory/transmissions.png)

Left to right are Create’s Gearshift, Copperline’s Inverted Gearshift, Create’s Gearbox, Copperline’s Gearshift Gearbox and the upright Inverted Gearshift Gearbox.

![Processing machinery inspected from the service side](evidence/clockwork-factory/processing-line.jpg)

The [crusher front](evidence/clockwork-factory/crusher-roll-gears.webp) shows which gears belong to which rollers. The [refinery rear](evidence/clockwork-factory/quarry-open-gears.webp) shows how a gear train can share a face with the machinery behind it. Both clips were captured in Minecraft under shaft power.

![Advanced Refinery with its mill, bearing and filled lava gauge](evidence/clockwork-factory/advanced-refinery.png)

![Integrated Kiln, Project Table and Freight Station](evidence/clockwork-factory/workshop.png)

## Metals and the Omni-Tool

Keep all material sprites readable at 16 pixels. Ingots have a broad lit top and two deeper side faces. A sheet has a sheared edge only a pixel thick. Nuggets occupy less of the slot. Storage blocks keep a restrained bevel and broad metallic highlights across adjacent faces. The Omni-Tool carries a tapered pick and a broad adze on the same cross-pin. Its handle and collar stay a fixed colour while the core tints the head. A worn-out head has its own crack overlay.

![Copperline metals and the native reference metals in Minecraft](evidence/clockwork-factory/metals.png)

From left are tin, bronze, rose gold and steel, followed by Create brass and vanilla copper. The copper sheet is Create’s.

![Copper, bronze, steel and worn rose-gold Omni-Tools](evidence/clockwork-factory/tools.png)

## Checking a change

Inspect a disposable world with the installed Create version. Put variants next to their Create counterparts, include an upright gearbox, and look directly into the sockets. Drive the machinery, disconnect it, and inspect the same face at rest. Check a tank empty and partially filled. Put items next to native ingots and sheets. Inspect the side as well as the front, because a good inventory icon can still hide a bad installation face.

These images are from the NeoForge 1.21.1 client with Create 6.0.10. The well clip contains 40 frames from a running machine. The drive reported −16 RPM while coupled and 0 RPM after disconnection. The preview machines and materials were placed in a disposable QA world.

The [earlier machine gallery](machine-visuals.md) shows the initial casings, precision fittings, fan assemblies and water mills.
