# Reading an item extraction face

[Transport contract](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8109732717) · [Real inventory baseline](https://github.com/zekenaulty/Coppermine/issues/639#issuecomment-8109915706) · [GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitObservationGameTests.java)

## Interpret a reading

Use `ConduitObservation.watch(level, receiver, sources, ticks)` on the server thread. An endpoint identifies a conduit by absolute position, physical arm, addressed inventory side, zero-based rule and numeric channel. Match the selected insert rule to up to 16 distinct named extraction rules in the same level. A channel mismatch is useful evidence. Keep those sources in the selection. The station must authorize the view and revalidate access, path, identities and configuration before displaying a result. Cancel on change.

A window opened at game time T observes T+1 through T+N inclusive. `read(level)` excludes the current partial tick and first returns the complete sample at T+N+1. A closed or cross-level read returns null. The server admits up to 16 concurrent windows per level and up to 200 ticks per window. Failed admission returns null. Treat missing coverage as unknown. Close the handle when done. Expired readings stop accumulating even if the caller forgets.

| Evidence per source | Interpretation |
|---|---|
| `pulses`, `signalBlocked`, `unavailable` | Scheduled checks, checks blocked by the control, and missing source capability. An unloaded contact might never run. |
| `empty`, `excluded`, `noRoute` | No simulated extractable stock, all simulated stock blocked by extract filter or reserve, or no resolved receiver for the eligible offer. A source can refuse to expose stock. |
| `limit`, `offered`, `attempted` | Units allowed on enabled checks, eligible source offers inspected, and units presented to the selected inventory after its insert filter. Repeated failed offers can exceed the transfer limit. |
| `accepted`, `elsewhere` | Actual committed units into the selected endpoint and other destinations respectively. No item identity or other destination is exposed. |
| `fullPulses` | Successful pulls spending the full batch across all destinations. Verify unmet demand, upstream surplus and receiver headroom separately. |
| `receiverExcluded`, `refused` | Offers completely blocked by the selected insert filter or stock limit, and offers rejected in simulation or entirely returned during insertion. A partial credit counts only units delivered. |

Only scheduled item conduit pulls from named sources contribute. Precision inlets, direct station faces, loose-world fittings, fluids, FE and sources outside the selection are outside this reading. No route walk, stock simulation, packet, permanent history or change to transfer priority is required to observe a pull. Cosmetic traffic samples are independent.

## Replay the server measurement

The measurement pins the transport at [`b1b76a44`](https://github.com/zekenaulty/Coppermine/commit/b1b76a44d2cef15262a6f61831b4cf12466bca9d). This directory supplies an isolated testmod overlay. It is outside the shipping and CI source sets. Use the [Java 21 test cache](../../../.agents/skills/copperline-verify/SKILL.md) and an authorized disposable fixture. Set `EULA` to the operator's accepted file, and choose unused loopback ports. Start at the repository root.

```bash
set -eu
root=$PWD
e="$root/docs/evidence/conduit-observation-638"
trial=$(mktemp -d)
rev=b1b76a44d2cef15262a6f61831b4cf12466bca9d
git cat-file -e "$rev^{commit}" 2>/dev/null || git fetch origin "$rev"
git archive "$rev" | tar xf - -C "$trial"
cd "$trial"
mkdir .local
cp -R "$root/.local/mod-cache" .local/
git apply "$e/counters.diff"
cp "$e/ContactProfile.java" coppermine/src/testmod/java/dev/zythis/coppermine/
python3 tools/mcbotty/coppermine_client.py prepare-server contact-qa --eula-file "$EULA" \
    --port 25638 --rcon-port 25639 --level-type minecraft:flat --seed 637639
mv runs/qa-server-contact-qa runs/coppermine-qa-server
touch runs/coppermine-qa-server/contact-disposable-ok
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runServer
```

Use that fixture's server console or McBotty loopback RCON. Confirm no players. Send these commands and wait for the four chunks to load.

```text
difficulty peaceful
gamerule doMobSpawning false
gamerule randomTickSpeed 0
gamerule doWeatherCycle false
forceload add 0 0 31 31
```

Run `contacts`. Confirm `CONTACTS started 19200`, run `tick sprint 19200`, wait for `CONTACTS finished` and stop the server with `stop`. From the trial directory run `python3 "$e/summarize.py" runs/coppermine-qa-server/contacts.csv > replay.csv`. Compare counters to [the measured summary](summary.csv). Recheck the seed, revision and commands first if they differ. Expect timings to vary.

### Controls and limits

The scratch harness injects the same supply before each server tick. Items move from a double chest to two single chests. Fluids move among three placed Project Tables, each fitted with 32 tanks. Whole and split item supplies are stacks of 64 or 32. Whole and split fluids are water or equal volumes of water and lava. The pool caps injected stock at 256,000 mB. Empty and full refer to empty source and full receivers. Copies use the same channel. Other multi-rule cases use distinct channels. The two network sizes are a 12-block line and a 184-block mesh. No client is connected.

There are 40 warm-up ticks and 200 measured ticks per case. Report amounts per 20 simulated ticks. The probes count visited source slots or tank indices. Visits count actual receiver-walk dequeues. Successful commits can span multiple offers per pull. Cross-check every tick's debit against both receivers and the per-rule sum. The verifier compares volumes, units by rule, source probes, commits and walks both in aggregate and in pull order between matched watched and unwatched cases. No GUI overhead or ordinary progression cost is measured. The source and sink resets happen outside the timed section. The pull timer spans the source conduit's scheduled transfer work. It includes the test counters. Report p95 on 40 active ticks and full server tick p95 and peak across 200 ticks. The sprint measures server work under this harness, without normal pacing.


## Measured on Java 21, NeoForge 21.1.268, Minecraft 1.21.1

All 16,000 measured ticks balanced. Each of 32 watched cases matched its control across all 40 active pulls. The 48 unwatched cases also matched a separate run on [the pre-observation build](https://github.com/zekenaulty/Coppermine/commit/d26db8d9cd397a9b1d5ad2dfae433710d78f82af) after aligning the first pull. The two servers started their measurements at different world times. The harness reads the observation on the last measured tick, so its self-check covers the prior 199 whole ticks. The GameTests separately exercise completed windows.

The 184-node mesh with 16 independent rules gave these results. Each timing and allocation triplet is for **0 / 1 / 16** simultaneous windows. Each window watches all 16 rules. The first three columns of numbers cover 20 simulated ticks.

| Supply | Delivered | Walks | Commits | Scheduled pull p95 (ms) | Pull allocation p95 (bytes) | Server tick p95 (ms) |
|---|---:|---:|---:|---|---|---|
| Empty | 0 | 0 | 0 | 0.085 / 0.090 / 0.206 | 3,560 / 7,936 / 28,160 | 0.727 / 0.263 / 0.330 |
| Full receivers | 0 | 64 | 0 | 18.509 / 13.984 / 8.127 | 1,464,520 / 1,485,280 / 1,505,504 | 15.478 / 8.972 / 7.952 |
| Whole | 4,096 | 64 | 64 | 7.698 / 11.339 / 10.795 | 1,451,720 / 1,456,608 / 1,476,832 | 6.002 / 8.656 / 8.412 |
| Split | 4,096 | 64 | 128 | 8.975 / 8.658 / 16.953 | 1,484,872 / 1,490,272 / 1,510,496 | 7.351 / 7.729 / 6.985 |

The two receivers split every flowing case evenly. Watching the empty source still cost allocations and 3,456 source probes per 20 ticks. No window added a probe or route visit. A whole-stack pull spent 6.311 / 9.357 / 9.254 ms at p95 in receiver discovery. A single fixed-order sprint with 40 active samples per cell cannot isolate timing effects from warm-up, GC and shared host load. In particular, the falling full-receiver times do not imply a speedup.

One unupgraded item rule delivered 256 per 20 ticks in either stack layout. Sixteen copies on the same channel delivered 4,096, illustrating the existing rule multiplier. One fluid rule delivered 80,000 mB of water but only 40,000 mB with equal parts water and lava. Investigate the compacting tank list before using this result to set upgrade rates. Total fluid volume alone cannot establish per-fluid conservation.

Raw CSV SHA-256 for the 80-case run is `a5208e5dda451cc8223dfc2daf05ab1d8ad27ae9e98cca32defc5c25f2a33815`. The 48-case baseline is `cce6cb510965f3b2c72458b98d71f8a9b69ba38450529e5789c197ed26e8f3c0`. Replays produce their own timings and hashes.
