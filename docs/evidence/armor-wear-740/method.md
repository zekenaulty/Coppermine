# Repeating the wear check

## Scope and controls

* [Existing native GameTests](https://github.com/zekenaulty/Coppermine/blob/a607e38341687f962033e92a75f461be3734326a/coppermine/src/testmod/java/dev/zythis/coppermine/ArmorProgressionGameTests.java#L119-L136) cover the last-hit rank increase, item modifiers, extra Travel and a repair plan. [Fractional wear](https://github.com/zekenaulty/Coppermine/blob/a607e38341687f962033e92a75f461be3734326a/coppermine/src/testmod/java/dev/zythis/coppermine/ArmorProgressionGameTests.java#L208-L218) already has save/load coverage. The [threshold hit](../armor-threshold-740) was on fresh gear. The [saved pairs](../armor-pairs-740) have independent ready and worn identities. The [longer candidate comparison](../armor-candidate-740) did not exhaust armor. This isolates the transition on a connected wearer and tracks each original piece through repair.
* Each build uses a new dedicated loopback server, disposable flat world with seed 740801 and one non-op Survival client. Confirm Normal on every launch. Disable natural regeneration, mob spawning, weather, daylight and random ticks. Use one empty work platform in the Overworld, a Project Table with Toolmaking Module and no other equipment. The starter inventory goes in a barrel. Initial profile, armor and material supply, skill fixture, teleportation, healing between rounds, hit timing and source are controlled inputs. The chestplate slot holds one piece at a time. Two others are in inventory. No arena session, mobs roaming the platform, purchased perks, shield, absorption, effects or enchantments.
* Synthetic identity 7401 starts with Protection 2304 and [Mixed 32](../armor-candidate-740/route.py). Use the game's actual single investment plans, with stacks of 64 offered loose units. Go through all 14 IDs in sorted order until all refuse, requiring zero cost on refusals. The old limit is 32 and the new endpoint here is 227. Value of inputs excludes crafting and fittings. Fit one service lining using the plan. These are direct fixture calculations on new gear. No claim of mining or paying that stock in play.
* For 426 parse the exact final column of row 426 from the corresponding [baseline](../armor-pairs-740/baseline.tsv#L426) or [candidate](../armor-pairs-740/candidate.tsv#L426). Both have original netherite history, three fittings and Protection 2304. The new side also has one credited gold step. Its extra enchantability is intentional. Start 7403 with 15 Protection and no fittings or payments.
* For the lined pieces inject damage equal to capacity less ten, then apply eight native one-point wear calls to bank 8000/10000. For 7403 inject capacity less two. Store all three, restart and keep 7401 equipped across restarts. Record health before resetting it to 20 for each round. Use an unarmed, unspawned zombie as the source of a controlled 3 HP mob attack via server damage handling. The client stays connected. No cooldown reset between hits. Inspect the damage events and item reference, next two player ticks, then the settled state. Rotate pieces after measurement. Repeat after restart with worn pieces, submit an ordinary equipped repair after each hit and reject a replay of the consumed quote. Restart and hit once more. The test calls the menu server-side. It does not exercise mouse input.
* Each stop requires no pending recovery, a client disconnect, flush and server shutdown. Check the world lock, sole player, game mode, dimension, inventory slots and lack of forced tickets. Only the three synthetic item records, phase and HP leave the stopped record. No server credentials, personal profile, raw world or bridge logs belong in evidence.

## Reproduction on authorized disposable infrastructure only

The overlay adds a console-only test command. Never ship it. Never point the trial at an existing install or a played world. Use a private temporary directory and private client display with the pinned Java 21 toolchain, approved McBotty bridge and mod cache. Run one build at a time. `Q` below is the absolute path of this evidence directory in a separate checkout. Use the [earlier test configuration](../armor-quote-740/coppermine-server.toml). Require unused loopback ports 25780, 25775 and 38780, an operator-provided EULA file and an explicitly authorized QA session.

From a clean repository export one of the two revisions in the report to a new empty directory. Set `build` to `baseline` or `candidate` and `pin` to its full revision. Supply the approved local mod cache at `.local/mod-cache` in the export.

```sh
git archive "$pin" -- . ':!art-and-assets' ':!docs/evidence' | tar xf - -C "$export_dir"
cd "$export_dir"
cp "$Q/Wear740.java" coppermine/src/main/java/dev/zythis/coppermine/
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar
jar=build/copper-release/libs/coppermine-0.41.0.jar
digest=$(sha256sum "$jar" | cut -d' ' -f1)
mkdir -p ".local/play-runtime/$digest"
cp "$jar" ".local/play-runtime/$digest/"
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare wear --bridge-jar "$BRIDGE" --user QA_Edge --port 38780
python3 -B "$P" prepare-server wear --eula-file "$EULA" --port 25780 --rcon-port 25775 --level-type minecraft:flat --seed 740801
cp "$Q/../armor-quote-740/coppermine-server.toml" runs/qa-server-wear/config/
python3 -B "$Q/inputs.py" "$build"
```

Run the client once on the isolated display. Leave it open for the four server phases.

```sh
python3 -B "$P" launch wear "$digest" --offline --heap 4G --window 1100x684
```

In the same export run the following pair in separate terminals for phase 0, then 1, 2 and 3. Require success, stopped verification and both exits before advancing. The file `startedN` is the per-phase interlock. Never replay setup, hits or payment after an interruption. Preserve evidence and inspect actual state first.

```sh
python3 -B "$P" launch-server wear "$digest" --offline --heap 3G
python3 -B "$Q/trial.py" "$phase"
```

After phase 3 use `python3 -B "$Q/trial.py" 3 quit`. Copy only `runs/qa-server-wear/wear740/[0-3].rows` and `observations/[0-3].json` to a fresh comparison directory per build. Use `verify.verify(build,*verify.dataset(folder))` with each directory as a Python Path, then compare the returned results. Check the profile markers, locks, display, processes and listeners before disposing of only the owned exports.

## Recorded inputs

| Build | Revision | Instrumented JAR SHA-256 |
|---|---|---|
| baseline | [9660cf3e34a72d534941bd3ff37b8e6698b70c3b](https://github.com/zekenaulty/Coppermine/commit/9660cf3e34a72d534941bd3ff37b8e6698b70c3b) | `f39c13348292fa466d213eca625525b607b83b2c970a9fa590c89558c7609ec3` |
| candidate | [a607e38341687f962033e92a75f461be3734326a](https://github.com/zekenaulty/Coppermine/commit/a607e38341687f962033e92a75f461be3734326a) | `08be88f5753fad219bbcae48df5c919e20e464771bddaa05d3b54afab85ea1d4` |

Both used OpenJDK 21.0.13.1, four active processors, tiered compilation through level 1, offline Gradle with cached dependencies, NeoForge 21.1.268, 3 GiB server and 4 GiB client heaps. SHA-256 values below identify the common inputs.

| Input | SHA-256 |
|---|---|
| [Overlay](Wear740.java) | `f18988514a83f8ca901a162047b471c255541d4d40e10ab57fa37860a115eb44` |
| coppermine/mods.lock.json | `b27c7dd6088f975b8c14e1b7a255e2d81cf2b47d0b90754642e87576de185668` |
| [Server config](../armor-quote-740/coppermine-server.toml) | `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d` |
| MineClient Bridge NeoForge 1.21.1 1.1.8+drag1 | `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a` |

## Reading a receipt

For session N, `N.rows` is the ordered server stream. `N.json` is the stopped inventory filter. Piece indices 0, 1, 2 are the saturated, archived and rank-up cases. During all stops the slots are 102 (equipped), 9 and 10. Player practice carries across pieces and rounds. Item practice never transfers between pieces.

* `trial` gives phase, build, seed, difficulty, bonus cap, price, growth and falloff. `pass` gives pass index, accepted count and cumulative loose cost. `aged` gives piece, maximum, damage, wear remainder, stat steps and enchantability.
* State rows start with a label such as `loaded`, `before`, `return`, `tick1`, `tick2`, `settled`, `repaired`, `fixed` or `seal`. Fields are piece, world time, HP, invulnerability ticks, raw armor, applied armor, toughness, knockback resistance, Defense marks, practice fraction, damage, maximum, wear remainder, worn, item rank, Protection XP, stat steps, retained armor and toughness bonuses, wear reduction and pending recovery count.
* `incoming` records source, original and effective incoming damage and cancellation. `pre` gives resolved damage and prior HP. `post` gives damage, resulting HP and reductions for armor, absorption and invulnerability. `quote` gives piece, material, operation (1 for repair), item count, loose change, nugget change and quoted damage.
* The server profile defaults to Easy on restart. The baseline first restart refused the fixture before the phase marker and any hit. After verifying the sole player, Normal was restored and checked in that same session. All subsequent boots proactively set and verify Normal. The current driver includes that check.
