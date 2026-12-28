# Ordinary Equipment inputs on a disposable server

This #740 baseline preserves two wrong return amounts, a dropped ingot and a client crash. Run `python3 -B verify.py` beside these files to check the sanitized receipts offline. An optional first argument selects another receipts directory. A match means the failure specimen is intact. A fixed build should diverge.

## What happened

One non-op Survival actor used a physical Project Table and its Equipment screen. McBotty drove the use key and mouse presses, including Shift and right-click. The server fixture supplied the station, module, platform, barrels, identified chestplates, payment stock and filler. It staged and stowed stock only with the menu closed. No fixture code clicked a menu, changed the quote, delayed packets or authorized payment. The observer writes synchronously and may affect timing. These cases cover placed items only.

- [Server checkpoints](receipts/server.rows) record the menu, both cursors, player stock and nearby loose items. The gear fields are units, maximum durability, paid copper and paid quartz. Cost and change pairs are single/bulk. Previews are mirrors. The unit of change is the loose material.
- [Client A](receipts/a.rows) and [client B](receipts/b.rows) record click entry/return, applied slot and data packets, and the entry and returned text of the quote helper. Compare sequence numbers within a file. The player tick restarts with the new client and menu numbers can repeat. Client and server clocks are independent. A returned string establishes what the helper built. No evidence measures visible frames or the duration of a player's exposure.
- [Client exception](receipts/client.txt), [disconnected stock](receipts/dropped.rows), [identity checks](receipts/identity.rows) and [stopped summary](receipts/saved.json) cover the lift, return and final custody. The suffix `s` on Age and PickupDelay is the NBT short type. Their values are tick counts.

| Case | Authoritative observation |
| --- | --- |
| single | One copper step on the cursor, maximum durability 344 and eight ingots in the bag. |
| merge | Shift bought four steps for eight of nine ingots. The chestplate used the last slot. An existing stack went from 56 to 57. |
| full | Splitting dirt exhausted the last slot. Status 43 cleared the previews. The Shift gesture left both inputs intact. Recombining dirt restored the quote. |
| one | Same last-slot purchase without a matching stack. Four steps, maximum durability 391, **one ingot on the ground** at take, close and the later check. Stowing collected that ingot explicitly. |
| swap | A 357–366 predicts quartz with copper's old amount. The helper returns eight quartz, then three after both previews, revision and change arrive. Taking the converged result spent one quartz and returned three. The copper block remained. |
| remove | A 441–443 lifts copper. The material and family are empty while the copper preview and 8/1 change remain. The trace ends entering help. The client exited in the payment dereference. |
| quick | B 57–64 predicts quartz but the update arrives before a stale return is recorded. B 73–82 predicts copper, returns three ingots then eight. Closing kept both blocks and the original chestplate. |

The same server stayed up during the client failure. With no player online the marked area held a copper block and the original chestplate. Neither entity had Owner or Thrower data. The same actor rejoined with empty stock, walked forward and recovered both. This required physical pickup in the fixture. It establishes neither exclusive ownership nor automatic recovery. The final stop recorded seven distinct pieces in separate barrels, an empty actor inventory, no loose items in the observed chunk and no forced chunks. The live and stopped readers check private identities locally. The public verifier checks their reported results and the ordering of the receipts. It cannot inspect the original world or independently authenticate the observers.

## Preparing a fresh run

Use the repository playtest procedure on Linux with Java 21, locked dependencies, a private display and isolated input. Use one fresh disposable export of `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3`. Use only authorized loopback QA profiles. Never point these files at existing profiles, played saves or shared installations. Keep all raw evidence, private identity markers, logs, credentials and EULA files outside the evidence branch. The overlay is for this fixture only.

Copy `join740.py`, `native740.py`, `disconnected740.py`, `disk740.py` and `verify.py` to the export root. Leave the published receipts behind. Under `coppermine/src/main/java/dev/zythis/coppermine/` place `NativeTrial.java` at the package root, `Arrival740.java` under `client/` and `QuotePackets740.java` under `mixin/client/`. In the export's `coppermine.mixins.json` append both `client.QuotePackets740` and `client.QuoteClicks740` to the **client** list. Both classes live in the latter Java source. Leave production logic unchanged.

