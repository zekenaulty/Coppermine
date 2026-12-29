# Local press and basin bookmarks · #402

This is an opt-in prototype for a single private integrated workstation. Keep the recorder off by default. The observations support local reconstruction. They do not establish acceptable tail latency or justify deploying continuous recording.

## Setup and procedure

- Packaged `95e3356689b5fef595f97d31a6412683e4c77b29`, Coppermine 0.41.0, SHA-256 `396ee9dc5bbf5843e2571ae58d4bd4c7740aaec3d29d6dba2c19b3ebcef1c34c`. Use the pack and mod locks at that revision. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Normal industrial profile, square compaction enabled. Linux, Java 21.0.13.1, four CPU quota, 16 GiB RAM, tiered compilation capped at level 1, software rendering, 1180 × 812 window at GUI scale 2. MineClient Bridge `d825eb5e` with both McBotty patches and process-local virtual input.
- Follow [operator guidance](../../basin-incidents.md). Prepare an authorized private QA client with empty saves and no incidents. Run `incident_basin.py` with `--cases uneven exact bulk filtered`. The first attempt to enter world creation timed out at the bridge. The operator observed the setup screen and cancelled before creating a world. The retry checked each transition, including the delayed experimental confirmation.
- Superflat seed 402, Creative construction and commands for the rig, position, filter and inventory. Survival inputs for the actual trial. Drop the chips first, then dust into a stopped, unheated basin. Hold the hand crank on the east face, observe 32 RPM, release, collect the contents, mark once and change hotbar slot. Only the armed controls first target the basin and press F10. F9 is the one-key mark. No player progression was tested.
- Outside the recorder, McBotty read the server basin, queried rolling tick costs, checked inventory and nearby drops, and captured the synthetic HUD. These checks were local QA operations. Screenshots, commands, seed and chat are absent from the incident format. No incident, screenshot, ID or raw log was posted.

## Reconstruction

A new reader had access only to the three files for the unfiltered 4+1 case. In 17 seconds it recovered the order of intake, stopped press, orientation, hand, speed, exact applied recipe and before/after counts. Six existing quartz became seven, one existing seal and three clay balls were unchanged, and one dust remained. No chips, ground items or pending basin stock remained. Drop and collection gestures were inferred from count changes. Even a complete receipt cannot establish which competing recipe *should* have won.

To replay the unfiltered 4+1 case, drop four chips into the stopped basin, wait for intake, add one dust and wait again. Crank from the east and reconcile the player, basin, overflow and nearby drops. Compare with 2+1, 4+2 and filtered 4+1. The pilot used a hand crank. The server tests load two stopped basins in opposite orders and then apply power.

At the time of the pilot, the unfiltered GameTest checked conservation without requiring a particular product. [PR #648](https://github.com/zekenaulty/Coppermine/pull/648) added [exact product and leftover checks](../../../coppermine/src/testmod/java/dev/zythis/coppermine/IndustrialRecipeGameTests.java#L241-L257) for both input orders. The [offline inspector](../../../tools/mcbotty/scenarios/incident_basin.py#L32-L43) still points to the same test.

| Four chips and one dust | Required product | Remaining input | Server replay |
|---|---|---|---|
| Unfiltered | 1 quartz | 1 clay dust | [`oneSealsWorthWithExtraChipsIsRecordedAndConserved`](../../../coppermine/src/testmod/java/dev/zythis/coppermine/IndustrialRecipeGameTests.java#L355-L359) |
| Ceramic Seal filter | 1 seal | 2 quartz chips | [`aSealFilterMakesOneSealFromFourChipsAndOneClayDust`](../../../coppermine/src/testmod/java/dev/zythis/coppermine/IndustrialRecipeGameTests.java#L330-L333) |

These expectations apply to the stopped, unheated fixtures. The pilot did not establish a general recipe priority rule.

## Paired observations

Each row used one off and one on pass. Order alternated across rows. The hotbar changed with the inventory closed after each mark. The four unarmed marks created no files. All complete incidents matched the expected build, sequence, pre/result receipts and file digest. All three files per incident were owner-only. Each complete capture ended 100 server ticks after the mark.

| Inputs | Result including leftovers | Prior ticks | Events | Bytes | Sampler p50 / p95 / p99 in ms | Work tick p99 off / on in ms | Afterward p99 off / on in ms |
| --- | --- | ---: | ---: | ---: | --- | ---: | ---: |
| 4+1 | 1 quartz, 1 dust | 735 | 82 | 70,346 | 0.134 / 4.072 / 10.485 | 55.5 / 766.1 | 997.1 / 140.7 |
| 2+1 | 1 seal | 708 | 70 | 58,597 | 0.107 / 3.841 / 10.013 | 337.5 / 134.0 | 74.7 / 118.6 |
| 4+2 | 2 seals | 870 | 76 | 63,465 | 0.118 / 4.379 / 14.800 | 76.9 / 235.0 | 193.6 / 470.4 |
| 4+1, seal filter | 1 seal, 2 chips | 669 | 76 | 68,536 | 0.112 / 2.427 / 10.093 | 175.0 / 231.0 | 347.7 / 86.2 |

Tick columns are the integrated server’s last 100 ticks from each `/tick query`. They include other game work and do not isolate recorder overhead. Server sample times measure elapsed time in the observer only, excluding action hooks, serialization, file IO and rendering. Even unarmed peaks were high. Neither these single pairs nor the software renderer establish a sub-millisecond p99 budget. Profile the observer and repeat on a stable worker before broadening the prototype.

The four complete bundles totaled 260,944 bytes. The median end-of-tick sample by case was 0.107–0.134 ms, while the corresponding p99s were 10.0–14.8 ms. Keep sampling opt-in. These measurements include scheduling delays. Profile on a less contended machine before choosing between event-driven updates and cheaper per-tick scans.

The round trip through McBotty for a marked key ranged from 130 to 2,129 ms. That includes the bridge’s state read, virtual input and software-rendered client scheduling. It is not a human key-to-display latency measurement. The first frame can still show the prior HUD. An additional local QA observation showed the six-character ID with the hotbar already on a different slot. The QA chat overlay can obscure that message. The trial did not prove a one-client-tick display bound or measure display frame times. The final driver samples two delayed frames after the slot change. The live pilot used a separate observer for those delayed frames. Remain within eight blocks of the same rig until the confirmation. Leaving early, quitting or opening to LAN can invalidate the capture.

## Deliberate gap

A fifth armed check used a fresh unheated rig, one dirt dropped into the basin, eleven cobblestone in the inventory and two custom-named quartz. After the command overlay cleared, the player marked once, saw a short ID on the HUD and changed hotbar slot. The local manifest reported `unsupported_basin_item`. The offline inspector rejected the partial capture. None of the three files contained the unsupported item ID, unrelated cobblestone ID, custom-name sentinel, player name or player UUID. The export still includes the session identifier, timestamp and allowed slot counts. Those details could be linkable. Keep the files private.

## Cleanup

After comparing the five local archives with their private evidence copies, the operator checked saved dimensions, input release, shutdown, the closed loopback listener and the identity of the marked disposable client. The bridge timed out on a secondary shutdown release after acknowledging explicit release. The private client was removed after the separate neutral control rehearsal. The final transport recovery and HUD receipt changes passed local tests. They have not had a second live paired trial.
