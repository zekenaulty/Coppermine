# Reproduce #638

Use Python 3.11 or newer from the repository root on this evidence branch. These checks use the standard library. No network or paid service is needed to analyze the checked-in data. Keep assertions enabled. The model never loads Minecraft.

```bash
E=docs/evidence/channels-638
export Q=$(mktemp -d)
export PYTHONDONTWRITEBYTECODE=1
python3 "$E/verify.py"
python3 "$E/bench.py" "$Q/repeat"
python3 "$E/verify.py" "$Q/repeat"
diff -u "$E/data/candidate.csv" "$Q/repeat/candidate.csv"
# Optional sensitivity run on a new directory. Omitting --bound means no added ceiling.
python3 "$E/bench.py" "$Q/extra" --tier 6 --bound 12
```

The deterministic CSV should match exactly. The timing file varies by host. The optional sweep is intentionally shorter than the prescribed matrix. Its rows use one saturated face. The full verifier rejects an incomplete matrix.

## Live controls only

The following is an optional new **unupgraded** run. It changes blocks, game rules, chunk loading and inventories in an empty disposable world. Never run against a played save. Use the [McBotty procedure](../../../tools/mcbotty/README.md), accepted operator EULA file, free ports, Java 21 and warm offline Gradle caches. Keep logs, RCON credentials and binaries private. Do not install the test meter in any shared instance.

The target is the [unchanged main build](https://github.com/zekenaulty/Coppermine/commit/23dc7127b08d4c87eb807ff212f459cf9d403909). The separate [#642 meter](https://github.com/zekenaulty/Coppermine/blob/9222a254356f3618a7867d09b6463c759771181f/docs/evidence/extraction-642/Meter.java) registers a deep iron handler on gold blocks and a water handler on diamond blocks at the three fixture locations. It uses server tick events and has no Coppermine hooks. The mapped NeoForge 21.1.268 jar for compiling it comes from a warmed `-Pcoppermine -PcopperTests compileJava` checkout. If the pinned evidence commit is absent fetch `origin codex/qa-642-extraction-archivist` first. Confirm loopback is available and set `EULA` to the operator’s accepted file.

```bash
set -e
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3
export COPPERMINE_OFFLINE=1
export PYTHONPATH=tools/mcbotty
MC=tools/mcbotty/coppermine_client.py
ref=9222a254356f3618a7867d09b6463c759771181f
test ! -e runs/qa-server-ar638
python3 "$MC" prepare-server ar638 --eula-file "$EULA" --seed 642 --level-type minecraft:flat --port 25865 --rcon-port 25875
for file in Meter.java meter.sh; do git show "$ref:docs/evidence/extraction-642/$file" > "$Q/$file"; done
bash "$Q/meter.sh"
mkdir -p runs/qa-server-ar638/mods
cp "$Q/meter642.jar" runs/qa-server-ar638/mods/
python3 "$MC" build --offline 23dc7127b08d4c87eb807ff212f459cf9d403909
# Set DIG to the SHA-256 of the staged jar printed in the previous step.
python3 "$MC" launch-server ar638 "$DIG" --offline --heap 3G --log "$Q/server.log" &
```

Wait for the server’s ready message. Keep this server empty. In the same environment run the dedicated driver and check its output.

```bash
python3 "$E/live.py"
PYTHONPATH="$E" python3 -c 'import os,pathlib,controls as c; d=pathlib.Path(os.environ["Q"]); c.table(d/"observed.csv",c.read_live(d))'
```

The driver freezes the server, verifies the test meter is present, keeps the single fixture chunk loaded, runs the trials, removes that ticket and stops the server. Confirm a clean exit. If interrupted, preserve the partial output and use `python3 tools/mcbotty/rcon.py --server-dir runs/qa-server-ar638` with each command in turn, `forceload remove 8 8`, `tick unfreeze`, then `stop`. Compare delivered quantities, schedule and receiver deltas. Absolute timestamps, unrelated arm refreshes and elapsed times need not repeat.

### Evidence formats

* [live.jsonl](data/live.jsonl) records rule count, setup, time boundaries, independent stocks [source, near, far] and saved cursor vectors. [live.tsv.gz](data/live.tsv.gz) is the #642 trace format. Columns are game tick, elapsed nanoseconds between server Pre/Post events, S/A/B stocks, then one field per source resolution. Each resolution contains domain and source side, A/B lookups, simulated slot extractions or tank reads, simulated drains, source debit, A/B credits and commits. All-zero resolutions are arm checks. The verifier matches actual probes against the expected side and schedule every tick. A receiver lookup is not a direct BFS visit count.
* [observed.csv](data/observed.csv) reports the three measured windows per live setup. Time intervals exclude the first tick and include the last. The initial 20 warm-up ticks are checked too. The meter excludes its own log write from the timed interval. Server p95 uses nearest rank.
* [candidate.csv](data/candidate.csv) has one row per simulation with three window rates, normalized movement and work, plus raw stocks, input, debit and credit over the entire measured period. Fields ending in 20 are per 20 ticks. Blank input and queue fields mean abundant preloaded stock. `backlog20` measures queue growth. `queued_end` includes warm-up. Vectors use ascending channel IDs, grouped copies in rule order and sum corresponding IDs across faces. `max_missed_pulses` counts consecutive offered opportunities without service for a ready channel. Empty, filtered and blocked channels do not count as starved.
* [cpu.csv](data/cpu.csv) measures Python thread CPU in microseconds for the allocation and transfer model, excluding setup, CSV, demand and outside ledger checks. One pulse groups all contacts for that case. Empty pulses are included in the overall figures. The offered-only percentile is blank without offers. This is not server tick cost.
* [lines.csv](data/lines.csv) contains all 32 paired feed and export sensitivity checks. Totals include warm-up. The normalized columns describe each of the three identical measured windows.
