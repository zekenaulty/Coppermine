# Two fresh Expert Hub visits (#446)

Run only in a private Linux worker checkout with an authorized disposable QA display, operator-accepted EULA file, JDK 21, Python 3.11+, lsof and the [reviewed, patched bridge](README.md). Give each worker its own checkout, build tree, Gradle home, run roots, ports and private evidence. Use the normal offline pack preparation first. No default instances, shared installations or played saves.

Build one pinned revision with McBotty. Keep the build log and leave that build tree, launch checkout and JDK unchanged for both runs. The single McBotty build record binds a 12-character commit prefix and full JAR digest to the staged files and build-tree HEAD. This assumes a trusted checkout and build log. Substitute the printed 64-character digest for DIGEST. The evidence paths must be new directories outside the run roots.

```sh
python3 tools/mcbotty/coppermine_client.py build REVISION --offline > "$PRIVATE/build.log" || exit 1
tail -1 "$PRIVATE/build.log"
for attempt in one two
do
    python3 tools/mcbotty/scenarios/expert_hub.py DIGEST \
        --build-log "$PRIVATE/build.log" --bridge-jar "$BRIDGE" --eula-file "$EULA" --evidence "$PRIVATE/$attempt" || exit 1
done
python3 tools/mcbotty/scenarios/expert_hub.py --compare "$PRIVATE/one/report.json" "$PRIVATE/two/report.json"
```

The pilot stages the two McBotty folders privately and claims each final name exclusively. Linux allocates three distinct available loopback ports. There is a gap before Java binds. A collision or unproven owner fails the attempt. Use fresh names and ports on retry. Use only trusted, worker-owned paths and one controller per checkout. The marker and path checks do not protect against a malicious process with the same account.

- **Generated** — Hub seed 263 begins on Normal. No scout joins. Confirm the Expert request, stop, inspect absent records and reopen for Expert's startup recipe verification, profile history and FTB quest bundle. The supported start is the first admission under Expert. There is no claim about Expert terrain generation.
- **Operator setup** — disable the playtest equipment kit and unrestricted Proving Ground access, restrict WorldEdit to permission level two, and set view and simulation distances to three. RCON positions and aims the player near the two gates and the barrel. It also reads server state and requests ordinary saves. No injected item, operator grant, mode switch or synthetic team.
- **Player actions** — use an empty hand on the Ocean gate, open the barrel and shift-click its single bucket. Disconnect, stop, reopen and join. Use the return gate and revisit Ocean. Verify the same owner, assigned address, safe landing, roster, inventory and unrefilled barrel. This measures fixture creation and persistence. It does not test navigation, industrial progression, other team topologies or loot affordability.

The default requires success at the normal rate. With `--slow-retry`, the exact village timeout message permits one more player use after an operator tick-rate change from 20 to 4. The generator has a 1,200-tick deadline. The controller requests 20 again in a finally block before testing the landing. A timeout can consume an Ocean address. Expect X 4096 on first success and 8192 after that retry. The report records both attempts. A different route between runs is displayed explicitly. The owner and assigned address must persist within each run. Background Wilds reservations can advance the fourth counter independently of player progress.

On a four-core 16 GiB worker, run one server and one rendering client at a time. A title screen still competes for CPU. A bridge timeout can arrive *after* Minecraft has accepted a menu click. When a connection or disconnection click is ambiguous, check the client state and server roster before continuing. Never replay a stock transfer on timeout.

Keep the reports, action receipts, logs and any frames private. The reports record build and input hashes, timings in seconds, logical and allocated file bytes before cleanup, player and home evidence, process exits and cleanup. Compare semantic results across runs. Ticks, wall times, temporary paths, level identities and file bytes may vary. Attribute client and server startup separately, including retries. No snapshot service or world cache is involved.

Stop only an identified QA process. On failure, the controller attempts input release and normal shutdown where ownership can be confirmed. Uncertain or interrupted runs remain quarantined. Check the stage log, PID, working directory, marked directory identities, ports and world lock before retiring a failed run. Never use a failed run for a baseline or reset preview. Do not repeat prepare on an existing name.
