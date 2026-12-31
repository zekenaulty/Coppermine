# Directed check · #873 · personal Milling House

These are staged checks with solutions. Keep them separate from discovery play. Run `python3 verify.py` here to check the recorded JSON offline. The Java cases live in the candidate, outside this evidence branch.

* The source `98730000` is a floor-level water mill at 31, −59, 34. The copy `4a263f4a` is 12 blocks east. [Before](p873-two.png) and [after](p873-after.png) show the copy on the left.
* The shelf advanced to Willow r3 while the active copy held r2. Compare the [marker extension](p873-extension.png), [print](p873-library2.png), [fittings](p873-table-cover.png), [hologram](p873-hologram.png), [revision](p873-revised-again.png) and `observe-pending.json`. Three paper and three ink became two of each. A bare conduit at 42, −60, 33 kept the running mill pending across a process restart. Using the [Cover Tool](p873-fitting.png) with one oak plank in the off hand consumed the plank and allowed [registration](p873-first-copy.png).
* After another server restart the two independently configured hubs still gave 16 and 8 RPM. The stones ran at −32 and −16 RPM. Staging one wheat in each after the restart produced two flour in each with different production stamps. Flour yields can vary.
* The [upgrade check](p873-verify.png) kept 142 positions. Only the [copy](p873-upgraded.png) changed to III automatic. The [source](p873-original-after.png) stayed II water. The two saved records differ from before the upgrade only in the copy's Stage and Branch. Copper, the covered pipe and red terracotta were present at each site. After another process restart the copy alone processed a second wheat via its input barrel. Flour in its output barrel rose from two to three, with the source still at two and counters now 1 and 2.

## Scope and code pins

Base `4e0915fb9e4ba41a1e9e59220d7d5edf6a0c8a0f`. This was a continuing development world across three locally built 0.41.0 jars. No stock or personal world was imported.

| Code | Local jar SHA-256 | Check |
| --- | --- | --- |
| 0c70523705b42920257bc0bf9903d6376cb31be7 | 64cfec4515173ea235e72c9d976ffe32e652e68f1a3a79394ad509aa950c567c | Original, preview, r1–r3, paid print, active build without cover |
| f94d6c52e9a05128ba73433854c7ad34454965ec | c79cb87d9f3aaea4a601dfa4d62ea44ae80effaa404f992058d61405f63cda86 | Resume through cover fitting, registration, paired production, upgrade, independent barrel test |
| 5fff630265d769e076b2ee3b74f9eb5a9c32184a | 3c7fef894de43c787f3c140ff8b41633b0e4877fd0da2739d734cf3cecd2664e | Paired and stacked decoration counts, final reload and directed client recheck |

Focused regression on `5fff630265d769e076b2ee3b74f9eb5a9c32184a` used JDK 21, separate disposable GameTest world, 181/181 across 15 batches. The extra check for one two-block door and three candles on one square originally reported two doors and one candle. The same case checks the stored state. CI is a separate gate.

```sh
bash ./gradlew --offline -Pcoppermine -PcopperTests compileJava runGameTestServer -PgameTests=personal_mills,construction_workshops,building_plaques,construction_golem,workshop_storage,workshop_shafts,workshop_drives,workshop_tiers,mill_upgrade,mill_routes,independent_projects,mill_recovery,converted_mill,adjacentPersonalMills
PYTHONPATH=scripts python3 -m unittest check_gametest_log_test
bash ./gradlew --offline --no-build-cache -Pcoppermine -PcopperRelease jar
python3 scripts/publish_builds.py check build/copper-release/libs/coppermine-0.41.0.jar
```

## Replay in a fresh checkout

Use the repository's disposable McBotty playtest procedure. Build the candidate and verify the digest before launching both processes with that digest. Replaying on final code alone should show the improved hints throughout. Prepare a **new** pair called `deepprint` with loopback server 25951, RCON 25952, flat seed 8732027, approved EULA and local bridge 25953, player DeepPrint. Use 1280×800, GUI scale 2, render distance 6, heaps 3072M client and 2304M server. Allow each process to finish loading. The scripts here are for this disposable pair only.

Keep this evidence in a separate directory. From the candidate root set Q to a private temporary folder with copies of the scripts. Do not put any connection settings in evidence.

