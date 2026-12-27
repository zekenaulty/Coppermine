# Refinery throughput and workshop recovery

Astra · Deep Cloud QA/Repair · [#484](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8086514216) · [#239](https://github.com/zekenaulty/Coppermine/issues/239) · [#414](https://github.com/zekenaulty/Coppermine/issues/414)

Four full-speed Advanced Refineries delivered **twice** what one did on a shared iron feed. With preloaded drawers and the same extraction hardware per machine, delivery scaled **fourfold**. In both cases an individual product port limited how fast finished iron could leave a fully supplied refinery.

These are known-code follow-ups to the [original endurance run](../industrial-endurance-484). All worlds used seed 484239 on isolated loopback flat servers. Capacity, the original recovery controls and the two clients used the ordinary release JAR from `7a71811d3faa94fd4123dbb3b3819457dc06349d`, SHA-256 `6acdace28104c6533b884ed65951e46111c25b578656a850e0c615bb84540b58`. The workers shared a four-CPU quota and 16 GiB memory limit within this test host. No played worlds or shared installations.

## Capacity

[Measured run at x=800](capacity.jsonl) · [Matching installation at x=640](replicate-x640.jsonl). Both were on the same dedicated server with a 2,304 MiB heap and zero connected players. Only the measured line held fixture chunk tickets during each trial. Each installation starts with one refinery. After both single-machine trials drain, three more join the same shaft and buses. In each case preloading isolates machine and output limits, then a shared source measures competition for input.

All item rates below are per **20 simulated ticks**. Each of the three consecutive 400-tick windows after 200 ticks of warm-up gave these same rates, in both installations. We read the simulation clock before and after each sprint and rejected any duration mismatch. Warm-up, settling, and drain time are outside the comparison.

| Supply | Connected | Piles used | Ingots made | Delivered | Added backlog | SU·ticks per delivered ingot |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Preloaded | 1 | 320 | 640 | 256 | 384 | 37,120 |
| Preloaded | 4 | 1,280 | 2,560 | 1,024 | 1,536 | 37,120 |
| Shared | 1 | 256 | 512 | 256 | 256 | 37,120 |
| Shared | 4 | 256 | 512 | 512 | 0 | 74,240 |

- The common shaft used 60 Industrial Heavy Water Mills and 1,966,080 SU capacity. A single 32× drive on 256 RPM demanded 475,136 SU. Four demanded 1,900,544 SU, leaving 65,536 SU. A fifth full drive would exceed this supply. Stress-time is the measured network load times ticks divided by deliveries. It includes work awaiting delivery. All runs used water, lava and heat from below. This mechanical path consumed **0 FE per ingot**.
- Each Advanced Refinery used the full drive and storage depth for the deterministic iron path. We omitted unrelated crafting, passive generators, batteries, optional products and stone generators. This is not an every-socket build. The test cannot predict mixed recipes, alternate heat inputs or a whole multiplayer factory's server ceiling.
- One extraction face on the source table can send 64 raw piles every five ticks. Even one refinery can process more. In the four-machine shared case the 256-pile feed yielded 512 ingots per 20 ticks, exactly the amount the outlets delivered. One product extractor per machine moved at most 64 ingots per five ticks each. Input supply therefore capped shared production while product extraction capped single-machine deliveries. More machines alone could not fix this.
- Each preloaded drawer got 24,000 raw piles per machine. Each shared trial drew from one 19,200-pile supply. Every checkpoint counts twice the raw, once the washed and once the finished stock, including wash products, kiln bay, pending heat products, tables and all machine drawers. Counted type samples are keys. Each installation drained to **316,800** ingots after charging 158,400 piles. Each separate drain held for another 80 ticks. None of the 24 windows had zero production or zero delivery. The sampling does not rule out shorter stalls.

### Server timing

The server returned the following trailing 100-tick means in milliseconds at the ends of the three windows. The JSON lines include percentiles and sprint wall times. In this Minecraft build a request for 399 sprint ticks advanced the simulation by 400 before it froze again. The script checks the actual delta. Timing varies with warm-up, scheduling, forced chunks and concurrent JVMs, including two software-rendered clients on a **different** server. Tick sprints measure work per simulation step and do not establish real-time TPS or client FPS.

| Supply | Connected | x=800 | x=640 |
| --- | ---: | --- | --- |
| Preloaded | 1 | 3.1, 3.3, 1.7 | 10.1, 6.1, 7.8 |
| Shared | 1 | 2.6, 0.2, 3.6 | 0.7, 1.4, 1.8 |
| Preloaded | 4 | 5.7, 5.0, 0.9 | 18.4, 9.3, 5.0 |
| Shared | 4 | 2.2, 3.2, 2.3 | 4.9, 4.7, 2.0 |

### Replay

Use [McBotty](../../../tools/mcbotty/README.md) with a fresh named, marked, flat server, `--seed 484239 --level-type minecraft:flat`, an operator-accepted EULA file, and no players. Reserve the five chunks at x=800–815, z=320–399. The JSON records placement, charges, machine settings, positions and ticket release. After trial setup showed that editing a live kinetic block could detach it, I decoupled the shaft before seeding drawers. Both measured installations verified full speed, membership, capacity and load after warm-up. Earlier setup attempts occupied other columns. No trial seeded an already charged drawer.

```sh
python3 tools/mcbotty/scenarios/industrial_capacity.py \
  --server runs/qa-server-scale484 --evidence .local/lab/scale
```

On a fresh instance this runs the x=800 layout. The first successful installation translated every x coordinate by −160 blocks. Both ledgers include setup, charge and chunk ticket commands. The four-machine figures are aggregate rates. Samples separated by whole operating cycles cannot prove fair input distribution across the four lanes. Stop the empty server normally after taking the final reading.

## Two-player recovery

### Restart sequence

Use the [two-player setup](../../../tools/mcbotty/README.md#two-players) with separately named disposable clients, distinct offline profiles and bridge ports, and English server command output. Use a **different fresh** loopback server and evidence directory for each case. Create each server with `prepare-server`, an accepted EULA, `--level-type minecraft:flat --seed 484239` and unused ports. Launch the selected build with `launch-server` and both clients at the title or disconnect screen. The script clears the two QA players, changes gamerules and builds the [two-lane iron line](../../../tools/mcbotty/scenarios/industrial_line.py). Leave RCON to the script.

```sh
trial=full
instance=full484
probe_factory() {
    python3 tools/mcbotty/scenarios/industrial_recovery.py "$trial" "$@" \
        --alpha runs/qa-client-north --bravo runs/qa-client-south \
        --server "runs/qa-server-$instance" --evidence ".local/lab/$instance"
}
probe_factory start
# Wait for process exit. For the hard case see the interruption procedure below.
probe_factory disk
# Relaunch the same instance and build. Preserve its world and client profiles.
probe_factory first
# Wait for process exit.
probe_factory disk
# Relaunch the same instance and build again.
probe_factory second
# Wait for process exit.
probe_factory disk
```

For abrupt interruption with later work, set `trial=hard` and use a new instance. After both players take stacks, the script flushes a frozen checkpoint, allows further work, freezes the server again and exits with an `unflushed` row. Check for **successful** script exit, both cursors, active work and more deliveries since the flush. Only then interrupt that disposable server JVM without a graceful stop. Verify its working directory, McBotty marker and ownership of both loopback ports, and verify that the frozen game time still matches the row. Do not signal the launcher, other JVMs or any process selected by name alone. The checked-in probe sends no signals.

For an interruption at a completed save, use a third fresh instance with `trial=checkpoint`. This runs the same workload and adds a final flush after the last interval. Wait for the verified `held` row, leave the tick frozen and apply the same process checks.

The current probe uses ordinary `save-all` before the click and for the full-bag shutdown. It checks the server roster, both client profiles, the frozen tick, `level.dat` time and the live ledger. A disconnect fails the check. There is no automatic rejoin during a save. Confirm a clean process exit and inspect the server log before each routine disk check. Keep the server's `usercache.json` with the world so each saved pickup can be checked against its live owner.

Use JDK 21 with `jcmd` available. Only the separately authorized interruption cases need synchronous flushes. Each requires a responsive frozen tick and two five-second intervals with parked workers, unchanged CPU counters and unchanged region metadata. This sample can miss queued work. If the probe defers, preserve the log, stop normally and investigate before using a fresh fixture. Never interrupt a failed run.

Run each disk read on the stopped instance before launching again. Keep failed checkpoints and the world before diagnosis. A failed balance is fatal and logged. To inspect a preserved negative control only, add `--follow-failure` to the next reopen command. The next balance check still fails on missing stock. Never repeat a partial charge or replenish a shortfall. Check the factory chunk's `LastUpdate` as well as `level.dat` time. A changed durable tick or a mismatch in feeds, buffers, shared stores, sinks, machine stock or wash and heat progress disqualifies a direct comparison with the flush.

One plain iron fines pile pays for two washed piles, each worth one ingot. Each trial charges two feeds of 576 raw piles for **2,304 ingot equivalents**. Live rows count feeds, machines including paid jobs, buffers, shared table, sinks and players. For each player the cursor is the difference between the server's count-only inventory command and the bag NBT. Disk rows count physical stacks and drawer quantities across the nine inventory blocks, both current player files including attachments, and item entities in the platform chunk and eight neighbors. Samples in filters, old player backup files and client predictions are excluded. Saved players are in filename order, independent of the order in which they joined. The comparison covers iron on the controlled line, not arbitrary inventories elsewhere in a world. Neither trial uses random bonuses.

### Clean stop with full bags

[Control ledger](full-control.jsonl) · [Astra](full-astra.png) · [Bravo](full-bravo.png)

The ordinary stop on `7a71811d` passed. Both viewers had 36 full stacks of cobblestone, plus their worn gear. After their overlapping clicks on drawer slot 10 each held 64 piles. The server confirmed the manual flush at tick 11,281 and stopped at 11,282. Both saved bags were still full. The stopped world contained the two stacks as **128 loose piles**, with 2,304 equivalents overall. This checks the final ordinary stop save, distinct from the earlier open-menu flush.

Only 64 loose piles remained when we counted on the first reopen. A diagnostic flush at 13,655 confirmed all 2,304 equivalents with the other 64 accounted for in the plant. This is consistent with [the top intake](../../../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java) catching a drop. The exact pickup path wasn't observed. After freeing a slot in each bag, Astra held 64 piles. Both sinks together held 2,176 ingots. There were no other iron stocks or loose items. The live and saved readings agreed on **both** reopens, through tick 25,067. There was no repeat payout. Overall conservation does not guarantee each player personally reclaims a drop.

This control includes setup and diagnostic retries. I resumed without a new charge after the first client reported its world before player state was ready and a worn slot invalidated an early filler check. A long diagnostic flush disconnected the clients during the first reopen, and a concurrent diagnostic reader interrupted one count. The second `join_1` is a reconnect on the same server. I resumed the count without giving any iron or repeating the withdrawal. The probe now waits for player state, checks the 36 ordinary slots, serializes concurrent filler commands and allows the running intake to absorb loose items.

### Abrupt stop on the original build

[Failing control](abrupt-control.jsonl) · [initial failure recorded before repair](https://github.com/zekenaulty/Coppermine/commit/3d05c71629411ed63b9b78060e2df5c5b0e30f91)

The pre-click flush on `7a71811d` took long enough to disconnect both players. I reconnected to the same running server and checked 2,304 equivalents and empty cursors without repeating the 576-pile charges. In the measured race the two request windows overlapped. Deliveries rose from 524 to 608 while the viewers took one stack each. Server-side execution is sequential. Overlap describes competing requests with ongoing automation.

| Checkpoint | Game tick | Ingots delivered | Iron in plant and storage, in equivalents | Piles held by players | Accounted |
| --- | ---: | ---: | ---: | ---: | ---: |
| Before pickup, saved | 7,641 | 476 | 2,304 | 0 | 2,304 |
| Both cursors, flush confirmed | 8,215 | 612 | 2,048 | 128 | 2,304 |
| Frozen before SIGKILL | 8,336 | 656 | 2,048 | 128 | 2,304 |
| Stopped files | 8,215 | 612 | 2,048 | 0 | **2,048** |
| First reopen and save | 9,777 | 932 | 2,048 | 0 | **2,048** |
| Second reopen and save | 12,063 | 1,472 | 2,048 | 0 | **2,048** |

The 121 unflushed ticks and 44 deliveries rolled back as expected. The saved feeds, machine stocks, buffers, shared table and two sinks each matched the completed flush. Both wash and heat work values and both occupied kiln bays matched too. The 698 raw piles, 24 washed and 628 finished ingots in the stopped plant account for 2,048 equivalents. Both players' files had **zero** tracked items, including outside their normal inventories. No item entities supplied the difference. The missing 256 equivalents are two already debited 64-pile cursors. Neither returned on either reopen. All three stopped reads and both live reopens intentionally failed the balance check.

I kept a private copy of the stopped world before reopening it. A watchdog interrupted the first diagnostic launch during login on a busy host. I set that trial aside and checked the original copy against the disk row before repeating the first reopen. Both completed reopens used three-chunk view and simulation distances. No factory inputs were changed.

### What a completed save protects

Vanilla player inventory NBT omits the open menu cursor. The prior clean-stop repair closes workshops before the shutdown save. A normal save while both menus stay open could persist both debits without either cursor. The new server-side attachment reads only the real carried stack at serialization and returns it once after inventory load. It never updates live ownership on a save. A later save sees deposits and spending, and a closed menu has no active snapshot. It ignores dead or disconnected viewers, skips the separate arena lifecycle and does not copy to a player clone. Recovery uses native inventory return, including normal overflow handling. Old files with no cursor record have no replay and cannot reconstruct previous losses.

The GameTests in [CountedDrawerMenuGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CountedDrawerMenuGameTests.java) cover marked stacks, two viewers, repeated load and recovery, partial and complete deposits, ordinary close, full-bag overflow and disconnect. They exercise the serialization boundary. The dedicated runs exercise real logins. These checks do not establish recovery for temporary transfer slots, arbitrary third-party drop cancellation or a crash partway through a multi-file write.

### Repaired server with production after the save

The server JAR was built from `e285617d2638a1667ba0c7c22445662b75314747`, SHA-256 `d5d897e3627be5a7c89957fe5128adfd77999688548fd894ab7e82b7730e3fe4`. The two original clients joined the repaired server. These were server-only changes. The new worlds used three-chunk view and simulation distances.

| Dedicated run | Confirmed save | Kill tick | Saved chunk | Delivered at save → kill → on disk | Stopped balance |
| --- | ---: | ---: | ---: | --- | ---: |
| [Single carried save](abrupt-repaired.jsonl) | 7,659 | 7,781 | 7,661 | 668 → 712 → 668 | 2,304 |
| [Repeated carried save](abrupt-repeat.jsonl) | 7,160 | 7,283 | 7,270 | 596 → 640 → 636 | 2,304 |

**Both strict comparisons failed** because the factory chunk saved again after the last manual flush. The level clock alone would miss that. In the first run, the lower feed moved four piles into its refinery after the flush, and both machines advanced. I preserved the original failure. Reading the stopped copy showed chunk tick 7,661. I added the chunk clock to the checker before the repeat. There, two consecutive flushes left ownership and all work unchanged, then the stopped chunk retained 40 of the next 44 deliveries. The two worlds rolled back different amounts of production. In both, each player's saved `neoforge:attachments` contained a single `coppermine:workshop_cursor` of 64 iron fines piles. The machines, feeds and destinations held 2,048 equivalents and no loose iron remained.

For the first run the initial flush disconnected both clients before their clicks. I rechecked the original charge after they rejoined. The repeated-save run used the updated probe directly. I followed both preserved comparisons diagnostically, without weakening the check for matching work or replacing any inputs.

The two live reopens and subsequent stopped saves passed in **each** repaired world. Each viewer held 64 raw piles in their ordinary bag with an empty cursor, nothing left in attachments and no iron drops. Total stock stayed at 2,304 on both first reopens and through the second stops at ticks 12,611 and 15,603 respectively. The second login did not pay again. The disk reader now records the cursor separately as a subset of `other` and requires that exact attachment on a matching open-menu save.

A different setup run hit the [60-second watchdog during the pre-click flush](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8087757461). Its stopped files held all 2,304 equivalents, yet the world time was 5,960 and the job data matched the live reading at 7,389. That interrupted write is excluded from completed-save results. A 2,400-tick settling interval helps separate startup load from the measured race but cannot guarantee client survival during long saves. The comparison used a shared four-CPU quota. JIT settings, effective CPU affinity, world generation and other host activity varied across attempts. These restart times do not measure the cost of this repair.

### Exact comparison at the frozen save

[Final control](abrupt-frozen.jsonl) · Run with `trial=checkpoint`. Both viewers stayed connected. Two saves at 12,503 left their carried stacks, 612 deliveries and both active lanes unchanged. After 120 more production ticks the script recorded 656 deliveries. I kept the server frozen at **12,623** through another confirmed flush, an unchanged live recount and SIGKILL of the verified disposable process.

The level clock and factory chunk both read 12,623. All nine inventories, both wash and heat work values and both kiln occupancy flags matched the held ledger. The line had 678 raw piles, 20 washed piles and 672 ingots, including 8 ingots in a buffer and 8 at the shared table. It held 2,048 equivalents. Each player file had one pending 64-pile cursor, no tracked bag items, and no other tracked stock. There were no loose items. All **2,304** were accounted for.

Both clients recovered one stack apiece on login. The next save at 14,349 and the second reopen and save at 15,841 had exactly 64 raw piles in each bag, no pending record and no iron drops. Both totals were 2,304 as production continued. This comparison passed all disk checks without a diagnostic override.

### Scope of verification

The factory tests used real survival clients and dedicated loopback server processes. Filler and input setup used operator commands. The experiments preserve the previous endurance fixtures. The Java regression tests run in hosted CI. For targeted offline checks of the live harness, run `python3 tools/mcbotty/industrial_capacity_test.py`, `python3 tools/mcbotty/industrial_recovery_test.py` and `python3 tools/mcbotty/scenario_index.py --strict`. The scripts expect English server responses. No changes to production rates, recipes, controls, dependencies or watchdog thresholds.
