# Does the workshop stop with its visitor? · #396

Only on a fresh [McBotty](../../README.md) disposable loopback pair. The server-only instrument samples a real paid Hall order and three vanilla hopper paths in one chunk. A QA teleport to distant flat ground ends the modeled visit. The installed entrance and inspection inputs are synthetic. The loading planner and latch run in an isolated package from the build's own sources. The fixture never grants access, buys tickets, hands out a door or moves a room.

Use JDK 21, the locked offline dependencies, the QA bridge jar and the operator's accepted EULA file. Set `revision` to the release source under test and `digest` to its build digest. Use the same digest in every shell. The [observations](../../../../docs/evidence/foldstone-stop-396/) identify the measured revision. Use free ports. Keep the names, seed and flat world.

```sh
driver=tools/mcbotty/coppermine_client.py
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare hall396 --bridge-jar "$bridge" --user HallKeeper --port 38196
python3 "$driver" prepare-server hall396 --eula-file "$accepted" --port 25696 --rcon-port 25697 --level-type minecraft:flat --seed 673
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=hall396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldstop/stage.py
```

Stage only on a stopped server. In its disposable server.properties set view distance 4 and simulation distance 3. Use Normal progression and the English client at GUI scale 2, render distance 3 and 12 FPS cap. Start each in a separate shell. Wait for the title screen and server readiness.

```sh
python3 tools/mcbotty/coppermine_client.py launch-server hall396 "$digest" --offline --heap 3G
python3 tools/mcbotty/coppermine_client.py launch hall396 "$digest" --offline --window 1280x720 --heap 3G
```

Use one controller. Set `mode=pending` first. Keep the server and evidence path together. Departure and resume disconnect the client, request a normal stop and verify the final saves and world lock release. Wait for the server launcher to exit successfully before offline verification. An RCON disconnect can precede the final write.

```sh
scenario=tools/mcbotty/scenarios/foldroom_stop.py
python3 "$scenario" "$mode" --evidence ".local/$mode"
python3 "$scenario" verify --evidence ".local/$mode"
# Relaunch the same server in its own shell. Leave the client in the multiplayer menu.
python3 "$scenario" resume --evidence ".local/$mode"
python3 "$scenario" verify --evidence ".local/$mode"
```

For `mode=pause` use another fresh server. Preserve the stopped pending server under a separate unused name, repeat prepare-server, settings and staging, then launch and run both steps again. The disconnected client can be reused. Close it through McBotty after both runs. If interrupted, inspect the last action and disconnect. If the server is still running, request a normal stop. Verify final saves, world lock release and a clean launcher exit before continuing. Keep the interrupted world separate. Start with fresh evidence and a new server. Never publish connection logs or bridge credentials.
