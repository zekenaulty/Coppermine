# Three more workshops in the Stone village

McBotty reopened [the five-workshop Stone trial](../780-workshops/README.md#three-functioning-mills-and-a-low-ceiling) in a disposable Survival client at 1280 × 720. The build was based on a93e632c with the workshop changes. The development JAR's SHA-256 was `ff8223e44ebad30c681d81617ab333445adeea1d72706a1fd734592ba11f6e71`. Follow-up Fanworks and Assay safety wording came later.

[Guarded forge and wash house](guarded.png) · [All six starter jobs inspected](noticeboard.png)

The board supplied each sheet. The trial used real clicks to accept, anchor and inspect, with commands for terrain, blocks, items, movement, keeping requesters near the board and reading state. The resident needed to be within eight blocks to inspect. The wash and saw lines were already operating before inspection. Removing and rebuilding a corner post and roof cell supplied four changed cells for each new job. Clicking the post instead of ground anchored the wash plan one layer high. Recovering and anchoring at floor level retained the physical work.

| Plan | Ground | Hand crank | Observation on the Depot |
| --- | --- | --- | --- |
| Sawmill | 143, 86, 0 | 141, 87, 2 | Ordinary use sent one oak log to the rear as [one stripped oak log](first-cut.png). A second run with a staged stripped log yielded six oak planks. |
| Wash house | 152, 86, 0 | 148, 87, 2 | One iron fine loaded by hand, then crouch-use on the crank, left [two washed iron grains](washed-grain.png) and fan mark 1. |
| Blast house | 161, 86, 0 | 157, 87, 2 | The Depot took sand through the loading slot. Crouch-use from the handle end made [one glass](fired-glass.png) and fan mark 2. Crouch-use with paper recorded the glass trial. |

## Checking the fire hazard

Fire tick was on and random tick speed was 40 during the trial. The floor was oak planks, the roof spruce slabs and the posts oak fences. The operator staged extra oak immediately above the grate and just outside the stone stop during the blast. Both probes still matched after processing. The upper probe was removed for inspection, then replaced for dismantling. After the drive stopped, an iron pickaxe [removed the grate](opened.png). The pickup appeared, both wood probes survived, and the former grate cell tested as air immediately and again ten seconds later. The Depot still held glass. The grate was staged again for the street view.

A solid catalyst with no fluid or ignition tick removes the source of lava spread. The masonry stop and slab guard the hot current. The observations cover this intact layout. They do not establish safety for exposed jets, altered builds or older chunks containing lava.

## Saved state

After a clean shutdown the dimension registry held eight distinct manual stage 1 records in one village. The three old mill IDs, press and mixer remained. The new IDs started with `72855fd3`, `1b49ac5f` and `ea913c51`, in table order. Their adjacent X ranges were 137–145, 146–154 and 155–163. All three spanned Y 86–94 and Z 0–8. The ledger held six paid plots and 450 village XP. This is a first-stage neighborhood. Connecting it to district power and proving interrupted upgrades are still on [the roadmap](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8170654129).

## Water-powered forge beside the hand-built shop

The same client reopened with all three new outputs still on their Depots. The template command placed `coppermine:village/jobs/blast_house` at 168, 86, 0. The water wheel drove the fan at −8 RPM. From the porch, aim over the stone stop at the far edge of the Depot to use its top face.

- [Fired glass](real-glass.png) carried the blasting mark. Crouch-use with paper recorded the trial.
- Draining the wheel stopped the fan. [Glass put on a fresh Depot by hand](cold-control.png) left the plate blank.
- Restoring the water let the forge turn washed iron grain into one nugget. [After another reload](reopened-heat.png) the Depot still held the nugget and the wheel was turning.

For the [fire check](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8171114687) we added oak walls and overhangs beside both workshops. A tick function in this test save scanned every block within four blocks horizontally and one below through five above each grate (159, 87, 2 and 174, 88, 1). It counted ticks while enabled with both centers loaded, checking for `#minecraft:fire` and `minecraft:lava` with fire tick on and random tick speed 40. The trial included power interruption, reload and removing and replacing the generated grate by command while stopped. [Final counters](monitor.png) showed 2,940 sampled ticks, zero fire and zero lava. The timber checks passed. Repeat this test for any new tier or change to the guards.
