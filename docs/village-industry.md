# The Village on the Clock

The Village Works introduces construction commissions and local reputation. **The Village on the Clock** adds specialist contracts for production, transport and stewardship. Quarryworks teaches the machines, Fanworks teaches processing with water and heat, Toolmaking introduces the golem crew, and Resonance teaches freight. Their existing milestones also work in villages.

Trade with a specialist near a bell and choose **Commissions**, or use a [village noticeboard](village-works.md#the-village-noticeboard). You can also crouch-use a resident with an empty main hand. A Mason starts with the watch store. A Line Fitter requests ore mills and refineries. Armorers commission presses and the wash-and-kiln plants. Toolsmiths oversee mixers and refinery crews. Farmers need a productive Gardener. Cartographers dispatch crews and commission receiving yards.

Stand at one corner of a build site facing its length. The block under your feet is the blueprint floor origin. In the unrotated plan, the width extends east and the depth extends south from the origin. For a handheld plan, choose **Accept** and place the sheet on the ground corner. For the command route, run `/coppermine village industry plan` for the material list, orientation and highlights. Build the plan or commission a suitable generated building. After you demonstrate fresh production, choose **Inspect and claim** at any board or trading resident in the same village. Check the [inspector and credit](village-works.md#inspection) first. The result advances your trade, your relation with the resident, and your local reputation. It also gives the settlement shared XP, the district a skill rank, and that resident experience in its current profession.

| District | Commission | Working proof |
| --- | --- | --- |
| Industry | Cobble feed ore mill | A powered Cobble Crucible supplies the three milling passes |
| Industry | Cobble feed crushing plant | The two-pass gravel column supplies the paired rolls |
| Industry | Wash and kiln mill | Iron fines reach the washer and the kiln produces metal |
| Industry | Wash and kiln crushing plant | Mixed fines are filtered, washed and turned into metal |
| Industry | Quarry refinery station | A real roll batch finishes |
| Industry | Advanced refinery crew hall | A coupled Artisan finishes and deposits the ordered batch |
| Industry | Press crew shed | A powered Press Golem delivers its requested batch |
| Industry | Mixer crew shed | A powered Mixer Golem delivers its requested batch |
| Agriculture | Gardener crew yard | A Gardener retains a crop or tree harvest from a local or registered remote pot |
| Logistics | Village dispatch post | A mobile golem delivers eight shafts |
| Logistics | Freight receiving yard | A mobile golem delivers eight copper ingots |
| Civic | Mason's watch store | The store matches the inspected blueprint |
| Works | Lumber mill | The plank saw cuts planks, and a mobile golem delivers eight bone meal to the pot's barrel |
| Works | Ore dressing works | The last millstone grinds and the wash depot washes iron fines |

The basic ore lines retain fines and byproducts in barrels. Advanced lines collect mixed products in a staging barrel, pass only suitable fines through the Precision Chute, and retain the kiln's metal nuggets in the lower barrel. Generated washers come filled with water. A player-built washer needs one bucket. For the chute filter, use iron fines in a mill and add copper and zinc fines in a crushing plant. Set the milling column to three passes for a mill or select its **stop at gravel** setting for the crushing line. Stock the fuel barrel to the side of the kiln with charcoal. Clear the retained byproducts as storage fills.

The two works commissions are the buildings of each settlement's [works quarter](works-quarter.md), issued by their resident Sawyer and Ore Dresser.

## Dispatching workers

Install a Workshop Coordinator in a Project Table or Advanced Refinery coupled to a mobile golem. Fit and charge a Spring Cell and leave a clear walking exit. Keep the receiving barrel, route and dock within the loaded area and within the worker's configured range. Put the quoted materials in the workshop drawer. After the receiving blueprint passes its structure check, stand by the workshop and run `/coppermine village industry dispatch <dock x y z>` using the dock's block position.

The worker reserves only the remaining required quantity, walks to the designated barrel and credits only the amount the barrel accepted. An unavailable or canceled order returns undelivered cargo to the dock. Ordinary golem orders resume afterward. Talk to the Cartographer again to settle the commission. For crossings between dimensions, build a Transit Node freight service first and dispatch the worker from the receiving dimension.

A village has a shared level and separate Industry, Agriculture, Logistics and Civic skills. Residents train in their current profession independently of their merchant level. A [Village Noticeboard](village-works.md#the-village-noticeboard) shows every contract in the village, including locked ones with all three requirements and the specialist who would issue each. The early open jobs help settlements qualify for the larger production lines. More than one player can contribute to the settlement. Each commissioned footprint has one claim.

## Using the schematic dictionary

Run `/coppermine village industry dictionary` to list plans and inspect their dimensions and materials. Ponder the Survey Compass to view the catalog in layers. The Milling Column and Hydraulic Washing Chamber also have direct Ponder entries. The preview illustrates the build and its processing stages. The running machines in the world provide the actual production witness.

Fresh expedition villages add one building in small sites, four in medium sites and nine in large sites. Industrial roads extend the original street network. Nether and End settlements can request construction after founding with a bell and native resident. Underworks and survey vaults gain supply shelters or salvage cages alongside existing ruins. The dictionary also contains standalone assay and contraption builds. Use the plan's printed structure ID in a structure block for creative layout review.

The versioned authoring source is `scripts/village_schematics.py`. Each entry emits an ordinary Minecraft structure, its Ponder copy, and the block positions and production checks read by the server. Build with `python scripts/village_schematics.py` and verify with `python scripts/village_schematics.py --check`. The FTB chapter is `coppermine/content/chapters/12-village-industry.json`. Existing quest IDs and published structure paths stay valid. Ponder registration follows the [Create 1.21.1 addon example](https://github.com/Creators-of-Create/Create/blob/mc1.21.1/dev/src/main/java/com/simibubi/create/foundation/ponder/CreatePonderPlugin.java).
