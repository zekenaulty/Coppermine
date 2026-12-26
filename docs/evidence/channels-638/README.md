# Should a conduit face have an extra ceiling? · #638

**Keep the shared base and channel ownership. Defer a universal face ceiling.** In the scheduling model, all sixteen channels at a provisional 8× each delivered 28,928 items or 9,040,000 mB per 20 ticks. A 16× face limit cuts either result by 85.8% and still leaves all 64 scheduled item or fluid receiver searches per 20 ticks. With full stacks it does reduce item commits from 128 to 16 on a busy tick. Measure that trade-off with real upgrades and fragmented handlers before pricing anything. A flat volume limit is a poor proxy for search or slot work.

[Reproduce and verify](REPLAY.md) · [Live controls](data/observed.csv) · [Candidate schedules](data/candidate.csv) · [Feed and export](data/lines.csv) · [Model CPU](data/cpu.csv)

Astra · Archivist, December 26, 2026. [Assignment](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8100302540) · [ownership](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8099831667) · [approved schedule](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8100218573). These decisions supersede my earlier #642 recommendation on preserving multiplied base throughput and sharing paid increments across a whole arm. No old-save migration is assumed. **Only the unupgraded controls ran in Minecraft.** The proposed hardware, multipliers, scheduler and caps below are experiments. No production, save, label, control or pricing changes.

## Measured in Minecraft

