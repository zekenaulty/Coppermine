# Running a shaft through a conduit

Use an Omni Tool to open the port map. Pick the physical arm on the conduit and click **Shaft** to engage just that end. Shift-click **Shaft** to engage both ends of that axis together, or disengage both if already paired. The gold line on a face button marks an engaged end. Hover **Shaft** for signed RPM or an overload warning. Close the entire arm to pause all its domains and reopen it to restore the configured shaft end. Clear both shaft ends before choosing another axis.

New player-placed conduits wait for a real shaft connection. A facing Create shaft or a fitted conduit extends the same axis along a loaded run, one block per tick. A drive is still required for motion. Multiple candidate axes leave the choice to you. Setting either end manually ends automatic fitting for that block, including when you switch both ends off. Previously saved shafts keep their settings.

Use an external gearbox to turn a corner, a gearshift to reverse, cogs for ratios and a clutch to disconnect under redstone control. Ordinary T junctions, crosses and loops still distribute the other resources. They carry torque only along the selected straight path. A device must present a real Create shaft at the point of contact. Neither remote face controls nor the clipboard can create a shaft on a hidden face. Ender Conduits have local shafts only. For a powered wireless jump use the existing Ender Cog and Ender Drive.

## One mill and two crushers

Place two crushing wheels with north–south axles, leaving one block between them east–west. Three blocks south of the wheels, place three adjacent small cogwheels along the east–west line, all with north–south axles. Put a forward industrial heavy mill immediately south of the middle cog and set it to 64 RPM.

* Connect the west cog to its wheel with two north–south conduit shafts.
* Put a powered Create gearshift immediately north of the east cog. Connect it to the east wheel with one north–south conduit shaft.
* Expect −64 RPM west and +64 RPM east. Both wheels must draw material down. If they eject upward, check the mill direction and verify the gearshift has power.

Both branches draw on the same stress capacity. Adding conduit segments does not create extra capacity. Conflicting drive directions, incompatible loops and excessive speeds retain Create's destructive behavior. Stop your drive before changing a live line.

## Engineering and progression

The [eight-piece recipe](../demo/src/main/resources/data/mycraft/recipe/copperline_conduit.json) keeps four copper sheets for heat and FE, uses two andesite alloy braces and puts a shaft, a fluid pipe and redstone in the center row. The pipe is one of four made with two copper sheets and one ingot in Create 6.0.10. A single dust serves the whole batch. Existing conduit blocks, item identifiers and recipes consuming conduits stay valid. No extra fitting is consumed to activate an end.

[The block](../demo/src/main/java/dev/mycraft/copperline/CopperlineConduitBlock.java) implements Create 6.0.10’s `IRotate.hasShaftTowards`. Create’s `RotationPropagator` checks both neighbors for a matching shaft and skips unloaded locations. [The block entity](../demo/src/main/java/dev/mycraft/copperline/CopperlineConduitEntity.java) inherits `KineticBlockEntity`, including source selection, stress and save/load behavior. Changes detach the old path and reattach through Create. No separate energy ledger or chunk tickets are involved. Create may retain a last known speed for an unloaded source until native validation resumes. State-only previews can infer a straight arm pair but cannot distinguish an active shaft from inactive arms at a crossing. Actual propagation and the inspector use the entity's configured axis.

Internal mechanical fittings are deferred for review. A first candidate is a paid gearshift on one fixed pair of opposing ports. Native split shafts need a source direction to apply the modifier on the output side. Such a fitting would need a separate stored item, a physical redstone input, detachment on transitions, one-time recovery on removal and an indicator even on covered shafts. An internal multi-axis gearbox would also need a different junction model and explicit port compatibility. External Create machinery already supplies these behaviors.

[GameTest fixtures](../demo/src/testmod/java/dev/mycraft/copperline/ConduitShaftGameTests.java) exercise the above crusher layout, a live covered conduit with concurrent item traffic, an overloaded refinery and external clutch, a two-path cog loop and a pair of opposing motors. A client check should compare the selected face, rotation direction and signed RPM with a native shaft, then cover the conduit and repeat.
