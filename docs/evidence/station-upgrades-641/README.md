# Two stations, one set of gear stages

[Astra · Deep Cloud QA/Repair on #641](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8115089987)

A Project Table and an Advanced Refinery shared an ordinary conduit branch. Every sampled balance reconciled, including the seven stages paid before a clean stop and a later 50-key return to a different player. These are isolated station tests with the entry switch open for QA. They measure ownership, eligibility and receipts. Empty source barrels cannot demonstrate production throughput or a benefit from higher tiers.

## First run

The local QA revision was `94c7f0d72a6d12aa7c17e49847424c40cf2b9155`, with the early shared exchange and the station entry enabled. See [fixture](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8114241507), [two screens](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8114573467), [unload](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8114619348) and [rejoin](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8114864083). The jar SHA-256 is `e79cb1386b0876ffa6e5d619bb1b1b2e68a53b15028f4c96160923d03ba401de`. Captures predate the adjacent-chest guard, the Totals view and fixes to the refresh button, first selected page and receipt wording.

[Ledger](ledger.json) includes the 16 server read intervals, every installed tier, original port and rule settings, interruption observations, client call intervals and frame times. Settings were identical across samples and appear once. Key `i:c` means west-facing item extraction at zero-based conduit index `i`, color `c`. Count the tier value as the number of installed stages. The 40-conduit branch uses five empty barrels. Two light blue pulls on the first barrel share one key. Its blue pull uses another. Red on the last barrel starts dormant with one stage.

| Settled checkpoint | Table bag | Refinery bag | Installed | Evidence |
| --- | ---: | ---: | ---: | --- |
| Seed and expired previews | 60 | 60 | 1 | [Scene](refinery-view.png), [survey](refinery-survey.png), [26-key section](table-section.png), [expiry](refinery-expired.png) |
| Dormant stage returned | 60 | 61 | 0 | Last red key cleared |
| Both confirmed light blue | 59 | 61 | 1 | [Table](table-race.png) and [Refinery](refinery-race.png) |
| Cut, then restored | 57 | 61 | 3 | [2 completed, 1 skipped, 47 unattempted](split.png) |
| Both left and returned | 51 | 61 | 9 | Three chunks absent at tick 15,129 and present at 15,168 |
| Restart and repeat read | 44 | 61 | 16 | [Seven fitted keys](restart.png), 43 unattempted in this order |
| Four return orders | 44 | 77 | 0 | 7, 6, 2, 1 credited in turn |
| All 50 active keys purchased | 44 | 27 | 50 | [Refinery spent 50](installed.png) |
| Return and menu close | 94 | 27 | 0 | [Table received 50](returned.png) |

The confirmation calls overlapped for 635 ms on the two clients. Server arrival order within a tick is unknown. After each interruption, every advanced tier matched the exact prefix of the chosen keys, including already fitted colors first on each arm. The middle conduit was empty and unfitted before removal. Its position was air during the split. On departure three visible debits became six by settlement. Before clean shutdown five became seven. A repeat after rejoin found no resumed spending. One client retried login. The first restart restored Easy until the inventories were checked and Peaceful restored. This exercise does not cover a crash or a torn world save.

The cloud host ran two 960×720 software-rendered clients capped at 10 FPS and the dedicated server on four CPUs. A 100-tick server sample after the full install gave mean 30.8 ms, median 18.0, p95 76.5 and p99 424.8. After the return the figures were 33.8, 25.4, 107.1 and 231.3 ms. Those windows include other server work on the shared host. They cannot isolate the cost of a payment or set a capacity limit.

## Fresh world with the guarded source and Totals screen

[Checkpoint](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8115607007) · [Cold read](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8115825967) · [Second ledger](second/ledger.json)

Local QA revision `cf20a2976b5bb95521abf1fb71d9089ef1a222df`, jar SHA-256 `c87f97a49d7fdab38db9c4a4b24976c11927f881ab2b7f2e4550cda300dec746`. This was the [guarded chest operation](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8114796873) before the input-only refinement. New world, same layout. Peaceful persisted across restart. The second client retried login once during setup. Both rejoined after the stop.

- [Table Totals](second/writer-totals.png) showed 26 chosen from 50 eligible at tier 0. The [Refinery](second/peer-preview.png) selected the one dormant red key on page 8/11. Its [Totals](second/peer-totals.png) showed 50 excluded at tier 0 and one tier 1 return. Both quotes expired without spending. The next survey went stale before selection. A fresh survey after checking both bags and the branch returned the red stage.
- [Table paid](second/writer-race.png) once for light blue. [Refinery refused](second/peer-race.png) the stale order. The two confirmation calls overlapped by 1.112 seconds. The first 50-key quote expired during screenshot capture. The controller stopped without cutting anything. A complete ledger confirmed 59/61 + 1 and an intact branch. Both expired steps required manual checkpoints in this run. The revised driver limits automatic reopening to an initial read with only Back active. It captures the live quote with a single frame request.
- A [new preview](second/writer-cut-preview.png) selected 50. Cutting after two visible debits settled [three completed, one skipped and 46 unattempted](second/writer-split.png). Reconnecting left 56/61 + 4. On [departure](second/writer-departure-preview.png) three more keys advanced. The station, middle and far chunks were all absent at 19,054 and back at 19,215. The server logged 21.2 s of lag while moving players to fresh terrain. This includes travel and world generation.
- [One more 50-key order](second/writer-cold-preview.png) started at 53/61 + 7. Observed one debit before stop. A cold read verified the same one payment. Only light blue advanced, from tier 3 to 4. Another read 120 server ticks later still showed 52/61 + 8. [Three fitted keys](second/peer-refund1-preview.png) returned 3 + 3 + 1 + 1 across four fresh orders.
- The [Refinery installed 50](second/peer-full50.png) and the [Table recovered 50](second/writer-return50.png). The final 102/19 + 0 held after closing both menus. All 20 checkpoints summed to 121. After close, 100 server ticks averaged 16.4 ms with median 9.8, p95 53.3 and p99 82.0.

## Two charged at shutdown and a 74-key branch

[Third run](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8116387740) · [Resolution](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8116765800) · [Ledger](third/ledger.json)

Local QA revision `6c11094563b77aaebd150699118a6d18fb9a5548` includes the [source-role check](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8115300760). Jar SHA-256 `c4a8bb4f3509d5b7e8d86d532da968adca5920825eeb699c3016786f526e4c94`. The Refinery [paid one](third/peer-race.png) for light blue. The [Table](third/writer-race.png) showed one unattempted. Client calls overlapped for 892 ms. The [first 50-key request](third/writer-refused.png) was refused with zero spent. McBotty logged 160 client ticks from starting Preview to starting Confirm. The server reserves 50 of the 200 quote ticks to finish an order of this size. Those clocks do not establish server arrival times. After two complete unchanged reads, continued manually using a fresh survey. The new driver clicks Preview where neither of its replacement controls will be, saving a pointer move to dismiss a tooltip.

- [Cut preview](third/writer-cut-preview.png) and [receipt](third/writer-split.png) show two completed, one skipped and 47 unattempted. [Departure](third/writer-departure-preview.png) advanced three more. Root, middle and far chunks were absent at 15,590 and present at 15,635.
- [Clean stop](third/writer-cold-preview.png) after one observed debit. One login timed out on rejoin. The marker matched the saved world. Two payments had settled, light blue 3→4 and blue 2→3. White stayed at 1. The next read began 111 ticks after the first ended and found the same 53/60 + 8. Four orders returned 3 + 2 + 2 + 1. The 50-key exchange and automated close left 103/18 + 0.
- For the following manual extension, select the [tier-0 group](third/writer-group50.png) in Totals, preview, change and clear. Verify zero debit. On the same bare branch, duplicate the 12-color source at index 7 onto indices 24 and 34. The first raw rule edit left both new arms closed. Reconnect those empty barrels after configuration. Check all seven west arms have `west_link=extract`. The ledger adds these settings at `partial74`. The connected sample is `connected74`.
- Select the group again. The seven arms had 74 distinct configured keys. The [partial survey](third/writer-partial-blocked.png) listed 64 and the group selected all 64. Network stayed disabled. Preview required Listed only. Changing modes cleared consent. The [short bag](third/peer-short64.png) held 18. With the funded bag, [preview](third/writer-paid64-preview.png) and [pay](third/writer-paid64.png) 64. Check index order and distinct colors in each barrel. The last selected key was `39:1`. All ten omitted colors stayed bare.
- After opening the Refinery, occupy its player's empty main and hotbar slots with one granite each. In this run 34 fillers left [room for 46](third/peer-room64.png). Requesting 64 returned nothing. Check every slot, remove only those fillers and compare with the original inventory. Reopen and [recover 64](third/peer-return64.png). Balances ended at 39/82 + 0. All 27 reads summed to 121. In the ledger `paid_as` refers to the identical map from a named earlier sample.

## Paired transport replay

[Final local pairing](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8116855882) · [All 16 intervals and settled balances](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8117444860)

The two commands below ran through their respective phases without manual recovery. The fresh disposable build was `6330fb9f41aef072781bea0b84bff09bd077bf8f`, jar SHA-256 `1ccceea1d7663d793f1fb8830fdbe8dbf5b2067edc59cd6fa6e229b2d036e2f3`. Before station changes, the isolated dependencies matched [the synced #701 on #709](https://github.com/zekenaulty/Coppermine/commit/2556c6b81681c59cbac4df07a4eedcf27fb213ea) under `coppermine/`. The second player retried login once at setup. All three 50-key interruption previews and the final two receipts matched the server ledger. The cold read verified the saved marker, one further payment and no subsequent change after another 105 ticks. Both menus closed before the final 103/18 + 0 read. One travel event logged 14.5 seconds behind on this shared host.

## Reproduce

Use [McBotty](../../../tools/mcbotty/README.md) and an isolated build with station orders enabled on both ends. The first run used manual McBotty steps. [The reusable scenario](../../../tools/mcbotty/scenarios/station_upgrades.py) automates those actions. Partial counts depend on server timing.

1. Prepare a **new disposable** loopback server with RCON, flat Overworld, seed 641, Survival, Peaceful, Normal industry and no operators. Set `difficulty=peaceful` in its server properties before launch to preserve it across restart. Use view and simulation distance 3. Reserve the server for these two clients.
2. Join two fresh named English clients at 960×720. Use GUI scale 2 for the Table and 3 for the Refinery. Close their screens and keep hotbar slot 8, offhand and a main slot empty. Start without gear stages, copper or iron ingots. The script builds the branch, teleports players and seeds 60 stages each. It uses actual station controls for purchases and returns.
3. With the example McBotty names below, start the script from the repo root. Use an unused evidence path. Omit `--stop-during-order` to finish after unload and return. With that flag the scenario issues a clean stop during a purchase. Wait for world saves and server exit before restarting the **same** folder and jar. Rejoin both clients, close screens, then run the final command. Omit `--cycle` for a read-only check after restart.

```bash
python3 -B tools/mcbotty/station_upgrades_test.py
args=(--server-dir runs/qa-server-m642 --writer runs/qa-client-m642a --peer runs/qa-client-m642b --evidence .local/station-replay)
python3 -B tools/mcbotty/scenarios/station_upgrades.py "${args[@]}" --stop-during-order
# Restart as above and rejoin both clients.
python3 -B tools/mcbotty/scenarios/station_upgrades.py "${args[@]}" --resume --cycle
```

Inspect both players’ frames. Verify each interrupted Network preview actually selected 50 and compare the split receipt with the paid prefix. The two players must be charged once between them for the same key. A client call window alone proves no settlement. Every balance must sum to 121 across both bags and all paid hardware. Do not replay a failed payment. Keep the attempt marker, frames and ledger for inspection. Use a fresh world and evidence directory for an independent rerun.
