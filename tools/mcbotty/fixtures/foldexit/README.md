# A return after the last gate disappears · #396

This is a private server fixture for the [test pilot](../../../../coppermine/src/testmod/java/dev/zythis/coppermine/FoldRoomExit.java).
The Nether roof stands in for a stable room threshold. A server-set, forced Overworld respawn
point models a current home address. It is not a request to load that chunk. The public
candidate is the raw world spawn. The live adapter rejects claims even for their owner.
Neither address comes from the requesting client. No Wilds relocation or production gate
is involved.

## Replay in an isolated worktree

Use [McBotty](../../README.md), JDK 21, the pinned dependencies, an operator-accepted
EULA, four free loopback ports and three new disposable directories. Set `revision` to the
base game revision below and `digest` to its build result. Stage from this PR with the
server stopped. The script changes the pilot's Java package for the private mod.

```sh
driver=tools/mcbotty/coppermine_client.py
sh gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava
python3 "$driver" build "$revision" --offline
python3 "$driver" prepare-server escape396 --eula-file "$accepted" --port 26050 --rcon-port 26051 --level-type minecraft:flat --seed 396
python3 "$driver" prepare escape396 --bridge-jar "$bridge" --user ExitSmith --port 26052
python3 "$driver" prepare other396 --bridge-jar "$bridge" --user OtherSmith --port 26053
sh gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=escape396 -PqaHeap=3G prepareServerRun
python3 tools/mcbotty/fixtures/foldexit/stage.py
```

Use Survival, Peaceful, normal industry, view 4, simulation 3, default FTB settings and
no operators. Set both `playtestEquipmentKit` and `provingGroundOpen` false under
`[playtesting]` in the disposable server's `config/coppermine-server.toml` **before first join**.
Launch separately with input isolation. Capture server stdout including `EXIT396`.

```sh
python3 "$driver" launch-server escape396 "$digest" --offline --heap 3G
python3 "$driver" launch escape396 "$digest" --offline --heap 3G --window 1152x648
python3 "$driver" launch other396 "$digest" --offline --heap 3G --window 1152x648
```

1. Confirm both sites are already resident with `execute if loaded`. At feet (8,−54,8)
   and (24,−54,8) set 3×3 stone floors at y=−55. Add a Hub Gate at (8,−54,10)
   and stone at (24,−53,8). Check actual world spawn (0,−60,0). Give it a 3×3
   stone floor with its center missing. Join both via McBotty. Abort on kit items or XP.
2. Console setup only. Place ExitSmith at (8.5,−54,8.5), set their spawnpoint to
   (8,−54,8) and call `exitproof arm` once. Retain the returned visit ID locally.
   A second arm must fail. Place ExitSmith in the Nether at (8.5,128,8.5).
   Clear (7,−55,7) through (9,−54,10) to air. Move their spawnpoint to (24,−54,8).
3. All return attempts use the **player's** McBotty command `exitproof leave <visit>`
   with that same ID. Try OtherSmith in the Overworld, then ExitSmith twice.
   Disconnect ExitSmith. Place OtherSmith at the exact Nether threshold and retry
   as OtherSmith. Disconnect, flush, stop normally and wait for launcher exit.
4. At each stop compare both player files with `world_files.read`. Check position,
   dimension, health, XP, full inventory, home and `NeoForgeData.CopperminePilotExit`.
   Restart the same server without restaging. Rejoin only ExitSmith, verify the
   floor hole, absent gate and blocked headroom. Attempt return again. Check
   the moved site is loaded. Remove only the head obstruction, then request a
   return and repeat. Stop as above. Restart, rejoin, replay once more and stop.
   If interrupted, inspect evidence before any retry. Close both disconnected clients.

## Measured trial

Base game `925ce05f08179ceca9c523019a44812f87b9643d`, jar SHA-256
`8c9474600201f6c1ac7ae931e702b22ef18ef55932a2bd4848d4e5b7be7d0f7b`.
Pilot source SHA-256 `ace171fde7b10f02af7b343f483576f9ab551dd6eb233e416dda3be56b941281`.
Staged jar SHA-256 `ff4c0dd9c2207b7a848169f20cb87d61730334f5e6805758c2e1dc3516f0b505`.
An initial kit-enabled setup was discarded. These are the three consecutive server
sessions on a fresh world, with setup crossings included and blank lines at restarts.

```text
EXIT396 crossed ExitSmith minecraft:overworld -> minecraft:the_nether (8.5, 128.0, 8.5)
EXIT396 OtherSmith DENIED minecraft:overworld (-7.5, -60.0, 5.5)
EXIT396 ExitSmith BLOCKED minecraft:the_nether (8.5, 128.0, 8.5)
EXIT396 ExitSmith BLOCKED minecraft:the_nether (8.5, 128.0, 8.5)
EXIT396 crossed OtherSmith minecraft:overworld -> minecraft:the_nether (8.5, 128.0, 8.5)
EXIT396 OtherSmith DENIED minecraft:the_nether (8.5, 128.0, 8.5)

EXIT396 ExitSmith BLOCKED minecraft:the_nether (8.5, 128.0, 8.5)
EXIT396 crossed ExitSmith minecraft:the_nether -> minecraft:overworld (24.5, -54.0, 8.5)
EXIT396 ExitSmith ARRIVED minecraft:overworld (24.5, -54.0, 8.5)
EXIT396 ExitSmith DENIED minecraft:overworld (24.5, -54.0, 8.5)

EXIT396 ExitSmith DENIED minecraft:overworld (24.5, -54.0, 8.5)
```

Only the traveler had a receipt at the first stop. Neither player had one at either
later stop. The traveler retained the moved address through both restarts. OtherSmith
stayed at the threshold. Both had 20 health, 0 XP, no mining, building, harvest or
Foldstone credit and one unchanged introductory book. All six inventory images hashed to
`caa5c4cb50b67844a33f78d2dc8a9511c7ec90d0e15000a580127d872610bb81`
(SHA-256 of `json.dumps(Inventory, sort_keys=True, separators=(',', ':')).encode()`).
Normal charting continued. ExitSmith's atlas counted 2, 3 and 4 charted chunks.

This proves one observed return with clean stops. The GameTests separately model interrupted
saves and a safe public fallback. A cold or unsafe pair of destinations leaves the traveler
inside with another attempt available. A disputed transfer stays held. This cannot establish
safety after a coherent rollback, a missing room, or a mod changing terrain during the
native transfer. Before any live integration, exercise those boundaries with the real
address and permission sources, including a private grant lost while inside. Keep
writable rooms and production travel disabled.
