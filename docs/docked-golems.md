# The docked golems

A worker earns its place beside the table. The Assembly Golem peers through a loupe. The Mixer brings its whisk, the Press brings its die, the Artisan carries calipers and the Gardener keeps a cultivator beside its tank. Painting two workers the same color should still leave them recognizable by sight.

The Artisan's own supply buffer now has the shared [Transfer slot](storage-transfer.md),
available from its controls and Buffer screen. Import or export supplies
through a packed table, refinery, upgraded belt or storage-bearing golem;
the tool and paid work stay with the Artisan. Companions expose the same
control for cargo and fitted workshop stock.

![Five docked workers and an overhead shaft in Minecraft](evidence/docked-golems/crew.webp)

## Making a worker yours

Name a vanilla name tag in an anvil, then use it on the dock. Aim at the frame or torso to see the name. Use a vanilla dye to paint its enamel. A wet sponge restores its original role color. The lenses, exposed metal, tread pads and working tools keep their own materials. The name and paint travel with the packed worker when you move it to another station.

The unpainted finishes are brass for Assembly, steel for the Mixer, gunmetal for the Press, copper for the Artisan and bronze for the Gardener.

![An unpainted Press Golem in its dock, with the other workers along the same aisle](evidence/docked-golems/unpainted-press.webp)

## Set a production order

Choose an output on the Artisan, Assembly, Mixer or Press screen, then open **Order**. Artisan, Assembly, Mixer and Press workers default to **Craft 1**. Choose a mode and click **Apply**.

- **Craft** makes the requested number of new output items, regardless of existing stock, then stops. The worker can pick up queued station work while your recipe stays selected. Click **Apply** again for another run.
- **Continuous** keeps the order and resumes when supplies arrive.
- **Maintain stock** replaces items removed from the shared drawer.
- **Until depleted & clear** finishes payable work, then clears its recipe when available ingredients run out. Power, equipment and heat blockers keep the order waiting.

The Gardener and companion default to **Continuous**, so they keep working when supplies or ripe crops become available. Both also offer the finite and stock modes. The Gardener has the same **Order** control. Choose a crop from JEI or a hotbar sample to count its output items. With no crop selected, Craft counts complete harvest or tray-collection actions. A depleted harvest order stays cleared until you apply another order. Packed work and remaining quantities survive relocation. Older continuous orders keep their saved behavior.

For a companion, drop a target from JEI or click its slot with a hotbar sample. **Prev recipe** and **Next recipe** pin a specific recipe. Hover over the target for its full recipe ID. **Auto** lets the companion choose from available supplies again. Choose the recipe before setting a quantity.

The counter adds up that item type across the linked station’s supply drawer. The player’s crafting grid, the Artisan’s private buffer, reachable chests and basin fluid have their own inventories. The Order screen shows paid output from every attached worker under **Work in flight**. For example, if two Press Golems keep one iron sheet in the same refinery, the first pays for a sheet and the second waits. Removing the delivered sheet opens one more job.

Workers finish whole recipes. A target of seven oak planks takes two logs in Crafting mode and delivers eight planks. When a stock order needs kiln preparation, the refinery heats one recipe’s worth of ingredients at a time. One diamond takes eight carbon pellets, leaving the other raw pellets in the drawer. Each chance output still rolls normally. A sequenced assembly claims its primary yield while its workpiece is on the bench. An unsuccessful roll releases the claim and lets the station try again. Fluid outputs use their native basin rules. A full drawer holds a stock order’s paid output in the worker until there is room. Changing the policy applies to its next batch. The stock target and paid goods travel with a packed golem.

## When a worker stops

Look at the dock with Jade or Engineer’s Goggles, or hover over the status in the worker’s screen. The report shows the current order, what the worker is doing, and the workshop coordinates. For a blocked order it shows the elapsed wait and what to change. A Press making Carbon Pellets can tell you how many Coal Dust are missing. An Artisan preparing a stripped log can ask for the axe or Mechanical Saw it needs for that step. Work with a predictable finish shows an estimated time remaining. A missing supply has to arrive before the clock can predict a finish.

To commission a Copperline fabrication plan, choose the output on a Mixer or an Artisan after learning the plan yourself. If an older order asks for a lesson you already know, select the output again at that worker. Give it the same constituents you would put in a Project Table. If a donor machine holds cargo that its plan cannot carry, the worker will ask you to unpack it.

Golems leave solid metal storage blocks in reserve when an order needs ingots. A Press making an iron sheet can use an iron ingot or prepare one from nine nuggets. At a refinery it can request an ingot from ore. To spend an iron block on the job, unpack it yourself in the crafting grid. Workers can still turn a full set of ingots into a block when you order one.

## Reading the mechanism

Start at the bottom. The dock drives a keyed coupling between the two tracks. Look through the open chest frame to see the large gear and smaller pinion turn on fixed centers. The smaller wheel turns faster and in the opposite direction. At the shoulders and elbows the output axes run across the body. The grippers articulate from the wrists, leaving the optics free to follow the work. The tracks carry distinct road wheels and individual shoes. They stay planted while the golem is docked.

Each crafted worker arrives in its own open-frame dock. A shaft entering underneath can continue straight through the top at the same RPM. You can also supply rotation from the rear or overhead. Mine the frame to pick up the worker and dock together. New docks face away from an adjacent Project Table or Advanced Refinery, leaving the front free for departure. The rear connection takes priority; existing front-connected workstations remain supported. Its drawer, job and skill determine what the worker can actually produce. See [Golem reach](golem-reach.md) for the rules for sharing stock and [Mobile golems](mobile-golems.md) for power and registered supply runs.

![Rivet, a cyan Press Golem, working copper at a Project Table](evidence/docked-golems/rivet-at-work.webp)

The worker brings a part into reach. Rivet holds the stock against the anvil on its wrist while the opposing die closes. The Mixer works over the bowl in its free hand.

When changing a pose, measure it with the worker seated in the dock. A wrist can reach the edge of the table in the bare model and still strike its side after the dock scales and positions it. View a complete working cycle from the aisle with an opaque table in front, then place a full block above the upper bearing to check clearance. Verify the indicated rotation by running a real load. The dock GameTests run a Create millstone above each trade, check its sand output, reverse the drive and remove its power.

## Equipment mounts

The rear battery and engine fittings now work. The other mounts below remain candidates for later equipment.

| Mount | First use worth prototyping | How a player could tell it works |
| --- | --- | --- |
| Rear slide rails and contacts | A removable spring battery charged at the dock, plus a separate sealed water engine. | The power page shows the charge. The worker reserves travel power and returns to recharge. |
| Wrist socket | A swappable instrument such as an assay probe for checking a quarry sample. | The player sees the probe take the sample and receives the result in the journal. |
| Gardener seed cassette | Hold a planting reserve of the seed selected on each pot. | After the last mature crop is harvested and its yield exported, the next planting can still begin. |
| Shoulder rail | A small delivery pannier carrying one requested stack between two named stations. | The loaded pannier leaves the first station and empties when the second accepts the shipment. |

Mobile cargo and equipment have one saved owner: the dock. A full destination returns its unaccepted shipment. Packing the dock retains that cargo, revokes its walking trip and disables mobility until reconfigured. Automatic lost-worker detection and replacement remain deferred. The [runtime contract](mobile-golems.md#runtime-contract) describes those boundaries for contributors.
