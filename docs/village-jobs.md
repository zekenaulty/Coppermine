# Village job houses

Every survey village has three Copperline job houses. Each is a vanilla plains building, refitted around a small Create line. Each house is a home: one bed, a crafting table, the job site and a resident who already holds the job. All three machines run from the same water race, a small water wheel in a trough sunk into the floor.

| House | Built from | Machine | Resident and job site |
| --- | --- | --- | --- |
| Sand mill | Mason's house | A mill tower in the back yard. A cobblestone generator feeds a drill, the drill drops each block onto a millstone, and a chute fills a barrel with sand. | Miller, Miller's Quern |
| Washhouse | Tannery | Under the yard awning, a fan blows through a water basin onto a depot. | Washer, Wash Tub |
| Blast house | Weaponsmith | A fan in the back wall of the lava forge blows through the lava onto a depot in its front wall. | Smelter, Casting Bench |

The depots are open to everyone. Set iron fines on the washhouse depot and take back washed grain. Carry the grain to the blast house depot and take back nuggets. The mill's barrel fills with about one sand every fourteen seconds.

Each job site is a real villager workstation. A crafted one at your base can employ an unemployed villager, and a resident needs its own site to restock its trades.

| Profession | Novice | Apprentice | Journeyman | Expert | Master |
| --- | --- | --- | --- | --- | --- |
| Miller | Buys 24 cobblestone; sells 12 sand | Buys 20 wheat; sells a millstone | Sells 8 gravel | Sells a quern | Sells a mechanical drill |
| Washer | Buys 10 gravel; sells 6 clay | Sells an encased fan | Sells 6 washed iron grain | Sells a wash tub | Sells 6 washed gold grain |
| Smelter | Buys 15 coal; sells 8 glass | Sells a depot; sells 10 bricks | Sells 2 iron ingots | Sells a casting bench | Fills a bucket with lava |

## How a village places them

Lane plots try every job house the village has not built yet before their usual buildings. Workshop plots and lane home plots both take them. The plaza homes stay vanilla, because they bring the first adult and the spare beds. A workshop plot repeats a job house only when nothing else fits it. Every layout the tests generate, in every world style and size, builds all three exactly once.

## Authoring rules

`scripts/village_jobs.py` builds the houses from the vanilla templates in the Minecraft client resources, which the dev setup unpacks under `build/moddev/artifacts`. The script also writes the `jobs` pool, the job site models, recipes, loot tables and tags, and the profession outfits. Run `py -3.13 scripts/village_jobs.py` from the repository root.

- Keep the original building recognizable. Change only what the job needs, and keep the vanilla materials so village styles restyle the new parts too.
- Every edit names the vanilla block it replaces. If Mojang changes a template, the script stops instead of writing a broken house.
- One job per house. A product that needs more steps gets a bigger building, not a second job.
- Power comes from the water race. Two trough cells sit under the wheel: a source and its one-step spill, closed at both ends. Their flow turns the wheel at 8 RPM and the water never moves. The house gains one layer below its floor for the trough bed, so its entrance stays at street level.
- Template fluids are placed already settled. A generator's first block is placed as solid stone, so breaking it starts the cycle even if worldgen never ticks the fluids.
- Lava is capped above by solid stone across its whole 3 by 3, with no flammable block beside it, so it cannot light the house.
- Create blocks carry no saved data. Each makes its own block entity when its chunk loads.
- Every house needs exactly one water wheel over its trough, one bed, one crafting table, one job site, one resident and its `building_entrance` jigsaw on the street face. The script checks all of these.

`VillageJobGameTests` builds each house the way a settlement does, in a village style and a rotation, and checks that it works: washing, blasting, and sand in the mill's barrel. It also checks that each job site employs only its own profession, and that generated villages build every job house.
