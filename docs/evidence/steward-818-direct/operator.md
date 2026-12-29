# Direct workshop trial · operator only

## Reproduce the starting conditions

Use a new private worktree, Java 21, Python 3.11+, a dedicated isolated display, warmed offline caches, GUI scale 2 and the approved MineClient Bridge 1.1.8+drag1. Follow the [neutral launch instructions](../steward-818-neutral/README.md) with the substitutions below. Use a never-used name and free port. This run used `direct818`, port 27289, English, 1280×720, 4G and a new Superflat seed 818. No played save or shared client.

From the root of this evidence checkout set `BRIDGE` to the approved JAR. In a single shell create two fresh, private temporary directories outside the repository and run the following. The [patch](ordinary.patch) is applied to a temporary copy of [stage.py](../steward-818-neutral/stage.py) only. It replaces the final Production and Trip navigation with a 240-tick wait for chat to clear.

```bash
set -eu
umask 077
export E="$PWD/docs/evidence/steward-818-direct" D="$PWD/docs/evidence/steward-818-neutral"
export O="$(mktemp -d)" S="$(mktemp -d)" PYTHONPATH="$PWD/tools/mcbotty"
pin=d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab
name=direct818b
export G="$PWD/runs/qa-client-$name"
test ! -e "$G"
tool=tools/mcbotty/coppermine_client.py
python3 "$tool" build "$pin" --offline >"$S/build.log"
digest=$(awk -v p="$pin" '$1==p {print $3}' "$S/build.log")
test "$digest" = 705c038f2b91213c0642462dc4a91e46ffafcd4dc8a96137692348f0fce64348
python3 "$tool" prepare "$name" --bridge-jar "$BRIDGE" --port 27290
python3 "$tool" launch "$name" "$digest" --offline --window 1280x720 --heap 4G --log "$S/client.log" &
qa() {
    python3 tools/mcbotty/mcbotty.py --game-dir "$G" --evidence "$G/qa-818" --step operator "$@"
}
qa wait-ready --timeout 600 >"$S/boot.log"
patch --output "$S/stage.py" "$D/stage.py" <"$E/ordinary.patch"
python3 -B "$S/stage.py" "$name"
qa frame start --settle 5
cp "$G/qa-818/start.png" "$E/pad.py" "$O/"
python3 -Bu "$E/controls.py" >"$S/controls.log" 2>&1 &
```

Check the successful preflight, the ordinary table and clear chat privately. Require the inspected plan, matching personal assignment and linked empty receiver, four open cells, two powered workers at 16 RPM, a docked courier with 24,000 DU, one active Keep 68 order, 64 protected bricks, zero paid, no raw input and no outstanding work. Do not reuse a partial world.

## Direct input protocol

1. Give a fresh tester only the verbatim [sheet](player.md) and their own starting PNG. Keep this report, the issue, tools and measurements private. Preserve their first file unchanged including prior exposure, prediction and intended input. Record UTC and SHA-256 and commit it before enabling control.
2. The operator uses `touch "$S/enabled"` to unlock the local socket. The tester alone invokes `python3 "$O/pad.py" ACTION` with one literal action and views the returned PNG. Provide only the control syntax after sealing. [pad.py](pad.py) accepts no scenario shortcuts. [controls.py](controls.py) translates physical pixels to GUI units at scale 2, sends ordinary inputs to McBotty and takes a frame after a 0.65 s delay. A walk presses and releases one key with the requested tick wait. It returns no state, labels or diagnostics.
3. At each explicit supply request, collect and seal the new prediction, require world view and lock the socket by moving the enabled file out of the way. Follow the [post-seal checks and four-stone procedure](../steward-818-neutral/after-seal.md). The operator must leave the camera and controls exactly as the tester left them. Use sequential probes with two matching full passes separated by 45 ticks, both before and after. Sample cargo, phase and ordinary delivery after 140 ticks, then allow 120 additional ticks before the settled checks. Let diagnostic chat fade for at least 245 ticks, unlock and let the tester fetch their own screens. End if a condition fails or if the tester finishes. Do not steer.
4. Preserve records and original frames before closing. Lock the socket, create `"$S/done"` to end the input process, and use `qa close` to shut down the disposable client.

| Action | Meaning |
| --- | --- |
| `screen` | Current frame |
| `move X Y`, `click X Y`, `right X Y`, `scroll X Y N` | Pixels from upper left, scroll −8 to 8. World clicks use the crosshair. |
| `look DX DY` | Signed relative degrees right and down |
| `key K` | Escape, e, f1, f5, space, tab, enter, arrows or 1–9 in lower case |
| `walk K N` | w, a, s, d, space or shift for 1–60 ticks |