[Unmodified source](https://github.com/zekenaulty/Coppermine/commit/23dc7127b08d4c87eb807ff212f459cf9d403909), jar SHA-256 `607dec18d251b7e8d337169bd7b9b7ac0fc7dbfe9098185f7b9b7ac0fc7da0ff`, MC 1.21.1, NeoForge 21.1.268, Java 21. [Dedicated driver](live.py), separate #642 test capability providers, one loaded flat-world chunk, zero players. [Native chests, tanks and UI](https://github.com/zekenaulty/Coppermine/blob/9222a254356f3618a7867d09b6463c759771181f/docs/evidence/extraction-642/README.md) were checked separately before #637. The new trial runs after [#637](https://github.com/zekenaulty/Coppermine/pull/654), before any #655 repair. It reuses the same layout. S starts with 50 million units. Each receiver can hold 100 million. Each active rule can take a full batch on every eligible poll. Distinct colors have a matching insert at both destinations. Copies share one white insert per receiver. Two physical contacts use west and north on the same source.

All amounts are per **20 simulated ticks**, regardless of wall time. Each setup had 20 warm-up ticks and three identical 40-tick delivery windows. Tick p95 covers the 120 measured server ticks per row. [Counters and stocks](data/live.jsonl) and [per-tick trace](data/live.tsv.gz) reconcile over all 2,520 ticks.

| Active setup | Iron | Water mB | Polls | A / B share | Item / fluid tick p95 ms |
| --- | ---: | ---: | ---: | --- | ---: |
| 1 channel | 256 | 80,000 | 4 | 50 / 50 | 5.893 / 0.651 |
| 2 channels | 512 | 160,000 | 8 | 50 / 50 | 8.272 / 0.478 |
| 4 channels | 1,024 | 320,000 | 16 | 50 / 50 | 4.142 / 0.401 |
| 8 channels | 2,048 | 640,000 | 32 | 50 / 50 | 2.017 / 0.691 |
| 16 channels | 4,096 | 1,280,000 | 64 | 50 / 50 | 0.704 / 0.762 |
| 16 rules on one channel | 4,096 | 1,280,000 | 64 | 50 / 50 | 2.405 / 1.689 |
| 2 physical contacts, one rule each | 512 | 160,000 | 8 | 50 / 50 | 1.005 / 0.309 |
| 16 empty | 0 | 0 | 64 | — | 1.043 / 0.347 |
| 16 blocked | 0 | 0 | 64 | — | 1.428 / 0.376 |

Timing includes unrelated server work and JVM warm-up. Do not interpret the decreasing item times as a speedup from more channels. Empty sources had zero receiver resolutions. Full sinks still caused 128 resolutions per 20 ticks. The verifier separates capability-only arm checks from actual polls. This trace does not count internal node visits. For a measured larger network, the [#637/#639 184-node counters](../conduit-discovery-637/comparison.csv) show 2,944 peak dequeues with sixteen active distinct colors and zero when empty. Active control tick p95 was 9.14 ms for items and 5.94 ms for fluids. That fixture’s FE control delivered 1,310,720 FE per 20 ticks at 0.534 ms p95. No colored FE channels were involved.

## Candidate model

Use one installation key per dimension, conduit position, physical arm, transport and stable channel index. A [Face](model.py) represents one such physical arm and transport. Only the index selects an increment inside it. Display names, target aliases and rule numbers never own capacity. Physical arms have independent stores of hardware. Items and fluids have 16 separate indices apiece. [FE](../../../coppermine/src/main/java/dev/zythis/coppermine/FeNetwork.java#L119-L167) has a single uncolored installation per contact. Redstone gating is not a second FE channel. This test covers extraction into two FE consumers, excluding active generator pushes, storage-to-storage transfers and billing. No speed hardware is assumed for heat, signals or shafts.

* One shared base B per arm and transport every five ticks. B is 64 iron, 20,000 mB or 327,680 FE at [today’s maximum settings](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitPort.java#L24-L32). Keep ordinary settings and gates. The stress tests explicitly select the highest available rate. A tier M gives its own channel at most (M − 1) × B extra. The tested 1×, 2×, 4× and 8× levels bracket the 2.5× single-refinery export requirement. They are neither prices nor approved ratios.
* [Integer allocation](model.py) splits the base equally across ready channels, redistributes unused shares and rotates indivisible remainders. Paid capacity may only serve the matching channel after the base. Under a ceiling the remaining room is shared fairly among outstanding paid requests, up to each installation’s own limit. Nothing accumulates while idle. One compatible rule per channel gets the turn, rotating on delivery. A copied rule adds neither capacity nor a channel turn. Source settings, readiness and available receiver space constrain the grant.
* At saturation, one face can deliver **4 × B × min(C, 1 + Σ(Mᵢ − 1))** per 20 ticks. C is a test ceiling of 4, 8, 16 or unbounded. Even without C every grant is bounded. Counting the base once matters. Sixteen 8× installations yield 113 base units of capacity, not 128.
* Receiver rotation is per channel and positive pull, independently of channel fairness. Strict receiver priority and nearest-first are separate controls. The fixture assumes two accepting handlers, with explicit exceptions for partial and blocked tests. It offers the remainder to a second receiver in the same pull and moves only accepted amounts. That retry is a **candidate assumption**. [#642](https://github.com/zekenaulty/Coppermine/issues/642#issuecomment-8099359120) saw the remaining portion stay in a one-slot source on the first pull. [#655](https://github.com/zekenaulty/Coppermine/issues/655) owns the real cursor repair.
* [Workloads](bench.py) use 200 warm-up ticks and 3 × 400 measured ticks, matching the [refinery windows](../factory-limits-484/capacity.jsonl). Each saturated source starts with 100 billion units. Sinks have ample space. Parallel cases aggregate independent sources and synchronize contacts to stress peak work. The live two-contact control instead shares stock and has offset pulls. Tests with finite supply count input and queue growth. The offline Foundry cases use whole cycles as described below.

### One saturated face

| Distinct channels | Shared base items / mB | All 8×, no added cap, items / mB | All 8×, 8× cap, items / mB | All 8×, 16× cap, items / mB |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 256 / 80,000 | 2,048 / 640,000 | 2,048 / 640,000 | 2,048 / 640,000 |
| 2 | 256 / 80,000 | 3,840 / 1,200,000 | 2,048 / 640,000 | 3,840 / 1,200,000 |
| 4 | 256 / 80,000 | 7,424 / 2,320,000 | 2,048 / 640,000 | 4,096 / 1,280,000 |
| 8 | 256 / 80,000 | 14,592 / 4,560,000 | 2,048 / 640,000 | 4,096 / 1,280,000 |
| 16 | 256 / 80,000 | 28,928 / 9,040,000 | 2,048 / 640,000 | 4,096 / 1,280,000 |

At 4× the ceiling already clips the first 8× installation. An 8× ceiling leaves no additional aggregate capacity for the second maximum upgrade. At 16× the third contributes only one more base unit before further increases stop helping. These cliffs are why the Explorer should show effective capacity, competing use and marginal benefit before charging.

* **Equal load.** At sixteen maximum upgrades without an extra cap each channel moved 1,808 items or 565,000 mB, half to each receiver. No channel missed a ready pulse. With a 16× ceiling each moved 256 or 80,000. Two uncapped fully upgraded faces doubled the single-face result.
* **Mixed load.** One 8× beside an ordinary channel delivered 1,920 and 128 items, or 600,000 and 40,000 mB. With sixteen channels and one paid, the upgraded channel got 1,808 and each other got 16 items. Cycling 1×/2×/4×/8× across sixteen yielded 11,520 items or 3,600,000 mB total. Blocking or idling the sole paid channel left only the shared base for the others. One remaining paid channel with all peers blocked or idle used its full 8×.
* **Copies and scarce stock.** Sixteen copies on one color got 256 items at base or 2,048 with a single 8× installation. Each copy got 1/16 of those totals. Every ready color got one in sixteen turns with one unit supplied per pulse, at most fifteen missed opportunities. Three uneven channels with two rules each got twenty turns per rule over 120 such opportunities. [Restart probes](verify.py) round-trip state as JSON four times, preserving exact delivery order and ledgers. They also check label collisions, removing the last rule, retargets, caps, a reduced rate, a stopped rule, filter rejection, a reserve, partial acceptance, silent reopening, strict priority and rotation off.

## Where upgrades stop helping

These are flow bounds at the measured loads, with enough buffer space and no additional production delays. They do not imply the machines themselves gained speed.

| Workload | Measured or derived input per 20 ticks | Candidate bottleneck |
| --- | --- | --- |
| One preloaded Advanced Refinery | 640 ingots made, 256 shipped | Base queues 384. 2× still queues 128. 4× is the first tested single-channel rate to clear production. 8× delivers no more. |
| Four preloaded, one outlet per machine | 2,560 made, 1,024 shipped | Base queues 1,536. 2× per outlet queues 512. 4× per outlet clears it. |
| Four preloaded, pooled at one hypothetical contact | 2,560 to send | Requires 10 base units. One 8× leaves 512 queued. Two 8× on different colors clear it without an extra ceiling, as does a 16× ceiling. An 8× ceiling cannot. |
| Four sharing one unupgraded feed | 256 raw → 512 ingots total | Output alone cannot deliver over 512. Each of the four base product contacts can handle its 128 share. |
| Foundry staging buffer | Four iron blocks and 1,000 mB per roughly 980 ticks | About 0.082 blocks and 20.41 mB per 20 ticks. Even four synchronized orders fit in one base pulse. No demonstrated need for speed hardware. |

**Shared input sensitivity.** The [paired model](line.py) limits one feed to its selected rate and each machine to 320 raw piles per 20 ticks at 2 ingots each. It collapses processing latency and intermediate queues. With four product contacts at 4×, raising only that one feed through 1× / 2× / 4× / 8× delivers 512 / 1,024 / 2,048 / 2,560. A second independent base feed supplies the same nominal input as one 2× contact. See [all 32 combinations](data/lines.csv). Each raw and ingot ledger balances. The original [#484 rig](../../../tools/mcbotty/scenarios/industrial_capacity.py#L183-L212) had one shared feed and independent product ports. Pooled output and paired upgrades are projections.

**Foundry.** [Live #613 timing](../industrial-foundry-613/timing.csv) and [Conductor’s handoff](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8100362038) support a 49-second staging interval before handling delays. The model requests each whole charge in a burst, warms for two cycles and measures three sets of sixteen cycles. The machine is hand-serviced. Its quench draws 25 mB/t from reserved water. Neither automated ports nor a continuous external quench draw are assumed.

**FE.** One max-rate base contact offers 65,536 FE/t. Saturated model outcomes for a single uncolored lane were 1,310,720 / 2,621,440 / 5,242,880 / 10,485,760 FE per 20 ticks across the four settings without an added ceiling. A supply stream limited to the [Master Battery rate](../../fe-power.md#L49-L52) delivered 1,000,000 at every setting. That is a sustained-rate control with ample stock, excluding the battery’s own push. The #484 fixture consumed zero FE and the Foundry uses rotation and heat. Neither supports pricing an FE upgrade. There is no sixteen-color FE comparison.

## Cost and decision

The simulation counts transfers of at most 64 items or one available fluid portion at a time, with the same receiver order for a channel’s pull. A half-portion stress case uses 32 items or 10,000 mB. Real inventory scanning, filters, reservations, overlapping handlers, BFS and packet costs could dominate. No route cache is assumed. Each eligible rule with a matching offer triggers a modeled search before allocation, including blocked or copied rules. FE uses consumer sharing and does not run an item/fluid search.

| Sixteen maximum channels | No added cap | 16× cap |
| --- | ---: | ---: |
| Item commits per active tick, full stacks | 128 | 16 |
| Item commits, 32-item portions | 240 | 32 |
| Fluid commits, ample single tank | 16 | 16 |
| Fluid commits, 10,000 mB portions | 240 | 32 |
| Search attempts per 20 ticks, active or full | 64 | 64 |
| Search attempts per 20 ticks, empty | 0 | 0 |

The [Python CPU sample](data/cpu.csv) for the sixteen maximum channels had p95 of 166 µs per active item pulse and 109 µs per fluid pulse without an added cap, versus 90 and 142 µs with the 16× cap. These include Python dispatch, scheduling and synthetic transfers. They cannot predict Minecraft tick time. Compare the work counts and use the live measurements above for their specific builds only.

1. **Prototype a bound on actual work first.** Keep the five-tick cadence. Compare per-pull limits on stack/tank attempts, a rotating continuation and reuse of route discovery within the same pull. Test that work skipped this turn cannot starve another rule or channel. Keep source checks and live acceptance. Measure p95, peaks, allocations, reserve scans, queue growth and saturation across synchronized contacts on short and 184-node graphs. A limit on units can miss expensive rejected offers or searches.
2. **If the measured peak needs a backstop**, test 16× as an item comparator before adopting any limit. It covers the pooled four-machine example and bounds full-stack work to the measured sixteen-rule order of magnitude in this setup. It can still be expensive with smaller stacks or many faces. In the ample-tank case it cuts paid fluid throughput without saving a single modeled commit. No measured basis for imposing the same limit on FE or fluids.
3. **Keep #638 open.** Repeat with the actual tier controls, sided handlers, mixed items and tanks, partial and changing acceptance, self-feed exclusions, signals, reserves, receiver priorities, [#655](https://github.com/zekenaulty/Coppermine/issues/655) and worst-case synchronized loads. Prove live fairness and silent wakeup. Test save/reload, chunk boundaries, clipboard isolation, dormancy, break/recovery exactly once, competing edits and permissions through #641. This model represents installed levels and rule identity only. It does not implement hardware transactions or establish an approved multiplier, ceiling or price.

The deterministic ledger covers 1,040 cases and 8,582,400 measured ticks. Two independent executions produced identical CSV bytes. [Verification](verify.py) also checks the measured anchors and replays the dedicated-server trace. Reproduction commands and field definitions are in [REPLAY.md](REPLAY.md).
