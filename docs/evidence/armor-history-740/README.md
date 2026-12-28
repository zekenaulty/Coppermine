# What an armor payment above 32 buys

**Keep the paid and credited ledgers separate.** A real bench accepted 36 paid steps on one chestplate. Only 32 steps added ordinary stats. Three diamond payments bought a future core, without adding diamond durability or armor. The same payment history and item identities survived two full server restarts.

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8143066388) · [Source audit](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8139217239) · [First live results](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8143302777) · [Earlier arena trials](../armor-arena-740/) · [Fractional armor threshold](../armor-threshold-740/)

## The paired comparison

These are single clockwork chestplates. All started at rank 0 without wear, fittings or enchantments. At a Project Table with a Toolmaking Module, Shift-apply each exact loose offer in order.

| Material | Items offered and spent | Steps bought | Cumulative ordinary steps | Maximum durability |
|---|---:|---:|---:|---:|
| Tin | 35 | 10 | 10 | 409 |
| Zinc | 35 | 10 | 20 | 463 |
| Brass | 29 | 9 | 29 | 532 |
| Iron | 5 | 3 | 32 | 605 |

This is the common, reachable baseline for six of the seven [fixtures](receipts/items/). The table prices a step after `p` prior payments of that metal at ceil(1 + p/2) loose units. Every payment above this baseline meets an existing core prerequisite. The paid counts include those payments. Ordinary `Units` stays 32.

| Fixture | Further payment and change | Paid steps after boot A → B | Rank 0 → rank 2 → rank 4 core |
|---|---|---:|---|
| [unpaid](receipts/items/unpaid.snbt) | None above the 32 ordinary steps | 32 → 32 | Copper → copper → copper |
| [iron](receipts/items/iron.snbt) | 1 iron block, 6 ingots back, 3 spent | 33 → 33 | Copper → iron → iron |
| [steel](receipts/items/steel.snbt) | 8 steel ingots, four steps, none back | 36 → 36 | Copper → steel → steel |
| [prepaid](receipts/items/prepaid.snbt) | 1 diamond block, 4 diamonds back, 5 spent | 35 → 35 | Copper → copper → diamond |
| [direct](receipts/items/direct.snbt) | At rank 4 only, spend 1, 2 and 2 loose diamonds | 32 → 35 | Copper → copper → diamond |
| [both](receipts/items/both.snbt) | Iron and diamond blocks, as above | 36 → 36 | Copper → iron → diamond |
| [legacy](receipts/items/legacy.snbt) | Synthetic first iron, then the iron route below | 33 → 33 | Copper → iron → iron |

The first six histories need no direct edits to payment data. The test supplies fresh equipment, a station and stock. It drives single and Shift actions through the server's actual menu, checks delivery, exact change and stale replay, and stows each original piece in its own slot. It injects 64 then 192 Travel XP via `EquipmentProgress.experience` on boot B. In normal play `ExplorationSkill.travel` can award one Travel XP per qualifying new chunk to worn pieces. The run excludes acquisition, travel time and manual client input. It does not measure any new rules or pack changes.

