# A conduit menu that arrives before its host

During [#638](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8113091117) a disposable server placed an ordinary conduit and opened its menu in the same tick. The client had no block entity at menu construction. The first frame threw in `ConduitScreen$FaceButton.renderWidget` when the disabled widget read `shaftOpen`. The screen and menu at that API pin were unchanged from [7121d008](https://github.com/zekenaulty/Coppermine/commit/7121d008a7fd36d8f98523d969515edeb78e10ef). This is an injected timing condition. Its prevalence in normal play is unknown.

A menu captures its host once. If it was missing, hide the controls and sample palette, suppress JEI ghost targets and tell the player to close and reopen. A later block at that position must never inherit the old screen.

## Two separate builds

Use a new disposable archive, Java 21, the matching locked mod cache, a warmed offline Gradle cache and an isolated display. Follow [McBotty](../../../tools/mcbotty/README.md) for the authorized operator EULA file, input isolation and bridge setup. The Linux driver checks listener process directories, disposable markers, private loopback server settings, flat seed 638145 and the sole player. Reserve the whole port set before starting. Keep the QA command out of ordinary builds.

From a clean checkout containing this evidence, set `BRIDGE`, `EULA` and `CACHE` to absolute paths for the authorized bridge jar, already accepted EULA file and locked mod-cache directory. Run in Bash. Record the printed revision and compare the screen states below. The original trial commit identifies the measured build. The replay uses the checkout so it also works in a fresh clone after squash.

```bash
set -euo pipefail
export COPPERMINE_OFFLINE=1 MINECLIENT_BRIDGE_ISOLATED_INPUT=true
D="$PWD/docs/evidence/conduit-unavailable-638"
A=$(mktemp -d)
git rev-parse HEAD
git archive HEAD -- . ':!art-and-assets' ':!docs/evidence' | tar -x -C "$A"
cd "$A"
mkdir .local
cp -a "$CACHE" .local/mod-cache
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare missing --bridge-jar "$BRIDGE" --user QA_Host --port 38648
python3 -B "$P" prepare-server missing --eula-file "$EULA" --port 25648 --rcon-port 25649 --level-type minecraft:flat --seed 638145
touch runs/qa-server-missing/missing-host-ok
for side in client server; do
    if [[ "$side" == server ]]; then
        cp "$D/MissingHostTrial.java" coppermine/src/main/java/dev/zythis/coppermine/
    fi
    sh gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar
    JAR=build/copper-release/libs/coppermine-$(python3 -c 'import json;print(json.load(open("coppermine/pack.json"))["version"])').jar
    SHA=$(sha256sum "$JAR" | cut -d' ' -f1)
    printf '%s' "$SHA" > "${side}638"
    mkdir -p ".local/play-runtime/$SHA"
    cp "$JAR" ".local/play-runtime/$SHA/"
done
```

Launch both sides from the new directory in separate shells with the same environment and the private display. In a third shell run the driver with `D` set as above. Wait for clean server exit. Quit the client through its own menu and verify all three listeners closed. If interrupted, keep the failed evidence and release the ticket on this fixture before stopping. Start a new directory for a new trial.

```bash
python3 -B tools/mcbotty/coppermine_client.py launch missing "$(cat client638)" --offline --heap 4G --window 1100x684
python3 -B tools/mcbotty/coppermine_client.py launch-server missing "$(cat server638)" --offline --heap 3G
python3 -B "$D/missing-live.py"
```

The driver uses one non-operator Survival player. The server places the host and supplies the Omni-Tool. A server-only command sends air to that client before opening the normal menu, keeping the authoritative host alive. It waits for a rendered fallback and a real click, then returns the block state and block entity packet. The **same menu** must stay inert. Escape and ordinary Omni-Tool use must open a **new menu** and the whole-face toggle must work both ways. Other mods can keep their widgets. Only the conduit controls and palette slots must disappear. Check the three private frames for readability and the recorded menu IDs, counts, labels and digests in `host-evidence/result.json`.

## Observed on 2026-12-27 UTC

One live client at 1100 × 684, scale 2, private software-rendered display, NeoForge 21.1.268 and Create 6.0.10. The client jar was built from [852212b9](https://github.com/zekenaulty/Coppermine/commit/852212b99561d9cdd8fb5a426b0a8222acc9ed04). I checked that only the second jar contained the probe. The [receipt](result.json) has both SHA-256 values. Rebuilds can have different jar metadata.

| State | Menu | Visible face buttons | Active sample slots |
| --- | ---: | ---: | ---: |
| Host withheld | 1 | 0 | 0 |
| Click, then restore host | 1 | 0 | 0 |
| Reopen with tool | 2 | 6 | 36 |

The first two frames showed the same readable instruction to close and reopen, with no interactive conduit widgets. The fresh screen restored the map. Two clicks changed the south face from open to closed and back to open. I did not drag a JEI ingredient, test every scale or simulate a Survival route to the initial timing race.

The disconnect click timed out in the bridge after all gameplay checks. The server had already logged the player leaving. I checked the client was out of world on the multiplayer list and the server had zero players, then removed the existing ticket and stopped normally without repeating the click. The driver now checks those same conditions if it loses the disconnect reply. The run receipt was recovered from the logged rows and original jar digests. The bridge also warned during input cleanup on exit. Both launchers exited successfully, all three listeners closed and the final forced chunk list was empty. The display and inputs were isolated throughout.
