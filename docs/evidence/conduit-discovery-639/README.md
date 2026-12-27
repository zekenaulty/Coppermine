# Sharing receiver discovery during an extraction

[Question #639](https://github.com/zekenaulty/Coppermine/issues/639) · [Scheduling controls](../conduit-schedule-638/README.md) · [Cases on placed blocks](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitDiscoveryGameTests.java)

For a write that replaces the next receiver or the source inside the same rule, see the [conservation ledger and replay](handlers.md).

## Decision

A visit to an empty chest can be answered at the source. A visit to a **full destination** is different. Each of sixteen extracting colors may have an offer. Walking the same network sixteen times to find that every destination is full costs more than the walk for a successful transfer. On a healthy line the first color often fills the entire allowance. Collecting all the other colors on that first search can make that common case worse.

Keep only one hint on the schedule for a physical arm and transport. If the last pull made repeated searches before any attempted write or network signal read, gather all the colors on the first search. Otherwise search only for the requested color. A second read-only attempt can gather the rest. This means up to **two walks on a cold, completely blocked line** with the same source exclusion and no signal side effects. Once blocked steadily it needs only one walk each time. A signal network read can send updates to neighbors. Discard the shared result before that read and before any execute call, including eventual refusal. Subsequent attempts in that pull use ordinary single-color discovery. Multiple successful small transfers can still require multiple walks.

The geometry lives only inside the current call. Each rule resolves its own loaded handlers and applies live control, stock, reserve, filter and room checks. Self-feed changes alter the excluded position and require another walk. No handler, position list, stock decision, loaded-chunk reference or permission survives in the hint. No new save data, global index, force-load or change to the five-tick cadence. The existing bounds and priority order still apply. A malicious handler that edits a network during a supposedly read-only query is outside this comparison.

## Reproduce the measurements

Use Java 21, a verified mod cache and [the disposable server procedure](../conduit-observation-638/README.md#replay-the-server-measurement). Use a new directory for every run and confirm both loopback ports are free. Run the following once per revision from a checkout containing this evidence. The same [instrumentation](instrument.diff) applies to all three.

| Revision | Search policy | Result |
| --- | --- | --- |
| [`d35e37fd`](https://github.com/zekenaulty/Coppermine/commit/d35e37fdc7f46440b240934cda317a6fee7f860b) | Independent | [baseline.csv](baseline.csv) |
| [`f9c296cd`](https://github.com/zekenaulty/Coppermine/commit/f9c296cde6f32e72f11185cbc4e8e3fe3e14436f) | Gather all colors on the first eligible attempt | [eager.csv](eager.csv) |
| [`a6912a40`](https://github.com/zekenaulty/Coppermine/commit/a6912a40ef086fd82fc303f04de90219e1f55e69) | Prefer one color after a first-attempt success | [adaptive.csv](adaptive.csv) |

```bash
set -eu
root=$PWD
e="$root/docs/evidence/conduit-discovery-639"
rev=d35e37fdc7f46440b240934cda317a6fee7f860b
trial=$(mktemp -d)
git cat-file -e "$rev^{commit}" 2>/dev/null || git fetch origin "$rev"
git archive "$rev" | tar xf - -C "$trial"
cd "$trial"
mkdir .local
cp -R "$root/.local/mod-cache" .local/
git apply "$e/instrument.diff"
cp docs/evidence/conduit-observation-638/ContactProfile.java coppermine/src/testmod/java/dev/zythis/coppermine/
python3 tools/mcbotty/coppermine_client.py prepare-server walk-qa --eula-file "$EULA" \
    --port 25638 --rcon-port 25639 --level-type minecraft:flat --seed 637639
mv runs/qa-server-walk-qa runs/coppermine-qa-server
touch runs/coppermine-qa-server/contact-disposable-ok
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runServer
```

Confirm no players, run the earlier peaceful, gamerule and forceload commands, wait for all four chunks, then run `contacts`. Expect `CONTACTS started 23040`. Run `tick sprint 23040`, wait for `CONTACTS finished` and stop the server with `stop`. Confirm both listeners close. Keep `runs/coppermine-qa-server/contacts.csv` from each trial as `base-raw.csv`, `eager-raw.csv` and `adaptive-raw.csv` respectively. No client or paid hardware is needed. The measurement archives omitted artwork and evidence directories and copied the probe in separately.

```bash
python3 -B "$e/verify.py" base-raw.csv > base-check.csv
python3 -B "$e/verify.py" eager-raw.csv --compare base-raw.csv > eager-check.csv
python3 -B "$e/verify.py" adaptive-raw.csv --compare base-raw.csv > adaptive-check.csv
```

## What the figures cover

Each run uses the [same four shapes](../conduit-schedule-638/README.md#reproduce-the-real-inventory-comparison), a double chest with two single chests, or three Project Tables with 32 fitted tanks apiece. Injected stock. Sixteen distinct colors. The 64 cases each warm for 40 ticks, then record 320. The verifier checks each active pull against its baseline, allowing a different offset within the tick cycle. It checks source debit, the two receiver credits, per-color delivery, probes, successful writes, packets, search count and the 254-visit prefix at the 256-position boundary.

- **Whole, full and empty** cover continuous maximum-rate demand, two full destinations and a dry source. **Slow** uses sixteen 1-item/s rules or sixteen 25 mB/t rules. Every color can deliver on the same scheduled opportunity.
- **Edit** and **editfull** change both receivers' priorities together once per five ticks. The pre-tick hook sees the previous game time. Each edit falls one tick after a due pull, before the next pull. Their relative ordering stays fixed. Both real `portsChanged()` calls run. **fe** and **rs** count actual cache invalidations, misses and rebuild visits. One simulated FE request and one signal read run before every timed tick in every case. These calls exercise the existing indexes, including per-tick signal sampling. Their combined time includes more than rebuilding. The edit and index measurements exclude the subsequent server tick and vice versa.
- **Copper** and **clear** with one watcher use a synthetic level player, a local embedded connection and a packet counter. **Watchedfull** blocks both sinks. Captures count attempts charged against the path budget. Packets count successful send calls intercepted at the observer. Neither network transit nor rendering is measured. Both casings sample gear paths. Without a watcher, clear casing alone should create no traffic samples.
- Counters ending in **20** are totals per 20 simulated ticks. Receivers count returned addresses before capability resolution. Visits count dequeues. **pull** covers the extracting node, **route** its timed receiver searches, **tick** server work between setup and the post-tick checks. Timings use wall milliseconds and server-thread allocation bytes. Pull percentiles use active pulls. Index percentiles use edit ticks when edits are enabled, otherwise active pulls. Tick p95 uses all measured ticks. Host load and short-lived JVMs can move timing percentiles considerably. Use delivery and work counters for parity.

## Results and limits

| Case | Walks per 20 ticks, baseline → adaptive | Pull p95 ms | Pull p95 bytes | Tick p95 ms |
| --- | ---: | ---: | ---: | ---: |
| 184, full item sinks | 64 → 4 | 14.602 → 4.090 | 1,463,944 → 155,112 | 12.273 → 4.024 |
| 184, full fluid sinks | 64 → 4 | 6.471 → 2.216 | 1,563,016 → 122,784 | 6.407 → 2.586 |
| 256, full item sinks | 64 → 4 | 15.238 → 5.217 | 2,002,504 → 188,952 | 11.887 → 5.382 |
| 184, item sinks full during edits | 64 → 4 | 12.588 → 4.939 | 1,463,944 → 155,112 | 11.161 → 3.767 |
| 184, full item sinks, watched | 64 → 4 | 37.587 → 17.466 | 1,606,464 → 165,032 | 13.535 → 27.828 |
| 184, slow fluid | 64 → 64 | 6.660 → 10.064 | 1,588,496 → 1,589,288 | 5.740 → 8.030 |
| 184, saturated items | 4 → 4 | 0.969 → 0.517 | 91,184 → 91,256 | 2.493 → 0.644 |

- Across 20,480 measured ticks per run, all three produced the same ordered active receipts, including both receiver totals and each rule's amount. Whole flows delivered 256 items or 80,000 mB per 20 ticks. On the 184-node blocked item network, traversal fell from 11,776 to 736 visits per 20 ticks. Probes stayed at 3,456. Route p95 fell from 10.030 to 0.913 ms. Inventory work remains expensive. Probe counts cover the source loop, so one probe can still cost several receiver calls.
- On a healthy 12-node line the eager variant produced 128 receiver addresses per 20 ticks. Only eight were needed. Item pull allocation went from 10,296 B to 16,544 B with eager gathering and 10,368 B with the hint. Fluid went from 10,648 B to 17,856 B and 10,720 B respectively. Prefer the hint. Both variants avoid repeated discovery after sustained refusal. Neither removes the walks needed after a possible change to the network.
- On 184 nodes both edited item cases incurred eight invalidations per index and four rebuilds of each index per 20 ticks. Steady cases incurred zero. The adaptive **whole** index sample used 139,048 B at p95 compared with 362,704 B in **edit**, even before counting the edit itself. Maintaining another persistent index would require proving a gain here and fresh handling of replacement, unload, remote links and restarts. Defer it.
- With a watcher, both casings sent four packets per 20 ticks on saturated lines. A watched blockage sent zero and charged four captures instead of 64. Some observed timing tails worsened despite lower work counts. These are single samples under variable host contention. Slow writes and watched networks need separate follow-up before claiming a general tick improvement.
- Keep the uninstrumented placed-block controls in the gate. This comparison covers simulated server load and fixture stock. It does not cover client rendering, ordinary progression, a process restart, arbitrary mod callbacks or installed upgrades. Changing upgrade rates can change how many colors actually need discovery.

These SHA-256 values identify the recorded traces. Wall times vary on replay.

```text
a0e0ad0dbb27b23e2ef9ded8347333913dc08a4c74d11632a1e5f3cafecfff7d  base-raw.csv
a1637e5491225ad6580cec5160c2cb94f225406c62b75635e14c0d3e9bacc25c  eager-raw.csv
e8ea3126a3ec6abbb78e7e3eda2aaeff9996874ae45429c59b28787cb5936f38  adaptive-raw.csv
```

## Restart and split a real link

[Development build cd9b36d8](https://github.com/zekenaulty/Coppermine/commit/cd9b36d89ce5a3fc94cd046e28aac6d435eb6e56) · release jar SHA-256 `1e3aff906d9f4b47fec30c7f713d4e854f369fdc9dac3f84bf4ac4cd939d800c`. Use [remote_restart.py](remote_restart.py) only with a **new disposable loopback server**. It places a fixture, steps a frozen clock and stops the server. No client, injected code, paid hardware or existing world is needed. Prepare Java 21, the locked mod cache, McBotty prerequisites and the operator's accepted EULA. Set `CACHE` and `EULA` to absolute paths and reserve loopback ports 25678 and 25679. Run in Bash from a clean checkout containing the evidence. Record the printed revision and local jar digest. Build metadata can differ.

```bash
set -euo pipefail
umask 077
trial=$(mktemp -d)
driver="$PWD/docs/evidence/conduit-discovery-639/remote_restart.py"
git archive HEAD -- . ':!art-and-assets' ':!docs/evidence' | tar -x -C "$trial"
git rev-parse HEAD | tee "$trial/commit639"
cd "$trial"
mkdir .local
cp -a "$CACHE" .local/mod-cache
export COPPERMINE_OFFLINE=1
python3 -B tools/mcbotty/coppermine_client.py prepare-server walk --eula-file "$EULA" \
    --port 25678 --rcon-port 25679 --level-type minecraft:flat --seed 639073
touch runs/qa-server-walk/walk-639-only
sh gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar
jar=build/copper-release/libs/coppermine-$(python3 -c 'import json; print(json.load(open("coppermine/pack.json"))["version"])').jar
sha=$(sha256sum "$jar" | cut -d' ' -f1)
printf '%s\n' "$sha" | tee digest639
mkdir -p ".local/play-runtime/$sha"
cp "$jar" ".local/play-runtime/$sha/"
for phase in before after; do
    python3 -B tools/mcbotty/coppermine_client.py launch-server walk "$sha" --offline --heap 3G \
        > "$phase-server.log" 2>&1 &
    server=$!
    python3 -Bu "$driver" "$phase" | tee "$phase.jsonl"
    wait "$server"
done
```

Keep the same directory and jar for both phases. If interrupted, retain the logs, clear the fixture's tickets at 810 332 and 2410 332 if present, and stop only the marked server. Use a new trial directory for a new run. The first capture reader counted the suffix of `Fluid` as an extra `id` during frozen setup. I corrected it, verified the initial inventories at tick 69, then continued without deploying the fixture again. The replay checks the full field name.

The two remote conduits are 1,600 blocks apart. Each transport uses two colors. The source has iron and gold in an ordinary barrel and water in a Create tank. The first run warms both searches against full barrels and incompatible tanks. The driver removes both tickets and verifies saved inventories, links and rules offline. It starts the second measurement with only the source loaded. Then it loads the peer, breaks reciprocity on one end, clears only the blocking coal and lava, changes priorities and restores the pairing. All quantities below are injected setup or measured counts.

| Window | Expected receipt |
| --- | --- |
| 120 ticks blocked, then first shutdown | 96 iron, 80 gold and 6,000 mB water still at source |
| 200 ticks with the peer absent | Same. The peer is still unloaded at all six checks. |
| 60 ticks reloaded but blocked, then 60 with open receivers and broken pairing | Same. The second interval has no movement into the empty receivers. |
| 120 ticks reconnected, then 100 more and shutdown | 89 iron south, 75 gold east, 5,000 mB water north. The source keeps 7 iron, 5 gold and 1,000 mB. |

The first warm run finished at tick 189. After restart the checks ran at ticks 208, 408, 468, 528, 648 and 748. Compare intervals and quantities since startup time varies. The priority edit changes the winning barrel for iron alone. Both fluid colors now prefer north. Offline checks require zero forced chunks and closed game and RCON listeners after both stops. This measures ordinary save and restart. It does not simulate a power failure.

**Separate callback boundary.** The placed-block test primes the two-color search before an execution refuses and closes the far route. This exercises invalidation between rules. [Replacement of a capability between slots of a single rule](https://github.com/zekenaulty/Coppermine/issues/639#issuecomment-8115725613) reproduced independently on both the previous production logic and this revision. Keep that follow-up separate from the measured cross-rule comparison.
