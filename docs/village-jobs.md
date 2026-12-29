# Village job houses

Fresh Coppermine expedition and placed settlements have five Coppermine job houses. Each starts from a vanilla plains building, refitted around a small Create line. Each house is a home: one bed, a crafting table, the job site and a resident who already holds the job. Each line has its own small water wheel, driven by a contained trough sunk into the floor.

These houses belong to Coppermine's settlement layouts; they are not added to every ordinary vanilla village in the Wilds. Existing chunks and player buildings are not rebuilt on update. Explore a newly generated Coppermine settlement to find the renovated houses. See [village workshop houses](village-workshop-houses.md) for the architecture changes and older industrial commission compatibility.

| House | Built from | Machine | Resident and job site |
| --- | --- | --- | --- |
| Sand mill | Mason's house | A stone-lined annex with oak framing, windows and a slate gable encloses the cobblestone generator, drill and millstone. A chute fills the collection barrel with sand. | Miller, Miller's Quern |
| Crushing house | Armorer's house | A glazed, gabled hall holds two opposing Create crushing wheels, an upper input hopper and a collection barrel beside the guarded aisle. | Crusher, Crusher's Anvil |
| Washhouse | Tannery | Under the copper-trimmed yard awning, a fan blows through a water basin onto a depot. | Washer, Wash Tub |
| Blast house | Weaponsmith | A fan in the back wall blows through a Sealed Blast Grate onto a guarded depot. Masonry piers, stone roof trim and a brick flue frame the porch. | Smelter, Casting Bench |
| Pressing house | Toolsmith's house | The L-shaped timber home keeps its crossed oak gables. A mechanical press stands over a depot, driven by gearing recessed into the back wall. | Presswright, Presswright's Bench |

## Using the workshops

The machines are open to everyone and run while their chunks are ticking. The Miller's generator supplies its own cobblestone; bring the material you want to process to the other houses. Residents trade and restock at their job sites, while the visible Create machinery performs the processing. Leave room in the collection barrel or take finished items from a depot before loading another batch.

- **Sand mill:** Follow the new side doorway from the mason's home into the annex and collect sand from the barrel nook. The wheel remains visible beneath a raised service porch; its ladder reaches the upper gearing. The masonry enclosure keeps the generator's water and lava contained. The line needs no player-supplied cobblestone or furnace fuel.
- **Crushing house:** Go through the armorer's rear doorway and the covered passage into the crushing hall. From the customer aisle, put gravel into the high input hopper above the wheels and collect iron, copper and zinc fines plus clay dust from the barrel at the guard rail. The normal recipe's chance byproducts are retained too. Input and collection are reachable from the aisle without standing between the wheels.
- **Washhouse:** Set iron fines on the depot under the yard awning and take back washed iron grain. The ordinary fan also processes other inputs with matching washing recipes.
- **Blast house:** Carry washed grain to the depot at the front of the forge and collect the resulting nuggets. Stand on the porch and aim over the stone stop at the far half of the depot’s top. The water wheel runs the fan. The sealed grate supplies heat without a lava source.
- **Pressing house:** Enter the toolsmith's home and use the clear aisle to reach the depot beneath the press. Put a copper or iron ingot on it and collect the sheet after the stroke finishes. Other inputs follow their normal pressing recipes. The entrance sign and shop window identify the working area.

The crusher supplies the fines used by the washhouse and forge. The Presswright supplies early metal sheets for further construction. These are separate jobs with their own machinery and homes. Past the houses, each settlement's [works quarter](works-quarter.md) adds two larger production buildings: a lumber mill and an ore dressing works.

## Making an older blast house safe

Existing chunks keep their original blocks. An old weaponsmith conversion can contain **two lava sources**, even when you see only one in the fan line. Stone trim alone gives no assurance against ignition. Keep wood and other flammable blocks away while working.

