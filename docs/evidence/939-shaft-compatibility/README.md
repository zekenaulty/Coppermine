# Workshop shaft substitutions · directed QA for #939

Engineering evidence. Keep separate from independent discovery. [Candidate cc50aedbe1fa](https://github.com/zekenaulty/Coppermine/commit/cc50aedbe1fa71480d69f247c718dea7b4e1ee05) on #943. The seven new tests run as `workshop_shafts`. All 156 focused tests passed including existing turn, mill, Basin, storage, construction and tier tests. Five log checks passed.

## Before and after

On unchanged #943 production with the two new fan tests only, both tests failed **after** the four houses in each test had made the required products. The north cases at −16 RPM with a valid guarded current were refused with “Shaft or Compound Gearbox · HIGH south”. Both passed on the candidate. A 2× Compound, ordinary wheel and separate straight transmission produced two Washed Iron Grain per Iron Fines on the Wash Depot or one Glass per Sand on the Blast Depot in all four facings. Switching just the signal reversed the current. Returning it restored safe operation.

The following was a directed south-facing Wash House in a fresh flat loopback world. McBotty used one Survival player, 1280 × 800, GUI scale 2. Commands supplied the registration, parts, positions and stock. No played data. The first three dedicated processes used local 0.41.0 JAR `fa597056c47b8f126843e5b30e03ed608773bf40220a19366b1e20e136413756`. The fourth ran the final candidate with the additional downstream source check, JAR `c2b48056b40e27b2f2d64391e706d46d98485e425f6caf615594b7b5f7b3884f`.

1. A 16 RPM Advanced Compact Water Mill powered a 2× Compound pointing north. At (27, −58, 35), an Inverted Gearshift Gearbox with [Z closed](shaft939-blocked.png) stopped the fan. The bill showed one blocker, no replacement cost. [Y closed, no signal](shaft939-pulling.png) gave all 103 cells kept but a −32 RPM fan pulling the wrong way. Signal on gave +32 RPM and [Ready](shaft939-how.png), 64 of 4,096 SU. Finished Tier II before making any sample. On the finished site I staged a change to the vertical version (X closed, signal on). One Iron Fines placed on the Depot gave two washed grains. [Same site](shaft939-x.png).
2. [Restarted](shaft939-restart.png) with X closed, signal on and both grains still on the Depot. I began Tier III, staged the additions, and saw [164 kept, no bill](shaft939-upgrade.png). I switched the signal off with the ready screen open. The server rejected Finish with “Blow east. Apply signal at 27, -58, 35.” [Reopened guide](shaft939-refusal.png). The flushed workshop record matched the prior Tier II record. I restored the signal, reopened and clicked Finish. [Tier III](shaft939-iii.png) changed only Stage and Branch. A second Iron Fines through the feed barrel brought the output to four grains. I switched off the signal before stopping.
3. [Restarted off](shaft939-reloaded-off.png) with X still closed, −32 RPM and four grains in slot 0. [Signal on](shaft939-restored.png) and a third input produced six grains total. The Depot registered three sluicing operations. The output filter still selected Washed Iron Grain at amount 7. All 13 emeralds remained in slot 44 of the Copper Barrel.
4. [Reopened on the candidate](shaft939-final-boot.png), measured +32 RPM, six grains and the original hub setting. Switched [off](shaft939-final-off.png), then [on](shaft939-final-on.png) and supplied a fourth input. Eight grains in slot 0, 13 emeralds in slot 44, feed and Depot empty, four sluicing operations. [Removed the downstream corner](shaft939-missing.png) and [replaced only that corner](shaft939-repaired.png). The same vertical box, power, Compound direction, +32 RPM and registration survived. No real-world construction cost, human discovery or different power source was tested.

## Replay

Run `python3 verify.py` here to compare six decoded workshop records. For a new replay use the candidate checkout with this folder copied separately, the repository’s disposable McBotty procedure, unused names and ports, an accepted EULA and a locally staged JAR. From the repository root set `fixture` to the absolute path of this folder.

```sh
export PYTHONPATH="$PWD/tools/mcbotty:$fixture"
client=tools/mcbotty/coppermine_client.py
mkdir -p .local/939-shafts/screens
python3 "$client" prepare-server deepshaft --eula-file "$EULA_FILE" --port 25935 --rcon-port 25936 --level-type minecraft:flat --seed 939
python3 "$client" prepare deepshaft --bridge-jar "$BRIDGE_JAR" --user DeepShaft --port 25937
python3 "$fixture/seed.py"
python3 "$client" launch-server deepshaft "$DIGEST" --offline --heap 2304M --log .local/939-shafts/server.log
```

Launch the matching client in a second terminal with `python3 tools/mcbotty/coppermine_client.py launch deepshaft "$DIGEST" --offline --window 1280x800 --heap 3072M --log .local/939-shafts/client.log`. Use the helper calls below interactively, starting a new Python session with the same PYTHONPATH for each process. Wait for the indicated outcome between steps. Restart the server after each stop. The calls were collected from interactive runs. Check the actual screens and inventory counts before continuing.

```python
from replay import *
join()
stage()
inspect("start", 1)
press("Start upgrade")
gear("z")
inspect("blocked", 1)
esc()
run("setblock 27 -58 35 air")
time.sleep(1)
run("setblock 27 -58 35 coppermine:inverted_gearshift_gearbox[axis=y]")
time.sleep(2)
report("y")  # Powered predicate should fail until the signal arrives.
inspect("pulling", 1)
esc()
signal(True)
report("y")
inspect("ready", 1)
press("Finish")
run('summon item 31.5 -58.03 34.5 {Item:{id:"coppermine:iron_fines",count:1},Motion:[0d,-0.1d,0d],PickupDelay:200s}')
# Check HeldItem before proceeding. In the measured run I moved a missed toss onto the Depot.
run("setblock 27 -58 35 air")
time.sleep(1)
run("setblock 27 -58 35 coppermine:inverted_gearshift_gearbox[axis=x,powered=true]")
report()  # Wait for two grains.
a.disconnect()
run("save-all flush", "stop")

# Second process
from replay import *
join()
report()
inspect("restart")
press("Upgrades")
press("Start upgrade")
upgrade()
inspect("upgrade", 1)
signal(False)
press("Finish")
run("save-all flush")  # Record refusal snapshot.
inspect("refusal", 1)
esc()
signal(True)
inspect("recheck", 1)
press("Finish")
run("item replace block 31 -59 36 container.0 with coppermine:iron_fines 1")
audit()  # Wait for four grains before switching off.
signal(False)
a.disconnect()
run("save-all flush", "stop")

# Third process
from replay import *
join()
audit()  # Expect powered=false and -32 RPM.
signal(True)
run("item replace block 31 -59 36 container.0 with coppermine:iron_fines 1")
audit()  # Wait for six grains.
a.disconnect()
run("save-all flush", "stop")

# Fourth process
from replay import *
join()
audit()
signal(False)
inspect("off")
esc()
signal(True)
run("item replace block 31 -59 36 container.0 with coppermine:iron_fines 1")
audit()  # Wait for eight grains.
run("data get block 31 -59 34 NeoForgeData.VillageProduction.sluicing")
run("setblock 27 -58 34 air")
inspect("missing")
esc()
run("setblock 27 -58 34 create:gearbox[axis=y]")
time.sleep(2)
inspect("repaired")
esc()
report()
a.disconnect()
run("save-all flush", "stop")
```

Inspect flushed records with `python3 -c 'print(__import__("world_files").read("runs/qa-server-deepshaft/world/data/coppermine_village_commissions.dat")["data"]["Workshops"])'`. See the separate game tests for all four directions, material credit at tiers II–V, overload and the Artisan boundary. The product counts above exclude the deliberate placement of 13 emeralds as unrelated stock.

## Recheck on the exact PR head

A fifth process [reopened the same site](shaft939-945-boot.png) with [#946](https://github.com/zekenaulty/Coppermine/pull/946) head `b4ea59f3e3f3f5edd85d48137b339f4652f86925` on #945 `1364e38bd24e8e2f3489d64eaf20686885abc8c8`. The local 0.41.0 JAR SHA-256 was `35f17cf22018146765715aad409296d1f33bf1ec2fc3d1f5e202906e0a374df3`. All 161 focused GameTests and five log checks passed after refresh.

Repeat the last signal cycle in the replay with this build. With the [signal off](shaft939-945-control.png) the fan ran at −32 RPM and the plaque pointed to the correct box. With [power restored](shaft939-945-restored.png), the fan ran at +32 RPM and the Tier III Wash House reported running. The sealed hub stayed at 16 RPM, the Compound pointed north on HIGH and the inverted gearbox kept X closed. One more Iron Fines brought the total to five sluicing operations, ten Washed Iron Grain in slot 0 and 13 emeralds in slot 44. Feed and Depot empty, filter amount 7. A flushed save retained the identical Tier III registration.
