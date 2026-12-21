# Restoring The Copperline in Create: Coppermine

**This includes the chord solution.** For discovery play, close this page and follow the in-game book. You can restore The Copperline on your own in a fresh survival Overworld. For 0.41.0, create a new world in the [current installation](../../docs/coppermine-migration.md). No particular seed, generated building, village, second player, operator command or quest reward is necessary.

## Timing to test

**Allow roughly two to four hours for the first two ages of the freight route.** The following are estimates of active first-time play from empty hands. An experienced Create player can beat them. Ore luck, terrain and learning the layouts can extend them. No completion timer or minimum session length is intended.

| Activity | Working estimate |
| --- | --- |
| Settle, find copper and iron, fuel a self-unloading kiln | 25–45 min |
| Scout two candidate sites, choose the far station and mark the way | 15–30 min |
| Source and assemble a drive, press and depot, then press a sheet | 35–60 min |
| Make three voices, interpret Ada’s score and tune the home station | 10–20 min |
| Prepare two usable barrels, send a load and visit the delivery | 15–25 min |

The main route totals **100–180 minutes** before optional work. Taking a survey loop, laying out a sheltered landing, using the press for a second product, or running a useful return load can add **20–60 minutes**, bringing a fuller run to **120–240 minutes**. These are planning values, not a measured human playthrough. If a stretch is mostly waiting on an empty progress bar, record where it occurred rather than lengthening the next task.

## Fieldwork

1. **Get two addresses on the map.** Choose a base with access to wood, stone, food and fuel. Make a barrel with an upright lightning rod on top. Crouch and use a loose copper ingot on the barrel in the Overworld. This is the home address. Compare two possible field sites and register a second barrel and rod at least 96 horizontal blocks from home. Copy the coordinates or make waypoints. The two rods need six copper ingots total, in addition to the loose ingot used for inspection. Reserve additional copper for the press and tuning.
2. **Witness the batch.** Stack a single chest, a downward hopper, and a regular furnace, bottom to top. Start with a clean output slot, hopper and chest. Put four or more cobblestone into the input, crouch and use copper on the furnace to start the observation, then add fuel. Work nearby, out of its inventory, until four stone reach the chest. If an earlier firing dirtied the output, empty it and arm the fresh batch again. A stockpile of stone or an already finished furnace output cannot by itself establish this fact.
3. Both the survey and the witnessed batch earn the personal **Age II** fact. Run `/coppermine status` if something looks incomplete. `/coppermine journal` refreshes or replaces the field folio. Check that its callbacks fit the actual player's record. Optional book checkmarks for signs, paths and seat placement are player reports.

## Resonance

1. **Power a press.** Use JEI for the exact installed recipes. A dependable solo arrangement is a Create water wheel with flowing water, connected by the shortest suitable shaft or gear train to a mechanical press. Put a depot on line below its head with a one-block working gap. Inspect the press’s Ponder scene if the head never reaches the depot. Keep both the drive and the depot accessible. Budget an iron block for the press and distinguish shafts from cogs in JEI. Confirm rotation before introducing an ingot.
2. Put a copper ingot on the depot, let the mechanical press flatten it, and leave the sheet on the depot. Crouch and use a separate copper ingot on the depot while the rig rotates. Only then remove the sheet. The check verifies the installed powered press and the presence of the sheet. It does not certify how that particular sheet was produced.
3. Build a line of three fresh note blocks **one block north of the home barrel and on the same Y level**. For a barrel at `(x,y,z)`, the west, middle, and east blocks go at `(x-1,y,z-1)`, `(x,y,z-1)`, and `(x+1,y,z-1)`. Each new block starts on note zero. The rod costs three copper. Add four for the square of stones, then three again for the last rise. Set notes to **3, 7, 10**, west to east. Use F3 note values or the nearby station status when playing without sound. Crouch and use one Create copper sheet on the home **barrel**. An incorrect attempt should leave the sheet in hand.
4. **Prove an actual delivery.** Clear unrelated items from both barrels and put one recognizable test cargo in the source. Choose a cargo with a job at the destination. Claim and force-load the destination through FTB Chunks if it lies outside simulation range. Crouch and use one redstone dust on the source barrel. Inspect the other barrel and count how much moved. A successful dispatch takes at most eight from the first occupied slot and spends one dust. A completely full destination should transfer nothing and spend nothing.
5. **Return the freight.** Start a second shipment at the end that received the first. Any ordinary cargo counts, including the same item. A successful trip back stamps the personal journal and unlocks passenger service. A second shipment in the original direction cannot do that.
6. **Try a passenger ticket.** With both endpoint chunks loaded, leave a flat, safe place to stand alongside the destination barrel, with space for the player's feet and head. Hold ordinary paper in the main hand, crouch and use it on the departure barrel. On success, check the actual arrival position, one sheet spent in survival, and the new personal journal entry. No chunks between stations need to be force-loaded. Test an obstructed landing or an unloaded destination, too. The player should stay at departure with the paper still in hand. Use the line in either direction, then release any spare chunk tickets.

## What to record

Write down active and idle minutes per age, whether any action required guessing a command, and the first point when the player voluntarily reused a machine or route. Photograph a failed arrangement before fixing it. Try the puzzle with sound muted and with the first optional clue only. Reopen the world midway, recover the journal, and verify that its descriptions match personal progress. A server fixture, a rendered book and a human survival run answer different questions. Keep their results separate.
