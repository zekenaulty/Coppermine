# The works quarter

Every new Coppermine settlement now has a works quarter: a street of large production buildings past the last houses. The [job houses](village-jobs.md) are vanilla homes refitted around one machine. A works building is drawn from an empty lot, with a whole production line built in. Each one is also a home with its own resident specialist, bed, crafting table and job site. Each is also an industry plan, so a village specialist can commission one from you.

The quarter has two buildings: the **lumber mill** and the **ore dressing works**. Like the job houses, they appear only in newly generated or placed Coppermine settlements. Existing chunks are not rebuilt on update. Like the village industry, they keep their own materials in every world style, so a generated building still matches its plan.

## Finding it

Follow a street past the last lane. Where no industry continues the road, a cobble-edged works street runs on outward, with a works building on each side. A street lamp marks its end. In the largest villages, a works road may also branch from the middle of a lane into the open ground between two streets.

## Lumber mill

A timber hall on a cobble plinth, with a spruce gable roof and a skylight over a tree pot. In the yard out front are a log stack and lamp posts under a porch canopy. The Sawyer lives in the front-left room, with a storage loft above.

- **How it works.** The tree pot grows oak and drops its harvest in its tray. A conduit behind the saws unloads the tray: oak logs go to the barker saw, and saplings, sticks and apples go to the by-product barrel beside the pot. The barker shaves each log. A second conduit keeps 32 shaved logs on the shelf barrel and sends the rest to the plank saw, whose planks drop into the plank barrel. A small water wheel at the back drives both saws.
- **What you take.** Shaved (stripped) oak logs from the shelf barrel, oak planks from the plank barrel, and saplings and sticks from the by-product barrel.
- **Keeping it running.** The pot spends one bone meal every 200 ticks. Put bone meal in the barrel just inside the door. A ceiling conduit carries it to the pot, and only bone meal goes in. The pot never uses up its water.

## Ore dressing works

A stone wash hall with a low slate roof, and behind it a taller mill keep with battlements. The mill tower rises out of the keep to a slate pyramid and a copper lightning rod. The Ore Dresser lives in the front-left room. Gravel and cobble heaps fill the fenced spoil yard behind the hall.

- **How it works.** At the top of the tower, a drill takes cobblestone from a sealed lava-and-water generator. Three millstones grind it down the tower, from cobblestone to sand, then gravel, then iron fines. A conduit under the last millstone sorts the output. Iron fines go to the depot in the wash bay, where a fan blows through water onto them. Flint and coal dust go to the by-product barrel. The conduit takes only washed iron grain off the depot and puts it in the grain barrel. A water wheel at the back drives the whole line along a shaft on the east wall.
- **What you take.** Washed iron grain from the grain barrel beside the wash bay, and flint and coal dust from the by-product barrel. The line feeds itself and needs no supplies.

## Residents and trades

The **Sawyer** works at a **Sawbench** and the **Ore Dresser** at a **Dresser's Buddle**. Both are real villager workstations, so a crafted one can employ an unemployed villager at your base. Each employs only its own profession.

| Profession | Novice | Apprentice | Journeyman | Expert | Master |
| --- | --- | --- | --- | --- | --- |
| Sawyer | Buys 16 oak logs; sells 16 oak planks | Sells 6 stripped oak logs; buys 8 oak saplings | Sells a tree pot | Sells a Sawbench; sells a mechanical saw | Sells 32 stripped oak logs for 5 emeralds |
| Ore Dresser | Buys 24 cobblestone; sells 4 flint | Sells 6 iron fines; sells a millstone | Sells 6 washed iron grain; sells 6 coal dust | Sells a Dresser's Buddle | Sells 6 washed copper grain; sells 6 washed zinc grain |

| Job site | Recipe |
| --- | --- |
| Sawbench | An iron ingot over three logs, over two sticks at the corners |
| Dresser's Buddle | A stick over cobblestone, a water bucket and cobblestone, over smooth stone, an andesite alloy and smooth stone |

## Industry commissions

Both buildings are on the [industry board](village-industry.md), under the **works** district. Ask the resident specialist, build the plan, and run it until it proves real production.

| Commission | Specialist | Proof | Golem cargo | Reward |
| --- | --- | --- | --- | --- |
| Lumber mill | Sawyer | The plank saw cuts planks | Eight bone meal to the barrel inside the door | A tree pot |
| Ore dressing works | Ore Dresser (village rank 2, 100 reputation) | The last millstone grinds, and the wash depot washes | None | Two millstones |

The lumber mill's cargo is useful: the delivered bone meal feeds the pot through the ceiling conduit. Both commissions appear in the quest book under **The Village on the Clock**. `/coppermine village industry dictionary` lists both plans with their materials. A Ponder scene for each is on the Survey Compass and on the building's own job site.

## How a village places them

The settlement lays out its roads, industry and houses first, so the works quarter never takes a job house's ground. A works street then grows outward from each open road end, one 17-block segment at a time. It continues while the segment stays clear and inside the settlement's reach, two blocks short of the 80-block limit. Each segment has a doorway on either side, and each takes a works building not yet built. Segments past the last building are not laid. If no works building fits on a street, the end keeps its usual lamp. Middle-of-lane works roads only fill in for buildings the streets could not place.

Each works building appears at most once per village. The [layout test](#tests) covers 144 layouts: every world style, all three sizes and twelve seeds. Every one has both buildings, clear of every other piece and inside the settlement's reach.

## Authoring rules

`scripts/village_works.py` draws both buildings cell by cell from an empty lot. It also writes the works road and street, the `works` pool, the plan dictionary `works_dictionary.json`, and the Ponder previews. It writes the job-site models, recipes, loot and tags, the profession outfits, the industry advancements and the empty GameTest lot. With `nbtlib` 2 and Pillow installed, run from the repository root:

```sh
python scripts/village_works.py
python scripts/village_works.py --check
```

- x is the width, z the depth away from the street, and y = 0 the floor layer. The `building_entrance` jigsaw sits in the floor layer at z = 0, pointing north at the street.
- Keep buildings 16 blocks tall at most, so a settlement stays within its height limit.
- Every empty cell is written as air, so a building clears the ground it stands in.
- Templates keep the block shapes they are given. The script joins panes, bars and fences itself. Lanterns stand on a full block or a fence, or hang under a full block.
- A plan compares only stable properties. It ignores the ones a neighbor, a hand or the world rewrites: pane and fence sides, stair shapes, doors, bed occupancy, hopper and barrel state, chute shape, and fluids.
- Conduit ports and closed sides are saved by face, and a template copies block entity data unturned. The `works` pool therefore places its buildings through the `coppermine:works` processor list. That list's `coppermine:conduit_turn` processor turns the saved faces with the building. Any new structure with configured conduits needs the same list.
- Each building needs exactly one job site, crafting table, bed and resident, and one entrance jigsaw on the street face. Its proofs must name real cells, and a drop-off must be a barrel. The script checks all of these.

## Tests

`VillageWorksGameTests` places each building from its pool element, the way a village does, and turned. The lumber mill is turned a quarter clockwise and the dressing works a quarter counterclockwise. The tests check that every cell matches the plan, that the industry board recognizes the building, and that it houses one resident specialist. Each test then checks real production: shaved logs, planks and delivered bone meal for the mill, and ground and washed iron grain for the works. Other tests check the conduit turn for every rotation and mirror, the works quarter layouts, and the specialists' trades and job sites. In the current run, the turned mill shelves logs and cuts planks within about 240 ticks of its tray filling, and the turned dressing works fills its grain barrel within about 1,170 ticks.
