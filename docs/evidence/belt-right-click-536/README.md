# One right-click rule for belt cells (#536)

McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player. Each check starts with 64 dirt in the belt.

| Screen | Right-click, empty cursor | Right-click, holding dirt | Evidence |
| --- | --- | --- | --- |
| Workbench | takes 32 | not run | `gestures.json` |
| Lower Belt tab on Engines | takes 32 (was 1) | not run | `gestures.json` |
| Supplies on a belt with only a drawer | takes 32 (was 1) | stores 1 (was all) | `supplies.webp` |

- **Conservation:** `belt_gestures.py` kept all 64 items on the seven Engines rows and six of the seven Workbench rows. The first run was cut off before the Workbench drop row. That row was then run with the same helpers and gave 1 in the bag and 63 in the belt, so it isn't in `gestures.json`.
- **Shift-click:** unchanged. The lower Belt tab's tooltip now says where it sends a stack (`tooltip.webp`).
- **Builds:** the gestures ran before the branch was rebased onto main, and before the Supplies hint changed from "Right: one" to "Right: half". The two images show the build with that hint, `8a7a457d`.
- **GameTest:** `rightClickMeansTheSameOnSuppliesAndTheLowerBeltTab` covers both clicks on Supplies and the lower tab, with 91, 5 and 1 items and with a stack size of 16.
