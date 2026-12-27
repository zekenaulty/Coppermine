# A pair of surrogate workshops for #396

This is a server-only measuring instrument for the [McBotty disposable workflow](../../README.md). Never copy the probe into a distribution or an existing installation. There are no room dimensions here. The four hoppers, claims, NeoForge tickets, player and inventories are real. The graph and permissions are fixture inputs. The server intercepts force requests for the two test positions and applies a combined cap on this one server only.

## Prepare

Use a clean worktree with the approved JDK 21, normal locked dependencies and the operator’s accepted EULA file. From the repository root, choose free loopback ports. The names, seed and player below are part of the guard. Keep the client and server on the same build. Use the revision and digest in the [evidence](../../../../docs/evidence/foldstone-loading-396/README.md) to reproduce the original build, or use the new digest printed for your revision. Staging checks that the source of the planner agrees byte for byte with the staged build. It compiles that source in a separate package for the measurement.

```sh
driver=tools/mcbotty/coppermine_client.py
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare-server nest396 --eula-file "$accepted" --port 25686 --rcon-port 25687 --level-type minecraft:flat --seed 396
python3 "$driver" prepare nest396 --bridge-jar "$bridge" --user SeatKeeper --port 38186
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=nest396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldroom/stage.py
```

In `runs/qa-server-nest396/config/ftbchunks-world.snbt`, use the following settings in the existing `force_loading` group, preserving all other defaults. If the file is new, create the group inside the root compound. Use Normal pack progression. The scenario sets vanilla difficulty to Peaceful for the Survival player.

```text
force_loading: {
    force_load_mode: "never"
    hard_team_force_limit: 3
    max_force_loaded_chunks: 3
}
```

## Run

Launch these in separate shells with the same digest. Wait for the title screen. Use only one controller at a time. RCON responses can interleave if another observer sends commands. Keep the raw logs and bridge settings private.

```sh
python3 tools/mcbotty/coppermine_client.py launch-server nest396 "$digest" --offline --heap 3G
python3 tools/mcbotty/coppermine_client.py launch nest396 "$digest" --offline --window 1280x720 --heap 4G
```

Run the first phase with an unused evidence directory. The scenario joins and disconnects the player and requests a clean server stop. Check the process has exited before changing the configuration. With the server stopped, change only `force_load_mode` to `"always"`. Relaunch the server on the same world. Leave the client disconnected until the second phase joins it.

```sh
python3 tools/mcbotty/scenarios/foldroom_nested.py online-only --evidence .local/pair
# After the clean stop, mode change and server restart
python3 tools/mcbotty/scenarios/foldroom_nested.py always --evidence .local/pair
# After the next clean stop, relaunch the server with the same offline permission
python3 tools/mcbotty/scenarios/foldroom_nested.py occupied --evidence .local/pair
```

Check the final clean stop and close the disconnected client. Compare the recorded splits in all three stopped saves. The fixture requires 320 items per hopper and chest pair combined, no loose items at any of the four sites, no leaked probe ticket and no direct interior reservation. If a check fails, retain its raw evidence and stop cleanly before repeating on a fresh disposable pair. Never replay setup commands over a populated world.

## Interpret the movement traces

The online-only phase arms two separate episodes with all four sites present. `pickup-trace.json` and `departure-trace.json` include the last held tickets and observed transfers, first cache transitions since withdrawal, actual unload callback times and final splits. The server observer labels each step by the latest Pre game time. The client and RCON may be several ticks behind it. `departure-residual.json` records each additional movement observed after the associated ticket is gone, with its carrier present at Pre and Post. Check the overflow and gap fields. The bounded traces are discarded when the operator resets the probe to idle.

For the simulated pickup, keep this fixture’s only door placed until the final observed unload and absence of all four sites. Give up after 200 ticks. If this times out, retain the failure, read `foldprobe trace` from the same controller after the script exits and inspect the cause. If a player is in the child, pickup must be refused. The scenario requires a normal visit to continue, without a second ticket or an automatic pickup when the visitor leaves. The production system would also need durable authority, pending arrivals, all independent sources, recovery and isolation against later loads.

In the final control, keep the exterior active with a visitor in B. Verify both rooms are working under the original allowance before requesting pickup. Require an occupied refusal, uninterrupted tickets and work, normal exit and no automatic move after departure. Withdraw the exterior, record `occupied-trace.json` and match all four splits to the stopped save. Allow enough stock for the three phases. If a slow machine exhausts the supply, preserve the evidence and repeat from a fresh pair.
