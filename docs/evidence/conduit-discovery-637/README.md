# Empty conduit pulls · #637 and #639

[The baseline](https://github.com/zekenaulty/Coppermine/issues/639#issuecomment-8098663692) is `52469897ebbf2c4672639c08184dcf0c7221db56`, shared with #642. The measured candidate changes only `ConduitTransfer.java` on that revision (SHA-256 `90ba3db499f9350374c4035dbd64071baf1ad351a2f89b1a3b62f1f5ae2126c5`). [Comparison](comparison.csv) pairs the 63 cases. The Java fixture and counters here are for a disposable test build only. Neither loads in CI or the shipping mod.

## Results

For 16 same-channel rules on 184 conduits, each row below covers 300 measured ticks. In every case all 960 polls fired. The 16 distinct-channel rules showed the same counts.

| Load | Walks before → after | Median eligible pull, µs before → after | Whole tick p95, ms before → after | Delivered per 20 ticks |
|---|---:|---:|---:|---:|
| Empty items | 960 → 0 | 3,913 → 13 | 4.82 → 0.19 | 0 |
| Empty fluid | 960 → 0 | 3,934 → 10 | 5.77 → 0.80 | 0 |
| Full item sinks | 960 → 960 | 5,558 → 5,691 | 7.39 → 7.00 | 0 |
| Full fluid sinks | 960 → 960 | 3,011 → 3,830 | 5.67 → 5.74 | 0 |
| Active items | 960 → 960 | 4,038 → 4,663 | 10.11 → 5.90 | 4,096 |
| Active fluid | 960 → 960 | 3,406 → 3,352 | 6.67 → 5.85 | 1,280,000 mB |

The empty peak fell from 16 walks and 2,944 dequeues to zero. Each domain still made 64 polls per 20 ticks. Locked, filtered and reserved stock also skipped discovery. Every measured tick balanced and both receivers got equal totals. Silent refill and restored capacity each delivered within five ticks. The independent FE control delivered 1,310,720 FE per 20 ticks while active. No speed change is implied for full or active networks.

With no receiver, lookup used to return before the first source probe. Now the first eligible offer ends the search, while a completely empty 1,024-position source costs a full scan. The median pull grew from 11.76 to 27.40 µs for items and 8.49 to 370.81 µs for Create's combined tank wrapper. The 64-position fully reserved fluid case read 64 offers plus 4,096 stock reads per pull. This is an existing reserve cost now exposed on disconnected sources. Keep measuring that case independently of route caching.

## Reproduce

Use Java 21, the repository's [cached development setup](../../../.agents/skills/copperline-verify/SKILL.md) and an authorized disposable loopback server. Run from the revision containing this evidence. Set `EULA` to the absolute path of the operator's accepted file. Choose unused ports. Repeat with a **new directory per combination** of before/after and control/traced. The control runs the same workload with no instrumentation in the transport code.

```bash
set -eu
variant=before
measurement=control
root=$PWD
evidence=$root/docs/evidence/conduit-discovery-637
base=52469897ebbf2c4672639c08184dcf0c7221db56
main=coppermine/src/main/java/dev/zythis/coppermine
testmod=coppermine/src/testmod/java/dev/zythis/coppermine
trial=$(mktemp -d)
echo "$trial"
git archive "$base" | tar xf - -C "$trial"
cd "$trial"
mkdir -p .local
cp -R "$root"/.local/mod-cache .local/
cp "$root/$testmod/ConduitTestEndpoint.java" "$evidence/ConduitProfile.java" "$testmod/"
if [ "$variant" = after ]; then cp "$root/$main/ConduitTransfer.java" "$main/"; fi
if [ "$measurement" = traced ]; then git apply "$evidence/counters.diff"; fi
python3 tools/mcbotty/coppermine_client.py prepare-server conduit637 --eula-file "$EULA" \
    --port 25637 --rcon-port 25639 --level-type minecraft:flat --seed 637639
mv runs/qa-server-conduit637 runs/coppermine-qa-server
touch runs/coppermine-qa-server/conduit-disposable-ok
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runServer
```

In that server's console, after startup, run the following. Wait until the four chunks are loaded before starting the profile. Confirm `PROFILE started 25200` before sprinting.

```text
difficulty peaceful
gamerule doMobSpawning false
gamerule randomTickSpeed 0
gamerule doWeatherCycle false
forceload add 0 0 31 31
conduit_profile
tick sprint 25200
```

After `PROFILE finished` and sprint completion, issue `stop`. Wait for shutdown and verify both listeners have closed. Retain only `runs/coppermine-qa-server/profile.csv` from each trial and discard its private directory. The measured runs used McBotty RCON for those same commands. The replay additionally checks the north receiver row, disposable marker and empty player list up front, and invalidates capabilities when attaching the test handlers. No stock change invalidates anything.

## Reading the results

- The fixture injects test handlers and rules. It exercises the normal block entity scheduler with one west arm, east-facing source access, always-on rules at maximum rate and two receivers. It does not test setting the controls. The 12-node line grows into a 16-wide grid of 184 or 256 conduits. The traversal stops at 256 discovered positions, leaving two nodes queued in the last grid.
- Each row covers three 100-tick windows after 100 warm-up ticks. Divide totals by 15 for work per 20 simulated ticks. Peaks are per tick. The 16-rule case repeats channel zero or uses one matched channel per rule. Each eligible tick has simultaneous pulls. The active fixture replenishes and clears outside the timer. Recovery starts empty, refills silently at tick 50, stocks against two full receivers at 65 and clears both at 85. Expect a delivery at the first scheduled opportunity after 50 and 85 in **each** window.
- `offers` counts extract simulations for items and top-level tank reads for fluids. `tankReads` includes nested stock checks. `drainSim` is a typed fluid simulation. Empty, locked, filtered and fully reserved cases all have a capability. Disconnected cases have no insertion rule. They use 1,024 slots or tanks, except the reserve stress case with one unit in each of 64 positions. The 184-node absent case has eligible stock but no receiver.
- Control tick times run from server tick Pre to Post, excluding fixture reset and CSV writes. They include other world activity. Traced pull times cover the extracting node's scheduled loop on eligible ticks, including measurement overhead. Walk time covers traversal and sorting. Bytes are thread allocations during the pull. `cogRequests` counts calls before event coalescing. `invalidations` counts calls to FE and redstone invalidation combined. The edit case toggles receiver priority every five ticks. No viewer was connected, so both casing settings skipped item trace capture. Packet behavior has separate coverage in `ConduitVisualizationGameTests`.
- Compare counts and conservation first. Sprint time, especially the tail, varies across fresh JVMs and includes unrelated work. These measurements cannot predict live TPS, graphical overhead, cache maintenance cost or the larger mixed factory in #587.
