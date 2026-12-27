# Recover one stage after a server restart

This is a survival-mode **server transaction** check for [#638](https://github.com/zekenaulty/Coppermine/issues/638) and [#641](https://github.com/zekenaulty/Coppermine/issues/641). A real, connected disposable player paid one of two injected Mill Gear Stages. The fixture chose the arm, opened a real conduit menu and invoked the server operation. It then disabled extraction and left a recovery preview uncommitted. After a clean server stop, the same player recovered that dormant stage once. Another server process checked the empty ledger. The player did not earn the parts or click an installation control.

The control runs at [11eae743](https://github.com/zekenaulty/Coppermine/commit/11eae7433eba84ed57e7c87f1b4c1ce567090806) with only `GearTrial.java` added to the QA build. SHA-256 of the measured jar was `32b96329b894ed50aa93c92b64c64c3910976a93d0f6e98dc7b7d94f1cb388f3`. That branch includes independent transport experiments. Match the source and compare the checks below. Build timestamps can change the digest, which must stay constant across your three boots.

## Scope of the proof

* The same west arm, items, internal colour index 3, ordinary host at (810, 102, 332) and barrel at (809, 102, 332) are used throughout. A new charge marker is created exclusively before setup. The surviving ledger and ordinary inventory are independent persistence records.
* Both successful commits immediately retry their own quote and require `STALE`. At the first stop a new, unused recovery quote exists only in process memory. The next process has to request another quote. A final fresh request must return `UNCHANGED`. No item entity can be present within five blocks of the contact at any receipt.
* A stopped-file check reads the sole player file and chunk (50, 20) directly. It checks the **entire** 33-entry west ledger, no other installed arms, stage count and absence of custom item components. The second and third stops require no hardware and two ordinary items. The CSV verifier checks the same saved player, digest and block type, ordered ticks and the final stopped world time, live and disk counts, preview state and ticket release.
* This covers a clean server shutdown between preview and commit. It cannot establish atomicity under a power loss between independent file writes, moving contraptions, multiplayer contention, control usability, throughput or value for money. No purchase is enabled by this exercise.

## Measured interruptions and limits

The initial probe placed and opened the host within a tick. The client crashed in the shaft indicator of a face widget before its host arrived. The server had already recorded one paid installation and a pending return. It closed normally after the player's connection timed out. The first driver used a synchronous save before closing. The replay below uses ordinary saves throughout, following the later [recovery guidance](../../../tools/mcbotty/README.md). For the remaining boots the driver switched to ordinary saves before the second join, checking the existing chunk ticket without reissuing it. Two connection attempts timed out before the player joined. No installation, payment or return was retried. The cleanly restarted client used the same jar and identity.

The first two changed chunks were written at ticks 6,212 and 14,565 after receipts at 6,210 and 14,562. The third check at 15,662 changed no block. Its chunk time was 14,582, after the recovery and before the check. The first verifier incorrectly demanded a chunk write after every observation. A second read of the same stopped files confirmed the receipt, final world time 15,664 and zero forced chunks. The verifier now requires the two changed chunks to postdate their commits. For the read-only step it requires at least the saved recovery chunk and world time at or after the receipt. Eleven corrupted receipts were rejected, including a stale changed chunk, a regressed final chunk and an old world time.

## Replay in isolation

Use an authorized **new** scratch archive, never a played save or an existing installation. Use Java 21, an offline dependency cache for this revision, the normal locked mod cache and a private display. The measured bridge was MineClient Bridge 1.1.8+drag1, SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`. Follow the [McBotty setup](../../../tools/mcbotty/README.md) for input isolation, the operator's already accepted EULA file and launch authorization. The driver checks Linux process ownership by working directory. Use only an idle loopback port set. Concurrent workers need separate roots, displays and port triples, with the matching driver constants changed together.

Use a clean checkout containing this evidence and the [client guard from #694](https://github.com/zekenaulty/Coppermine/pull/694). The guard avoids the known render failure above. Record the checkout revision for the replay. The original digests identify the earlier measurement. A fresh clone can repeat the transaction without either trial branch. Use the same rebuilt jar throughout.

Set `BRIDGE` and `EULA` to the authorized files and `CACHE` to the locked mod-cache directory. Use absolute paths. The following Bash commands stage the separate build. Keep the probe out of production sources.

```bash
set -euo pipefail
export COPPERMINE_OFFLINE=1 MINECLIENT_BRIDGE_ISOLATED_INPUT=true
D="$PWD/docs/evidence/conduit-recovery-638"
A=$(mktemp -d)
git rev-parse HEAD
UI=coppermine/src/main/java/dev/zythis/coppermine/client/ConduitScreen.java
git grep -q 'Conduit unavailable' HEAD -- "$UI"
git archive HEAD -- . ':!art-and-assets' ':!docs/evidence' | tar -x -C "$A"
cd "$A"
mkdir .local
cp -a "$CACHE" .local/mod-cache
cp "$D/GearTrial.java" coppermine/src/main/java/dev/zythis/coppermine/
sh gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar
JAR=build/copper-release/libs/coppermine-$(python3 -c 'import json;print(json.load(open("coppermine/pack.json"))["version"])').jar
SHA=$(sha256sum "$JAR" | cut -d' ' -f1)
printf '%s' "$SHA" > digest638
mkdir -p ".local/play-runtime/$SHA"
cp "$JAR" ".local/play-runtime/$SHA/"
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare gear --bridge-jar "$BRIDGE" --user QA_Gear --port 38638
python3 -B "$P" prepare-server gear --eula-file "$EULA" --port 25638 --rcon-port 25639 --level-type minecraft:flat --seed 638144
touch runs/qa-server-gear/gear-disposable-ok
```

Run the launchers in separate shells in that directory, with the same offline environment and isolated display. Keep the client available between stops. Start a **new server process** on the same marked fixture at each phase. Never repeat preparation on that directory.

```bash
python3 -B tools/mcbotty/coppermine_client.py launch gear "$(cat digest638)" --offline --heap 4G --window 1100x684
# In a separate shell, once per phase
python3 -B tools/mcbotty/coppermine_client.py launch-server gear "$(cat digest638)" --offline --heap 3G
```

Run these in order for `phase=install`, then `phase=recover`, then `phase=check`. The first command uses one non-operator player and the private server console. It releases its forced chunk, saves and requests an ordinary stop. **Wait for successful server process exit** and both listeners to close before the second command. Prepare no new player, charge or world between phases.

```bash
python3 -B "$D/gear-live.py" "$phase" run
# After server exit
python3 -B "$D/gear-live.py" "$phase" disk
```

After the last stop, run `python3 -B "$D/verify-gear.py" gear-evidence`. Compare the splits in [recovery.csv](recovery.csv). Elapsed ticks vary. Quit the isolated client, check all three listeners are gone and retain only the six receipt files and the verifier output privately. Never publish client logs, world data, authentication material or RCON properties. On any failed check preserve the failure and inspect the last receipt. Never retry a charge, delete a marker or replay a partially completed phase.