The seventh case reuses the synthetic old format from [the existing regression](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/testmod/java/dev/zythis/coppermine/MetalworkGameTests.java#L111-L124). One generic iron payment was inserted before any bench action. Migration from a real pre-ledger release remains untested. Tin, zinc and brass then use the same offers. Two ordinary iron steps cost four instead of five ingots, followed by the same iron block. This is the only direct ledger edit. The injected payment is excluded from observed spend.

### Stat and payment checks

* `unpaid` remains eligible for a fourth iron payment at rank 4 despite all 32 ordinary steps being filled. Its next quote consumes 3 iron and promotes immediately. The other tier-one choices are also available on this item.
* `iron` has 4 paid iron, 3 credited. Before rank 2, `Metalwork.candidate` is still true for iron. That flag alone would overstate eligibility. The remaining amount is zero. The actual quote already refuses the next payment (AT_MAX). Steel and bronze are also refused. `steel` shows the reverse lockout despite its three ordinary iron steps.
* `prepaid` has its three diamond steps at rank 0. It can still buy iron at rank 2. At rank 4 the prepaid diamond activates for free. `direct` only buys diamond after reaching rank 4 and jumps directly from copper on the third payment. `both` first earns iron at rank 2 and then diamond at rank 4. All three end with toughness 0.8. Their paid histories must still be retained individually.
* No fourth diamond charge applies to a fully paid diamond core. All seven items can still prepay a higher netherite core at rank 4. No netherite was purchased. A complete Shift payment can retain the **first** step's progress status. The actual resulting ledger and next quote show what remains.

| Measured value | Six fresh histories | Synthetic legacy |
|---|---|---|
| Generic count / typed count | 0 / 32 | 1 / 31 |
| Iron offset / typed iron | absent / 3 | 1 / 2 |
| Maximum durability at ranks 0, 2, 4 | 605, 629, 653 | 615, 639, 663 |
| Armor bonus at ranks 0, 2, 4 | 0.61, 0.71, 0.81 | 0.54, 0.64, 0.74 |
| Enchantability | 30 | 30 |

For the six fresh records iron contributes 0.25 × (1 + 0.8 + 0.64). The synthetic one preserves a generic 0.18 plus 0.25 × (0.8 + 0.64). It keeps the 40-point legacy durability bonus. Active core tier adds 0, 0.4 or 0.8 toughness separately. Rebuilding `MetalBonuses` from `Investments` would silently credit payments that only bought core progress. Future eligibility and pricing are Zeke's decision.

## Use the seven-item fixture

The entire [item directory](receipts/items/) is 3,008 bytes. These are the rank-zero item records from boot A, before training. They retain the game-generated gear IDs and NBT types. None is a player identifier. No personal inventory, world or client data is needed. For a future isolated migration test load one in memory with the test server's registry access. Keep the input bytes unchanged and never put duplicate copies into a live inventory.

```java
var tag = TagParser.parseTag(Files.readString(file));
var restored = ItemStack.parse(level.registryAccess(), tag).orElseThrow();
```

On the producer build, compare `restored.save(level.registryAccess())` with the tag **before** calling any method that may assign identity, promote or refresh capacity. See `History740.snapshot` for the original reload comparison. For migration, compare the observed old fields, derived stats, refusals and legal next prices before exercising any approved new step. These fixtures do not establish cross-version compatibility.

### Audit without a running game

Run `python3 -B verify.py` and `python3 -B test_verify.py` in this directory with Python 3.10+. Both passed normally and with `-O`. Nineteen altered histories were refused. The verifier recomputes the expected prices, components, effective stats and quote pairs. It checks each rank-zero SNBT fixture against the expected typed encoding and each stopped JSON file against the exact canonical writer output. Only the Java reload checks compare full typed tags in game. It checks consistency of the recorded data. The live process, stale-action, no-drop and cursor checks require a rerun.

* [Boot A](receipts/A.rows) settled 34 actions. [Boot B](receipts/B.rows) checked the original item tags and repeated all rank-zero readings. It trained the items and settled three single diamond actions. [Boot C](receipts/C.rows) only rechecked the final gear and quotes. The 37 actions settled 239 actual steps, excluding the one synthetic credit.
* Each `pay` row records action number, case, offered item, count, bulk flag, underlying material, previous and new paid counts, menu status, loose cost, loose change, ordinary units and capacity. `bag` counts iron and diamond change. Totals across all actions were 245 tin, 245 zinc, 203 brass and 8 steel offered and consumed. Iron was 61 offered, 43 spent and 18 returned. Diamond was 23 offered, 15 spent and 8 returned. All figures are loose equivalents.
* A `state` row gives stage, case, XP, rank, core, tier, ordinary units, generic count, typed durability, capacity, enchantability, armor bonus, toughness, wear and fitted slots. Each `next` row gives stage, case, metal, paid count, formula price, candidate flag, single status and detail, actual single and bulk consumption, and bulk step gain. Each quote uses 64 loose items, a module and a fresh read. A rejected price consumes zero. Status 2 means invest, 3 reforge, 14 at limit, 29 core payments remaining and 30 awaiting rank.
* [A](receipts/A.json), [B](receipts/B.json) and [C](receipts/C.json) preserve the seven item records and money totals read from stopped saves. Each inspection required the expected player alone, released session lock, a complete inventory census and zero forced tickets. B and C match byte for byte. Live reads of the same items checked complete component equality before training and on the final start. All 35 single/bulk quote pairs matched across each restart.

The pinned producer is [`3bfac62f`](https://github.com/zekenaulty/Coppermine/tree/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3), the same build as the prior measurements. Key sources are `EquipmentProgress` for rank, promotion and maximum durability, `Metalwork` for admission and stats, and `ToolmakingMenu` for payment and batch handling. The later [quote](https://github.com/zekenaulty/Coppermine/pull/754) and [capacity](https://github.com/zekenaulty/Coppermine/pull/758) changes to the menu are outside this measurement. See the [native input evidence](../armor-change-740/native/) separately.

## Reproduce the history on a disposable server

For an authorized rerun, use only an isolated export of `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3` with the same locked dependencies and warmed offline caches, Java 21, Minecraft 1.21.1 and NeoForge 21.1.268. Use a private display and unused loopback ports. The original machine used Linux, isolated Xvfb and software GL. See [the arena setup](../armor-arena-740/) for dependencies. Copy `History740.java` into `coppermine/src/main/java/dev/zythis/coppermine/` in the disposable export and the Python scripts here into its root. Run from that root. Do not copy the existing receipts into the export. Use the operator's accepted EULA file in `EULA` and local MineClient Bridge 1.1.8+drag1 in `BRIDGE`. Never put the observer in an installation or a production build.

| Input | SHA-256 from this run |
|---|---|
| Observer | `761a37172143a2a0471e500296ae94062dd50e3403967a60b95ad053e868de18` |
| Test jar | `d2e6d7d239e9c427ec1cb4099577d7db99f34cbbe5eab1bda5507776f00859bb` |
| Bridge | `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a` |
| Server config before first boot | `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d` |

Use separate shells for the client, each server and the controller. Use `set -eu`, the private display, `MINECLIENT_BRIDGE_ISOLATED_INPUT=true`, `COPPERMINE_OFFLINE=1` and `P=tools/mcbotty/coppermine_client.py` in each. Keep the new client open between boots and use the locally built digest throughout.

```sh
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease --console=plain -q jar
JAR=build/copper-release/libs/coppermine-0.41.0.jar
DIGEST=$(sha256sum "$JAR" | cut -d' ' -f1)
mkdir -p ".local/play-runtime/$DIGEST"
cp -n "$JAR" ".local/play-runtime/$DIGEST/"
test ! -e runs/qa-client-history
python3 -B "$P" prepare history --bridge-jar "$BRIDGE" --user QA_History --port 38790
python3 -B "$P" launch history "$DIGEST" --offline --heap 4G --window 1100x684
```

Prepare the single new server once. The original run used the full default configuration generated by that build with only `playtestEquipmentKit = false` under `[playtesting]` changed. For an exact file, generate it on a separate fresh disposable server, stop and edit the one setting, then check the hash above. The minimal file below lets NeoForge fill in defaults on first boot. Its initial hash will differ. Verify the effective settings.

```sh
server=runs/qa-server-history
test ! -e "$server" && test ! -e receipts || exit 1
python3 -B "$P" prepare-server history --eula-file "$EULA" --port 25790 --rcon-port 25791 --level-type minecraft:flat --seed 740819
test -f "$server/.mcbotty-disposable"
mkdir "$server/history740"
test ! -e "$server/config/coppermine-server.toml"
printf '[playtesting]\nplaytestEquipmentKit = false\n' > "$server/config/coppermine-server.toml"
```

For each phase A, B and C in order, run this in the server shell. Check both ports are free, the previous process has exited cleanly and its stopped inspection succeeded before advancing. Keep the original world, actor and evidence folder across boots.

```sh
phase=A
server=runs/qa-server-history
test -f "$server/.mcbotty-disposable"
test ! -e "$server/history740/$phase.started"
DIGEST=$(sha256sum build/copper-release/libs/coppermine-0.41.0.jar | cut -d' ' -f1)
echo "$phase" > "$server/history740/permission"
python3 -B "$P" launch-server history "$DIGEST" --offline --heap 3G
```

Use the matching phase in the control shell. The live script connects, runs the one guarded command, disconnects, saves and requests shutdown. On failure stop and inspect the receipts and processes. Never repeat a partially executed command.

```sh
phase=A
python3 -B history_live.py "$phase"
# Check the launcher exited successfully and logged all dimensions saved.
python3 -B history_disk.py "$phase"
```

After C, close the QA client normally, check the ports are free and release the private display. In the disposable export run the following to preserve the boot-A fixtures under the same names.

```sh
mkdir receipts/items
for f in runs/qa-server-history/history740/zero-*.snbt
do
    cp "$f" "receipts/items/${f##*/zero-}"
done
python3 -B verify.py
python3 -B test_verify.py
```

The server marker to final stopped receipt took 297 seconds including client startup, two restarts and inspection gaps, using whole-second file birth times. First setup took 134 seconds. The final server folder used 22,308 KiB from `du -sk`. Build time and final client shutdown are separate. Keep only verified, privacy-checked item records and summarized receipts. Leave the actor marker, logs, world, credentials and private client evidence out of the bundle. Discard only the verified disposable export.
