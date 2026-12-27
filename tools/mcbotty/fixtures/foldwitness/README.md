# Observe a Copper Barrel placement · #396

Use this [McBotty](../../README.md) server instrument only on a new disposable loopback pair. It can cancel one Survival placement and, on explicit console signals, briefly remove and restore the empty barrel's components, reload its own image or replace it with another object at the same position. It cannot enable a room, issue a key or certify a placement. Never deploy the instrument to a played installation.

## Prepare

Use JDK 21, the locked dependencies, your QA bridge jar and the operator's accepted EULA file. Run from the repository root. Set `revision` to the revision under test and use the digest printed by the build in every shell. Choose free ports. Preserve the names, seed and flat world because the test checks these.

```sh
driver=tools/mcbotty/coppermine_client.py
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare-server witness396 --eula-file "$accepted" --port 25692 --rcon-port 25693 --level-type minecraft:flat --seed 396
python3 "$driver" prepare witness396 --bridge-jar "$bridge" --user DoorKeeper --port 38192
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=witness396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldwitness/stage.py
```

Use Normal progression. For the repeat on a small cloud machine, set the disposable server's view distance to 4 and simulation distance to 3 in its generated server.properties. Use English, GUI scale 2, render distance 3, 10 FPS cap and isolated input on the client. The scenario sets vanilla difficulty to Peaceful. Use one controller and keep raw game, bridge and console logs private.

## Run

In separate shells start the server and client with the same digest.

```sh
python3 tools/mcbotty/coppermine_client.py launch-server witness396 "$digest" --offline --heap 3G
python3 tools/mcbotty/coppermine_client.py launch witness396 "$digest" --offline --window 1280x720 --heap 3G
```

From the English title screen, use a third shell for the scenario. Each active phase ends with the client disconnected and a server stop request. Wait for the server process to exit successfully before each offline read. Keep the client open between phases.

```sh
trial=tools/mcbotty/scenarios/foldroom_witness.py
python3 "$trial" place --evidence .local/run
# After the first successful exit
python3 "$trial" stopped --evidence .local/run
# Relaunch only the server in its shell without preparing it again.
python3 "$trial" reopen --evidence .local/run
# After the second successful exit
python3 "$trial" finished --evidence .local/run
```

Close the disconnected client through McBotty. Check the paired saved inventories, item-use and break counts, scores, scene chunk, drops and event samples in the [evidence](../../../../docs/evidence/foldstone-witness-396/). A disappearing RCON listener by itself does not establish process exit. If interrupted, inspect the last completed action and the server before proceeding. Start a new pair for a fresh complete run.

The in-session unload is triggered by teleporting the only player away. The observer uses only the loaded chunk map or the chunk supplied to the unload callback. The off-site read does not request a ticket. A final restart has a new observer with no native placement history.

**Workshop rewards vary.** The inventory check accepts the untouched control stacks, or the recorded first dividend of exactly four cobblestone in slot 1 with the saved Building reward flag, zero dry count and six total XP. It compares the complete inventory with the closed-menu save thereafter. If another reward appears, preserve the records and identify it in the client frame and saved ledger before proceeding. Never clear the award. Inspect the actual `playerSave` values at `after-flush` for the save-order comparison. An equal counter sample cannot demonstrate the split.
