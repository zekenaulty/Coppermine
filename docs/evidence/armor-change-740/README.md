# Last ordinary slot at the Equipment bench

For #740 on unchanged gameplay sources `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3`. This is a failure specimen. The only Java addition is the [fixture](ChangeTrial.java) in an isolated export. Do not install this jar. Keep QA data, coordinates outside this synthetic world, player IDs, logs, passwords, bridge credentials and owner EULA outside Git.

## Boundary

Use only a new, marked McBotty server and a fresh controlled QA client. All actors and materials here are disposable. The server opens a physical Project Table within reach of one connected non-op Survival player with a personal team. No module is needed for copper. Supplies, the floor and empty barrels are injected. The test moves starter items to barrel zero and fills ordinary slots with dirt. It uses the real inventory and invokes the server’s menu button handler and the captured action integer directly. This isolates settlement. It does not test network transport, mouse input, rendered feedback, Work Belt routes or earning the materials.

Each case starts with a new identified, undamaged clockwork chestplate and one copper block worth nine ingots. No fittings or enchantments. The result, batch and target mirrors cannot serve as physical stock. The census checks both inputs, the inventory including equipment and offhand, both cursors and item entities on the 16×16 test platform. A replay uses the exact original button before another tick. A normal take keeps its cursor occupied for that replay. Only after both censuses does the fixture transfer earlier control items to one barrel per case, discard its counted dirt and close the menu. The last case remains in place with no edits to the dropped item. The two stopped reads cover the escrowed controls and the live failure. They do not test reopening a partially filled menu.

The initial disposable preflight received the default playtest equipment and had a Work Belt equipped. The guard refused setup before the first action marker. That world was saved and stopped, then put aside. The measured run used a fresh server and the already isolated client, with only automatic playtest kit delivery switched off in the generated Coppermine server configuration.

## Observations

[Server actions](receipts/A.rows) and [stopped save A](receipts/A.saved) · [rejoin](receipts/B.rows) and [stopped save B](receipts/B.saved).

| Placement | Bag before | Result after original action | Block remaining | Ingots in bag | Loose |
| --- | --- | --- | ---: | ---: | ---: |
| Placed Shift | Full | Refused, input unchanged | 1 | 0 | 0 |
| Placed Shift | Two vacancies | Four steps, slot 8 | 0 | 1 | 0 |
| Placed Shift | One vacancy, 56 copper | Four steps, slot 8 | 0 | 57 | 0 |
| Placed Shift | Last slot filled after quote | Refused, input unchanged | 1 | 0 | 0 |
| Placed ordinary | One vacancy | One step, menu cursor | 0 | 8 | 0 |
| Equipped bulk | One vacancy | Four steps, chest slot | 0 | 1 | 0 |
| Placed Shift | One vacancy | Four steps, slot 8 | 0 | 0 | **1** |

All seven replays returned false with unchanged custody. The two refusals left 320 max durability. One step cost one and reached 344. Four cost 1 + 2 + 2 + 3 = 8 and reached 391. Excluding the original 56 copper, the 63 offered units break down into 33 spent, 18 in the two original blocks, 11 ingots returned to the control inventories and one dropped as an item entity. The defect puts paid change at risk. No destruction or duplication was observed.

The [placed quick move](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java#L775-L789) checks change against the original inventory, moves the result and then invokes payment. [Returning the change](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java#L591-L606) can encounter a now-full bag. A regression test for a future fix should invert only the last expectation. Refuse before moving anything when the result and all change cannot coexist at the actual destination. Keep the successful controls.

## Separate client observation

The first client terminated during the accelerated menu sequence. See the [sanitized exception](receipts/client.txt). The server issued seven receipts and saved cleanly. It was possible to start a second client process with the same marked profile and rejoin. The original failed exit is part of this record.

[ToolmakingClient](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/client/ToolmakingClient.java#L279-L303) checked for a nonempty preview and positive change, then dereferenced a null payment while building the Returns line. The stock fixture closes and opens menus faster than typical play. It cannot attribute the client failure to a particular transaction or prove ordinary input can cause the same failure. Preserve a separate stale-mirror test. No client can authorize or retry settlement on its own.

## Marginal quote on independent copies

The setup row calls the real investment and guide methods on an independent rank-12 chestplate with 2,304 supplied Travel XP. Iron step 31 costs 16 (271 cumulative), step 32 costs 17 (288 cumulative), and further iron is refused without charge. Both late steps leave max durability 614, enchantability, toughness and the iron core unchanged. Step 32 adds 0.000247588007857 armor. The displayed bonus remains +1.849 while the comparison formats a positive +0.00025. This records the strings assembled by the guide. A visual check and combat measurement remain separate.

## Reproduction

Use the repository playtest skill and Java 21 on Linux. Check out the pinned commit into a new disposable directory with its locked dependencies available. Copy this directory’s Java file into `coppermine/src/main/java/dev/zythis/coppermine/` and the two change scripts to the root of that export. Do not copy the receipts. Build `sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease --console=plain -q jar`. Stage that jar as `.local/play-runtime/<sha256>/coppermine-0.41.0.jar` in the export. Set `DIGEST` from that build. Recorded overlay SHA-256 `51a6c5bc1a7880866e3ff1b26064f0e0046b95272913de60fa99fae9599a9399`, Java source `f0f9d9e2d5626ca222ba2bcf9fe4a44147a001fa324b97451c8ded8d51e43ff4`. MineClient Bridge 1.1.8+drag1 SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`. Use a dedicated private display, isolated input and an already accepted EULA. Confirm all profiles are absent and ports are free before preparing. Never prepare over existing profiles.

```sh
export MINECLIENT_BRIDGE_ISOLATED_INPUT=true
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare change --bridge-jar "$BRIDGE" --user QA_Change --port 38740
python3 -B "$P" prepare-server change --eula-file "$EULA" --port 25740 --rcon-port 25741 --level-type minecraft:flat --seed 740723
mkdir runs/qa-server-change/change-740
touch runs/qa-server-change/change-740/permission
```

Before first boot set `playtestEquipmentKit = false` under `[playtesting]` in the new server’s `config/coppermine-server.toml`. Measured full config SHA-256 `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d` after changing that one option in generated defaults. Start these in separate shells with the variables above.

```sh
python3 -B "$P" launch-server change "$DIGEST" --offline --heap 3G
python3 -B "$P" launch change "$DIGEST" --offline --heap 4G --window 1100x684
```

1. Run `python3 -B change-live.py A` once. Wait for normal server exit, all dimensions saved and the client disconnect. Retain any client failure. Run `python3 -B change-disk.py A` with the server stopped. If a guard fails, inspect the markers and receipts, release any owned ticket and close the disposable environment safely. Never repeat an attempted action on a partially settled world.
2. Restart only the marked server with the same command. If the client process exited, relaunch the same disposable client. Use `python3 -B change-live.py B` for observation only. Wait for server exit, then `python3 -B change-disk.py B`. Quit the client normally. Check port release and remove only the owned disposable data. The server uses a temporary chunk ticket during each run. Both disk checks require no remaining tickets and a shared nonblocking session lock.
3. Run `python3 -B verify.py` here or give it the new receipts directory as one argument. This checks the preserved failure, including its exact spill and the two stopped reads. It does not independently prove the runtime or require a client crash. The full identity and item-component comparisons run inside the isolated server and stopped reader. The retained data consists of anonymous rows, aggregate counts and four application frames from the client failure.
