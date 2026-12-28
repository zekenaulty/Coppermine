# Can a held click fold a workshop? · #396

This [McBotty](../../README.md) probe runs only on a disposable dedicated loopback server. The players, barrel, input and passages are real. The room, claim checks, work, unload and persistence acknowledgments are simulated. Success increments one preview counter. The barrel stays put. No item, permission, teleport or production command is issued.

## Prepare

Use a fresh worktree with JDK 21, locked dependencies, the QA bridge jar and the operator's accepted EULA file. Set `revision` to the commit under test and `digest` to the resulting build digest. Use the same digest in every shell. The [original measurements](../../../../docs/evidence/foldstone-latch-396/) identify the release sources under test. The probe compiles those exact dormant types in a separate package. Keep it out of the pack and out of all played installations.

```sh
driver=tools/mcbotty/coppermine_client.py
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare-server latch396 --eula-file "$accepted" --port 25690 --rcon-port 25691 --level-type minecraft:flat --seed 396
python3 "$driver" prepare latchkeeper396 --bridge-jar "$bridge" --user LatchKeeper --port 38190
python3 "$driver" prepare latchguest396 --bridge-jar "$bridge" --user LatchGuest --port 38191
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=latch396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldlatch/stage.py
```

Use free ports. Keep the server name, world name, client names, seed and flat world. Stage once while the server is stopped. Use Normal progression. The scenario sets vanilla difficulty to Peaceful.

## Run

Launch in separate shells. Leave the clients on the English title screen or multiplayer list. Use 1280×720, GUI scale 2, chat shown, chat width and scale 1, line spacing 0 and default bindings. Keep the chat clear of unrelated traffic. The final input checks use the actual clickable lines.

```sh
python3 tools/mcbotty/coppermine_client.py launch-server latch396 "$digest" --offline --heap 3G
python3 tools/mcbotty/coppermine_client.py launch latchkeeper396 "$digest" --offline --window 1280x720 --heap 3G
python3 tools/mcbotty/coppermine_client.py launch latchguest396 "$digest" --offline --window 1280x720 --heap 3G
```

Run one controller in a fourth shell with a fresh evidence path.

```sh
python3 tools/mcbotty/scenarios/foldroom_latch.py --evidence .local/latch
```

Watch for the owner’s waiting reason, the guest returning on foot and a rejected old link before the one successful preview. The scenario verifies final saves and world lock release on shutdown. Wait for the server launcher to exit successfully. The final row of `events.jsonl` checks the two saved player inventories, the installed barrel and the absence of loose items in the scene chunk. Close the disconnected clients through McBotty. Keep raw bridge, game and connection logs private. If interrupted, release held keys, inspect the last recorded action, and disconnect both players. If the QA server is still running, request a normal stop. Verify shutdown and a clean launcher exit before starting a fresh trial.
