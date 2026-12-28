# Can the last 17 iron ingots change incoming damage?

**Yes, by 0.12 HP on the measured hit.** The chest bonus rose by just 0.000247588. On one reachable mixed set, total armor crossed 17. On another, the same purchase left applied armor unchanged. [Dispatch asked for an example](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8141751872). These six cases cannot tell us how often it happens or what a fair price is. [Zeke retains the design choice](https://github.com/zekenaulty/Coppermine/issues/740). No tuning or eligibility change here.

## How to try the example

Start with four full-durability, rank-12 clockwork pieces. Use a Project Table with a Toolmaking Module. Leave fittings, enchantments, other armor sources and skill purchases out. Use single investments with loose ingots. From fresh ledgers the baseline costs 280 iron and 39 copper beyond crafting. Counts in the middle columns are **steps**. The spending columns give ingots.

| Piece | Iron steps | Copper steps | Iron spent | Copper spent | Core | Armor bonus |
|---|---:|---:|---:|---:|---|---:|
| Helmet | 0 | 1 | 0 | 1 | Copper | 0.650000001 |
| Chest | 31 | 0 | 271 | 0 | Iron | 1.848762060 |
| Legs | 1 | 2 | 1 | 3 | Copper | 0.940000001 |
| Boots | 4 | 10 | 8 | 35 | Iron | 1.561156458 |

For each piece, invest the iron first. At 31 iron, the chest refuses 16 loose ingots. With 17 the server accepts a 32nd step. Maximum durability stays at 614. Enchantability stays at 12. The core and 0.4 chest toughness also stay fixed. [Both displayed totals read +1.849](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8139667056). The comparison shows +0.00025. Display rounding hides the difference if the totals are read alone.

### Reachability and boundaries

The [pinned build](https://github.com/zekenaulty/Coppermine/tree/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3) has base armor 2 + 5 + 4 + 1 in `EquipmentContent`. `EquipmentProgress` uses 16 × rank² XP, including Travel and Protection. For example, `ExplorationSkill.travel` gives one Travel XP to each worn clockwork piece per qualifying new chunk. At 2,304 XP every piece is rank 12. Leveling via exploration can leave the gear undamaged. Iron promotes at four steps and rank 2. No paid-only promotion, legacy contribution, offsets or shared history across items are needed.

This fixture supplies the fresh armor, 2,304 Protection XP per piece, station, module and each exact payment. It skips gathering, training time, crafting and human input. It calls the server menu with a real connected non-op Survival player. Each accepted quote must consume the offered stack and return the predicted gear on the cursor with unchanged identity. The next step uses that returned item. Negative controls are quotes on the same item through `ToolmakingMenu.planAtTable`. They do not attempt a debit. See the [separate native interaction trials](../armor-change-740/native/) for client input.

`verify.py` searches combinations of three other pieces, each with up to 16 iron and copper steps combined, all at rank 12. It uses the mapped float copper value and diminishing returns. It picks a crossing with the lowest combined count of loose ingots in that search and breaks ties by enumeration order. That search only proposes a candidate. All its individual steps went through actual bench settlement. No claim of global optimality or natural frequency.

## Six independent worlds

All start from the baseline above. Added costs are loose items. Each trial uses one controlled 3 HP hit. Damage is measured before regeneration. Every piece took one wear and toughness stayed at 0.8.

| Trial | Additional payments in order | Raw armor | Applied | HP lost | HP left |
|---|---|---:|---:|---:|---:|
| [t0](receipts/t0/events.rows) | None | 16.999918520 | 16 | 1.2436363 | 18.756363 |
| [t1](receipts/t1/events.rows) | Chest 17 Fe | 17.000166108 | 17 | 1.1236364 | 18.876364 |
| [t2](receipts/t2/events.rows) | Helmet 2 Cu | 17.039918520 | 17 | 1.1236364 | 18.876364 |
| [t3](receipts/t3/events.rows) | Chest 17 Fe, then helmet 2 Cu | 17.040166108 | 17 | 1.1236364 | 18.876364 |
| [t4](receipts/t4/events.rows) | Chest 1 Cu | 17.049918521 | 17 | 1.1236364 | 18.876364 |
| [t5](receipts/t5/events.rows) | Chest 1 Au | 16.999918520 | 16 | 1.2436363 | 18.756363 |

* **Across pieces**, the helmet alone crosses 17. The helmet and final iron together do no better on this hit. The additional iron stays on the ledger. Changing which other pieces are equipped can restore its marginal effect. Compare t2 with t3, then t0 with t1. These are paired configurations in separate worlds.
* **On the same piece**, the current shared 32-step budget matters. Iron first leaves no ordinary slot for copper. Copper first buys the same applied defense here, takes chest durability from 614 to 638 and enchantability from 12 to 13, and prevents the 32nd iron step. Gold first increases enchantability to 16, leaves armor below 17 and also blocks the iron step. These ordinary quotes return AT_MAX. Eligible higher-core progress beyond the limit is a separate rule. No step was reversed.
* **For the decision**, a minimum gain based on rounded totals or an isolated piece can suppress a real effect. Requiring immediate damage reduction on the current outfit would make the same chest payment depend on the wearer's helmet. I recommend preserving paid history, reporting the small raw delta and showing the price before confirmation. Whether to offer such a small step remains an owner decision.

### What was measured

`Metalwork` applies the per-material repeat curve (falloff 0.8) and checks for a strict benefit. `EquipmentProgress` caps each piece's bonus at 2, which none reaches. After the server had time to apply `EquipmentSkills` attributes, the observer read the actual armor attribute, integer `getArmorValue()` and floating-point toughness. It called the player's normal damage path once with an unarmed, unspawned zombie as the mob source. No AI timing or arena wave multiplier. All cases have 20 starting HP, no blocking, cooldown, absorption, effects, enchantments, fittings, Defense marks or purchased skills. See [the independent wave trials](../armor-arena-740/) for the mapped method inspection and actual combat.

For this hit, total armor floors to A. The Java damage calculation uses floats. The independent reader checks the following with a 0.0000005 HP tolerance for damage and 0.000002 HP for the remaining health.

```text
effective = min(20, max(A / 5, A - 3 / (2 + 0.8 / 4)))
loss = 3 × (1 - effective / 25)
```

Neither effective-armor bound engages. `incoming` records the original and incoming damage, `pre` and `post` the actual event values and health, and `after` the immediate health and wear. The later stopped save can include natural regeneration. Use it to check custody and history. Each stopped reader checks one expected player, all four distinct original piece IDs, equipment records, paid counts equal to bonus counts and no remaining forced chunk ticket. It publishes no identifiers. The positive menu statuses are 29 for partial core progress, 3 for reforge and 2 for investment. The refusal statuses are 6 for insufficient materials and 14 for the limit.

### Fixture cost and isolation

[Measured costs](costs.csv) use whole-second birth times from GNU stat and filesystem allocation from du, recorded before copying. From fresh profile marker to the actor marker took 127 seconds including cold client launch, then 56–65 seconds with a warm client (median 61). Settlement through the hit took 2–3 seconds. Server shutdown through the verified disk receipt took 5–7 seconds. The intervals sum to 481 seconds, of which 433 were provisioning. This excludes build time, gaps between trials and final client exit. Server profiles occupied 111,280 KiB. The 12 public receipts total 17,913 bytes.

Each world started empty on the same seed. The client rejoined a new server each time. Ports were checked before reuse. Across the six worlds the reader checked 300 single payments, 24 original pieces in their own saves and zero outstanding tickets. All six server launchers and the client exited successfully. The three loopback ports and the private display were released.

## Reproduce or audit

For the offline check, run `python3 -B verify.py` and `python3 -B test_verify.py` here with Python 3.10+. The first searches for the example and recomputes costs, order, armor, cores, toughness, maximum durability, enchantability, the hit and later inventory from the sanitized receipts. The second perturbs independent copies. These checks establish consistency. The private checks of identity, module, distinct saves, authority and live cursor settlement require the game.

For an authorized rerun, use only an isolated export of `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3` with the same locked dependencies and warmed offline caches, Java 21, Minecraft 1.21.1 and NeoForge 21.1.268. Use a private display and unused loopback ports. The original machine used Linux, isolated Xvfb and software GL. See [the arena setup](../armor-arena-740/) for dependencies. Copy `Threshold740.java` into `coppermine/src/main/java/dev/zythis/coppermine/` in the disposable export and the Python scripts here into its root. Run from that root. The rerun helper now checks unresolved profile and marker paths before contact, verifies the scenario number and refuses an existing actor marker. This preflight was tightened **after** measurement. The original `edge_join.py` digest was `33c66bdaecf57afc22553aa2148f6790fa1b6621fc71969de5b52b1d68682fc5`. I checked the revised preflight against the stopped profiles and rejection fixtures. The observer and action sequence are unchanged.

Use the operator's accepted EULA file in `EULA` and local MineClient Bridge 1.1.8+drag1 in `BRIDGE`. Never put the observer in an installation or a production build.

| Input | SHA-256 from this run |
|---|---|
| Observer | `d233ea8b93025291779c4e3cf267f57faa33055209d305e195b00eef0fc7bdd4` |
| Test jar | `d78b0e4dd5d2fd220b92021a541d46fce4545e2ce253233a2c5184bdccec2519` |
| Bridge | `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a` |
| Server config before first boot | `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d` |

Use separate shells for the client, each server and the controller. Use `set -eu`, the private display, `MINECLIENT_BRIDGE_ISOLATED_INPUT=true`, `COPPERMINE_OFFLINE=1` and `P=tools/mcbotty/coppermine_client.py` in each. Keep the new client open between trials and use the locally built digest throughout.

```sh
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease --console=plain -q jar
JAR=build/copper-release/libs/coppermine-0.41.0.jar
DIGEST=$(sha256sum "$JAR" | cut -d' ' -f1)
mkdir -p ".local/play-runtime/$DIGEST"
cp -n "$JAR" ".local/play-runtime/$DIGEST/"
test ! -e runs/qa-client-edge
python3 -B "$P" prepare edge --bridge-jar "$BRIDGE" --user QA_Edge --port 38780
python3 -B "$P" launch edge "$DIGEST" --offline --heap 4G --window 1100x684
```

Repeat with each `n` from 0 through 5 sequentially. The run used the full server defaults generated by this build, with only `playtestEquipmentKit = false` changed under `[playtesting]`. To reproduce the exact file, take the generated `config/coppermine-server.toml` from a separate, freshly started and stopped disposable server of this build, set that line and compare the hash above. `prepare-server` alone does not generate that file. The example below uses the minimal override instead and lets NeoForge fill in the other defaults. Its pre-boot file hash will differ. Verify effective settings before comparing. Reuse ports only after the previous server process exits.

```sh
n=0
DIGEST=$(sha256sum build/copper-release/libs/coppermine-0.41.0.jar | cut -d' ' -f1)
profile=edget$n
server=runs/qa-server-$profile
test ! -e "$server" && test ! -e "receipts/t$n" || exit 1
python3 -B "$P" prepare-server "$profile" --eula-file "$EULA" --port 25780 --rcon-port 25781 --level-type minecraft:flat --seed 740801
test -f "$server/.mcbotty-disposable"
mkdir "$server/edge740"
echo "$n" > "$server/edge740/permission"
test ! -e "$server/config/coppermine-server.toml"
printf '[playtesting]\nplaytestEquipmentKit = false\n' > "$server/config/coppermine-server.toml"
python3 -B "$P" launch-server "$profile" "$DIGEST" --offline --heap 3G
```

Run these controls in order, using the same `n`. On an error stop, check the marker, process ownership, roster and last receipt. Never repeat a mutating step against a partially run fixture. Stop only the owned processes. Use a fresh profile if another attempt is needed.

```sh
n=0  # Match the server shell for this trial.
python3 -B edge_join.py "t$n"
python3 -B edge_close.py "t$n" close
# Wait for the launcher to exit successfully with all dimensions saved.
python3 -B edge_close.py "t$n" disk
```

After the last trial run `python3 -B costs.py` in the original export. Close the test client normally. Verify the server and client ports are free, no profile is open and the private display has stopped. Retain only the sanitized `events.rows`, `saved.json` and cost summary. Leave accounts, UUIDs, worlds, private logs, ports' credentials and the EULA file out of evidence. Discard only the verified disposable export.
