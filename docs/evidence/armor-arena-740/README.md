# How much defense the current armor buys

This [#740](https://github.com/zekenaulty/Coppermine/issues/740) baseline uses [current equipment rules](https://github.com/zekenaulty/Coppermine/tree/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3) in independently generated worlds. There is no candidate implementation here. See the [material arithmetic](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8139239051) and [separate bench experiments](../armor-change-740/native/). Each row is a four-piece set. The step count is per piece. Prices below give **additional loose items for the full suit**, excluding the initial 24 copper recipe. The resources differ in value and time to acquire.

| Build | Initial rank / core | Additional resources for all four | Entry armor / toughness | Max damage at entry, head to feet |
| --- | --- | --- | --- | --- |
| Fresh | 0 / copper | None | 12 / 0 | 220, 320, 300, 260 |
| Copper 4 | 0 / copper | 32 copper | 12.5904 / 0 | 291, 391, 371, 331 |
| Mixed 10 | 12 / netherite | 32 iron, 20 diamond, 12 steel, 4 netherite | 20 / 8 | 894, 994, 974, 934 |
| Mixed 32 | 12 / netherite | Mixed 10 plus 32 each of copper, tin, andesite alloy, rose gold and brass, plus 12 zinc | 20 / 8 | 1199, 1299, 1279, 1239 |

**Measurement.** Each first full hit was a wave-one zombie for 3 raw HP. The two early sets lost 1.74 HP each. The two mixed sets lost 0.69 HP each. On this mapped Minecraft 1.21.1 / NeoForge 21.1.268 runtime, `LivingEntity.getArmorValue()` floors total armor. `getDamageAfterArmorAbsorb` passes that integer and floating-point toughness to `CombatRules.getDamageAfterAbsorb`. To inspect locally, use `javap -c -p -classpath "$MAPPED_JAR" net.minecraft.world.entity.LivingEntity` on the matching NeoForm runtime jar. The observed values can be checked separately against the public records. For these unenchanted ordinary attacks, let D be wave-scaled damage after any reduction for a recent stronger or weaker hit, A be floored armor and T be toughness. The expected damage is

```text
effective armor = min(20, max(A / 5, A - D / (2 + T / 4)))
damage = D × (1 - effective armor / 25)
```

For example, 3 at 12 armor and 0 toughness yields 10.5 effective armor and 1.74 damage. The same hit at 20 armor and 8 toughness yields 19.25 effective armor and 0.69 damage. Fractional armor can still help a combined set cross a whole point. Never floor individual pieces or compare rounded tooltip strings to decide whether to charge. An early training rank added 12 maximum durability to **each** piece and 0.2 raw armor to the **set**. The mixed pair started at the same rank, core, armor and toughness caps. The additional 172 materials bought 305 maximum durability per piece, or 1,220 across the suit. No piece approached its worn threshold here.

## Conditions and limitations

* Disposable dedicated server, flat seed 740801, Normal pack and Normal difficulty, first arena plot. One new non-op Survival character in a personal team per world. No progression carried between worlds. Standard world entry only before fixture setup. No quest edits or manual quest progression. Automatic quest state was not independently inspected. The server froze time at noon, set random tick speed to zero, disabled ambient mob spawning and weather, and made a staging platform. It stowed the one starter stack, then released its temporary chunk ticket before arena entry.
* Supplies and rank were injected. The QA-only observer created four identified pieces, applied Protection XP (0 or 2304), used the existing single-step plans on copies with supplied stock and equipped a fresh netherite sword. It checked material prices, steps and identities. This setup exercises the resulting gear. It does not prove acquisition or payment through a player menu.
* No belt, other equipment, offhand item, enchantments, fittings, purchased player benefits, potion effects or absorption at entry. Entry HP 20, hunger 20, saturation 5, sword damage attribute 8, speed 1.6. Ordinary Defense practice, travel, wear and regeneration remained enabled. No eating, commands for healing, potions, sprinting, jumping or deliberate blocking.
* The client requested arena entry and used the same McBotty policy on every visit. It walked toward the nearest observed living hostile within the 32-block scan, stopped forward input at about 2.05 blocks, aimed and attempted a normal attack only with a hostile under the crosshair and at least 13 client ticks between clicks. It waited through intermissions. The endpoint was the first defeat or clearing wave five. A timeout, connection loss or mismatched identity invalidates a run. The observer wrote synchronously, which can change timing.
* Same seed and policy do not guarantee identical paths, attackers, critical timing or latency. Compare matched hits first. The three repeats per loadout are descriptive. Zeke’s movement and equipment are unknown. Wave, defender health and wear are coupled. An earlier exit can reduce total wear. No support-set, independent-material, endurance, tuning or artwork comparison was run.

## Results

The number in each trial ID is the number of investments per piece. Letters distinguish the first pass, reverse pass and repeat. Health is in HP, with two per heart. Each chain starts at the end of wave one and ends at defeat. The last zero is measured before restoration. Defense is the final player practice count. The early sets reached rank 1, and the mixed sets remained rank 12.

| Run | Defeat wave | Applied / incoming | Partial hits | HP lost | HP recovered | Wear each | Defense | HP after successive waves |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| [p10](receipts/p10/events.rows) | 4 | 33 / 41 | 3 | 24.83 | 4.83 | 33 | 48 | 18.07 → 17.63 → 6.89 → 0.00 |
| [p32](receipts/p32/events.rows) | 4 | 36 / 46 | 2 | 24.90 | 4.90 | 36 | 49 | 16.69 → 14.45 → 6.11 → 0.00 |
| [p0](receipts/p0/events.rows) | 3 | 15 / 17 | 0 | 25.33 | 5.33 | 15 | 50 | 12.89 → 7.60 → 0.00 |
| [p4](receipts/p4/events.rows) | 3 | 15 / 19 | 0 | 25.17 | 5.17 | 15 | 50 | 13.73 → 4.92 → 0.00 |
| [r4](receipts/r4/events.rows) | 3 | 15 / 18 | 0 | 25.17 | 5.17 | 15 | 50 | 12.73 → 5.58 → 0.00 |
| [r0](receipts/r0/events.rows) | 3 | 14 / 18 | 0 | 25.07 | 5.07 | 14 | 50 | 14.37 → 5.90 → 0.00 |
| [r32](receipts/r32/events.rows) | 4 | 30 / 36 | 2 | 24.14 | 4.14 | 30 | 48 | 18.41 → 15.62 → 4.23 → 0.00 |
| [r10](receipts/r10/events.rows) | 4 | 33 / 35 | 3 | 23.76 | 3.76 | 33 | 47 | 19.79 → 17.38 → 8.02 → 0.00 |
| [s10](receipts/s10/events.rows) | 5 | 33 / 39 | 1 | 24.83 | 4.83 | 33 | 49 | 18.07 → 16.43 → 7.75 → 2.39 → 0.00 |
| [s32](receipts/s32/events.rows) | 4 | 35 / 40 | 4 | 24.45 | 4.45 | 35 | 48 | 19.10 → 17.59 → 8.36 → 0.00 |
| [s0](receipts/s0/events.rows) | 3 | 16 / 18 | 1 | 25.17 | 5.17 | 16 | 50 | 10.99 → 5.12 → 0.00 |
| [s4](receipts/s4/events.rows) | 3 | 15 / 19 | 1 | 24.91 | 4.91 | 15 | 49 | 15.95 → 8.80 → 0.00 |

290 of 346 incoming events had paired Pre and Post measurements. This includes 17 partially reduced by cooldown. The other 56 had neither Pre nor Post, with time remaining and amount consistent with cooldown. No incoming cancellation, shield block or absorption was recorded. Each paired event cost one point of wear on each piece. No unexplained net loss appeared between observations. Healing is inferred from increases between samples and hits. An intervening loss and heal could be missed.

The largest survival difference within a set was mixed 10 reaching wave five once. [That trial](receipts/s10/events.rows) entered wave five with 2.39 HP and 29 wear per piece. Four hits later it was defeated. Both mixed sets took damage from wave one. No run cleared wave five. There is no evidence here for lowering defense caps. Isolate extra support and the attack mix before interpreting wave counts. The additional 22 payments per piece on the mixed route did not improve matched mitigation.

**Counting a defeat.** In [p10](receipts/p10/events.rows#L143-L145) the final hit for 0.8333161 reduced 0.113637924 HP to zero. The arena canceled death and restored HP to 20. The observer emits the queued hit after the death row in the same tick, using the HP saved at Post. Summing all nominal damage would give 25.55. Measured loss was 24.83 including 4.83 healed. Each return was to the same home with zero pending recovery. Each stopped save matched all four piece identities and wear.

## Cost of repeating the trial

[Measured intervals and disk allocation](costs.csv) come from `python3 -B costs.py` in the original Linux export after stopping all servers. This uses whole seconds from GNU stat and KiB from du. Measure before copying. Provisioning runs from server marker creation to the first observer file, qualification to opening the client input log, driving to its last write, and shutdown to the stopped-save receipt. Durations include operator pauses, intermissions and command latency. They exclude the initial build, gaps between trials and final disposal.

The first pilot took 139 seconds to stage, including client startup and manual work. Later fresh worlds took 68–85 seconds to stage, median 73, with the same running client. Across all twelve trials the measured intervals totaled 1,967 seconds, of which 960 were provisioning and 776 were in the input driver. The twelve stopped server directories occupied 433,528 KiB together. No snapshot was reused.

## Offline checks

Use Python 3.10+ in this directory. `python3 -B verify_arena.py` reads only sanitized receipts. Each output line gives the trial totals and per-wave data. For one trial use `python3 -B verify_arena.py receipts p10`. Run `python3 -B test_arena.py` for six corruption controls on temporary copies. No game installation is needed. The offline check verifies internal consistency. Only the live observer and stopped reader had access to the actual identities.

* `events.rows` is the server observation, ordered by row number then labeled with ticks since fixture setup. Read gear head to feet. Each tuple contains damage, maximum, wear remainder, rank, Protection XP, Travel XP, core tier, units, fitted slots, enchanted and worn. Use the entered row for active attributes. Attributes at setup can lag the new stacks. At every state sample the observer checks the original private identities. Each spawn gets a local number. The observer requires a single run and ends on return or records interruption.
* The verifier counts Incoming events and applies a separate test for a matching Pre and Post. It checks the actual attacker and wave scale, preceding hit during cooldown, armor reduction and absorption, HP changes, rank and wear. It uses a tolerance of 0.00002 for float arithmetic. `waves[].roster` gives zombies, spiders, skeletons and husks, in order. `t` runs from first observed spawn to clear or defeat, in server ticks. `shots` counts arrows that reached the incoming damage hook. `first` gives the first Post damage. `wear` and `hp` are cumulative damage per piece and actual remaining health at wave end.
* `inputs.rows` records client game time and input requests. The mob label is the nearest selected target. The crosshair may catch another hostile. Sweep can hit several entities. Do not equate clicks, struck entities and weapon wear. Client and server times are independent.
* `saved.json` records the stopped inventory checks after leaving and saving. The reader requires four unique original identities in the correct slots, compares damage, maximum, tiers, materials, paid steps, bonus steps, XP and sword wear, and checks one Survival player at home with zero forced chunks. Loose drops outside this inventory are outside the comparison. Raw profiles, IDs, private bridge output and authentication data stay out of this branch.

## Reproducing safely

Use the repository playtest instructions and only explicitly authorized disposable QA. Use a new private export of `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3` with Java 21, locked offline dependencies, an authenticated private display, isolated input and no shared installation. Allow one worker per set of ports in a network namespace. The scripts require loopback ports 25760, 25761 and 38760. Stop if occupied or any profile, receipts or marker already exists. Never use these scripts against a played world.

Copy only the Python sources to the export root. Place `Arena740.java` under `coppermine/src/main/java/dev/zythis/coppermine/` in that export. Do not ship it. Use an already approved private EULA file (`EULA`) and the local MineClient Bridge 1.1.8+drag1 (`BRIDGE`, SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`). Run the build below. Stage its `build/copper-release/libs/coppermine-0.41.0.jar` under `.local/play-runtime/<sha256>/` and set `DIGEST` to that SHA-256. The observed overlay was `3912063321ec069b5864edc9b750c5c6b1c5e469b278d18d59aec27e84a31c8f`.

```sh
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease --console=plain -q jar
export MINECLIENT_BRIDGE_ISOLATED_INPUT=true
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare arena --bridge-jar "$BRIDGE" --user QA_Arena --port 38760
python3 -B "$P" launch arena "$DIGEST" --offline --heap 4G --window 1100x684
```

Use separate shells with the same environment for the server and controls. Keep the one QA client open, English and default bindings. For each trial create a separate server, reusing the ports only after verified shutdown. The recorded order was `p10 p32 p0 p4 r4 r0 r32 r10 s10 s32 s0 s4`. The suffix after the letter gives units per piece. Example for the first trial only, with `set -eu` in every shell.

```sh
id=p10
profile=arena$id
server=runs/qa-server-$profile
test ! -e "$server" && test ! -e "receipts/$id" || exit 1
python3 -B "$P" prepare-server "$profile" --eula-file "$EULA" --port 25760 --rcon-port 25761 --level-type minecraft:flat --seed 740801
test -f "$server/.mcbotty-disposable"
mkdir "$server/arena740"
printf '%s\n' "${id#?}" > "$server/arena740/permission"
```

Before each first boot set only `playtestEquipmentKit = false` in the fresh server's `[playtesting]` config. Observed `config/coppermine-server.toml` SHA-256 `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d`. Start `python3 -B "$P" launch-server "$profile" "$DIGEST" --offline --heap 3G`. From the export root in the control shell, set the same id and server path. Run `python3 -B arena_join.py "$id"` once. Verify the expected staged units and no open screen. Confirm the attributes below with the player connected and the player standing in the overworld.

```sh
python3 -B - "$id" <<'PY'
from arena_join import *
s, r = session(), authority()
check(r, s)
keys = ("armor", "armor_toughness", "attack_damage", "attack_speed")
actual = [float(r.command(f"attribute {actor} minecraft:generic.{key} get").split()[-1]) for key in keys]
expected = [{0:12,4:12.5904,10:20,32:20}[units], 8 if units >= 10 else 0, 8, 1.6]
require(all(abs(x - y) < .001 for x,y in zip(actual, expected)), "attributes")
require(not s.screen_class() and s.state()["world"]["dimension"] == "minecraft:overworld", "client")
PY
python3 -B arena_fight.py "$id"
python3 -B arena_close.py "$id" close
```

Wait for successful server exit and the all-dimensions-saved line. Then run the stopped reader and inspect the receipts.

```sh
python3 -B arena_close.py "$id" disk
cp -n "$server/arena740/events.rows" "receipts/$id/"
python3 -B verify_arena.py receipts "$id"
```

On p0 the first shutdown precheck caught a transient loading screen after return. No disconnect or save command had run. After confirming the dimension and screen, the shutdown helper was changed to wait up to 30 seconds for both and recheck identity. No fight was repeated. On any mismatch, do not replay a setup or combat request. Inspect state, release inputs and stop only the identified disposable processes. Preserve the failure separately. Different encounters can need new analysis. At the end quit the client normally, verify all listeners have gone and dispose of only the owned profiles after collecting sanitized data.
