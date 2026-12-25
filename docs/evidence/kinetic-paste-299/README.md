# A pasted water-wheel rig runs on its own network (#299)

`tools/mcbotty/scenarios/kinetic_paste.py`, run on `37a37a5f`. That build has main's kinetic paste fix (#302) and the preview's shared copy session (#350); `EditSession` and `HomeClone` are unchanged since.

The world is a fresh "Coppermine Hub (multiplayer)" world, seed 299, played in Creative.
- McBotty used the Hub's Wilds gate with an empty hand. The search founded a Wilds home at (9046, 71, −952), next to a native village.
- The Hub gallery's water-wheel rig was cloned into that base and its flume poured again. The rig has four wheels, a flume, a two-stage gear train and a stressometer.
- McBotty copied the rig with the WorldEdit wand (`worldedit copy`) and pasted it 20 blocks south (`worldedit paste --at`). That paste goes through the same `EditSession` that #302 fixed, which the Wilds preview and move also use.
- Readings are `/data get block` on a wheel and on the stressometer; [report.json](report.json) has every reading.

| | Original | WorldEdit copy |
|---|---|---|
| Network ID | 2488469687697480 | **2488469687779400**: its own network |
| Wheel rotation source | (9053, 72, −944), inside the original | (9053, 72, −924), inside the copy |
| Speed and capacity | −8 RPM at the wheel, 256 RPM at the gauge; 1,024 SU over 15 blocks | the same: all four wheels in place and turning |
| Items on the ground around both rigs | none after the paste | none |
| Original's water removed | stopped: speed 0, no network, the gauge reads "No Rotation" | **still running** at −8 RPM with 1,024 SU |

[original-and-copy.webp](original-and-copy.webp) shows the Engineer's Goggles views of both stressometers, before and after the original was stopped. It also shows the copy's wheels turning, and both rigs from above.

The overview was retaken in the same world after the run, from a higher perch. The scenario's first perch was beside a hill, and a ".5" tp misplaced it on negative coordinates; both are fixed in the script.

## Not covered here
The later [preview check](../wheel-preview-299/README.md) covers the first two, and freezing.

- **The Wilds preview itself** (`/coppermine rtp home preview`). On this seed, two tries each timed out safely after 300 s, with 334 and 448 clearings rejected. The reasons sampled were below sea level, overlapping a native structure, no fresh terrain provenance, and no village start. `--preview` tries it once more.
- **Adjacent large water wheels.** The client rig has four small wheels. `KineticPasteGameTests.adjacentLargeWaterWheelsSurviveACloneAndDriveTheirOwnNetwork` covers four large wheels in a row through `HomeClone.cloneBlocks`.
- **Snowy biomes** (the original report's village). Freezing wasn't tested.
