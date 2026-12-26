# Repeat the #642 comparison

This is evidence on a QA branch. Keep it out of release builds and player instances. The fixture replaces blocks and inventories in its own test volume. Use a new disposable world and a non-op test player alone on loopback. Never add the meter to a shared server. It exposes counters as capabilities at three fixed positions and deliberately does not persist their stock.

Use the [McBotty instructions](../../../tools/mcbotty/README.md) for Java 21, NeoForge, the reviewed 1.21.1 bridge with screen hold, display and offline caches. Start in the repository root on this evidence branch. Check that the named folders, ports and display are unused. Set `EULA` to the existing operator-accepted EULA file and `BRIDGE` to the reviewed bridge jar. Keep raw logs and bridge state private.

```bash
export E=docs/evidence/extraction-642
export Q=$(mktemp -d)
export PYTHONPATH="$E:tools/mcbotty:tools/mcbotty/scenarios"
export COPPERMINE_OFFLINE=1 PYTHONDONTWRITEBYTECODE=1
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3
MC=tools/mcbotty/coppermine_client.py
python3 "$MC" build --offline 52469897ebbf2c4672639c08184dcf0c7221db56
# Set DIG to the SHA-256 printed for your built jar. Confirm the same file for both launches and passes.
test ! -e runs/qa-server-ar642 && test ! -e runs/qa-client-ar642 || exit 1
python3 "$MC" prepare-server ar642 --eula-file "$EULA" --seed 642 --level-type minecraft:flat --port 25864 --rcon-port 25874
python3 "$MC" prepare ar642 --bridge-jar "$BRIDGE" --user ArchFlow --port 38192
```

Run these in separate shells with the same variables, a private display and the staged digest. Wait for the server ready message and client title screen. This capture used 1,280 × 720 at GUI scale 2, Xvfb with software rendering and two llvmpipe threads. The dedicated server ran Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. Settle waits based on game time will stall while frozen, so the readback uses mouse clicks and screen labels.

```bash
python3 "$MC" launch-server ar642 "$DIG" --offline --heap 3G --log "$Q/server.log"
python3 "$MC" launch ar642 "$DIG" --offline --heap 3G --window 1280x720 --log "$Q/client.log"
```

1. With no extra server jar, run `python3 tools/mcbotty/scenarios/extraction_642.py stock`. This groups the native measurements and UI steps. Read the screenshots and inspect results. The original session ran the functions interactively, including a 15-tick item preflight, a tank NBT readback, a sprint calibration before the metered pass and UI retries before capture. The runner omits those extra setup ticks. Compare deltas because absolute game times vary. Each pass ends by disconnecting and stopping this server.
2. Wait for a clean server exit. Leave the client open. Run `bash "$E/meter.sh"` against the warmed compile cache (`-Pcoppermine -PcopperTests compileJava` supplies the mapped jar). Copy only `"$Q/meter642.jar"` to `runs/qa-server-ar642/mods/`. Relaunch only the server using the same command and digest with a new log name. Wait for readiness and check the meter loaded. Run `python3 tools/mcbotty/scenarios/extraction_642.py meter`. The client reconnects without adding a mod. Confirm the server stopped. Close only this test client with `python3 tools/mcbotty/mcbotty.py --game-dir runs/qa-client-ar642 --evidence "$Q/ui" close` and release the private display.
3. If interrupted, unfreeze and stop only the named server via its local RCON, disconnect and close the test client. Preserve the partial evidence separately. Do not mix captures or continue from old counters.
4. Save the time series with `gzip -n -c runs/qa-server-ar642/meter642.tsv > "$Q/meter.tsv.gz"`. Run `python3 "$E/report.py" "$Q" > "$Q/windows.csv"` with assertions enabled. The checked-in trace contains just the 6,000 indexed ticks. Other ticks from startup and shutdown can stay in your private copy. This checks the pinned behavior, including known failures of fairness. For an intentional change, inspect the first mismatch and compare raw counters before revising expected behavior. For an offline check of this capture without launching Minecraft, run the following.

```bash
python3 "$E/report.py" "$E/data" > "$Q/check.csv"
diff -u "$E/data/windows.csv" "$Q/check.csv"
```
