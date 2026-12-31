# Directed engineering replay · converted Millstone #903

**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Synthetic Survival builder on a disposable server. Keep these answers separate from discovery work. No player save or shared installation was used.

## Reproduce the mismatch on unchanged production

In a fresh disposable checkout of `916379af26a72663e2d75df107cd1c05841b2e15`, copy [the baseline probe](ConvertedMillGameTests.java) into `coppermine/src/testmod/java/dev/zythis/coppermine/` and run the following command with the GameTest dependencies cached.

```sh
bash ./gradlew --offline -Pcoppermine -PcopperTests --console=plain compileJava runGameTestServer -PgameTests=converted_mill
```

The probe constructs a south-facing personal Tier I record from the pre-#836 [drawing](https://github.com/zekenaulty/Coppermine/blob/1886bfb2ee939445176e2a09d6d17dd441c6f3da/coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java) and [lot](https://github.com/zekenaulty/Coppermine/blob/1886bfb2ee939445176e2a09d6d17dd441c6f3da/coppermine/src/main/java/dev/zythis/coppermine/WorkshopLot.java). Inspect the MILL903 lines. The raised stone and the restored stone opened the book preview. Replacing the lower crank with the Millstone produced “Use the original machine of a finished job or personal workshop.” The same refusal persisted after completing the floor drawing and serializing and reading back the registry. The ordinary mill lessons remained. The overview still pointed at the old anchor. This first check only round-tripped NBT.

## Directed client on the candidate

Source `2768a9250a1991a339564dba3da1f0477ebd41cb`, local release jar SHA-256 `8a0ca6124aef7c033c9050499d6022d60ac4c41bf2e82bf9fe854f03c5e840af`. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. English, 1280 × 800, GUI scale 2, Survival, empty offhand. McBotty drove the client. Commands staged the site and block changes. We never started the upgrade or asked the game to move the site.

Use the candidate checkout plus this branch’s [McBotty files](../../../tools/mcbotty/). Follow its bridge and offline build instructions first. Use only fresh unused deep903 folders, free loopback ports and an accepted EULA file. Run from the checkout root.

```sh
client=tools/mcbotty/coppermine_client.py
python3 "$client" prepare-server deep903 --eula-file "$EULA_FILE" --port 25905 --rcon-port 25906 --level-type minecraft:flat --seed 903
python3 "$client" prepare deep903 --bridge-jar "$BRIDGE_JAR" --user Deep903 --port 25907
python3 tools/mcbotty/scenarios/legacy_903.py
```

Run the next two commands in separate terminals with the local jar digest. Keep logs private. Bring the client to the title screen.

```sh
python3 "$client" launch-server deep903 "$DIGEST" --offline --heap 2304M --log .local/deep903-server.log
python3 "$client" launch deep903 "$DIGEST" --offline --window 1280x800 --heap 3072M --log .local/deep903-client.log
```

The original inputs were issued in steps. [The replay](../../../tools/mcbotty/scenarios/converted_903.py) groups those inputs by phase. Run `python3 tools/mcbotty/scenarios/converted_903.py PHASE` for each row. Inspect the frames and messages. A screen check alone cannot verify the advice.

| Phase | Actions and observed results |
| --- | --- |
| raised | Stage a south-facing mill. Crouch-use a plain book on the stone at (31, −58, 34) with the crank below. [Tier II preview](903-raised-good.png). Smart Omni-Tool opened [the original building](903-tools.png). Fit its plaque as setup. |
| floor | Lower the stone into the crank cell and add the rear vertical-axis Cogwheel and upward Hand Crank. [Book](903-book.png) gave the raised position and crank direction. [Smart Omni-Tool](903-omni.png) preserved the mill lessons and added the same instruction. No upgrade menu opened on the moved stone. [Plaque](903-plaque.png) and [Noticeboard → Buildings → View](903-board.png) agreed. |
| rejoin | After the restart below, the [book](903-reloaded.png) and [plaque](903-reloaded-plaque.png) retained the diagnosis. Restore the original stone and crank with fixture commands. The book again opened [Tier II preview](903-restored.png) on the same building. |

Between floor and rejoin, use `tools/mcbotty/rcon.py --server-dir runs/qa-server-deep903` with `"save-all flush"` and then `stop`. Wait for clean exit. Save the **Workshops** compound only. Relaunch the same server with a fresh log path and no preparation or seeding. Leave the disconnected client running. After rejoin, flush and stop again, compare, then quit the client. This reads only the synthetic workshop registry.

```sh
PYTHONPATH=tools/mcbotty python3 -c 'from world_files import read; import json; print(json.dumps(read("runs/qa-server-deep903/world/data/coppermine_village_commissions.dat")["data"]["Workshops"],sort_keys=True))'
```

Observed one record, identical across the two stopped-process reads including layout 1, stage 1 and drive (31, −59, 34). The regression tests separately cover partial builds, conflicts, missing fields, extra stones, visitors and stale actions. The evidence does not establish anything about the exact contents of a played world, a player's discovery of the hint or other redesigns.
