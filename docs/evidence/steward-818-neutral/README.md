# Staffed workshop · operator setup

Give the reader **only [player.md](player.md) and the live starting screen**. Open that file directly, away from the issue, solution notes and repository history. Keep all commands, diagnostic files and checks with the operator. An informed tester can prepare the scene for someone else. If the same person must do both, record their exposure.

This stages one new English Superflat singleplayer world in a disposable McBotty client. Use Java 21, Python 3.11+, an isolated display, warmed offline Gradle and mod caches, and the [approved MineClient Bridge](../../../tools/mcbotty/README.md#set-up-the-bridge-once). No QA server or save import. The stock McBotty client template supplies GUI scale 2. Keep 1280×720 and default controls. The script uses the repository's construction helpers and the placed table's Production tab position at this scale.

## Launch

From a clone with no local changes to the QA tooling, create a separate checkout of this evidence commit. Use a free worktree path and an unused bridge port. Set `BRIDGE` to the absolute path of the approved bridge JAR. Use a new lowercase client name in both terminals for every attempt. Preparing an existing name can replace its disposable folder.

**Terminal 1** · start the pinned game and leave it running. The evidence branch is a single docs commit above the pin.

```bash
set -eu
git fetch --no-tags origin refs/heads/steward/issue-818-neutral
git worktree add --detach ../neutral818-qa FETCH_HEAD
cd ../neutral818-qa
pin=5a39fb4175a915d3a338cba0326ad4aa8c29432e
test "$(git rev-parse HEAD^)" = "$pin"
git diff --quiet "$pin" HEAD -- . ':(exclude)docs/evidence/steward-818-neutral/'
name=neutral818c
test ! -e "runs/qa-client-$name"
test -f "$BRIDGE"
tool=tools/mcbotty/coppermine_client.py
python3 "$tool" build "$pin" --offline > neutral-build.log
digest=$(awk -v p="$pin" '$1==p {print $3}' neutral-build.log)
test "${#digest}" -eq 64
python3 "$tool" prepare "$name" --bridge-jar "$BRIDGE" --port 27287
python3 "$tool" launch "$name" "$digest" --offline --window 1280x720 --heap 4G --log neutral-client.log
```

**Terminal 2** · from the new checkout root after `prepare`, leave the game at its title screen. The helper waits for the client. Do not click through loading screens or select an existing world.

```bash
set -eu
name=neutral818c
game="runs/qa-client-$name"
qa818() {
    python3 tools/mcbotty/mcbotty.py --game-dir "$game" --evidence "$game/qa-818" --step operator "$@"
}
qa818 wait-ready --timeout 600 >/dev/null
python3 -B docs/evidence/steward-818-neutral/stage.py "$name"
qa818 frame start --settle 4
```

## Gate before handing over

Require a successful exit and the final preflight message. Inspect the private local `$game/qa-818/start.png` or the live Trip screen. The counts must show **64 of 68**, **64 protected**, **0 free**, **0 paid**, four assigned pavers and **0** at the other table. No ordinary repeat. If any check fails, withhold the trial. Read `$game/qa-818/operator.log`, `actions.jsonl` in the same folder and `$game/logs/latest.log` locally. Fix prerequisites and repeat with a new disposable name. Never resume a partial run for an independent reading.

The script accepts Footpath lanterns, anchors it, finishes its floor with QA commands and requests inspection. It checks the completed project, learned design and village receipt. It prints and anchors a separate personal copy and assigns the stationary mason with paper and an offhand clay brick **before** adding the order. The player’s copy, assignment and station IDs must match. The script waits for the Omni-Tool to receive an ID, confirms its binding to the courier, registers the other table once and compares the courier's recorded receiver ID, dimension, face and coordinates with the empty installation. The script opens Trip and stops. No supply event, comparison selection or routing decision is made.

| Operator checkpoint | Required state |
| --- | --- |
| Home at 41 80 129 | One active Keep 68, one protected stack of 64 plain stone bricks, no raw input or existing preference |
| Personal plot anchored at 30 80 133 | South-facing personal print, air at X 26 through 29, Y 80, Z 134 |
| West at 40 80 129 and south at 41 80 130 | Assigned builder and separate producer attached to home, both turning at 16 RPM in magnitude, no paid work |
| East at 42 80 129 | Empty docked courier with a full 24,000 DU Spring Cell, one local link, ordinary route off |
| Second table at 47 80 129 | Empty, north face linked, actual installation ID matched |

Once the reader has sealed their prediction, switch to [the separate operator supply and observation sheet](after-seal.md). Keep setup logs and screenshots private. When the session ends, close this client with `qa818 close` and let it finish saving locally. No save transfer.

## Verification on 29 December 2026

One uninterrupted launch from a newly prepared client reached the gate at 15:08:51 Central, client tick 1446. The inspected screen showed 64/68, protected 64, free 0, paid 0, four assigned pavers and an empty receiver. The audit found both anchors, Accept and Inspect, a printed copy, an assignment and the link steps. The final click was the Trip tab. No input batch, policy selection or player test followed.

- Java 21, MineClient Bridge 1.1.8+drag1, seed 818, plain Spring Cell at 24,000 DU. The local offline JAR SHA-256 was `705c038f2b91213c0642462dc4a91e46ffafcd4dc8a96137692348f0fce64348`.
- Two title/world transition replies timed out. McBotty's existing world helper observed both transitions and continued without operator intervention. During development one unregistered port correctly stopped setup. The finished script waits for the tool ID and verifies the binding before registration.
- The preflight accepted the final readings. A separate local check altered one recorded reading at a time and rejected 15 inconsistent states, including an unpowered worker, wrong installation ID and added stock. These were offline checks of the gate. No intentional faults were introduced into the final world.
- Assisted setup only. This verifies neither a player’s understanding nor the outcome of a supply event. The post-seal instructions were checked for syntax. The supply command matches a previous rehearsal and was deliberately left unused here. No save, image or private log is included.
