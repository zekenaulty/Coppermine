# Can I reuse a delivery after changing teams? · #396

Use a new disposable [McBotty](../../README.md) pair and an isolated worktree. One Survival non-operator, Normal pack progression, vanilla Peaceful, English. The probe copies dormant room sources and a simulated registry store into a dedicated-server-only package. It observes native FTB claims. It does not create tickets. Only the two QA copper barrels accept simulated delivery attempts. No folded dimension, real access point or permission policy is installed.

Use JDK 21, locked dependencies, the QA bridge, the operator’s accepted EULA file and three free ports. Set `revision` to the [measured source](../../../../docs/evidence/foldstone-transfer-396/), then use its returned `digest` in each shell. The stage step compares the room and store sources against that build.

```sh
driver=tools/mcbotty/coppermine_client.py
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare-server transfer396 --eula-file "$accepted" --port 25762 --rcon-port 25763 --level-type minecraft:flat --seed 396
python3 "$driver" prepare transfer396 --bridge-jar "$bridge" --user GateKeeper --port 38261
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=transfer396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldtransfer/stage.py
```

In the disposable settings use server view distance 4, simulation distance 3, client render and simulation distance 3, GUI scale 2 and a 12 FPS cap. Keep FTB defaults, an empty operator list and input isolation. Start server and client in separate shells.

```sh
python3 tools/mcbotty/coppermine_client.py launch-server transfer396 "$digest" --offline --heap 3G
python3 tools/mcbotty/coppermine_client.py launch transfer396 "$digest" --offline --window 1280x720 --heap 3G
```

Start with the isolated client at the title screen. Use one controller. Server commands supply the two hopper lines, sixteen ingots and the two positions. Claim, force, party creation, leave, release and unclaim are player commands.

```sh
trial=tools/mcbotty/scenarios/foldroom_transfer.py
python3 "$trial" run --evidence .local/transfer1
# Wait for a successful server launcher exit.
python3 "$trial" verify --evidence .local/transfer1
```

The assertions pin the observed callback order and ticket behavior of the installed versions. Investigate differences against the raw events before updating them. Verify the stopped receipt and close the disconnected client through McBotty. On interruption inspect the last state before cleanup. Never retry a partial party change or delivery. Disconnect, stop normally and start the next trial on a fresh pair. Avoid a diagnostic flush during joins or generation.

## Two-player leadership trial

Start again with new disposable directories. Use [the measured release](../../../../docs/evidence/foldstone-party-396/) and the server and GateKeeper steps above. Add GateSmith before launch. Use four different free ports across the server, RCON and both bridges. Give GateSmith the same client settings. The second trial used 25768, 25769, 38267 and 38268 respectively.

```sh
python3 "$driver" prepare successor396 --bridge-jar "$bridge" --user GateSmith --port 38268
# In another shell after starting the server and first client
python3 "$driver" launch successor396 "$digest" --offline --window 1280x720 --heap 3G
```

Wait for both isolated title screens. Run only the party driver. GateKeeper first holds offers across leadership changes. GateSmith kicks and reinvites GateKeeper. The probe explicitly clears consent before rejoining and names the new writer only at the final step.

```sh
trial=tools/mcbotty/scenarios/foldroom_party.py
python3 "$trial" run --evidence .local/party1
# After the server launcher exits successfully
python3 "$trial" verify --evidence .local/party1
```

Close both disconnected clients through McBotty. The driver writes GateSmith’s frames under `successor/`. The recorded `party` object contains event-time ranks, claim and ticket observations and the number of ingots accepted on each attempt. If any record is missing or contradictory, stop and preserve the world. Do not replay a partial transfer.