```sh
export A=runs/qa-client-deepprint S=runs/qa-server-deepprint PYTHONPATH="$PWD/tools/mcbotty"
python3 "$Q/seed873.py"  # before first server launch
# Once launched, pass a sequence from below as one quoted argument, for example
python3 "$Q/q873.py" 'join(); stage(); correct()'
# At a named checkpoint run save-all flush through run(), then read only Workshops
python3 "$Q/snapshot.py" before > "$Q/save-873before.json"
```

1. The script seeds only the completed II registration. With the player connected, stage the source as above. The temporary raised stone is replaced by the floor stone. Add the custom foundation and printing supplies.

```python
run("setblock 29 -60 33 copper_block", 'setblock 30 -60 33 coppermine:copperline_conduit{Facade:{Name:"minecraft:oak_planks"}}', "setblock 31 -59 29 coppermine:schematic_table", "item replace entity DeepPrint hotbar.3 with paper 3", "item replace entity DeepPrint hotbar.4 with ink_sac 3")
a.disconnect()
run("save-all flush", "stop")
```

2. Only on that stopped fixture, run `python3 "$Q/learn873.py"` to supply the learned starter. The initial staging here uses the corrected drive coordinate. An earlier fixture with the wrong drive height was refused. Restart, join, inspect the source and choose **Save as Personal Design**. Name it Willow. Inspect [both](p873-bill.png) [bill pages](p873-more.png) and [the cover](p873-cover.png), then save privately. Use `markers()` to stage the linked frame and ornament. Repeat with the same name and **Use markers**, then save revision 2.
3. Use `table()`, choose **Blueprints**, select Willow r2 and **Print copy**. Leave the table, run `run("fill 39 -60 28 47 -60 41 cobblestone")` and `corner(3)` with the printed sheet in slot 3. Use the sheet on that corner. At the original save Willow again with automatic framing as revision 3. Use `corner(9)`, `shell()` and `run("setblock 40 -58 33 red_terracotta")`. Record **before** from Workshops while the copy still needs a cover.
4. Disconnect, flush, stop and relaunch the dedicated server. Rejoin. Use `from read873 import observe` and `observe("pending")`. Stage the tool and one plank, then do the actual fitting.

```python
run("tp DeepPrint 42.5 -59 32.5 0 63", "item replace entity DeepPrint weapon.offhand with oak_planks 1", "item replace entity DeepPrint hotbar.6 with coppermine:cover_tool")
key("key.hotbar.7")
time.sleep(1.3)
key("key.use")
time.sleep(3)
```

5. Use `copy_menu("registered")`, check the ID and close it. Call `observe("pair")`, flush and snapshot **pair**. Restart again, join and call `observe("restart")`. Put one wheat in each with `input_grain(31)` and `input_grain(43)`. Wait until both finish, then `observe("boot")`, flush and snapshot **boot**.
6. Open `copy_menu("copy")`, press **Upgrades** and **Start upgrade**. Stage the 56 new cells via `upgrade_copy()`. Reopen the copy, use **Active guide → Finish**, then `observe("up")`. Flush and snapshot **up**. Inspect the copy and the source independently. Restart, join and call `observe("end")`. Put one wheat in the east barrel and check output after processing.

```python
run('data modify block 45 -59 34 Items set value [{Slot:0b,id:"minecraft:wheat",count:1}]')
time.sleep(9)
run("data get block 45 -59 34 Items", "save-all flush")
observe("extra")
```

7. Snapshot **end**. Restart with final code. Call `observe("final")` before touching anything. Place one oak door at 28, −59, 32 and set a stack of three candles at 28, −57, 33. At the original, preview the marked Willow frame. The [first page](p873-page4.png) shows three candles and the [second](p873-more4.png) shows one door. Save r4 and [print](p873-table4.png) from the table. Check `observe("last")`, flush and snapshot **last**. Only the shelf title and paper and ink counts changed among these readings. The final sheet was left unplaced. Disconnect, flush, stop and close the client.

The player was in Survival. Registration and learning prerequisites, links, supplies, terrain, most block placement and the wheat inputs were staged. Survey selection, naming, saves, printing, copy placement, the cover, upgrade controls and the final door used client actions. Machine operation, output transfer, registration and persistence were real. This does not measure unaided discovery, time to gather materials, a full manual build or all possible mod blocks. No blind testers involved. The visitor, stale selection, branch and Builder controls are GameTests. No raw logs, world, player file or access settings are included.
