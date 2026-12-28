# Can a break receipt identify a gift after pickup?

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8138070139) · [Transfer decision](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8136857848) · [Removal controls](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8137393541)

A loose entity can disappear into another stack before anyone touches it. Even with the same pickup events, one player can receive one unit or none. Treat a break ticket as evidence of the attempt, source host, quantity and observed disposition at that instant. Keep the ticket separate from plain stack identity. It cannot certify a final recipient or authorize a replacement.

## Read the comparison

Run `python3 -B verify.py` here with Python 3.11+. It reads eight sanitized files and checks the ordered operations, events, stock, ground counts, sentinel, team count, ticket release and saved clocks. An optional directory argument selects another run. No Minecraft installation is needed. The comparison checks internal consistency. Process exits, private identifiers and the actual save contents were checked during QA, outside the public receipts.

One new flat loopback world, two successive non-op Survival clients on different personal FTB teams, four separate dedicated server launches. Each row in `receipts/*.rows` gives the step, game time, current player's stage count, nearby loose stage count and operation facts. `-1` means no Post observation. Each `.saved` reports a stopped read of both known inventories (only the maker exists at A), the fixture chunk (50,20), its separate entity records and level state. Names like `merge-drop` stand for private UUID comparisons. Ticks vary with startup.

| Stop | Maker | Recipient | Plain stages on ground | What changed |
| --- | ---: | ---: | --- | --- |
| A | 2 | 0 | 63 + 3 + 2 | The 63 gift kept its thrower. A tossed one merged with two from mining. The mined entity survived with three, no thrower and no pickup target. The donor identity disappeared. |
| B | 2 | 64 | 3 + 1 | Recipient collected 63, took one of a pair and had no room on retry. The remaining one kept the pair's identity. |
| C | 2 | 68 | 0 | Removing a known stone filler stack made room for one. Automatic contact added the merged three into that same slot. Saved stacks were 64 and 4. |
| D | 2 | 68 | 0 | Rejoined on a fresh server process and checked again, with no new transfer. |

**Accounting.** A used a real crafting result quick-move with supplied ingredients for 64 stages. Four new test conduits each had two stages directly fitted by the probe, adding eight. Each host was mined via `ServerPlayerGameMode.destroyBlock` while a local recovery was pending. Both confirmation attempts after each removal returned STALE. Two hosts released pairs. One injected join veto left two unaccounted for in the checked area. A second veto first copied two into the maker's bag. Both denied joins produced no live stage entity. The 70 observed out of 72 from A onward include the redirected pair. This rules out a blind refund even when the original entity never joins. It says nothing about other chunks or external handlers.

**Receipt.** B's limited and full contacts each emitted one Pre and zero Post. Only the first changed the inventory (63 → 64) and entity (2 → 1). The second preserved the serialized inventory and single remainder. The complete contacts for 63, 1 and 3 each emitted one Pre and one Post with the expected original count and zero left. The final 68 is evidence of aggregate receipt in this bounded setup. Individual source units inside the four are indistinguishable.

