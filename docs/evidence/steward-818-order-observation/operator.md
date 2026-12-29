# Operator notes for the changed workshop trial

Keep these notes, filenames and all earlier evidence away from a new player. This trial used a separate worktree and a new disposable client. The only two inputs to the first reading were the [unchanged sheet](player.md) and the fresh ordinary screen.

## Build identity

| Item | Value |
| --- | --- |
| Source checked out and built | `bdb9c7e5331b241c467d10743d641a371cb928a9` |
| Local JAR SHA-256, initial and clean rebuild | `1a4355996d6c6124a2d8af8a2d95d5d7fe52544df0ccdd4682982a2ac24582ca` |
| Dispatch's reported JAR SHA-256 | `e2bb1a1f7dfab31a6502a32e2afd28a734921b7aace5fea47ed97dbc92ef9029` |
| Local CoordinatorScreen.class SHA-256 | `7ebec190d7dd2a88052bb17d37650058f66084d77739b977b318882667c71674` |
| Neutral sheet SHA-256 | `32226073c3cbeba4193a5000e43a4a94807c4d1644ea6af2e26b5856cdb29e1b` |
| Staging script with ordinary-screen patch, SHA-256 | `ca6b8e77227a4345e466ae08a9e4f8480da31532e756da804c3ab1a93ed92274` |

The [branch tip](https://github.com/zekenaulty/Coppermine/commit/14cd03ae3bd7d08df5cd7df0e20045f828b16670) added only notes and frames. Its parent is the exact requested source. The offline McBotty build and a separate clean release rebuild in its detached build worktree produced byte-identical local JARs. I verified both worktrees at the pin, the compiled cue string and the running client's open JAR path. The earlier [published baseline](https://github.com/zekenaulty/Coppermine/blob/builds/versions/0.41.0/d9e0bda71b25/coppermine-0.41.0.jar) was used only for an archive comparison. Its SHA-256 matched the earlier trial (`705c038f2b91213c0642462dc4a91e46ffafcd4dc8a96137692348f0fce64348`). Of 9,871 entries in the same order, 9,870 had identical uncompressed bytes. Only `dev/zythis/coppermine/client/CoordinatorScreen.class` differed, 39,579 → 39,909 bytes. This matches the sole game source file changed. Dispatch provided a digest but I did not have that binary to compare. The difference between the two candidate digests remains unexplained. This result is specific to the local artifact.

## Reproduction

Use an isolated display, private warmed caches, Java 21 (here OpenJDK 21.0.13.1), MineClient Bridge 1.1.8+drag1, Python 3.11+ and an unused name and port. Keep the [original direct protocol](https://github.com/zekenaulty/Coppermine/blob/60ac797c2ff297463f5460d9dea0896711dce602/docs/evidence/steward-818-direct/operator.md) unchanged apart from this pin, local digest, working paths, name and port. This run used `round818` and 27291. In a clone with the pinned objects, prepare the temporary operator files from the repository root as follows. Set `BRIDGE` to the approved bridge JAR.

```bash
set -eu
umask 077
pin=bdb9c7e5331b241c467d10743d641a371cb928a9
panel=60ac797c2ff297463f5460d9dea0896711dce602
neutral=e728d12cad96a7ea3ef90f7bbac03f93b641054c
test "$(git rev-parse HEAD)" = "$pin"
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
test "$digest" = 1a4355996d6c6124a2d8af8a2d95d5d7fe52544df0ccdd4682982a2ac24582ca
name=round818b
export G="$PWD/runs/qa-client-$name"
test ! -e "$G"
python3 "$tool" prepare "$name" --bridge-jar "$BRIDGE" --port 27292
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

Require the original readiness checks before showing the ordinary screen. Use the [same input protocol](https://github.com/zekenaulty/Coppermine/blob/60ac797c2ff297463f5460d9dea0896711dce602/docs/evidence/steward-818-direct/operator.md#direct-input-protocol). The [supply instructions](https://github.com/zekenaulty/Coppermine/blob/e728d12cad96a7ea3ef90f7bbac03f93b641054c/docs/evidence/steward-818-neutral/after-seal.md) are operator-only. Preserve the tester’s camera position and controls. Require a new request and sealed prediction each time, with menus closed by the tester. Recheck that exactly 64 protected bricks occupy the home drawer with no extra input, commitments or cargo. Only introduce four plain stone. Sample cargo, phase and repeat after 140 ticks, wait another 120 ticks before the settled observations and allow 245 ticks for chat to fade before restoring input. Compare two full passes at least 45 ticks apart on each side of the supply. Test both air and stone bricks at X 26 through 29, Y 80, Z 134. A failed block test means the queried type was absent there. Do not transfer the save.
