# One and four Advanced Refineries under load

[#638 comparison](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8112259852) and [restart](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8112377731), following the [#484 line](../factory-limits-484/README.md). The machines, shaft, tables and transfer calls are real. The machine build and iron charges are injected. Only the two-contact control uses extra physical arms. The other higher rates simulate a larger allowance for one color in a disposable build. No installed part, payment, survival progression or general face ceiling is tested here.

## Where the line stops gaining output

[All 28 cases](steady.csv) use the same upstream drive at 256 RPM. Sixty mills provide 1,966,080 SU. Each plant consumes 475,136 SU. No FE used. Rates below are ingots shipped per 20 simulated ticks.

| Extraction from each plant | Preloaded one | Preloaded four | Shared one | Shared four |
| --- | ---: | ---: | ---: | ---: |
| Ordinary | 256 | 1,024 | 256 | 512 |
| Eight times the allowance, one pass | 256 | 1,024 | 256 | 512 |
| Two physical contacts | 512 | 2,048 | 512 | 1,024 |
| Two stack requests | 512 | 2,048 | 512 | 1,024 |
| Three stack requests | 640 | 2,560 | 640 | 2,560 |

In the shared runs the first four rows also apply that policy to the **single** incoming supply. The last row needs **two** feed stacks for one plant and **five** for four. Four feed stacks with four plants deliver 2,048 ingots. Eight bring in 2,048 fines but process only 1,280, adding 768 unused fines to the plants every 20 ticks. Keep the ordinary starter rate available.

A stocked drawer group yields at most a stack per call. After a full accepted 64 the repeat policy can revisit the same slot, simulating again within a finite budget. It never increases polling frequency. The markers at x = 800, 801 and 802 (y = 101, z = 320) select feed, outlet and repeat policy. The parallel control enables an additional top outlet on each plant and a second extraction on the shared table. These measurements do not establish fairness under mixed channels, partial stacks or foreign handlers.

Each case warms for 200 ticks, samples three successive 400-tick sprints, drains in 400-tick steps, then settles for 80 ticks. Each fines pile is worth two ingots. Count wash products, kiln stock and heat products as well as physical drawer quantities. Never count a drawer type sample. The results include cumulative output from drained earlier cases. Across all cases the final sink held 3,091,200 ingots. In the CSV, feed and paid mean raw piles moved and processed. Backlog is made minus sent. The last 100 ticks of each window supply the tick-query P95. Sprint wall time includes command overhead. For the four-plant five/three case P95 was 4.2, 16.6 and 3.4 ms. One ordered run on a shared cloud host cannot establish a live TPS improvement.

## Stop in the middle of work

On a second fresh server the five/three line took one charge of 96,000 fines. After warmup and another 413 ticks all four machines had active jobs. At tick 1,096 there were 56,640 fines at the source, 76,800 ingots at the sink and 1,920 ingot equivalents in the machines. Save, flush and stop with the five chunk tickets retained. Compare the closed region with that ledger. A test-only server start hook freezes the second JVM before the first resumed tick. [Per-plant balances](restart.csv), job progress, five transfer cursors and the shaft readings matched. Check every stack against its actual destination or source plant, even across the stop.

The next two 400-tick windows shipped 51,136 and 51,200. At tick 2,376 after drain and settlement, each plant had received 24,000 fines and shipped 48,000 ingots. All 4,500 transfers fit the per-contact five-tick intervals. The second closed-region check found all 192,000 ingots at the sink. This measures normal shutdown with forced tickets. Crash recovery, natural chunk unload, installed upgrades and timing under receipt logging remain separate checks.

## Replay

Use the [loopback procedure](../conduit-observation-638/README.md#replay-the-server-measurement) on Linux, Python 3.10+, Java 21, a verified cache, and an authorized EULA file at `$EULA`. Start in the repo root. Run the following once with `trial=steady` and separately with `trial=restart` in **another fresh extraction**. No played saves, shared installations, clients, other RCON readers or exposed ports. Keep a failed fixture for diagnosis. Never reapply the initial charge.

```bash
set -eu
trial=steady
root=$PWD
e="$root/docs/evidence/conduit-refinery-638"
rev=dabca102b33f22be7d99fc68d4ead80c80e4234b
git cat-file -e "$rev^{commit}" 2>/dev/null || git fetch origin "$rev"
work=$(mktemp -d)
echo "$work"
git archive "$rev" -- . ':!docs/evidence' ':!art-and-assets' | tar xf - -C "$work"
cd "$work"
mkdir .local
cp -R "$root/.local/mod-cache" .local/
git apply "$e/batch.diff"
if [ "$trial" = restart ]; then
    git apply "$e/restart.diff"
    cp "$e/FreezeLine.java" coppermine/src/testmod/java/dev/zythis/coppermine/
fi
command -v lsof
test -z "$(lsof -nP -iTCP:25638,25639 -sTCP:LISTEN -t)"
python3 tools/mcbotty/coppermine_client.py prepare-server "line-$trial" --eula-file "$EULA" \
    --port 25638 --rcon-port 25639 --level-type minecraft:flat --seed 484239
mv "runs/qa-server-line-$trial" runs/coppermine-qa-server
touch runs/coppermine-qa-server/line-disposable-ok
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
run_refinery_server() {
    COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
        -Pcoppermine -PcopperTests --console=plain -q runServer
}
run_refinery_server > before.log 2>&1 &
pid=$!
```

For the steady trial, continue in that shell.

```bash
python3 -B "$e/line-comparison.py"
wait "$pid"
python3 -B "$e/verify_plant.py" refinery.jsonl > steady.csv
```

For the restart trial, continue in its own shell. Preserve the same working directory and world for the second invocation only.

```bash
python3 -B "$e/restart-line.py" before
wait "$pid"
test -z "$(lsof -nP -iTCP:25638,25639 -sTCP:LISTEN -t)"
python3 -B "$e/restart-line.py" hold > hold.json
test -f runs/coppermine-qa-server/resume-frozen
run_refinery_server > after.log 2>&1 &
pid=$!
python3 -B "$e/restart-line.py" after
wait "$pid"
grep '^FREEZE638 ' after.log
grep '^LINE638,' before.log > before.csv
grep '^LINE638,' after.log > after.csv
python3 -B "$e/restart-line.py" settled > settled.json
python3 -B "$e/verify_restart.py" . > restart.csv
```

Confirm five matched ticket removals, clean stop and no remaining listeners before discarding each disposable directory. Compare deltas and balances. Absolute game times, machine phase and wall times can vary. Keep only trial data and summaries for sharing. Original refinery.jsonl SHA-256 was `ec0daedb7a2d4f08ad291edabe136043fc1b54c6802f9cd0450bc2be23f52719`. Logs, credentials and server folders stay private.
