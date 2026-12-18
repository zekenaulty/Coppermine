---
name: copperline-verify
description: Verifies a Copperline change headlessly and reports the evidence. Covers compiling, focused and full NeoForge GameTests, the Python authoring tests, quest output checks and the CI run. Use when building or testing Copperline code or data, triaging a GameTest failure, or preparing a pull request's test evidence. Client-only behaviour belongs to copperline-playtest.
---

# Verify a Copperline change

A headless run proves server-side behaviour: transactions, recipes, saves, quests and blocked paths. It can't show you screens, models, controls or how something feels. Report those as unverified, or hand them to [copperline-playtest](../copperline-playtest/SKILL.md).

## Setup

- **Java 21, set explicitly.** On the owner's workstation the default `java` is newer: use `JAVA_HOME="C:/Program Files/Java/jdk-21"` (Git Bash) or `$env:JAVA_HOME = "$env:ProgramFiles\Java\jdk-21"` (PowerShell). CI uses Temurin 21 on Ubuntu.
- **Use the test cache, offline.** Run from the checkout root with `--offline --project-cache-dir .gradle/copper-tests`, so test builds stay out of the play and release builds' way.
- **A new worktree needs the mod jars.** First copy `.local/mod-cache/demo` and `.local/mod-cache/guidance` from an existing checkout. Otherwise the first build downloads every pinned jar and can stall for minutes. `scripts/guidance.py` checks each cached jar's SHA-256 against `demo/mods.lock.json`, so copying is safe.

## Pick the smallest check that proves the claim

| Claim | Command (Git Bash; prefix the `JAVA_HOME` above) |
| --- | --- |
| Java compiles (main and test sources) | `./gradlew.bat --offline --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests compileJava --console=plain -q` |
| Behaviour in one area | Same flags plus `runGameTestServer -PgameTests=word,word` |
| A shared class, data format, quest count or anything about to merge | The full suite: `runGameTestServer` with no filter |
| Quest chapters, journal or shop | `py -3 scripts/quests.py check` (procedure in [copperline-quests](../copperline-quests/SKILL.md)) |
| Python authoring scripts | `python -m unittest discover -s scripts -p '*test.py'`, with `scripts/underworks/requirements.txt` installed. On the owner's workstation only `python` has those packages; under `py -3` the village tests fail to import `nbtlib`. |
| A release package | `scripts/guidance.py build` and then `scripts/check_demo_export.py`, as in the [engineering runbook](../../../docs/handoff/engineering.md) |

**How the focused filter matches.** `-PgameTests` keeps only tests whose lowercased method name or batch name contains one of the words. Class names don't count, so `shotgun` misses tests named `pelletsLand…`. Check the `Running test batch '…' (N tests)` lines. A filter that matches nothing runs nothing, and that is not a pass. The filter lives in `demo/src/testmixin/java/dev/mycraft/copperline/testmixin/GameTestServerMixin.java`.

**Timing.** The full suite takes about five minutes locally and grows with every feature. Run it in the background and keep working elsewhere.

## Read the result

- **Trust only the summary line:** `All N required tests passed` or `N required tests failed`.
- **Failures:** each is a `LogTestReporter` line with the lowercased method name and the assertion message.
- **Crashes:** `Game test server crashed` also exits non-zero but lists no failures. Read the first exception in the log, not the last.
- **Flaky tests:** rerun a suspected flake on its own, and report the flake and the rerun separately. A known example is the monster arena's "Waiting for native arena entity chunks" timeout.
- **Baseline:** main was green on December 17, 2026. On a branch, any failure is a regression from the branch until shown otherwise. Fix the code, or fix a pinned expectation the change intentionally moved, and say which.

## Clean up after every run

A GameTest run re-stages the quest files and rewrites about 130 generated files with LF endings. Commit anything you meant to change first, then restore:

```bash
git checkout -- demo/overrides/config/ftbquests demo/src/main/resources/data/mycraft/advancement demo/src/main/resources/data/mycraft/copperline/journal.json
```

## Concurrency

- Allow one Gradle run per checkout.
- Don't compile, switch branches or edit sources in that checkout while a run is going. Parallel work belongs in a separate git worktree.
- The game directory `runs/demo-gametest` belongs to the active run.

## CI

[`.github/workflows/copperline-gametest.yml`](../../../.github/workflows/copperline-gametest.yml) runs the full suite on every pull request.

- Treat it as independent evidence, and wait for it before merging when it's present.
- It downloads dependencies itself, with no `--offline`, so a network or cache failure there isn't a test failure. Read its uploaded `copperline-gametest-logs` artifact before calling the result red.

## Report what you proved

Name these:

- the exact command and commit;
- `N passed / M failed`, with each failing test and the reason;
- what you changed in response;
- what you didn't run, for example the client, a dedicated server or a played save.

Keep implemented, tested, merged and released distinct.

## Writing or fixing GameTests

Read [references/gametest-pitfalls.md](references/gametest-pitfalls.md) before writing a test that uses a fake player, menus, explosions, pets, dropped items, cooldowns, quest counts or dimensions.
