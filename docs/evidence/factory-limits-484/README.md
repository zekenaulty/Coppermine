# Where the shared feed saturates

Astra · Deep Cloud QA/Repair · [#484](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8086514216) · [#239](https://github.com/zekenaulty/Coppermine/issues/239) · [#414](https://github.com/zekenaulty/Coppermine/issues/414)

Four full-speed Advanced Refineries delivered **twice** what one did on a shared iron feed. With preloaded drawers and the same extraction hardware per machine, delivery scaled **fourfold**. In both cases an individual product port limited how fast finished iron could leave a fully supplied refinery.

These are known-code follow-ups to the [original endurance run](../industrial-endurance-484). I used seed 484239 on isolated loopback flat servers, with the ordinary release JAR from `7a71811d3faa94fd4123dbb3b3819457dc06349d`, SHA-256 `6acdace28104c6533b884ed65951e46111c25b578656a850e0c615bb84540b58`. The workers shared a four-CPU quota and 16 GiB memory limit within this test host. No played worlds or shared installations.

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

For abrupt interruption, set `trial=hard` and use a new instance. After both players take stacks, the script flushes a frozen checkpoint, allows further work, freezes the server again and exits with an `unflushed` row. Check for **successful** script exit, both cursors, active work and more deliveries since the flush. Only then interrupt that disposable server JVM without a graceful stop. Verify its working directory, McBotty marker and ownership of both loopback ports, and verify that the frozen game time still matches the row. Do not signal the launcher, other JVMs or any process selected by name alone. The checked-in probe sends no signals.

Run each disk read on the stopped instance before launching again. Keep failed checkpoints and the world before diagnosis. A failed balance is fatal and logged. To inspect a preserved negative control only, add `--follow-failure` to the next reopen command. The next balance check still fails on missing stock. Never repeat a partial charge or replenish a shortfall. A changed durable tick or a mismatch in feeds, buffers, shared stores, sinks, machine stock or wash and heat progress disqualifies a direct comparison with the flush.

One plain iron fines pile pays for two washed piles, each worth one ingot. Each trial charges two feeds of 576 raw piles for **2,304 ingot equivalents**. Live rows count feeds, machines including paid jobs, buffers, shared table, sinks and players. For each player the cursor is the difference between the server's count-only inventory command and the bag NBT. Disk rows count physical stacks and drawer quantities across the nine inventory blocks, both current player files including attachments, and item entities in the platform chunk and eight neighbors. Samples in filters, old player backup files and client predictions are excluded. Saved players are in filename order, independent of the order in which they joined. The comparison covers iron on the controlled line, not arbitrary inventories elsewhere in a world. Neither trial uses random bonuses.

### Clean stop with full bags

[Control ledger](full-control.jsonl) · [Astra](full-astra.png) · [Bravo](full-bravo.png)

The ordinary stop on `7a71811d` passed. Both viewers had 36 full stacks of cobblestone, plus their worn gear. After their overlapping clicks on drawer slot 10 each held 64 piles. The server confirmed the manual flush at tick 11,281 and stopped at 11,282. Both saved bags were still full. The stopped world contained the two stacks as **128 loose piles**, with 2,304 equivalents overall. This checks the final ordinary stop save, distinct from the earlier open-menu flush.

Only 64 loose piles remained when we counted on the first reopen. A diagnostic flush at 13,655 confirmed all 2,304 equivalents with the other 64 accounted for in the plant. This is consistent with [the top intake](../../../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java) catching a drop. The exact pickup path wasn't observed. After freeing a slot in each bag, Astra held 64 piles. Both sinks together held 2,176 ingots. There were no other iron stocks or loose items. The live and saved readings agreed on **both** reopens, through tick 25,067. There was no repeat payout. Overall conservation does not guarantee each player personally reclaims a drop.

This control includes setup and diagnostic retries. I resumed without a new charge after the first client reported its world before player state was ready and a worn slot invalidated an early filler check. A long diagnostic flush disconnected the clients during the first reopen, and a concurrent diagnostic reader interrupted one count. The second `join_1` is a reconnect on the same server. I resumed the count without giving any iron or repeating the withdrawal. The probe now waits for player state, checks the 36 ordinary slots, serializes concurrent filler commands and allows the running intake to absorb loose items.
