# A saved lot without its test handlers · #681

**Hold the line stopped.** After two normal whole-server restarts the receipt and balances agreed.
Both endpoint tables were present, but neither could supply the original fluid handler.
Each attempt to reconnect, admit a unit, vent, release or start was refused. No further payment occurred.

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8143430594) ·
[Earlier partial unload evidence](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8139935330) ·
[Retained endpoint control](../steam-checkpoint-681/README.md) · [Observations](observations.txt)

## What survived

One isolated Normal server, three JVM launches of the same world, Java 21, NeoForge 21.1.268, Minecraft 1.21.1, Create 6.0.10.
Base [56e08900](https://github.com/zekenaulty/Coppermine/commit/56e08900f3fded630d75123a1a8d1ae7bbd13421).
The first process alone purchased 400 mB with 12,000 J and 400 mB water. The existing scheduler transferred 39 mB at tick 24.
One 20 mB stroke turned the shaft at 64 RPM at tick 25. Closed immediately. At every later sample the drive and shaft were stopped.

| Stopped save | Live sample ticks | Fluid / item / energy on each endpoint | Disk world time | Disk LastTick | Next JVM's first tick / loaded LastTick |
| --- | --- | --- | ---: | ---: | --- |
| [After payment](cold.check.json) | 41, 86 | All three present | 86 | 86 | 87 / 86 |
| [First return](return.check.json) | 105, 150 | All three absent | 150 | 88 | 151 / 88 |
| [Second return](repeat.check.json) | 169, 214 | All three absent | 214 | 88 | Unobserved |

- Same lot UUID on all five parts and drive, same packed drive position and prepaid marker. The empty cell omits stored joules and keeps receipt 6,279,259. The test supplied 12,000 J before the first purchase. The receipt alone cannot establish who supplied the original charge.
- **361 upstream + 19 inlet + 20 spent = 400 mB.** The spent amount was 20 captured and zero vented. Exhaust cannot be counted again. The reserve field is a saved balance. The restored checkpoint has no active transfer path. The 19 mB inlet and full exhaust would independently prevent a full stroke. The explicit reconnect and ownership checks show why this line cannot resume even before those limits matter.
- The reciprocal peer positions, fluid port configuration and extraction cursor survived. The endpoint-facing links changed from extract and insert to none. Both tables kept their lot stamps. Their [test attachments](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitTestEndpoint.java#L27-L65) have no serializer. The [reconnection check](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamQuarryTransfer.java#L69-L98) needs the original retired line and both handlers. No item or FE stock was seeded.
- The [drive tick](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamTrialDrive.java#L118-L173) advances LastTick in memory even when disarmed. Each restart read the preceding disk value. The second and third saved values lagged the world clock. Kinetic update flags also varied. Do not rank receipts by either signal. Exact chunk write timing was outside this observation.
- Replacing the controller while the endpoint objects were retained worked in #735. Here a new process had no original endpoints in memory. This evidence covers clean stops only. It gives no recovery authority after a crash, rollback, partial save or unknown payment.

## Verify the records

Run `python3 docs/evidence/steam-restart-681/verify.py` from the evidence checkout. The standard-library check uses only saved records.
It checks this specific run, including observer SHA-256, lot identity, ticket levels and clock observations. A fresh run will have a different lot ID and timing.

## Repeat in isolation

Use the [disposable QA rules](../../../.agents/skills/copperline-playtest/SKILL.md), a fresh worktree with these files, the locked offline cache and the operator's existing accepted QA EULA. Reserve loopback ports 27774 and 27775. Check no existing instance or world occupies the path. Use an empty Linux server. Prepare once only.

```bash
e=docs/evidence/steam-restart-681
s=runs/qa-server-restart681
test ! -e "$s" && python3 tools/mcbotty/coppermine_client.py prepare-server restart681 \
  --port 27774 --rcon-port 27775 --level-type minecraft:flat --seed 681 --eula-file "$EULA"
```

For each launch, run the following from the checkout. The isolated [Gradle script](trial.gradle) selects the disposable directory and includes the [observer](observer/Restart681.java) only for this test profile. The original run used the same source from scratch.

```bash
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests=whole_restart -I "$e/trial.gradle" --console=plain runServer
```

Use McBotty RCON on that server only. Start promptly after startup while the empty spawn area still ticks.
The observer checks an empty roster, exact world path, natural ticking across three columns and no forced chunks.
For this seed the line starts at (−1, 110, 8), extends 17 blocks east and has a shaft to the south.
No player or chunk-loading command is needed.

1. On the first fresh launch only, use `restart681 buy`. Wait for DISARM. Use `restart681 inspect` twice about 45 ticks apart.
2. Stop normally with `recovery_stop.stop_and_verify`. Wait for successful process exit and lock release. Save a separate copy of the output of `PYTHONPATH=tools/mcbotty python3 "$e/readback.py" "$s"` after each stop. This reads the fixture only. Preserve the log lines beginning with the observer's RESTART681 marker.
3. Launch the same world again. Verify FIRST and inspect before probing. Use `restart681 probe` twice about 45 ticks apart, then inspect and stop as above. Repeat one more clean launch without buying again. The expected ticket levels are 31/30/31 and no observed promotions during probes. A refusal leaves the evidence intact. Never replace, refill or reconnect a missing handler to obtain a passing result.
