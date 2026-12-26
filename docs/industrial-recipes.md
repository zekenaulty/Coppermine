# Building the industrial parts line

Check `/coppermine difficulty` before laying out a factory. JEI shows the active recipes. Changing difficulty changes the construction of specific machines. Your installed equipment, water-wheel output, gearing ratios, ore yields and smelting times stay the same.

**Easy** shortens the first production line. A small cog and large cog make one Mill Gear Stage. The Integrated Kiln takes a furnace, a hopper, two chests and two copper ingots. Solar panels take ingots directly. The Refinery Works still needs both Crushers, one inside the Quarry Refinery, and the mill and wheel lessons.

**Normal** uses the standard construction materials. Before converting the second Crusher and the Quarry into Works, feed cobbled deepslate to a powered Paired Roll Crusher. Run cobblestone on a Quarry Refinery set to full line with the mesh removed. Check both lessons on the Works plan at a Project Table. Empty the machines before packing them for assembly. The grit and fines can go into your next project.

**Expert** adds a shared parts line. Start by powering an ordinary Create Mechanical Press and Mechanical Saw. Neither tool needs one of the new parts. A press over a depot produces sheets. A press over a basin makes seals. A single press can do both jobs if you swap the equipment beneath it.

**Extreme** gives frame and regulator production a sustained load. Build the two parts lines side by side, then split off a few single frames for the saw. An eight-bushing batch equips four gear stages. One pair of banks can finish a Kiln. Panels, heat receivers and steam engines use a single regulator alongside a frame bank. This matters at scale because a Master Solar Hearth consumes 64 heat receivers.

## What to stock

| Output | Inputs | Where |
| --- | --- | --- |
| 1 Pressure Frame | 2 iron sheets, 1 copper sheet | Crafting grid |
| 8 Mill Bushings | 1 Pressure Frame | Mechanical Saw |
| 1 Ceramic Seal | 2 quartz chips, 1 clay dust | Mechanical Press over an unheated basin |
| 2 Ceramic Seals | 4 quartz chips, 2 clay dust | The same press. It runs this batch first whenever it fits |
| 1 Thermal Regulator | 1 glass, 1 copper sheet, 1 Ceramic Seal, 1 smooth stone | Crafting grid |
| 1 Reinforced Frame Bank | 4 Pressure Frames, 2 Ceramic Seals, 2 smooth stone | Crafting grid |
| 1 Thermal Regulator Bank | 4 Thermal Regulators, 2 Pressure Frames, 2 glass | Crafting grid |

A Fiber Mesh and a handful of four sand in running water supply the chips and dust for one seal. Fit the mesh on a powered sifting line as demand rises.

For one **pair of banks**, budget 6 frames, 4 regulators, 2 additional seals, 2 additional smooth stone and 2 additional glass. That expands to 12 iron sheets, 10 copper sheets, 6 seals, 6 smooth stone and 6 glass. These are the parts alone. The machine still needs its ordinary working components. The recipe book unlocks the grid recipes as you collect their ingredients. The six part IDs stay registered in every world so a later profile change preserves existing stock.

### Cutting Mill Bushings

A Pressure Frame becomes eight Mill Bushings at a **Mechanical Saw** facing up. This cut is the same on every difficulty: difficulty never changes saw recipes. Expert gear stages take 1 bushing each and Extreme stages take 2, so one frame covers eight Expert stages or four Extreme ones.

* **At a saw.** Power the saw with a water wheel or a Hand Crank, then drop a frame on top. A [companion](companion.md) can turn the crank for you. The saw cuts a frame in about 10 seconds at 8 RPM and about 1 second at 256 RPM.
* **With an Artisan.** Power the Artisan and drag a Mill Bushing from JEI onto its screen. It picks Process mode and the saw cut by itself. Put frames in its table's drawer. The Artisan uses a Mechanical Saw or an Omni-Tool fitted with a **Saw Arbor**, taking either from its tool slot, its buffer or the drawer. It takes about 10 seconds per frame at 32 RPM and about 1.3 seconds at 256 RPM.

A Mechanical Saw does not wear. An arbor Omni-Tool loses one durability per frame and learns one woodcutting. Either way, the Artisan gains one point of Cutting practice per frame. These figures come from the GameTests for #432 and #398.

