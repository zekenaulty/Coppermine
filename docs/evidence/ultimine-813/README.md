# FTB registration and Ultimine on a dedicated server (#813)

## Diagnosis

[The report](https://github.com/zekenaulty/Coppermine/issues/813) and the [earlier clean-start probe](../ftb-gametest-bootstrap.md) point to the same lookup. In Architectury 13.0.12, `NetworkAggregator.collectPackets` looks up the payload ID and calls `encode` at line 146. A valid held key can trigger a shape send before an attack. FTB Library also uses this code at login. Inspect `javap -c -p -l dev.architectury.impl.NetworkAggregator` with the pinned jar on the classpath. The class initializer builds eight plain hash maps and separate calls to `put` populate them. Distinct IDs can be lost under concurrent writes.

I saw three distinct loader thread IDs register packets in one unpatched startup. The worker names were identical. I did **not** reproduce the live disconnect in this sample. The earlier probe observed an actual missing shape codec. A separate stress replay here lost both implicated IDs on the unguarded implementation. This supports a startup race without establishing the exact interleaving in the player's process.

## Fixture

- Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268, FTB Ultimine 2101.1.15, FTB Library 2101.1.40 and Architectury 13.0.12. Gradle verified the [locked jars](../../../coppermine/mods.lock.json). Linux OpenJDK 21.0.13.1, software rendering at 1024×600. The report used Windows and Java 21.0.8.
- Private McBotty loopback pair, disposable `coppermine:hub` seed 813, `coppermine:home_ocean`. English, Normal industry, Shapeless (index 0), `max_blocks=64`, both tool requirements false. Both processes used `maxThreads = 8` in their own `config/fml.toml`. McBotty normally sets the server to one. No changes to pack defaults.
- Old release jar at `f3739694` SHA-256 `27e2c3b48febc4b0a1761ea56f261e094cbdc57b2f371d3f107d98e4f31d90c1`.
- Patched release jar on `8a329e37` plus this patch, SHA-256 `0dd8ac694fc25e1327f9a371bdbbefc1f055e35ff88915976ec402383d747ca6`. The intervening change only added freight fixtures and CI. Test probes were separate from both jars.

## Registration and sync

The optional diagnostic mod was private to these QA processes. At load completion it compared the union of the four key sets in each direction against both codec and transformer lookups. It observed threads on return from both overloads of `registerReceiver` and `registerS2CType`. On the client it recorded only config names and shape data at return from the two packets' `lambda$handle$0` methods. The probe does not add, reorder or remove registrations. Instrumentation can change thread timing.

| Process | C2S / S2C codecs | Missing pairs | Logins receiving all four configs |
| --- | --- | --- | --- |
| Original, flat smoke | 45 / 67 | 0 | 1 |
| Original, Hub | 45 / 67 | 0 | 1 |
| Original, restarted Hub | 45 / 67 | 0 | 2 |
| Patched, Hub | 45 / 67 | 0 | 2 |
| Patched, restarted Hub | 45 / 67 | 0 | 2 |

Both clients had the same 45 and 67 key sets as the servers. Each instrumented join received `ftbultimine-server`, `ftbchunks-world`, `ftbteams-server` and `ftblibrary-server`. Neither side logged a null codec, ticking-player error or unexpected disconnect. Offline update and public-key requests failed in the isolated environment.

### Separate contention replay

The [scratch replay](Stress.java) uses the 67 real outgoing IDs and their codec objects from a successful boot. It groups by namespace, releases six writers together for each fresh table and checks identity by lookup after all writers finish. Invoke `Stress.run(NetworkAggregator.S2C_CODECS)` from a disposable probe at `FMLLoadCompleteEvent` with Java 21. It never writes to the original map. Keep it out of release builds and CI. Counts vary with scheduling and are **not** a live incident rate.

| Implementation | Trials with missing keys / 300 | Shape missing | Config missing |
| --- | ---: | ---: | ---: |
| Original server, plain HashMap | 8 | 1 | 1 |
| Patched server, synchronized wrapper | 0 | 0 | 0 |
| Patched server, fresh process | 0 | 0 | 0 |
| Patched client | 0 | 0 | 0 |

## Survival

Use [the McBotty scenario](../../../tools/mcbotty/scenarios/ultimine_packets.py) on matching disposable fixtures only. Start a fresh Hub server and a named client at the title screen with the same jar digest. Run from the checkout root with a new evidence directory each time.

```sh
python3 -B tools/mcbotty/scenarios/ultimine_packets.py NAME --evidence .local/ultimine-first
# Disconnect, stop and restart the dedicated process with the same world and jar.
python3 -B tools/mcbotty/scenarios/ultimine_packets.py NAME --evidence .local/ultimine-restart
```

RCON staged the platform, three contiguous blocks and a fresh tool per swing. The Survival client aimed at the north face of the middle block and used native keyboard and attack input. The script moved loose drops into reach after each break. Counts include inventory and Work Belt. Check the overlay frames separately, since block counts alone cannot show a working preview.

| Action per tool and block | Row after | New items | Damage |
| --- | --- | ---: | ---: |
| Key up, one attack | sides remain | 1 | 1 |
| Key down, wait, release without attacking | intact | 0 | 0 |
| Hold again and attack | empty | 3 | 3 |

This held for the Omni-Tool and iron axe against oak fences and oak planks on the old Hub server and both patched server processes. The original restart repeated the Omni-Tool fence pair. All sixteen armed selections across the two instrumented patched processes (preview, then actual attack per pair) delivered the three positions at X 99–101, Y 251, Z 100. Sixteen releases cleared the selection. The first patched pass went from 15 to 23 fences and 8 to 16 planks. The next began at those counts and finished at 31 and 24. Both reconnects retained stock and the last axe's three damage points. No loose items remained on the platform.

- [Omni-Tool and fence](selection.png) · [Iron axe and planks](control.png)
- [First eight swings](first.jsonl) · [Eight after restart](restart.jsonl). `X` is the expected block and `.` is air. `bag_belt` lists ordinary inventory and Work Belt quantities, in that order.

I removed the diagnostic mod from both sides and restarted both processes with the patched jar, McBotty and eight loader threads. [All eight swings](clean.jsonl) and a reconnect passed again. The four Shapeless frames showed three blocks each. Final stock was 39 fences and 32 planks. This pass exercised the native handlers without observing them internally.

## Focused regression

`-Pcoppermine -PcopperTests runGameTestServer -PgameTests=ftb_packets,oneultimineswing` ran three required checks. The original failed only the table guard on `java.util.HashMap`. All three passed with the mixin. The wire test calls Architectury's normal send path and decodes config, selection and clear packets. The existing vein test verifies an actual multi-block break. The guard assertion covers the serial boot used in CI.
