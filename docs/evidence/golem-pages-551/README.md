# Pages of docked golems (#551)

McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player. `golem_pages.py` passed 11 of 11 rows on `8feab1e1` (`golem-pages.json`): each page opens, no buttons overlap, and **Golems** leads back. The bridge can't read the status lines, so the table below comes from the frames.

| Case | Before | After |
| --- | --- | --- |
| Gardener, belt stopped | "Place a Project Table or Advanced Refinery in front" (`before-gardener`) | "Start the belt and check Engines" (`gardener-stopped`) |
| Golems list, belt stopped | the same advice in the Gardener's row | all three rows say to start the belt (`docks-stopped`) |
| Assembly Golem, belt paused during a step | not seen in game | "Step 2/15 · Start the belt and check Engines" (`assembly-paused`) |
| Artisan or Assembly Golem with nothing chosen | says to choose an output | unchanged (`artisan`, `assembly-idle`) |
| Status too long for the Assembly page | cut mid-word (`before-assembly`) | ends in "…" (`assembly-idle`), full on hover (`hover-long-step`) |
| Hovering a working golem that had waited earlier | "Waiting 9s · awaiting condition" | "Current step · about 3s left" (`hover-long-step`) |

- **Artisan's Clear button:** four pixels wider, because its label was scrolling.
- **GameTests:** `dockedWorkersExplainAStoppedBelt` and `dockedWorkerStopsWaitingOnceItWorks`.
- **Other screens opened for #484:** Equipment's **Placed item** and **Equipped item** views, and the companion's page, **Links** and **Production** (`companion`). No defects found.
- **Not checked:** a docked Press or Mixer page in game, placed golems in game, the pages behind **Order**, **Pots** and **Buffer**, other GUI scales and networked play.
