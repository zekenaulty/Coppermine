# Industrial endurance on a dedicated server

Known-code follow-up for [#484](https://github.com/zekenaulty/Coppermine/issues/484), [#239](https://github.com/zekenaulty/Coppermine/issues/239) and [#414](https://github.com/zekenaulty/Coppermine/issues/414). Astra · Deep Cloud QA/Repair. The [measurements](factory.jsonl) include startup, steady operation, interruptions and recovery. Tick numbers refer to the server.

![Both refineries, the shared Project Table, conduits, storage, battery and Create line](factory.png)

## What ran

* Release from `d673e20de57f88520ffbf2d98e25e874611c2a1b`, SHA-256 `70e3f8bf1d6e4e4908be8afc84f2477d3233ad6cc3598f09af8801ca34cb4533`. New disposable flat Overworld, seed 484239, peaceful at noon. Standalone loopback server with a 3 GiB heap. Two real McBotty clients using 3300 MiB heaps, 960 × 720, GUI scale 2, default interactions, software rendering capped at 10 FPS. Shared cloud host with a four CPU quota and 16 GiB. Stock was seeded with commands. No progression or operator permissions were needed by the Survival players.
* Everything on the production floor fits in chunk (6,6). Barrel → 4 items/s conduit → Advanced Refinery → 8/s filtered conduit → buffer barrel → 8/s filtered conduit → shared Project Table. Two identical lanes enter from opposite sides. Independent 4/s exits draw from the same iron group into separate barrels. The first plant has an internal heavy mill, a generator and a battery. The second takes shaft power from a placed heavy mill. Both run at 128 RPM. Heat comes from below, with water and lava charged and both stone sources disabled. The FE branch from the west intake charges an industrial battery above it. The refinery's top face excludes FE.
* [Create crushing line](wheels.png) with opposing 16 RPM creative motors, two real wheels, controller, depot and conduit-fed storage. The motors provide fixed test inputs. This is a concurrent load in the same chunk with its own recipe and inventories.
* The recorder pauses simulation for multi-block counts, then resumes in a finally block. It sums plain stacks, including paid products and cooking inputs. A drawer's one-item type sample identifies the group. Only its quantity enters the sum. Server count-only inventory queries include cursors, and ordinary inventory NBT excludes them. The difference gives the carried amount. Loose stock in the line is a failure. The iron equation is twice the remaining fines piles plus washed piles plus ingots, including player holdings. No training bonus or cog multiplier. The sand check subtracts unprocessed controller sand from the amount paid and counts clay and gold across controller, depot and output. Every consumed sand must yield one clay. Gold can vary from zero to one per sand.

## Repeatable checks

| Check | Observation |
| --- | --- |
| Calibration | Two 32-pile warmups left 128 ingots. The recorded third 32-pile single-lane run ended at 192, split 114 and 78. |
| Shaft interruption | During ticks 4644–4769 B stayed at 0 RPM, wash 153, heat 29 and eight ingots. Its raw input rose from 24 to 48. A went from 16 to 38 ingots. With the shaft restored B reached 30 by tick 4893. |
| Both outputs full | Each downstream buffer held 27 stacks of stone. At ticks 6564 and 6736 each refinery held 256 drawer ingots, six finished pending and 58 washed. The filters kept stone out. After removing only these blockers, both outlets moved and all 832 cumulative units drained. With inputs exhausted the balance was unchanged at ticks 8828 and 8954. |
| Shared destination blocked | Redstone on both exits. At 10868 the shared group held 256 and buffers held 60 and 68. Opening one exit moved 88 in 453 ticks (3.89/s at 20 TPS). Opening both moved 196 in 483 ticks (8.12/s). Short windows include whole transfer pulses. All 1,216 cumulative ingots arrived by 12263. |
| Portable vs placed | A separate 16 RPM pair ran 13 and 29 kelp. McBotty swapped the loaded Belt from offhand to hotbar. Its remaining work stayed at 122.5 while the placed tray went from 125.5 to 115.5. Re-equipping resumed work. With keepInventory off, death yielded one Belt, zero carried. Ground and recovered work both read 105. A real pickup and another swap finished 13 and 29 dried kelp with the same Belt ID, 137 counted shards, mills and fluid charges. The [recovered Belt](parked.png) was shift-clicked into a barrel before the multiplayer check. Fittings were seeded. This exercises offhand use, without making a claim about fitting controls or every equipment slot. |


## Shutdown defect and recovery

Two Survival players used the same Workbench supply slot while the refinery ran. The [north](astra.png) and [south](bravo.png) frames were taken separately. The UI can change between them. Both bridge click calls overlapped for more than a second, which says nothing about arrival on a particular game tick. From 21479 to 22037 each input barrel fell by 112 piles and deliveries rose from 1,752 to 1,956. Server-side counts identified the cursors even when the pointer obscured the slot.

| Original release | Tick | Plant, transport and storage | Players | Total in iron equivalents |
| --- | ---: | ---: | ---: | ---: |
| Paid wash and heat, both screens open | 22056 | 633 raw × 2 + 22 washed + 1,976 ingots | 64 piles on each cursor | 3,520 |
| Both players back on the dedicated server | 23260 | 520 raw × 2 + 24 washed + 2,200 ingots | No piles in bags or on cursors | **3,264** |
| Remaining stock drained | 27880 | 1,616 + 1,648 ingots | Empty | **3,264** |

Clean `save-all flush` and `stop` at tick 22056. The stopped world had that same time, both saved player Inventory lists empty, no piles elsewhere in the two player files, no factory chunk item entities and the post-withdrawal 108 and 233 raw in the respective machine drawers. The restart assertion failed by exactly 128 raw piles. The original ledger explicitly marks that deficit. Later observations use the remaining 3,264 to check for further loss. No replacement stock was injected.

The dedicated server saves players before disconnecting them. Open menu cursors are outside ordinary player inventory. [#619](https://github.com/zekenaulty/Coppermine/pull/619) closes active workshop menus during server stopping so their normal cursor, Belt loan and transfer dock handlers run ahead of that save. The arena retains its existing settlement policy. The exercise covers clean shutdown with free inventory space. Hard process termination and full player inventory overflow during shutdown remain unmeasured here.

### Server repair replay

Fresh disposable world, same seed and topology. The two unchanged clients connected to a server built from `a98d07cc449236391e0b774c28a2582e9686f818`, SHA-256 `409435e9e7fff9b78d568c59e4a5eed1d7e54726cf28291342cbfa0b7ac4aa4d`. The 9,347 original jar entries were byte-identical. Only `dev/zythis/coppermine/WorkshopShutdown.class` was added. The shorter replay starts from empty iron storage with 576 piles per lane. See the [replay ledger](repaired.jsonl) and [stopped world check](stopped.json).

* The bridge calls overlapped. From 3421 to 3700 each feed dropped by 56 and the sinks gained 100. The two clients each held 64 raw on the cursor. At tick 3726 both machines had paid wash and kiln work. Plant, storage and transport contained 695 raw, 30 washed and 628 ingots. Adding both cursors gave 2,304 units.
* The [stopped save](stopped.json) at 3726 had one 64-pile stack in each player's inventory and no loose piles in chunk (6,6). The check used McBotty `world_files.read` on the two stopped player files and `level.dat`, and `world_files.chunk` on region and entity data. No names, UUIDs or directories from the saves were needed.
* On this run, before iron was charged, the 300-tick two-player baseline took 20.972 seconds (14.30 TPS, endpoint p95 174.4 ms). The loaded window took 81.538 seconds for 1,401 ticks (17.18 TPS, endpoint p95 145.4 ms). The first 1,405 ticks with both lanes delivered 472 ingots, or 6.72 per simulated second. The original first 1,406 delivered 476. The different wall rates did not materially change output per tick.

Both players returned at the first measured post-restart point (4458) with exactly 64 piles per bag and empty cursors. After another disconnect and rejoin, deliveries reached 944 at 5070. With the players split between dimensions, deliveries rose to 1,012 at 5257. The factory chunk was absent on both checks 402 ticks apart (5300–5702). Deliveries rose from 1,052 at 5806 after returning to 1,188 at 6177 and 1,456 at 6906. The first Nether transition again produced a server warning of 26,903 ms behind. None of these transitions reset the balance.

At 10221 both plants, both buffers, the table, the sand controller and the depot had drained. The sinks held 1,124 and 924 ingots. The [first player's hotbar](recovered-astra.png) and [second player's hotbar](recovered-bravo.png) both showed the 64 raw piles that the server counted. **2,048 ingots + 2 × 64 × 2 = 2,304 units.** The 384 sand charge left 292 sand, 92 clay and 18 fines. No loose stock. The last five 720–724 tick production and tail windows ran at 18.77, 19.84, 19.99, 19.99 and 20.00 TPS. By the last window A had finished and only B still had work. This explains the falling output rate.

## Endurance and scaling

* Three calibration batches of 32, a blocked batch of 160 per lane, a gated batch of 96 per lane and a main batch of 576 per lane gave 1,760 iron piles in all. Both clients rejoined. A separate disconnect left Bravo local. The server advanced 241 ticks during a timed window with one player. Three configuration handshakes timed out on the returning client. A temporary simulation pause at 25948 preserved live work until reconnection. Deliveries reached 3,120 at 26128 and 3,154 at 26314 with just Bravo in the Overworld.
* When both players were on the Nether roof, `execute if loaded` reported the factory absent at both ends of a 406-tick window (26367–26773). No ticket was retained. On return there were 3,172 deliveries, then 3,240 at 27256. Across 577 elapsed ticks from split to return, the bank gained 6,780 FE, consistent with about 113 ticks at its loaded rate. Loading boundaries include transitional ticks. There was no full-window catch-up burst.
* Across the original wheel run, 384 sand became 156 unused sand, 228 clay and 39 random gold fines. Nothing remained in the controller or on the depot after gating and natural drainage. The observed bonus fraction is one sample. The final external battery had 1,273,440 FE. A paid batch and stored power survived restart and travel.
* Two-player iron delivery rose by 476 over 1,406 ticks from a cold charge, about 6.77 ingots per simulated second at 20 TPS. During contention it rose by 204 over 558 ticks, about 7.31/s. One 4/s exit bottlenecks this pair. Two nominally provide 8/s with little headroom for faster producers. Bursts saturate the base 256-item group and then back up into the buffers. Finite 27-slot sinks cap unattended runtime. Exit splits need not be equal. The wheels processed small batches much more slowly under their own 16 RPM drive. These values apply to the tested configuration.
* The independent FE branch accepted 84,300 FE between 19900 and 21306. The generator pushes in pulses. It does not replace shaft torque or kiln heat. No attempt was made to change processing rates, stack depth or chunk policy.

### Simulation measurements

The first two rows are early no-player samples while the clients loaded. The pair baseline has the wheels running but no iron work. The server targets 20 TPS. Wall timings use game-time deltas and a monotonic clock, excluding paused stock reads. Short windows can exceed 20 during catch-up. Server `tick query` statistics cover the last 100 ticks at each endpoint.

| Window | Active ticks | Wall seconds | Observed TPS | Mean / p95 / p99 ms |
| --- | ---: | ---: | ---: | --- |
| Empty plant | 205 | 10.230 | 20.04 | 2.8 / 18.1 / 34.4 |
| Single lane | 362 | 18.104 | 20.00 | 4.4 / 21.1 / 83.7 |
| Two players, wheels only | 300 | 14.973 | 20.04 | 22.1 / 62.6 / 105.1 |
| Two players, both lanes and wheels | 1,405 | 72.428 | 19.40 | 24.3 / 70.6 / 115.9 |
| Open Workbenches at 21801 | — | — | Below target | 51.2 / 101.9 / 427.6 |
| Factory unloaded, both clients in Nether | 406 | 22.451 | 18.08 | 33.6 / 108.2 / 131.8 |

The original timing check stopped at the below-target message. I corrected the recorder to distinguish a running but late server from a frozen server and sampled again without repeating either withdrawal. The first Nether transition produced a dedicated log warning of 28,335 ms behind at 23:09:32. Login, fresh terrain, shader and recipe setup, concurrent builds and CPU scheduling make this a shared-host stress run. Software-rendered frame cadence and bridge response times are separate from server tick costs. CPU affinity was temporarily constrained during login retries. These readings do not establish a machine-only profiler result or a client FPS benchmark.

## Reproducing the run

Use the [McBotty setup and two-player directions](../../../tools/mcbotty/README.md#two-players) with new, separately named, disposable client directories, distinct offline names and distinct bridge ports. Use fresh disposable servers for separate runs. The harness changes gamerules, clears the starter gear, modifies the platform, kills a QA player, and stops the server. Run only on the named loopback fixture. Use the prepared server's existing EULA acceptance. For a new server, supply `prepare-server` with `--level-type minecraft:flat --seed 484239`. Start both clients at their title screens and the server with the chosen staged release. Keep the same server folder and evidence directory across the restart.

```sh
run_factory() {
    python3 tools/mcbotty/scenarios/industrial_endurance.py "$1" \
        --alpha runs/qa-client-astra --bravo runs/qa-client-bravo \
        --server runs/qa-server-endurance --evidence .local/mcbotty/industrial
}
run_factory plant
run_factory portable
run_factory pair
# Relaunch the same server with launch-server. Do not prepare it again.
run_factory recover
```

For the shorter regression, use a fresh server and evidence directory, run `restart-only` in place of the first three stages and then `recover` after relaunch. A failed assertion is a stop for inspection. Never retry a partially completed seed. The server command output must be English. Consult the JSONL ledger, both client images and the dedicated log. The log of the original development run includes extra timing samples and retries. The first two calibration batches preceded the corrected JSONL writer. The automated replay records all three. The test keeps the chunk loaded during setup and removes that ticket before the main batch.

Run the accounting regressions with `python3 -m unittest discover -s tools/mcbotty -p industrial_test.py`. The Java regression `shutdownSavesBothSharedWorkbenchCursorsExactlyOnce` exercises both shared hosts through server-side pickup, normal close and player serialization. It does not start or stop a server.

## Parallel launch isolation

The original concurrent launch requested two different users but both initial game logs said `Setting user: QA_Astra`. Joining the second one evicted the first. The corrected run started Bravo separately and checked both live bridge names against the server roster. Discarded the duplicate-login attempt from all two-player results. The original Gradle play tasks shared `build/copper-play/moddev/clientRunProgramArgs.txt`. The launcher change scopes generated files by validated QA client name. Ordinary play and release paths are unchanged.

To exercise the fix on a staged digest, start the following two preparations concurrently and inspect both results **after both processes exit**.

```sh
./gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaClient=astra -PqaUser=QA_Astra -PqaHeap=3300M prepareClientRun &
a=$!
./gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaClient=bravo -PqaUser=QA_Bravo -PqaHeap=3320M prepareClientRun &
b=$!
result=0
wait "$a" || result=1
wait "$b" || result=1
if [ "$result" -ne 0 ]; then exit "$result"; fi
for name in astra bravo; do
    dir=build/copper-play-qa-client-$name/moddev
    grep -A1 -- --username "$dir/clientRunProgramArgs.txt"
    grep -- -Xmx "$dir/clientRunVmArgs.txt"
done
```

Observed `QA_Astra / -Xmx3300M` and `QA_Bravo / -Xmx3320M` in independent files. This checks simultaneous argument generation. The endurance clients used the original launch helper and both ran at 3300 MiB.
