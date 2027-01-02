---
name: copperline-verify
description: Verifies a Copperline change and reports the evidence. Covers GitHub Actions GameTests, CI logs and retries, local builds and exceptions, quest output, Python checks and whether a fixture skips a required step or tests reject valid behavior. Use when building or testing Copperline code or data, triaging a GameTest failure or reviewing pull request evidence. Client-only behavior belongs to copperline-playtest.
---

# Verify a Copperline change

A headless run proves server-side behaviour: transactions, recipes, saves, quests and blocked paths. It can't show you screens, models, controls or how something feels. Report those as unverified, or hand them to [copperline-playtest](../copperline-playtest/SKILL.md).

Use the [balancing guidance](../../../AGENTS.md#balance-recipes-and-machines) to choose profile baselines and live measurements for recipes, machines and progression.

For generator checks, client-only inputs, uncovered suites and release rehearsal see [the verification map](../../../docs/capabilities/verification.md) and [upgrade checklist](../../../docs/capabilities/README.md#rehearse-a-minecraft-and-neoforge-upgrade).

## CI runs the tests

This is owner policy, set on issue #262 (December 18, 2026):

- **GitHub Actions is the default place to run automated tests.** That covers the unit, regression and NeoForge GameTests.
- **Don't run the test suites locally as a matter of routine.** Push an isolated branch, open the pull request, and use the CI result and job logs. Fix failures and rerun them remotely.
- **Focused isolated checks** follow the [standard engineering authorization](../../../AGENTS.md#standard-engineering-authorization). Keep automated suites in CI by default. For a local GameTest run or another local suite, give a reason or cite owner approval. Valid reasons include CI being down, or a harness CI can't run, such as the Underworks studio trial. State the reason on the pull request.
- **Local graphical playtesting is a separate thing** and stays local; see [copperline-playtest](../copperline-playtest/SKILL.md).

[`.github/workflows/copperline-gametest.yml`](../../../.github/workflows/copperline-gametest.yml) runs the full GameTest suite on Temurin 21 on Ubuntu for every pull request and every push to main. [Offline authoring](../../../docs/content-authoring.md#verify-a-rebuild) follows the server run. Check the pinned wheel install, client prerequisites, skipped suites, generator matches, ordered receipts and standalone readbacks before reporting success.

### The loop

1. **Compile locally before you push.** Compiling is a build, not a test run, and it catches most mistakes in seconds (setup below).
2. **Push and open the pull request.** CI starts on its own. Keep working on something else meanwhile.
3. **Check the result:** `gh pr checks N`. The job fails unless its log holds `All N required tests passed`.
4. **Read a red run's log before you change anything:** `gh run view RUN --log-failed`, or download the artifact with `gh run download RUN -n coppermine-gametest-logs`.
   - Each failure is a `LogTestReporter` line with the lowercased method name and the assertion message.
   - A crash (`Game test server crashed`) lists no failures. Read the first exception in the log, not the last.
   - CI downloads dependencies itself, with no `--offline`, so a network or cache failure there isn't a test failure.
5. **Fix and push again, or rerun a flake:** `gh run rerun RUN --failed`.
   - Report the flake and the rerun separately.
   - #275 tracks three known flakes: the diamond solar focus beam cost, the belt workshop supply check and the silent contest's chunk wait. The monster arena's "Waiting for native arena entity chunks" timeout is another.

### Report what CI proved

- Check [expected batch minima](../../../scripts/fixtures/gametest_batches.json) and [production scenarios](../../../scripts/production_benchmark.py) even if the total increased. Reconcile moved or removed tests against main. Use `python tools/mcbotty/scenario_index.py --strict` to audit scenario discovery when changing QA tooling.
- Give the commit the run tested and the run link. A later push needs its own run.
- Give the required-test count and compare it with the last green main run. A count that drops means tests stopped running.
- Name each failure and what you changed in response.
- Never claim a test passed if no run you can point to covered it.

## Setup for local builds

- **Java 21, set explicitly.** On the owner's workstation the default `java` is newer: use `JAVA_HOME="C:/Program Files/Java/jdk-21"` (Git Bash) or `$env:JAVA_HOME = "$env:ProgramFiles\Java\jdk-21"` (PowerShell).
- **Use the test cache, offline.** Run from the checkout root with `--offline --project-cache-dir .gradle/copper-tests`, so test builds stay out of the play and release builds' way.
- **A new worktree needs the mod jars.** First copy `.local/mod-cache/coppermine` and `.local/mod-cache/guidance` from an existing checkout. Otherwise the first build downloads every pinned jar and can stall for minutes. `scripts/guidance.py` checks each cached jar's SHA-256 against `coppermine/mods.lock.json`, so copying is safe.

## Local checks

These run locally because CI doesn't cover them, or because they are builds and validators rather than test suites.

| Claim | Command (Git Bash; prefix the `JAVA_HOME` above) |
| --- | --- |
| Java compiles (main and test sources) | `./gradlew.bat --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava --console=plain -q` |
| Quest chapters, journal or shop | `py -3 scripts/quests.py check` (procedure in [copperline-quests](../copperline-quests/SKILL.md)) |
| Skill files | `py -3 scripts/agent_skills.py check` |
| Python authoring scripts | PR CI runs [the pinned checks](../../../scripts/verify_authoring.py). For uncovered cases follow the [local environment instructions](../../../docs/content-authoring.md#verify-a-rebuild) and record which prerequisite or harness needed separate evidence. |
| A release package | `scripts/guidance.py build` and then `scripts/check_demo_export.py`, as in the [engineering runbook](../../../docs/handoff/engineering.md) |

Check the current workflow before a local Python run. It includes skill, work-learning and McBotty tests. Document any missing coverage that requires a local exception in the PR.

## Local GameTests with a recorded reason

Record the reason for running GameTests locally, whether focused or full, or cite the owner's approval. A stated reason is sufficient.

- **Focused:** add `runGameTestServer -PgameTests=word,word` to the compile command's flags. It keeps only tests whose lowercased method name or batch name contains one of the words. Class names don't count, so `shotgun` misses tests named `pelletsLand…`. Check the `Running test batch '…' (N tests)` lines: a filter that matches nothing runs nothing, and that is not a pass. The filter lives in `coppermine/src/testmixin/java/dev/zythis/coppermine/testmixin/GameTestServerMixin.java`.
- **Full:** `runGameTestServer` with no filter.
- **Trust only the summary line:** `All N required tests passed` or `N required tests failed`.
- **Allow one Gradle run per checkout.** Don't compile, switch branches or edit sources in that checkout while a run is going, and leave `runs/coppermine-gametest` to the active run.
- **Clean up afterwards.** A run re-stages the quest files and rewrites about 130 generated files with LF endings. Commit anything you meant to change first, then restore:

```bash
git checkout -- coppermine/overrides/config/ftbquests coppermine/src/main/resources/data/coppermine/advancement coppermine/src/main/resources/data/coppermine/copperline/journal.json
```

## Check what the test proves

- What did the fixture, operator or player do that the feature was meant to do? Start before that step when testing the complete outcome. A staged test still proves the steps it actually exercises.
- When a test expects a refusal, identify the rule or failure it guards against. Check a nearby valid case too. If an old assertion preserves an implementation shortcut, test the actual guarantee instead. [#902](https://github.com/zekenaulty/Coppermine/issues/902#issuecomment-8247052451) allowed a second project on another lot while checking that the first kept its progress. Conflicting work on the same lot still had to fail.

## Keep claims distinct

- Start each CI report or verification comment with your [identity line](../../../docs/agents/identity.md).
- Name what you didn't run, for example the client, a dedicated server or a played save.
- Keep implemented, tested, merged and released distinct.
- On a branch, treat any failure as a regression from the branch until shown otherwise. Fix the code, or fix a pinned expectation the change intentionally moved, and say which.

## Writing or fixing GameTests

Read [references/gametest-pitfalls.md](references/gametest-pitfalls.md) before writing a test that uses a fake player, menus, explosions, pets, dropped items, cooldowns, quest counts or dimensions.