1. Stop the wheel or disconnect the drive. Empty the depot. From a safe position collect **both** lava sources with buckets. Check the cell between the fan and depot and the one beside it. Wait for any flows to clear.
2. Use one lava bucket to craft a [Sealed Blast Grate](village-works.md#wash-and-blast-houses). Put it between the fan and depot. Fill the adjacent former lava cell with stone bricks.
3. End the draft with a full stone brick block immediately beyond the depot. Fit a **top-half** stone brick slab in the block above the depot so the top face remains reachable over the guard. Keep the porch clear. The smaller hand-built design loads from the side and uses a lower slab.
4. Reconnect the drive and test with sand. Keep people and animals out of the stream. Stop the drive before opening the guard or removing the grate.

## Residents and trades

Each job site is a real villager workstation. A crafted one at your base can employ an unemployed villager, and a resident needs its own site to restock its trades.

| Profession | Novice | Apprentice | Journeyman | Expert | Master |
| --- | --- | --- | --- | --- | --- |
| Miller | Buys 24 cobblestone; sells 12 sand | Buys 20 wheat; sells a millstone | Sells 8 gravel | Sells a quern | Sells a mechanical drill |
| Crusher | Buys 16 gravel; sells 4 flint | Sells 6 iron fines; sells 6 copper fines | Sells 6 zinc fines | Sells a Crusher's Anvil | Sells 4 chutes |
| Washer | Buys 10 gravel; sells 6 clay | Sells an encased fan | Sells 6 washed iron grain | Sells a wash tub | Sells 6 washed gold grain |
| Smelter | Buys 15 coal; sells 8 glass | Sells a depot; sells 10 bricks | Sells 2 iron ingots | Sells a casting bench | Fills a bucket with lava |
| Presswright | Buys 12 copper ingots; sells 3 copper sheets | Buys 8 iron ingots; sells 2 iron sheets | Sells a depot | Sells a Presswright's Bench | Sells 2 golden sheets |

The Crusher does not sell crushing wheels. Trade quantities and stock levels are defined in [VillageJobs.java](../coppermine/src/main/java/dev/zythis/coppermine/VillageJobs.java).

## How a village places them

Lane plots try every job house the village has not built yet before their usual buildings. Workshop plots and lane home plots both take them. The fitter, farm and plaza homes are reserved first; the homes stay vanilla because they bring the first adult and the spare beds. Small villages extend one lane along each of two streets to make room for all five jobs without lengthening their maximum reach. Building footprints still have to clear roads, industry and neighbors. A workshop plot repeats a job house only when nothing else fits it.

The [current native qualification](evidence/village-workshops/gametest-receipt.txt) checks 96 layouts across world styles, all three settlement sizes and eight seeds: all five job houses appear in each, for 480 job houses in total.

## Authoring rules

`scripts/village_jobs.py` builds the houses from the vanilla templates in the Minecraft client resources produced by the NeoForge development setup. It discovers the pinned resource jar in normal, test and release build directories. The mill, crusher and press builders live in separate `village_house_*.py` modules beside the entry point. The script also writes the `jobs` pool, the job site models, recipes, loot tables and tags, and the profession outfits. With `nbtlib` 2 and Pillow installed, run from the repository root:

```sh
python scripts/village_jobs.py
python scripts/village_jobs.py --check
```

`--check` regenerates into a temporary directory and compares the committed structures, pools, job-site assets and profession textures without changing them. It ignores gzip header differences and compares textures by pixels.

- Keep the original building recognizable. Change only what the job needs, and keep the vanilla materials so village styles restyle the new parts too.
- Every edit names the vanilla block it replaces. If Mojang changes a template, the script stops instead of writing a broken house.
- One job per house. A product that needs more steps gets a bigger building, not a second job.
- Power comes from the water race. Two trough cells sit under the wheel: a source and its one-step spill, closed at both ends. Their flow turns the wheel at 8 RPM and the water never moves. The house gains one layer below its floor for the trough bed, so its entrance stays at street level.
- Template fluids are placed already settled. The mill generator's first block is placed as cobblestone, so the drill starts the cycle even if worldgen never ticks the fluids.
- Lava is capped above by solid stone across its whole 3 by 3, with no flammable block beside it, so it cannot light the house.
- Create blocks carry no saved data. Each makes its own block entity when its chunk loads.
- Every house needs exactly one water wheel over its trough, one bed, one crafting table, one job site, one resident and its `building_entrance` jigsaw on the street face. The script checks all of these.

`VillageJobGameTests` builds each house the way a settlement does, in a village style and a rotation, and checks real sand production, retained crushing output, copper and iron pressing, washing and blasting. It also checks that each job site employs only its own profession, every merchant level has valid stock, and generated villages build every job house. See the [validation receipt and native screenshots](evidence/village-workshops/README.md).
