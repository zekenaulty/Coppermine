# Running a shaft through a conduit

Place a conduit against a facing Create shaft or another fitted conduit. New player-placed segments follow adjacent shafts through loaded blocks, one hop per tick. An undriven line sits still. Old saved settings stay in place.

Open the port map with the Omni Tool. Click **Link shaft** or **Cut shaft** for one end, or Shift-click for both ends of an axis. The first manual change pins that block’s configuration, even if you turn every shaft off. The gold line marks each coupled end. Hover the button to check the selected face’s signed RPM or an overload warning. Closing an entire arm pauses all its domains and preserves its fitting for reopening.

## Turning and splitting a drive

Fit a second axis to engage the bevels. A straight run keeps its direction. An elbow, tee or planar cross follows Create’s gearbox rules. With +32 RPM entering from the west, expect −32 east, −32 north and +32 south. Removing the last perpendicular fitting restores a straight shaft, so the east output returns to +32. Stop the drive before changing a running line.

Three-axis junctions use two staggered 1:1 crowns on the east–west sleeves. Turning between a vertical arm and a north–south arm crosses two meshes via the common sleeve. All coupled branches run at the same absolute RPM and share the drive’s stress capacity. There is no independent wheel speed, gear selection or extra fuel cost. Cargo travels through the open center independently of shaft motion.

External Create cogs, gearshifts and clutches still handle ratios, reversal and redstone control. Only a neighboring physical shaft can drive a port. Neither remote face controls nor the clipboard can create a shaft on a hidden face. Ender Conduits have local shafts only. For a wireless jump use an Ender Cog and Ender Drive.

## One mill and two crushers

Place two crushing wheels with north–south axles, leaving one block between them east–west. Three blocks south of the wheels, place three adjacent small cogwheels along the east–west line, all with north–south axles. Put a forward industrial heavy mill immediately south of the middle cog and set it to 64 RPM.

* Connect the west cog to its wheel with two north–south conduit shafts.
* Put a powered Create gearshift immediately north of the east cog. Connect it to the east wheel with one north–south conduit shaft.
* Expect −64 RPM west and +64 RPM east. Both wheels must draw material down. If they eject upward, check the mill direction and verify the gearshift has power.

Both branches draw on the same stress capacity. Adding conduit segments does not create extra capacity. Conflicting drive directions, incompatible loops and excessive speeds retain Create's destructive behavior. Stop your drive before changing a live line.

## Engineering and progression

The [eight-piece recipe](../coppermine/src/main/resources/data/coppermine/recipe/copperline_conduit.json) keeps four copper sheets for heat and FE, uses two andesite alloy braces and puts a shaft, a fluid pipe and redstone in the center row. The pipe is one of four made with two copper sheets and one ingot in Create 6.0.10. A single dust serves the whole batch. Existing conduit blocks, item identifiers and recipes consuming conduits stay valid. No extra fitting is consumed to activate an end.

[The block](../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitBlock.java) implements Create 6.0.10’s `IRotate.hasShaftTowards`. Create’s `RotationPropagator` checks both neighbors for a matching shaft and skips unloaded locations. [The block entity](../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitEntity.java) uses Create’s `SplitShaftBlockEntity` to supply a per-face sign while Create owns source selection, stress and save/load behavior. Changes detach the old path and reattach through Create. No separate energy ledger or chunk tickets are involved. Create may retain a last known speed for an unloaded source until native validation resumes. State-only previews can infer a straight arm pair but cannot distinguish an active shaft from inactive arms at a crossing. Actual propagation and the inspector use the entity's configured faces.

[GameTest fixtures](../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitShaftGameTests.java) exercise the above crusher layout, a live covered conduit with concurrent item traffic, an overloaded refinery and external clutch, a two-path cog loop and a pair of opposing motors. A client check should compare the selected face, rotation direction and signed RPM with a native shaft, then cover the conduit and repeat.