Build from the export root. Stage the release jar from this build as `.local/play-runtime/<sha256>/coppermine-0.41.0.jar` and set `DIGEST` to its SHA-256. The recorded overlay SHA-256 is `3dbbc97691023d1a6442cf9a678e5ec82940346c65426a76e6581f89919e6d45`. Use the local MineClient Bridge 1.1.8+drag1 (`BRIDGE`, SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`) and an already accepted private EULA file (`EULA`). Check that the profiles, receipts directory and markers do not yet exist and all three ports are free.

```sh
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease --console=plain -q jar
export MINECLIENT_BRIDGE_ISOLATED_INPUT=true
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare quote --bridge-jar "$BRIDGE" --user QA_Quote --port 38750
python3 -B "$P" prepare-server quote --eula-file "$EULA" --port 25750 --rcon-port 25751 --level-type minecraft:flat --seed 740750
mkdir runs/qa-server-quote/native-740 runs/qa-client-quote/arrival740
touch runs/qa-server-quote/native-740/permission runs/qa-client-quote/arrival740/permission
```

Before first boot set only `playtestEquipmentKit = false` in `[playtesting]` of the fresh server's `config/coppermine-server.toml`. The reference kit-off config SHA-256 is `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d`. Launch in separate shells with the same environment. Keep the client language English and the default input bindings.

```sh
python3 -B "$P" launch-server quote "$DIGEST" --offline --heap 3G
python3 -B "$P" launch quote "$DIGEST" --offline --heap 4G --window 1100x684
```

## Recording the baseline

Run each command once. Verify the listeners belong to these processes. Each Python block below runs from the export root in a new process. The scripts use real mouse hold and release events. Do not inject retries if a check fails. A timing difference, unexpected roster, missing trace, changed menu or surviving first client warrants retaining the partial evidence and stopping safely. Release held inputs, release only this fixture's ticket, save and stop the owned server and close the client. Never replay the failed command on the same state.

1. At the title screen run `python3 -B join740.py A`. This initializes the platform, stows starter stock separately and positions the player. The first case records an extra open-menu snapshot. The following block then runs the controls and the forward exchange.

```sh
python3 -B - <<'PY'
import native740 as n
n.record("single", "single")
n.enter()
n.record("single.open")
n.slot(3, shift=True)
n.record("single.tool")
n.slot(4, shift=True)
n.record("single.quote")
n.single_result()
n.record("single.escrow", "stow")
for case in ("merge", "full", "one", "swap"):
    n.begin(case)
    if case == "full":
        n.full_result()
    elif case == "swap":
        n.swap(case)
    else:
        n.shift_result(case)
    if case == "one":
        n.s.act("observe", "settle", 40)
        n.record("one.check")
    n.record(case + ".escrow", "stow")
PY
```

2. Run the lift separately with `python3 -B -c 'import native740 as n; n.begin("remove"); n.remove_payment()'`. The observed process lost contact during the material click. A transport error by itself does not qualify. Confirm the client exited with code 1 and match the exception and four application frames. Retain only the sanitized six-line excerpt in `receipts/client.txt` in the published format. With the client process stopped, **move** its `runs/qa-client-quote/arrival740/trace.rows` to `receipts/a.rows` so the next process starts an empty trace. Do not restart the server.

3. Confirm the roster is empty. Run `python3 -B disconnected740.py` once to record loose counts, positions, pickup delay and the identity comparison. The chunk remains loaded and items age, so rejoin promptly. Relaunch only the same client with the launch command above. At the title screen run `python3 -B join740.py B`. Leave both entities untouched until the following observation and movement.

```sh
python3 -B - <<'PY'
import native740 as n
n.recover()
n.record("remove.escrow", "stow")
n.reposition()
n.begin("quick")
n.swap("quick", quick=True)
n.record("quick.escrow", "stow")
n.stop()
PY
```

4. Wait for normal server exit and complete dimension saves. Quit the client normally. Move its new trace to `receipts/b.rows`. Run `python3 -B disk740.py` with the server stopped, then `python3 -B verify.py`. The stopped reader checks the session lock, saved player, team, chestplate identities, typed investments, durability, stock, local entities and released ticket. Verify both processes and all listeners have exited, retain only the sanitized receipts and remove only the owned disposable data.

The verifier is intentionally specific to this observation, including slot addresses, packet order, click types, helper text and the final checkpoint. A missing transient or a different packet interleaving needs its own analysis. Do not manufacture a match by editing a trace.
