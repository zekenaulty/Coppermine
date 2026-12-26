# Two fresh Expert Hub visits · #446

This is a phased pilot of [the McBotty procedure](../../../tools/mcbotty/expert_hub.md). Both runs used the same game build and independent empty run roots. A controller drove the phases separately as the harness evolved. The final single-command path and its strict two-receipt comparator still need their own unattended run. The two early driver revisions differ, so retain the original receipts and compare their observations directly.

## Reproduction inputs

- Source `faf8c90b5eb44a231a81896c856ff6890c1be552`, Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268, Java 21.0.13.1. Offline game JAR SHA-256 `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa`. The pack and 22 mod lock entries were the same. Use the lock files at that revision.
- MineClient Bridge `d825eb5eac204f25d0fc26a8b4c774247658ac0a` with both reviewed patches. For the offline worker build, used ModDev 2.0.141 with recompilation disabled, NeoForge 21.1.268, local JDK, no toolchain resolver or repository filters. Bridge JAR SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`. Virtual input confined to each process.
- Linux, four CPU quota, 16 GiB, software rendering, two renderer threads, four active JVM processors, tiered compilation capped at level 1. Separate client, dedicated server, three distinct loopback ports per pair and separate logs. Same pinned build and warm Gradle dependencies. No saved world was copied, imported or cached.
- Seed 263, Hub void generator, Survival, offline QA_Alpha. Both servers generated on Normal without a player, queued Expert, stopped and reopened. No player, stats, advancement, personal or party records, owned home or prior starter. The Expert profile and quest bundle were checked before first admission. For A the initial generation used view/simulation 8/6 and default WorldEdit. B used 3/3 and permission level 2 throughout. Both used 3/3, level 2, no operator, no playtest equipment, no open Proving Ground and identical parsed Coppermine settings at admission.

## Observations

At first admission both players had the expected offline identity, personal FTB team, position (0.5, 64, 31.5), journal and workshop manual only, no XP or equipped Curios, one charted chunk, no discoveries, home or starter membership. Wilds had reserved one plot in both worlds. The login records matched except for the world clock. For both trials RCON positioned and aimed the actor and requested normal saves. Empty-hand gate use and the shift-click transfer went through the client. These are setup-assisted interaction and persistence checks. No item or team was granted by the controller.

A timed out at the Ocean gate. A second use at an explicitly reduced four ticks per second succeeded. The controller restored 20 before measuring the landing. B succeeded on the first attempt at 20. The first address was consumed on timeout. This pair cannot establish why the retry worked.

## Cost on this worker

Wall seconds, rounded. Phases overlapped, so do not add columns to predict turnaround. The title proxy spans opening the client log to the first Overworld pipeline log, before a connection. The operator left the clients at menus while waiting on other phases. Manual pauses and review time are excluded from timed phases. These are two observations, insufficient for percentile or cache savings estimates.

| Stage | A | B |
| --- | ---: | ---: |
| Stage private run folders | 0.12 | 0.16 |
| Generate and request Expert | 363 | 474 |
| Stop and inspect empty world | 17 | 9 |
| Reopen and check Expert | 428 | 375 |
| Client startup proxy | 799 | 901 |
| Initial connection attempts | 2 | 2 |
| First login, including retry | 172 | 204 + 4 settle |
| Gate, stock, transfer and readback | 112 + 64 + 41 | 127 |
| Restart after transfer | 423 | 373 |
| Connection attempts on restart | 6 | 2 |
| Reconnect and recheck | 161 + 232 | 126 |
| Return and revisit | 74 | 38 + 26 |
| Check and remove both marked roots | 3.0 | 1.7 |
| Server logical bytes before cleanup | 39,580,783 | 31,476,960 |
| Client logical bytes before cleanup | 10,497,700 | 10,384,345 |
| Total allocated file bytes | 52,195,328 | 43,978,752 |

Both actors returned from Ocean to the Hub through the gate, then used the Ocean gate again. The persisted owner, single starter membership, team, assigned address and clear landing matched within each world. Exactly 26 expected starter stacks on arrival included one bucket in barrel slot 19. One shift-click moved it to inventory slot 8. The same 25 other stacks and one player bucket were present both immediately after reconnect and on revisit. The first save added only the generated empty `chapter_groups.snbt` to the Expert quest tree. The separately checked [read-only preview](https://github.com/zekenaulty/Coppermine/issues/448#issuecomment-8083646972) on A ran between stop and restart.

### Interpretation

One earlier calibration server hit its watchdog during a forced flush and was retired separately. It is excluded. Normal `save-all` plus server block queries and a clean stop allowed independent validation after restart. The two counted attempts include connection retries. Client clock reads during B’s first login and a dimension change were retried after confirming the session. Some menu clicks timed out at the bridge after taking effect. The operator reconciled the screen and server roster before continuing. No stock transfer was repeated.

The two client logins contended with other JVM startups on this worker. For A's final successful connection the operator temporarily paused B at its disconnected menu. During B's reconnect the next unrelated QA client was briefly paused before reaching its title screen. These are resource interventions. Timings include work by overlapping processes and occasional explicit JVM garbage collection. Prefer sequential proofs on a worker this size. Reuse a verified build and locked dependencies first. The cost here was startup and login, while private directory setup was under a second. No cold dependency download, snapshot, restore, cross-machine replay, human progression or industrial fixture performance was measured.

For each pair, every server launch reported all dimensions saved and all four Gradle launches succeeded. The controller checked process ownership, marker and directory identities and required all three loopback ports to reject connections before removing only that pair's two QA roots. Both paths were verified absent. The local reports and logs stayed outside those paths. Logical file bytes exclude directory entries and shared dependencies. Raw local receipts contain environment details and are excluded from version control.

Both clients acknowledged explicit input release before close. Both bridge shutdown hooks later warned that their additional release attempt timed out. The clients used isolated virtual input. No listener or live game process remained.
