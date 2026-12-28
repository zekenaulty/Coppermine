# What wakes an FTB claim? · #396

Use only a new [McBotty](../../README.md) disposable pair in an isolated worktree. Keep default FTB world settings and an empty operator list throughout. The server-only probe observes two ordinary claims and their native tickets. The only refusal is a stand-in at Overworld chunk (88, 24) on this dedicated QA server. It does not request tickets, change an allowance or run inside a played world.

With JDK 21, locked dependencies, the QA bridge jar, an operator-accepted EULA file and free ports, build the [measured release](../../../../docs/evidence/foldstone-map-396/). Set `revision` to that source and `digest` to the returned release hash in every shell.

```sh
driver=tools/mcbotty/coppermine_client.py
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare-server map396 --eula-file "$accepted" --port 25698 --rcon-port 25699 --level-type minecraft:flat --seed 396
python3 "$driver" prepare map396 --bridge-jar "$bridge" --user MapKeeper --port 38198
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=map396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldmap/stage.py
```

Stage once on the stopped server. Set the disposable server view distance to 4 and simulation distance to 3. Use Normal progression and the English client at GUI scale 2, 12 FPS cap and render distance 3. Keep the default Shift+M claim manager binding and input isolation. Use separate shells to start the server and client.

```sh
python3 tools/mcbotty/coppermine_client.py launch-server map396 "$digest" --offline --heap 3G
python3 tools/mcbotty/coppermine_client.py launch map396 "$digest" --offline --window 1280x720 --heap 3G
```

Start with the client on the title screen. Use one controller, with no second player or other commands. The map driver opens the 15×15 claim grid centered on the player. Left click claims, Shift-left requests a ticket, Shift-right unloads and right click unclaims. Shift stays down through mouse release. The command comparisons go through the client player using radius 0. Console setup positions the player and supplies the empty flat test world with four hopper rigs.

```sh
trial=tools/mcbotty/scenarios/foldroom_map.py
python3 "$trial" entries --evidence .local/map1
# Wait for the server launcher to exit successfully.
python3 "$trial" first-stop --evidence .local/map1
# Relaunch the same server with the same digest. Do not join manually.
python3 "$trial" reopen --evidence .local/map1
# Wait for the server launcher to exit successfully.
python3 "$trial" final-stop --evidence .local/map1
```

At each stop the scenario verifies final saves and world lock release. Check all four saved inventory splits and wait for a clean launcher exit before continuing. Keep the raw event log and personal team receipt private. Verify the FTB configuration is unchanged. Close the disconnected client through McBotty. If interrupted, release held input and inspect the last observed state before disconnecting. If the server is still running, request a normal stop and verify the same shutdown checks. Start a new trial in a fresh world. Avoid repeating a toggle on an unknown claim.
