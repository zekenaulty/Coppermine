# Optional industrial forms

Proposal for #158. Prototype a milling column cutaway first. Its three existing stages can tell a player which stone has run out of feed and which cannot unload. Preserve the compact and belt versions with exactly the same recipes, capacity and processing speed.

## References and tradeoffs

| Model | Lesson | Decision |
| --- | --- | --- |
| Connected display | The visible moving parts in [Create](https://github.com/Creators-of-Create/Create/blob/mc1.21.1/dev/src/main/java/com/simibubi/create/content/fluids/tank/FluidTankBlockEntity.java) can share a controller. [Coppermine's detail renderer](../coppermine/src/main/java/dev/zythis/coppermine/client/MachineDetailClient.java) already draws Create components. | Lowest risk. Add an inspection view only where it exposes hidden state. |
| Functional bay | Mekanism's [evaporation plant](https://wiki.aidancbrady.com/wiki/Thermal_Evaporation_Plant) separates repeatable layers from its controller and access valves. | Allow players to move an awkward port. The cost is maintaining capability and ownership rules. |
| Required structure | The [Mekanism turbine](https://wiki.aidancbrady.com/wiki/Industrial_Turbine) makes interior dimensions meaningful. Compare [Extreme Reactors](https://github.com/ZeroNoRyouki/ExtremeReactors2) in the Big Reactors family and [IndustrialCraft rotor clearance](https://wiki.industrial-craft.net/index.php?title=Kinetic_Wind_Generator). | Reserve full validation for future #148 machines with real internal clearance requirements. Preview the swept volume and first obstruction before consuming parts. |

## Prototype order

### 1. Milling column

Stack two brass inspection drums above a base controller for a 1 × 1 × 3 tower. A vertical glass slit reveals three stones. Show a load marker moving with actual work, a dark empty drum for missing feed and a closed brass flap for rolled output waiting to unload. Let the shaft coast while the marker stalls.

[MillingColumnEntity](../coppermine/src/main/java/dev/zythis/coppermine/MillingColumnEntity.java) owns three independent stones, waiting and working stacks, remaining work and finished products. Read these once to publish a small stage code and progress fraction. Keep bottom and rear ports. The cap must proxy the original top face before covering it. For a read-only prototype place the display beside the machine on a free side. Never overwrite a connected port. Test by filling the outlet and releasing it without another input charge.

### 2. Quarry gantry

Use a 5 × 3 floor, four blocks tall. From left to right show a lifting bucket over the feed, two milling drums and a pair of rolls over the fitted mesh. Leave the front open for orders, the rear for the axle and opposite ends for feed and discharge. Show an extraction stroke only when a source actually supplies material. No terrain changes or bonus drops.

[QuarryRefineryEntity](../coppermine/src/main/java/dev/zythis/coppermine/QuarryRefineryEntity.java) owns stage inputs, work, mesh, order and redstone pause. Show a sample falling between stages only on a committed handoff. Sand and gravel orders stop at their real endpoints. A separate wash-bay variant for a machine with a washing lane adds a fan, a glazed water stripe and output windows. Distinguish low water, no rotation and full output.

### 3. Advanced Refinery gallery

Start with a 3 × 3 pad and the [compact controller](advanced-refinery.md) in the middle. Reserve front access for the workbench, bottom for heat or a port and rear for the shaft. Fit a two-block-high service bay on each free side. The engine bay exposes installed mills and a speed dial. The processing bay displays the active mesh, reservoir level and blocked lane. A discharge hood is optional where the top is free. Link each bay to the relevant Equipment selection under the [component rules](refinery-components.md). Empty sockets remain empty. Extensions grant access and inspection only. Additional processing requires the usual installed components.

## Shared structure contract for #148

* Describe roles, rotations, optional cells, port mappings, clearance and maximum extents in controller-local coordinates. Queue one validation per changed structure. Limit cells visited per tick. Claim all cells together after validation, rejecting overlapping owners. Store dimension, controller position and generation on members. Report the first bad coordinate and permitted replacements.
* Never force chunks. Missing cells in unloaded chunks suspend access until revalidation. An optional gallery falls back to compact processing. An incomplete required turbine accepts no new work and retains paid inputs. Never create a second processor or move an active member separately.
* Only the controller owns inventory, stress, rolls and paid work. A proxy checks generation, permission, loaded owner and original logical face on every call as in [WorkshopFluidPort](../coppermine/src/main/java/dev/zythis/coppermine/WorkshopFluidPort.java). Invalidate old handles before remapping. A closed face closes its proxies. Reject recursive calls and deduplicate routes.
* A broken bay returns only itself. Packing disconnects proxies and leaves frame blocks in place. Only the controller packs contents. [Belt operation](belt-workshop.md) requires no frame or new recipe.
* Animate once per visible controller. Hide duplicate compact details, interpolate sparse server updates and freeze on pause. Use static silhouettes at distance. Avoid item entities, inventory scans during drawing and production ticks on shell blocks.

## Prototype exit tests

Compare compact and expanded machines at equal speed with identical inputs and a fixed recipe seed. Require equal stress, energy, fluids, outputs and pending work. Repeat with full storage, power loss mid-charge, stale ports, controller replacement, split chunks, competing owners, packing and reload. Check all rotations with a belt, chute, conduit and worker. Profile 32 active and 32 idle controllers at close range and distance. A player should be able to diagnose a blocked stage and reach its remedy without opening unrelated menus.