**Code path.** At [a0191ba1](https://github.com/zekenaulty/Coppermine/commit/a0191ba12ec4419e7232e5850d8585dcb467da92), `CopperlineConduitBlock.onRemove` calls `CopperlineConduitEntity.releaseHardware`, which clears the host before `ConduitHardware.drop` calls `Block.popResource`. On the mapped 1.21.1 / NeoForge 21.1.268 path, check `ItemEntity.tryToMerge` (target equality), `ItemEntity.playerTouch` and `Inventory.add(int, ItemStack)`. The add loop can place one, retry with the remainder, make no further progress and return false. This skips Post. A pickup listener counting only Post would miss that unit. Check the actual slot delta and surviving entity after callbacks and again on disk. A chunk's LastUpdate can predate a pickup in the separate entity store (B, 1322 vs 2977). It is no transaction clock.

For any future protected return, record intent and source revision, independently confirm the destination and remainder, and hold conflicting or missing evidence for reconciliation. Do not retry, reissue or bind gifts to crafters. No durable journal, purchases, payment UI, crash, concurrent actors, natural progression or unrestricted world scan were exercised here.

## Repeat only in fresh, authorized disposable QA

Measured with Coppermine 0.41.0, default recipe configuration, Java 21.0.13.1, Python 3.12.14, Linux with lsof, a private X display and offline warmed dependencies. Start in a checkout containing this evidence. Set CACHE to a matching disposable mod cache, BRIDGE to the 1.1.8+drag1 JAR (SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`) and EULA to the operator's existing acceptance. Use absolute paths. Verify that 25678, 25679, 38678 and 38679 are free and that the display and new folder belong only to this job. Never use a played save, shared profile or installed game. Keep the QA overlay out of shipped source.

```bash
set -euo pipefail
umask 077
proof="$PWD/docs/evidence/conduit-pickup-638"
fresh=$(mktemp -d)
git archive a0191ba12ec4419e7232e5850d8585dcb467da92 -- . ':!art-and-assets' ':!docs/evidence' | tar xf - -C "$fresh"
cd "$fresh"
export COPPERMINE_OFFLINE=1 MINECLIENT_BRIDGE_ISOLATED_INPUT=true LIBGL_ALWAYS_SOFTWARE=1
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
mkdir .local
cp -R "$CACHE" .local/mod-cache
cp "$proof/PickupTrial.java" coppermine/src/main/java/dev/zythis/coppermine/
cp "$proof"/pickup-{live,disk}.py .
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease --console=plain -q jar
jar=build/copper-release/libs/coppermine-0.41.0.jar
sha=$(sha256sum "$jar" | cut -d' ' -f1)
echo "$sha"
mkdir -p ".local/play-runtime/$sha"
cp "$jar" ".local/play-runtime/$sha/"
P=tools/mcbotty/coppermine_client.py
python3 -B "$P" prepare smith --bridge-jar "$BRIDGE" --user QA_Smith --port 38678
python3 -B "$P" prepare pal --bridge-jar "$BRIDGE" --user QA_Pal --port 38679
python3 -B "$P" prepare-server pickup --eula-file "$EULA" --port 25678 --rcon-port 25679 --level-type minecraft:flat --seed 638723
mkdir runs/qa-server-pickup/pickup-638
touch runs/qa-server-pickup/pickup-638/permission
```

The measured probe source SHA-256 was `8c4d96b24245f698321bc61823a02cd0ebfacc00a0dbf83e9a729617dc2583b6`, QA JAR `a7c8c1ccf94bdf56de69c6b928360b47811292ee7ef802aa73d3818fe1081a35`. Use the locally built digest for both launches. Verify both bridge configs bind only to loopback. Retain private console logs outside the repository.

1. For A, launch `python3 -B "$P" launch smith "$sha" --offline --heap 4G --window 1100x684`. Use `pal` in place of `smith` for B. Leave pal on the disconnect screen between B, C and D. No other players.
2. For each phase A through D in order, start `python3 -B "$P" launch-server pickup "$sha" --offline --heap 3G` in the same fresh directory with the same environment. While the client and server are running, use `python3 -B -u pickup-live.py A` (substitute the phase letter). This joins via the bridge, checks loopback listener ownership, stages positions, runs each console action once, removes the force ticket, requests an ordinary save and stops the server. Keep the server and client consoles separate from the driver.
3. Wait for driver success, all dimensions saved and server process exit 0, then run `python3 -B pickup-disk.py A` for that phase with the world stopped. It checks the session lock, marker, personal teams, inventories, fixture chunk, entity identities, paper control, saved clocks and empty forced list. Quit smith through the menus after A and wait for exit before launching pal. After D quit pal and run `python3 -B "$proof/verify.py" receipts`. Use all three checks together. The driver and disk reader alone do not assert the entire sequence and event pattern.
4. On failure stop the experiment. Never replay a step. Release any remaining fixture ticket through the verified loopback console and stop cleanly. Check ports, processes and markers before discarding only this job's files and private display. Keep only validated `.rows` and `.saved` files. Never publish player IDs, bridge traces, configs, credentials or raw logs.

The fixture uses a stone floor, peaceful difficulty, no random ticks or mob spawning, teleports, a loaded chunk, stationary delayed items and a paper sentinel. The first four pickup checks move the item to the actor and call native `playerTouch` explicitly. The last moves the actor above the merged stack and clears its pickup delay for normal ticking. B fills vacant slots with stone. C clears only a marked filler. The logs reported 126, 128, 73 and 67 seconds for the four server tasks, including time waiting for joins and actions. Fresh working files occupied about 422 MiB after D, excluding shared caches and private console logs. Both clients and all servers exited cleanly. The isolated display, profiles, world, private logs and build were removed after comparing the retained receipts.
