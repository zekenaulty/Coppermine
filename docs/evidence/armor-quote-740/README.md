# Reading and paying an armor quote

[Dispatch assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8145738448) · [#740](https://github.com/zekenaulty/Coppermine/issues/740) · [#764 client and server](https://github.com/zekenaulty/Coppermine/commit/4d0ad26c765d4985e67cd31978155e14079393eb)

**The preview predicted each payment, including both 17-iron purchases.** Hovering the result shows the precise piece gain and equipped change together. The refusal explains why payment stopped. It does not say that another metal can still help. Shift-Apply can lose the most important lines at 240 GUI pixels high.

## What a player sees

| Interaction | Quote and result | Direct evidence |
| --- | --- | --- |
| Ordinary Apply, rank 12 mixed suit | Piece armor +0.000247588. Two iron blocks in, one ingot back. Live armor 16.99991851977217 → 17.000166107780025, displayed 16 → 17. The next iron step still has a price of 17. | [Wide preview](frames/threshold.png) · [narrow preview](frames/small-threshold.png) · [Ctrl after payment](frames/threshold-wide-ctrl.png) |
| Shift-Apply, rank 3 chest only | Four blocks offered. Consumed two, returned one ingot. Piece +0.0000340241. Live 6.999965975897144 → 7, displayed 6 → 7. Two blocks remain. | [Last useful iron](frames/cap-shift.png) · [empty result](frames/cap-refused.png) |
| Same chest, iron exhausted | “No stat or core gain”. No payment or change on ordinary or Shift clicks at disabled Apply. Ctrl identifies iron as exhausted with copper and diamond prices still visible. The single-line reason leaves the alternative implicit. | [Narrow history](frames/cap-item.png) · [full history](frames/cap-wide-item.png) |
| Replace remaining iron with gold | Ordinary Apply took one gold block, returned eight ingots and recorded one paid and credited gold step. Preview projected enchantability 17 → 21 with armor unchanged at 7. | [Gold quote](frames/gold.png) |
| Worn chest, no training | The [ordinary preview](frames/core-small.png) names the rank gate and one core-only payment. Paid one block, received eight bronze ingots. [Shift bought the remaining three steps](frames/core-settled-result.png) for seven, returning two more ingots. One of three blocks remained. | [Paid core, no credits](frames/bronze-wide.png) · [disabled Apply](frames/bronze-disabled.png) |

Bronze finished at four payments, zero stat credits, the original copper core, 379 damage on a 380 maximum and zero equipped armor. Rank 2 is still required. A second ordinary and Shift refusal pair left that state intact. [Material help](frames/bronze-hint.png) says “Armor • Per material”. It describes potential benefits, including durability. The result quote identifies actual benefits on this piece.

### Layout

All frames use scale 2. With three bronze payments remaining and Shift held, compare [1100×684 Apply](frames/core-wide-apply.png), [854×480 Apply](frames/core-mid-apply.png) and [640×480 Apply](frames/core-settled-apply.png). The smaller two lose the paid progression and rank at the top. At minimum width, left-side icons also cover text on [ordinary Apply](frames/small-apply.png). The problem persisted after notifications disappeared. At 640×480 the same [result](frames/core-settled-result.png) and [status hover](frames/core-settled-status.png) show the full quote. Long Ctrl histories extend above the window, although the iron exhaustion line remains visible.

A player can use the result or status hover now. For review, keep the action, cost, change and rank on screen when hovering Apply. Add a metal-specific refusal hint such as “No further gain from iron. Try another material.” Keep the server checks and prices unchanged. No UI change is included here.

## Conditions and scope

Real Minecraft 1.21.1 and NeoForge 21.1.268, Java 21, isolated Linux software display, starter settings, no additional art pack. McBotty bridge 1.1.8+drag1 with process-local input. Dedicated loopback with generated Superflat seed 740801, normal difficulty, Survival, no mob spawning, daylight or weather cycles. The [generated server configuration](coppermine-server.toml) disables automatic playtest gear. The starter field book stayed in slot 0. No paid Defense, arena, resource pipeline, existing installation or played world. No multiplayer race or blind comparison was attempted.

Setup used commands to stage the platform, table, equipment and payment materials. Only the bench transactions measure normal player actions. From each staged state onward, menu navigation, hotbar selection, gear stowing, transfers, hovers, purchases and refusals used virtual player input. Inventory slot 1 on the **bench** holds physical material, 2 shows a preview and 39 mirrors the equipped piece. Player inventory and menu slots have separate numbering. Snapshots include the live armor attribute and check for loose items within 20 blocks. The final stopped player record includes all six gear identities. Only the book contents were omitted.

- Rank 12, 2,304 Protection XP apiece. Helmet 1 copper, chest 31 iron, leggings 1 iron plus 2 copper, boots 4 iron plus 10 copper. This isolates [the existing threshold](../armor-threshold-740/).
- Rank 3, 144 Protection XP. Chest with 31 iron, 15 copper and 2 diamond credits, iron core, no fittings, maximum durability 766. The last iron step reaches the configured +2 armor cap without more rounded durability. Gold can still improve enchantability.
- Worn rank 0 chest. The synthetic maximum of 380 and damage of 379 isolate the core-only path from [ArmorBenefitGameTests](https://github.com/zekenaulty/Coppermine/blob/4d0ad26c765d4985e67cd31978155e14079393eb/coppermine/src/testmod/java/dev/zythis/coppermine/ArmorBenefitGameTests.java#L64-L87). The fresh item's server-assigned identity must stay stable after the first payment.

## Trial cost and limits

An initial empty-player preflight fell while the elevated floor loaded. That server was stopped without a purchase. The following two measurements used independent fresh worlds and created the floor before login. The first used the same isolated client after disconnecting from that preflight. The [scripted repeat](repeat/) used a new client and server at the same pinned build. It reproduced the clipped narrow Shift-Apply panel. Each pair produced 23 inventory observations and a matching stopped inventory. The first check included seven extra modifier hovers, making 111 input receipts versus 97 scripted. Input receipts retain scoped clicks and key requests including the two exit inputs. They omit mouse movement, login and raw transport logs. The 18 linked PNGs and sidecars are from the first measurement.

The repeat took about 4 minutes 23 seconds from launch through Quit with cached build dependencies, a fresh world and a local copy of the same JAR. This includes scripted waits and frame captures. The temporary export, staged runtime, both profiles and evidence occupied about 275 MiB. The automated script closes the pair. Both runs released all three ports and the session lock. No restart claim. The visual comparison concerns the menu and item text only. Dispatch owns the pack comparison.

## Verify offline

Run in this directory using Python 3. The [interactive ledger](receipts/ledger.jsonl), [input requests](receipts/inputs.jsonl) and [stopped NBT extract](receipts/saved.json) are independent of the image viewer. The verifier compares each menu, expected inventory and identity, both refusal pairs, live armor and the final disk record. Each screenshot has the McBotty action ID, window, screen and tick interval alongside it. Frame validation checks timing and dimensions. Read the lettering in the PNGs to judge legibility.

```sh
python3 -B verify.py
python3 -B verify.py --scripted
python3 -B check_frames.py
sha256sum --check SHA256SUMS
```

## Repeat the measurement

Use a separate clean, authorized QA checkout at `4d0ad26c765d4985e67cd31978155e14079393eb`. The evidence branch contains the driver and records. **Build the linked gameplay commit**, with its own scripts and both locks. The release-format JAR was staged locally for QA only.

| Input | SHA-256 |
| --- | --- |
| coppermine-0.41.0.jar | `8cae88e057513caf3b3516426d76cde95cacbea65541381a1ce496553756379f` |
| pack.lock.json | `782da3147a04569f1150508e637101981546afd8064320644ebcb1a88eee941c` |
| coppermine/mods.lock.json | `b27c7dd6088f975b8c14e1b7a255e2d81cf2b47d0b90754642e87576de185668` |
| MineClient Bridge | `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a` |
| Fixture TOML | `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d` |

Use a private Xvfb display `:186` at 1440×900, 24-bit, local authenticated access only, with no other client or window manager. Check that display and ports 25774, 25775 and 38774 are free first. Use the existing project JDK 21, offline Gradle and mod caches. Set `PROOF` to this evidence folder, `BRIDGE` to the local bridge JAR and `EULA` to an already accepted operator file. Never publish the operator file, credentials, bridge secrets, profiles or raw logs. Use a fresh workspace with no existing runs or observations. Launchers are blocking. Run each launch and the driver in separate processes with the same directory and exports.

```sh
set -eu
test ! -e runs
test ! -e observations
export DISPLAY=:186 LIBGL_ALWAYS_SOFTWARE=1 MINECLIENT_BRIDGE_ISOLATED_INPUT=true
export COPPERMINE_OFFLINE=1
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar
JAR=build/copper-release/libs/coppermine-0.41.0.jar
SHA=$(sha256sum "$JAR" | cut -d' ' -f1)
printf '%s' "$SHA" > digest740
mkdir -p ".local/play-runtime/$SHA"
cp "$JAR" ".local/play-runtime/$SHA/"
export P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare quote --bridge-jar "$BRIDGE" --user QA_Quote --port 38774
python3 -B "$P" prepare-server quote2 --eula-file "$EULA" --port 25774 --rcon-port 25775 --level-type minecraft:flat --seed 740801
cp "$PROOF/coppermine-server.toml" runs/qa-server-quote2/config/
```

```sh
python3 -B "$P" launch quote "$(cat digest740)" --offline --heap 4G --window 1100x684
python3 -B "$P" launch-server quote2 "$(cat digest740)" --offline --heap 3G
python3 -B "$PROOF/quote740.py" --fresh-quote2
```

The driver creates one flat platform before login, releases the temporary ticket, and checks player and table before staging gear. Keep the default GUI scale 2 and English controls. Stop on unexpected screen, costs, occupancy or roster. Do not repeat a click after a timeout. Inspect current state first. If interrupted, disconnect only the disposable player, flush and stop its own server, then quit that client. After both processes exit, read the stopped save before discarding the generated pair.

```sh
python3 -B "$PROOF/stopped740.py"
python3 -B "$PROOF/verify.py" --scripted observations
```

Check the three listeners and world lock are free. Stop the dedicated display after checking its ownership. Retain only the QA evidence. The client also emits private raw action logs. Publish only selected screenshots, sidecars and the filtered extracts.
