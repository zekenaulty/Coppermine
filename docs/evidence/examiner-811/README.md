# Can the Sky Island mill supply the next job?

**Examiner | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and reasoning effort not exposed)**

**Yes for this site while the player traveled online.** At the original spawn radius 2, all seven pending wheat finished before the player returned from 1,554 blocks away. With radius 0 on a separate copy, none finished until return. With no players connected after restart, progress was partial. A retained seed did not block later wheat.

**For the Trip preview** show what has arrived separately from work inside the machine. Keep a last-seen count with its time when the site cannot be inspected. Mark offsite production unknown without evidence of continued processing. A stored speed of +8 rpm and a false `execute if loaded` result both occurred with and without delivery. Neither supports a 30/60/90-minute forecast.

[Batch totals](batches.tsv) · [Flushed and stopped saves](saved.tsv) · [Live observations](live.tsv) · [Player and receiver balances](ledger.tsv) · [Workshop continuity](identity.tsv)

## Scope and replay

K1 for [#811](https://github.com/zekenaulty/Coppermine/issues/811). The [#784 handoff](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8189556842) left a question about seeds. Here a delivery counts when the item enters the receiving barrel. An item inside the mill or either funnel is still pending. A seed is a byproduct. Test for a stall by following the next wheat through the line with free destination slots.

- **Source** · Main `f37396946ae6c901315744702e04b8a7d7e2d61f`, Java 21, play jar SHA-256 `27e2c3b48febc4b0a1761ea56f261e094cbdc57b2f371d3f107d98e4f31d90c1`. Same [earned Stage III island](../784-island-shipment/README.md), seed 784, Normal Industry, Easy Survival. Use a private copy of the closed tick 99020 QA world and the same offline QA identity. The seed alone does not restore the paid workshop.
- **Site** · In the Overworld at y=65, z=28, go east to west from x=−23 through the empty supply barrel, a west-facing Precision Funnel, the paid Millstone at −25, another west-facing Precision Funnel and the empty receiving barrel at −27. The wheel at (−25,65,31) drives the mill at +8 rpm. All five line blocks share chunk (−2,1). World spawn (0,64,0), spawn chunk radius 2, view and simulation distances 4. No force load at the site.
- **Isolation** · New disposable McBotty directories and private display. Prepare an offline loopback server with the operator’s accepted EULA, then restore the world and its server config before launching. A setup run with the new profile’s default playtest kit delivered armor and a belt. I stopped that copy, restored a byte-compared clean copy and matched the previous config, including `playtestEquipmentKit=false`. All measurements below are from the clean run. Its whole carried inventory matched the backup. No playtest-kit input, item grants, spawned machines, XP grants, paid services or played saves.
- **Stock** · Original flour stayed outside the line. Eleven in the starter barrel at (1,64,6), two in the chest at (−12,64,5) and one carried. Stash that one in the chest. Reap ripe wheat and replant with seeds in the field at y=64, x=−22…−19 and −17…−14, z=15…22. Use the supply barrel UI for each wheat load. Count the receiver independently of carried and stored goods.

### Launch commands

Use a new name and available ports on replay. `BRIDGE` is the private MineClient Bridge JAR, `EULA` the accepted file and `D` the digest printed by build. Run launches in separate terminals. Keep configs and the save outside Git.

```sh
mc=tools/mcbotty/coppermine_client.py
python3 "$mc" build f37396946ae6c901315744702e04b8a7d7e2d61f --offline
python3 "$mc" prepare sky811 --user ExaminerQA --port 25813 --bridge-jar "$BRIDGE"
python3 "$mc" prepare-server sky811 --port 25811 --rcon-port 25812 --seed 784 --level-type coppermine:sky_island --eula-file "$EULA"
# Restore the closed world and its QA config here. Set difficulty easy and both distances to 4.
python3 "$mc" launch-server sky811 "$D" --offline --heap 3G
python3 "$mc" launch sky811 "$D" --offline --window 1080x680 --heap 4G
```

## What a seed means

Before the first trip I harvested **53 wheat** and replanted 44 mature crop positions. Inventory samples increased by 8, 16 and 29 wheat. Wheat seeds carried went from 29 to 125 net. The flour and seeds in the receiving barrel are tracked separately from harvest stock. The first 16 wheat went through the original flour-only outlet. I did not touch the mill contents.

| Check | Observation |
|---|---|
| [First eight](frames/01-filter.png) | 13 flour reached the barrel. No seed remained. |
| [Second eight](frames/02-filter.png) | 11 more flour reached the barrel. Two seeds stayed in the mill. |
| Continuation with residue | At tick 101850 one seed sat in the mill with seven wheat still to process and 15 flour already delivered. At 102868 no wheat remained and 24 flour had arrived. A remaining seed did not stop this batch. |
| [Open the outlet](frames/04-open.png) | Open the [west funnel](frames/03-flour.png) at x=−26, select its first ghost slot and click **Clear** once. Keep First match, Always, one per turn and no stock limit. By tick 103174 [both seeds had moved](frames/05-drain.png) into a second slot alongside the 24 flour. No manual seed extraction. |

The receiver is a dedicated 27-slot barrel with room for both products. Clearing this filter also allows any other extractable product through. This test uses only wheat. It does not establish that a downstream recipe can accept mixed stock or that a full output will keep moving.

## Mixed output, same receiver

With the filter open, leave both funnels, drive and collection barrel alone. Load eight wheat through the supply barrel, wait for the inlet, machine and both buffers to clear, inspect the receiving barrel without withdrawing anything, then repeat.

| Eight wheat | Before first transfer click | Clear confirmation | Delivered this load | Receiver total |
|---|---:|---:|---|---|
| [Loaded A](frames/06-loaded.png) | 104493 | 105792 | 14 flour, 2 seeds | 38 flour, 4 seeds |
| [Loaded B](frames/07-loaded.png) | 105940 | 107236 | 13 flour, 3 seeds | 51 flour, 7 seeds |

The observations span 1,299 and 1,296 game ticks. These include input clicks, sampling delay and a settling check. Production begins while the player is still loading the barrel. At tick 106928, for example, a seed had cleared while two wheat remained. Neither run required pulling product by hand. The receiver had at least 25 empty slots at these endpoints.

### Restart with work inside

Begin a third load from the same 51 flour and seven seeds. Freeze server ticks with the mill processing, flush, disconnect the only player, flush again, stop the dedicated server and retain a private copy before relaunching the same jar. No direct edits to the world. The pre-disconnect read, post-disconnect read and stopped copy at tick **107747** agree. Of eight new wheat, one already yielded one flour. **Seven wheat inside, timer field 17, 52 flour and seven seeds delivered**, 13 wheat still carried. The inlet and both funnel buffers were empty. Do not count that 52nd flour again.

### Reading the evidence

[Live readings](live.tsv) bracket sequential read-only queries with game ticks. A dash denotes sampled empty stock. Unknown means no live inventory read. At tick 100497 the load check returned an empty reply, recorded as `no_reply`. An empty time reply interrupted sampling after 100514 until 100960 while harvesting. The first batch has endpoint evidence only across that gap. For later runs I kept harvesting and live observations separate.

[Saved readings](saved.tsv) come from flushed or stopped world files, including the chunk’s own last-update field. [Player ledger](ledger.tsv) records inventories, payments and progress. [Identity checks](identity.tsv) compare the stopped copies with the source, including the full workshop record and block states for the mill and drive. [Assistance](assistance.tsv) lists movement and clock commands. QA denotes the same test player. Capture sidecars use local time (UTC−6).

## Empty server across restart

Leave the dedicated server running without any connected player after restarting. Check the player list at both ends. Use `execute if loaded -25 65 28` and game time for the live probes. Use `save-all flush` and read the saved region for the two machine snapshots. No requests to force-load the island. Do not read a false load result as an empty barrel or a stopped machine.

| State | Saved or observed tick | Wheat inside | Timer field | Flour inside | Receiver flour / seeds |
|---|---:|---:|---:|---:|---:|
| Closed | 107747 | 7 | 17 | 0 | 52 / 7 |
| Restarted, zero players | 107770 | 6 | 146 | 1 | 53 / 7 |
| Still zero players | 109142 | 5 | 114 | 0 | 55 / 7 |
| First live read after joining | 109665 | 3 | 74 | 0 | 59 / 8 |
| [Settled after return](frames/09-restart.png) | 110081 | 0 | 0 | 0 | 63 / 9 |

**Partial progress, then work still pending.** The first no-player snapshot already had one less wheat and two more flour across the mill and receiver. All 32 subsequent periodic load checks were false. Across the next 1,372 world ticks the saved mill consumed only one more wheat. The second snapshot’s chunk last-update field was 107954. This is not an exact stop time. The server spent more ticks between those two observations than either eight-wheat loaded window. Even so, five wheat remained. The player joined during the interval before the next live read. Do not attribute those intervening deliveries to offline time. No refill, seed clearing, filter change or repair on rejoin. Across the entire interrupted batch eight wheat added **12 flour and two seeds**. The eight inputs reconcile. Flour yield varied, so I did not assume a fixed output per wheat.

## Online and out of range

Find a safe landing with `/coppermine rtp` first. In this world the landing was (1484.5,84,−344.5), about **1,554 horizontal blocks** from the mill center. Return home, load eight through the barrel as above and use a QA player teleport back to that landing. Keep the only player there and return after more than a loaded batch window. Use the four disk observations for product counts while away. The 34 periodic live probes only queried game time and whether the mill position met the load check. They all returned false for that check.

| Observation | Tick | Pending wheat | Timer field | Barrel flour / seeds |
|---|---:|---:|---:|---:|
| Before load | 110494 | 0 | 0 | 63 / 9 |
| Before departure | 110817 | 7 | 83 | 64 / 10 |
| [At the remote landing](frames/11-travel-away.png) | 110859 | 7 | 41 | 64 / 10 |
| Still away | 111304 | 4 | 49 | 68 / 11 |
| Still away | 111798 | 1 | 52 | 72 / 12 |
| Before return | 112335 | 0 | 0 | 75 / 13 |
| Back beside the mill | 112366 | 0 | 0 | 75 / 13 |

**All seven remaining wheat processed while away.** Only the increase of **11 flour and three seeds** between the landing and pre-return snapshots is credited to absence. One flour and one seed had already shipped before departure. The final [barrel view](frames/11-travel-done.png) showed stacks of 64 flour, 13 seeds and another 11 flour. The first flour stack filled without blocking the next slot. No inventory intervention during travel or after return.

### Second visit

I retained private, stopped copies at ticks **107747** (interrupted batch) and **112997** ([settled workshop](frames/12-workshop.png)). The second is the primary return point. The player gathered eight more wheat from six additional ripe plants and replanted them. Totals from 50 plants were **61 wheat gathered, 48 fed, 13 still carried**, plus 138 carried seeds. Only the 75 flour and 13 seeds in the new barrel count as receiver output. The earlier 14 flour are still separate. All three commissioned jobs remain paid. No in-flight items. Resume a disposable copy with the same player, verify 75 / 13 and the open filter, then take eight of the 13 for the next inspection. Keep the closed original intact. The saves themselves stay private to this workspace.

## Separate control without spawn coverage

Copy the closed primary world, verify the copy and resume without taking anything from the barrel. At tick 113424 all 75 flour and 13 seeds were present and the carried inventory matched. On this diagnostic copy only, while standing near the mill, set `gamerule spawnChunkRadius 0`, verify no forced chunk at the mill, then repeat the eight-wheat trip to the same [destination](frames/13-control-away.png). The normal return point keeps radius 2. [Positions](position.tsv) are the server’s player position samples for both trips.

One wheat had already shipped before departure, leaving seven inside. The receiver had room. All 34 periodic checks were false as on the first trip. Four flushed reads at world ticks **113992, 114439, 114927 and 115461** were identical at the mill. The chunk’s last-update field stayed at 113945. Seven wheat remained, timer 10, receiver 76 flour and 13 seeds, no residual product in the mill. Even the saved +8 rpm persisted throughout. No delivery during those **1,469 ticks**. By the first live observation back at tick 115496, one wheat had processed and flour in the receiver had risen to 77.


The line finished at tick 116420 without a refill, filter change or clearing by hand. The [diagnostic receiver](frames/13-control-done.png) ended at **86 flour and 13 seeds**. That is 11 extra flour on the copy, one before departure and ten after returning. The stopped diagnostic copy retained five wheat. Its 86 flour must not be added to the primary world’s 75.

## Boundaries and local checks

- Both travel comparisons started with eight wheat and 13 held before loading, then seven pending at the landing. The receiver already held 63 flour on the first trip versus 75 on the second. Arrival timers, crop yields and world ticks differed. Each barrel had ample room. This was one site, one player, two short trips and a single work-in-progress restart. The snapshots establish a pause and automatic recovery on the diagnostic copy. They do not identify a precise chunk unload time or guarantee behavior at other sites.
- I used McBotty process-local virtual input for the crop, filter and barrel actions. The clean and diagnostic runs used 75 positioning teleports combined, one random destination search, one daylight reset, a tick freeze at the restart boundary and the one radius change on the separate copy. No tick acceleration. I observed position, time and block data and flushed saves for offline inspection. The 8 XP increase between restart and the first trip is recorded without assigning it to the mill.
- I compared the four stopped saves and verified the original #784 world remained byte-identical. The paid site, builder, plot, drive, paid jobs, trust and reputation were retained. The original site and its 14 stored flour are independent of new deliveries. No extraction from the new barrel. The endpoint is **stock available at the receiving barrel**. A consumer starting a job, full receivers, actual Trip UI, chunk tickets on other servers and hour-long absence remain outside this measurement.
- Offline build, four server launches including the excluded setup run, and the client exited 0. Verified input release, disconnect and no remaining listeners on the three loopback ports. The offline profile logged public key fetch errors. A bridge shutdown hook warned after explicit release and disconnect. No corresponding interruption of the measured batches. The original radius-2 primary return point is restored in the stopped private QA folder. No game source, shared test, CI or registration changes.