### Pressing in a basin

Load chips and dust two to one, for example 8 chips and 4 dust, then turn the crank. Every pair becomes seals, in either loading order, up to full stacks of 64 chips and 32 dust.

When the press starts, it takes the recipe with the most ingredients that the basin can complete. It repeats that recipe until it no longer fits, then chooses again. It counts the basin's finished goods as ingredients too, so it can press what it just made.
- Chips and dust have four-item conversions into quartz and clay balls. Four quartz make a quartz block, four quartz blocks make quartz bricks, and four clay balls make a clay block.
- The two-seal batch outranks those conversions, so leftover chips or dust are only compacted after the seals are made.
- A load with just one seal's worth beside four spare chips or dust, such as 4 chips and 1 dust or 2 chips and 4 dust, compacts the spare into quartz or a clay ball instead of making the seal.

Set the basin's output filter to Ceramic Seal to make only seals. A filtered basin leaves the surplus in place. Take finished goods out, or filter, before loading other press jobs into the same basin.

Under constant power the press starts on whatever it can make as each item arrives. Chips poured in alone become quartz before the dust follows. Load the dust first, or use the filter, when feeding a running press.

The diamond chain behaves the same way. Eight coal dust and a flint make a carbon pellet with nothing competing for them. A heated press makes a diamond from eight fired carbon pellets and one quartz. Heat the basin before adding the quartz: an unheated basin turns four quartz into a quartz block. Quartz left over after the diamonds also becomes a quartz block, and nine diamonds left in the basin become a diamond block. Load eight pellets per quartz, and set the output filter to Diamond for repeated batches.

## Where the parts go

On **every difficulty**, the [Industrial Foundry](industrial-foundry.md) uses two Pressure Frames and one Thermal Regulator. Its first casting needs four iron blocks, a water bucket and a reusable Bed Mold.

| Machine | Expert | Extreme |
| --- | --- | --- |
| Mill Gear Stage, including direct Compound Gearbox upgrades | 1 bushing per stage | 2 bushings per stage |
| Coppermine Conduit, batch of 8 | Frame and seal | Frame bank and regulator |
| Remote Conduit or Remote Cog, paired ends | Frame and electron tube | Frame bank and precision mechanism |
| Solar Thermal Panel, batch of 3 | Frame and regulator | Frame bank and regulator |
| Solar Heat Receiver | Frame and regulator | Frame bank and regulator |
| Integrated Kiln | Frame and regulator | One of each bank |
| Paired Roll Crusher or Quarry Refinery | 2 frames each | 2 frame banks and 2 Geared Tool Bearings each |
| Refinery Works | Frame and Geared Tool Bearing | One of each bank and a Geared Tool Bearing |
| Hydraulic Washing Chamber | Seal | Regulator |
| Thermal Exchanger | Regulator | One of each bank |
| Create Mechanical Pump | Seal | Seal and 2 bushings |
| Create Mechanical Crafter, batch of 3 | 2 bushings | 2 bushings and 2 frames |
| Create Rotation Speed Controller | Geared Tool Bearing | Geared Tool Bearing and 2 electron tubes |
| Create Steam Engine | Frame and seal | Frame bank and regulator |

The table highlights what changes. Use JEI for the full recipe and exact slots. Intermediate machines carry their costs into later assemblies once. The Advanced Refinery still combines the same five machines, including the Project Table that carries your supplies.

## Editing a profile

The [profile folders](../coppermine/src/main/resources/data/coppermine/industrial_profiles) contain complete replacements at the target namespace and original recipe path. For example, `expert/create/crafting/kinetics/mechanical_pump.json` overrides `create:crafting/kinetics/mechanical_pump` on Expert. Keep the serializer, product, yield and fabrication receipt unchanged. Omitting a file leaves that profile on the underlying recipe. The [six shared part recipes](../coppermine/src/main/resources/data/coppermine/recipe/industry) are ordinary grid or Create recipes.

If you edit the Mill Gear Stage, also change each of the six direct Compound Gearbox recipes by the same amount. The separate stage and train shortcuts already consume paid components. Charge those components once. [IndustrialRecipeGameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/IndustrialRecipeGameTests.java) checks the installed serializers, matching grids and native saw and press paths.
