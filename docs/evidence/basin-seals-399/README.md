# #399 Ceramic Seals and diamonds in a basin under a hand-cranked press

McBotty reran the original basin report's cases in a real client, following #414's workshop checks. The scene is `tools/mcbotty/scenarios/basin_seals.py`: Creative Superflat, window 1280×720, GUI scale 3, main at `8b34ebbb`.

## Scene
- **Rig.** A basin sits two blocks under a Mechanical Press, with a Hand Crank on the press's shaft. The player holds use on the crank. The press's saved speed read 32 RPM in every case.
- **Fresh start.** Each case starts with a fresh, empty basin.
- **Loading.** Stacks are dropped onto the basin one at a time, in the case's order, the way a player throws them in.
- **Cranking.** The player cranks until the basin's contents stop changing, checked every six seconds.
- **Counting.** Counts come from the basin's saved inputs, outputs and overflow, read with `/data get`, not from the frames.
- **Filters and heat.** Filters are set in the basin's saved filter slot, the same slot a player sets by hand. For the diamond case a Blaze Burner under the basin is kindled and kept lit.

## Frames
`basin-cases.webp`: each case as loaded and after cranking. The basin draws only some of its stacks, so the counts are in `report.json`.

## Results
| Case | Loaded, in order | Expected | Got |
|---|---|---|---|
| seals-8-4 | 8 chips, then 4 dust | 4 seals | 4 seals |
| seals-4-8 | 4 dust, then 8 chips | 4 seals | 4 seals |
| seals-5-2 | 5 chips, then 2 dust | 2 seals, 1 chip | 2 seals, 1 chip |
| seals-4-3 | 4 chips, then 3 dust | 2 seals, 1 dust | 2 seals, 1 dust |
| uneven-4-1 | 4 chips, then 1 dust, no filter | quartz instead of a seal | 1 quartz, 1 dust |
| uneven-2-4 | 2 chips, then 4 dust, no filter | a clay ball instead of a seal | 1 clay ball, 2 chips |
| filtered-4-1 | as above, Ceramic Seal filter | 1 seal and the rest | 1 seal, 2 chips |
| filtered-2-4 | as above, Ceramic Seal filter | 1 seal and the rest | 1 seal, 3 dust |
| running-chips-first | 4 chips into a turning press, then 2 dust | early quartz | 1 quartz, 2 dust |
| running-dust-first | 2 dust into a turning press, then 4 chips | 2 seals | 2 seals |
| diamond | 16 fired carbon pellets, then 2 quartz, Diamond filter, heated | 2 diamonds | 2 diamonds |

All eleven match #414's expectations. Loading order makes no difference while the press is stopped.

**Why uneven loads go wrong.** Create tries the recipes that fit with the most ingredients first, and the results bear that out:
- **Seals win on balanced loads.** The bulk seal (4 chips and 2 dust, six ingredients) beats quartz (4 chips, four), so balanced loads make seals.
- **Conversions win on uneven loads.** Quartz and the clay ball (four ingredients each) beat the single seal (three). So 4:1 and 2:4 convert instead.
- **A turning press works on what's there.** Chips that arrive alone already match quartz.

#428's hint covers all of this: load 2 chips per dust before cranking, and filter for seals when quantities are uneven or the press is already running.

## Diamonds without a filter
Run later on `37a37a5f` in the same scene (Superflat, seed 399), with the Blaze Burner kindled. #414 asks that missing items be checked for re-pressed outputs, including quartz and diamond blocks. [report-diamonds.json](report-diamonds.json) has the readings, and [diamond-cases.webp](diamond-cases.webp) shows the basins.

| Case | Loaded | Expected without re-pressing | Got |
|---|---|---|---|
| diamond-unfiltered | 16 pellets, then 2 quartz, no filter | 2 diamonds | 2 diamonds |
| diamond-unfiltered-9 | 72 pellets, then 9 quartz, no filter | 9 diamonds | **1 Diamond Block**: the press compacted the nine diamonds it had made |
| diamond-spare-quartz | 16 pellets, then 6 quartz, no filter | 2 diamonds and 4 quartz | **2 diamonds and 1 Quartz Block**: the four spare quartz were compacted |
| diamond-filtered-9 | 72 pellets, then 9 quartz, Diamond filter | 9 diamonds | 9 diamonds |
| diamond-filtered-spare | 16 pellets, then 6 quartz, Diamond filter | 2 diamonds and 4 quartz | 2 diamonds and 4 quartz |

**Nothing is destroyed:** a Diamond Block is nine diamonds and a Quartz Block four quartz. But an unfiltered press turns finished diamonds into a block. A player who expects diamonds sees them disappear, which fits the original report. A Diamond filter stops it. Whether to accept this, as with the uneven seal loads, or to change it is the owner's call on #399.

## Not covered here
- **The seal's tooltip and JEI page.** Checking them in each profile is #414's separate "Seal hint" check.
