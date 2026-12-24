# Station reopens the last task (#546)

McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player. `station_tab.py` passed 12 of 12 rows on `ff49b952`. That commit was later rebased onto main as `858d8663` with the same change.

- **Fully fitted worn belt:** Workbench, Belt, Refine, Smelt, Craft grid, Golems, Equipment, Components and Channels. Each was opened, then two of Reserves, Fluids, Engines and Production, then **Station**, which led back to it.
- **Golems by way of its Orders button,** which skips the top tabs: **Station** led back to Golems.
- **Placed Project Table:** Item sides and Workbench, by way of Reserves.

`station.webp` shows the screen after **Station**: Smelt on the belt (left) and Item sides on the placed table (right). `station-tab.json` has every row.

- **GameTest:** `stationTabReopensTheLastTaskWhereItExists` covers the choice itself, and the default when the station lacks the last task.
- **Not checked:** networked play, a base belt's Supplies and the companion's page. A base belt has no other top tab to come back from.
