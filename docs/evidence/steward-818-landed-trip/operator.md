# Operator only · #831 observation

Give the tester only the unmodified [player sheet](player.md) and their own fresh ordinary starting frame. Do not expose this report, the issue, filenames or prior observations. The tester alone navigates. A missed screen is a valid outcome.

| Input | Verified value |
| --- | --- |
| Source for both the clean checkout and detached build | `e42f02c62b7bc5ec2a26d690468cb0be1c0aed46` |
| Source tree | `250d2c9cd29021cdb87e5c06292ff9d4ba96e64b` |
| Coppermine 0.41.0 JAR SHA-256 | `13d9752e3ea269e4c9b1acb4a23830e969517024dc794cfa3022296a91169c46` |
| Neutral sheet SHA-256 | `32226073c3cbeba4193a5000e43a4a94807c4d1644ea6af2e26b5856cdb29e1b` |
| Staging script with ordinary-screen patch SHA-256 | `ca6b8e77227a4345e466ae08a9e4f8480da31532e756da804c3ab1a93ed92274` |
| Control adapter SHA-256 | `e28ee3c4b94afdc4a163adec0538d384fcb2349af4b25be89100c9bb19918e10` |
| Player input client SHA-256 | `7ea8eefa779a972523caad7e01eecef36bcf0bd2eb7feaf8d7a3c8017c26cef1` |

The local build passed the release package check. Its release and McBotty launch copies were byte-identical. The compiled CoordinatorScreen contained the landed Trip strings and no experimental order-row cue. Six ordinary input translation checks and fourteen rejected inputs passed before handoff. A locked request returned no frame.

## Reproduction

Use an isolated display, private warmed caches, Java 21 (here OpenJDK 21.0.13.1), MineClient Bridge 1.1.8+drag1, Python 3.11+ and an unused name and port. Keep the [original direct protocol](https://github.com/zekenaulty/Coppermine/blob/60ac797c2ff297463f5460d9dea0896711dce602/docs/evidence/steward-818-direct/operator.md) unchanged apart from this pin, local digest, working paths, name and port. This run used `landed818` and 27293. In a clone with the pinned objects, prepare the temporary operator files from the repository root as follows. Set `BRIDGE` to the approved bridge JAR.

```bash
set -eu
umask 077
pin=e42f02c62b7bc5ec2a26d690468cb0be1c0aed46
panel=60ac797c2ff297463f5460d9dea0896711dce602
neutral=e728d12cad96a7ea3ef90f7bbac03f93b641054c
test "$(git rev-parse HEAD)" = "$pin"
test -z "$(git status --porcelain)"
export S="$(mktemp -d)" O="$(mktemp -d)" PYTHONPATH="$PWD/tools/mcbotty"
export E="$S/panel" D="$S/neutral"
mkdir "$E" "$D"
for f in stage.py after-seal.md; do
    git show "$neutral:docs/evidence/steward-818-neutral/$f" >"$D/$f"
done
for f in pad.py controls.py ordinary.patch; do
    git show "$panel:docs/evidence/steward-818-direct/$f" >"$E/$f"
done
patch --output "$S/stage.py" "$D/stage.py" <"$E/ordinary.patch"
git show ee18de5faba89a7c9854482c00e79e55537254cc:docs/evidence/steward-818-direct/player.md >"$S/player.md"
tool=tools/mcbotty/coppermine_client.py
python3 "$tool" build "$pin" --offline >"$S/build.log"
digest=$(awk -v rev="$pin" '$1==rev {print $3}' "$S/build.log")
test "$digest" = 13d9752e3ea269e4c9b1acb4a23830e969517024dc794cfa3022296a91169c46
python3 scripts/publish_builds.py check ".local/play-runtime/$digest/coppermine-0.41.0.jar"
name=landed818b
export G="$PWD/runs/qa-client-$name"
test ! -e "$G"
python3 "$tool" prepare "$name" --bridge-jar "$BRIDGE" --port 27294
python3 "$tool" launch "$name" "$digest" --offline --window 1280x720 --heap 4G --log "$S/client.log" &
qa() {
    python3 tools/mcbotty/mcbotty.py --game-dir "$G" --evidence "$G/qa-818" --step operator "$@"
}
qa wait-ready --timeout 600 >"$S/boot.log"
python3 -B "$S/stage.py" "$name"
qa frame start --settle 5
cp "$G/qa-818/start.png" "$E/pad.py" "$O/"
python3 -Bu "$E/controls.py" >"$S/controls.log" 2>&1 &
```

This run used a fresh Superflat world with seed 818. The original table at (41,80,129) was open on Station, viewed from (41.5,80,126.5) at yaw 0 and pitch 20.5. The inspected plan had a personally assigned builder and four gaps. The builder and producer each ran at 16 RPM. One linked courier had 24000 DU and an empty receiver at (47,80,129). Keep targeted 68, with one protected stack of 64 bricks, zero paid and no plain stone.

Require the original readiness checks before showing the ordinary screen. Use the [same input protocol](https://github.com/zekenaulty/Coppermine/blob/60ac797c2ff297463f5460d9dea0896711dce602/docs/evidence/steward-818-direct/operator.md#direct-input-protocol). The [supply instructions](https://github.com/zekenaulty/Coppermine/blob/e728d12cad96a7ea3ef90f7bbac03f93b641054c/docs/evidence/steward-818-neutral/after-seal.md) are operator-only. Preserve the tester’s camera position and controls. Require a new request and sealed prediction each time, with menus closed by the tester. Recheck that exactly 64 protected bricks occupy the home drawer with no extra input, commitments or cargo. Only introduce four plain stone. Sample cargo, phase and repeat after 140 ticks, wait another 120 ticks before the settled observations and allow 245 ticks for chat to fade before restoring input. Compare two full passes at least 45 ticks apart on each side of the supply. Test both air and stone bricks at X 26 through 29, Y 80, Z 134. A failed block test means the queried type was absent there. Do not transfer the save.
