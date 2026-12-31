# Upgraded Milling House, directed Survival replay for #903

Engineering evidence. Keep this material separate from blind play. [Gameplay revision](https://github.com/zekenaulty/Coppermine/commit/ae832a179e6a99b0c4510adb3bf88e61c1b16e8d) on #940. Coppermine 0.41.0 local release JAR SHA-256 `1ac7c7e9be19e92fa8ee34f6a39e28627ef1fcadf6da813e8ba032c2e567bdf6`. One McBotty client at 1280 × 800, GUI scale 2, four loopback server processes, fresh flat world, synthetic pre-plaque personal record. The actor was in Survival. Commands staged the blocks, items and positions. No played data.

## What happened

1. [Raised Tier II](mill903-raised.png) showed Running. With both inventories empty, I replaced the raised stone and the cog under it with the [floor layout](mill903-floor.png). Speed went from −32 to −32 RPM. The server stopped with the [old raised record](mill-old.json) still pointing at the former machine position through layout 1.
2. On a new process I dropped one wheat by command. For this particular roll the mill held two flour, the player had zero. **One ordinary empty-hand right-click** [collected both](mill903-collected.png). The mill held zero and the player had two. No management screen, book, plaque, blueprint, placement or trial was required. The stopped [record](mill-used.json) changed only layout and drive. The drive moved from (31, −59, 34) to (31, −58, 35).
3. On restart the [same site](mill903-restart.png) reported Running at (31, −59, 34). Two flour, one grinding credit, 16 RPM hub setting and −32 RPM Millstone survived. I selected Upgrades and Start upgrade, staged the added parts, then opened the guide by book. [Finish](mill903-planned.png) showed 142 kept, zero missing, swaps or blockers. The [Tier III screen](mill903-automatic.png) and [flushed record](mill-automatic.json) show the promotion. The same balances and drive readings remained.
4. In that session I staged a separate Tier III correction back to raised geometry with empty ports, blocked all four plaque spots and placed a Copper Barrel holding 13 emeralds in slot 44. The output filter selected Wheat Flour with amount 7. This replaced the empty front blocks for the fixture. No continuity claim for data in a block destroyed during fixture setup. [Buildings](mill903-board.png) → [View](mill903-rebound.png) at the original board updated the [record](mill-board.json) without visiting either machine. [Second view](mill903-board-repeat.png) gave no further update. [After another restart](mill903-final.png) the [saved record](mill-final.json) matched, along with barrel contents, filter, amount, hub selection, speed and player flour.

Run `python3 verify.py` to compare all five decoded workshop records. The checks outside the registration used RCON reads. No production code writes blocks as part of recovery. The commissioned site, guide continuity, unauthorized and unloaded cases, specialist upgrade, storage and separate Basin heat paths are covered by GameTests. This does not cover arbitrary machine offsets or new gearbox combinations.

## Replay

Use the gameplay revision with this evidence folder. Use the repository's McBotty instructions, an accepted EULA and the locked offline client. These commands require unused disposable names and ports. Set `DIGEST` to your freshly built local candidate. The replay combines the recorded interactive calls into four phases with explicit stops and fixture checks. The combined driver was syntax checked. The measurements above come from the interactive calls.

```sh
export PYTHONPATH=tools/mcbotty
client=tools/mcbotty/coppermine_client.py
fixture=docs/evidence/903-upgraded-mill
mkdir -p .local/903-upgraded/screens
python3 "$client" prepare-server deepmill --eula-file "$EULA_FILE" --port 25915 --rcon-port 25916 --level-type minecraft:flat --seed 903
python3 "$client" prepare deepmill --bridge-jar "$BRIDGE_JAR" --user DeepMill --port 25917
python3 "$fixture/seed.py"
python3 "$client" launch-server deepmill "$DIGEST" --offline --heap 2304M --log .local/903-upgraded/server.log
```

In a second terminal start the client once and leave it open across all four phases.

```sh
python3 "$client" launch deepmill "$DIGEST" --offline --window 1280x800 --heap 3072M --log .local/903-upgraded/client.log
```

With both ready, run `python3 "$fixture/replay.py" raised`. After clean shutdown record the registration using the command below, then restart only the server on the same world. Repeat for `collect`, `upgrade` and `confirm` in order. Also take a registration snapshot at the mid-upgrade prompt after the flush. Read the output counts before collection as yield can vary. Allow slower clients more time between inputs.

```sh
python3 -c 'from world_files import read; import json; print(json.dumps(read("runs/qa-server-deepmill/world/data/coppermine_village_commissions.dat")["data"]["Workshops"],sort_keys=True,indent=2))'
```

## Smart Omni-Tool as the first interaction

I checked [the automated finding](https://github.com/zekenaulty/Coppermine/pull/943#discussion_r5111465357) separately on refreshed head `636f5e074f7cc015bad4c7c9e35143066c828e62` with the same verified JAR. A fresh disposable server was seeded using the same legacy schema. No earlier use of a Millstone, plaque, book or board on this server. Engineering was fitted by command. The entire SelectedItem upgrades list was `{added:["engineering"]}`, with default Smart mode.

The [flushed registration](mill-omni-flushed.json) was still layout 1 immediately [before the click](mill903-omni-before.png). One McBotty sneak-down, use click, sneak-up opened [the running Tier II Overview](mill903-omni-first.png) at (31, −59, 34). No Millstone in the player's inventory. The block was still present at −32 RPM. The [result](mill-omni-after.json) matched the earlier ordinary-click result exactly and remained identical after shutdown.

To replay on another fresh empty deepmill setup, start from the same seed and run these calls from this folder's replay module in the prepared environment. Pause at each flush for the comparison above. My second fixture used the unused server name deepomni with the same ports and client identity after clean shutdown of the first.

```python
from replay import *
join()
time.sleep(2)
stage()
correct()
run('item replace entity DeepMill hotbar.1 with coppermine:omni_tool[coppermine:omni_upgrades={added:["engineering"]}]')
at_mill(2)
run("data get entity DeepMill SelectedItem", "save-all flush")
cap("mill903-omni-before")
use()
time.sleep(1)
print(a.screen_class())
cap("mill903-omni-first")
run("data get block 31 -59 34 Speed", "clear DeepMill create:millstone 0", "save-all flush")
esc()
stop()
```

### Four independent event controls

For the [review follow-up](https://github.com/zekenaulty/Coppermine/issues/773#issuecomment-8261508116) I used a temporary [GameTest probe](MillGestureProbe.java) against unchanged gameplay head `636f5e074f7cc015bad4c7c9e35143066c828e62`. To repeat in an isolated checkout, copy the probe into `coppermine/src/testmod/java/dev/zythis/coppermine/` for this local run only. Use a fresh disposable GameTest world and the repository’s locked test dependencies.

```sh
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain compileJava runGameTestServer -PgameTests=mill_gesture,workshop_upgrades
```

All seven required tests passed, four probes and three existing controls. Each probe starts with a separate unregistered floor anchor and a working geared mill. The Survival player uses an Engineering-fitted Omni-Tool via `gameMode.useItemOn` while crouching.

- Smart mode recovered the original site, read the gravel lesson and kept the same Millstone instance.
- Explicit Wrench mode and Ctrl each passed through the uncanceled event and performed the intended pickup in their disposable rooms. Both retained the old registration.
- With a fitted companion selected, the unsupported assignment kept the selection and the stone. The registration remained unchanged.

The probe is excluded from the shipping PR and its test counts.
