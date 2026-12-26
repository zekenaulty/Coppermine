# How to verify a change and hand it over

[Capability map](README.md) · [Engineering runbook](../handoff/engineering.md) · [QA assignments](https://github.com/zekenaulty/Coppermine/issues/414)

At [fc7c0a37](https://github.com/zekenaulty/Coppermine/tree/fc7c0a3786d5832afe7140482720e0cbd153d6a0), **V** marks a named local observation, **D** a procedure traced in source or docs, **L** a procedure requiring local inputs and **?** a gap. Run Python commands from the repository root with Python 3.11+. No game sessions, archive builds or publications were part of this inventory.

## Recover the work before picking a test

For a blind assignment, seal the independent verdict before reading implementation, previous findings or lesson contents. Use a fresh evaluator if exposed. Keep [#578](https://github.com/zekenaulty/Coppermine/issues/578) and [#580](https://github.com/zekenaulty/Coppermine/issues/580) separate.

| Status and workstream | Start with | What to run and what to keep |
|---|---|---|
| D · [#262](https://github.com/zekenaulty/Coppermine/issues/262) | [Agent instructions](../../AGENTS.md), [shared skills](../agents/README.md) and [Claude entry point](../../CLAUDE.md) | Edit a canonical skill under [`.agents/skills`](../../.agents/skills). Run `python3 scripts/agent_skills.py sync` after a skill edit, then `python3 scripts/agent_skills.py check`. The [checker](../../scripts/agent_skills.py) compares generated Claude entry points, frontmatter, skill references and lesson records. Check ordinary documentation links separately. |
| V · Provider discovery | [Prompt probe](../../scripts/codex_discovery.py) and [prior evidence](../agents/continuity.md#discovery-audit) | `python3 scripts/codex_discovery.py` with codex-cli 0.172.0-alpha.2 found eight skills and passed the policy order check in a disposable prompt fixture without a model call. Repeat after CLI changes, then give a fresh agent a concrete task to check actual use. Check Claude imports separately. |
| V · [#518](https://github.com/zekenaulty/Coppermine/issues/518) | [Scoped records](../../.agents/learning/MEMORY.md) and [learning procedure](../../.agents/skills/copperline-work-learning/SKILL.md) | `python3 scripts/work_learning.py status` returned current after reconciliation. `python3 scripts/work_learning.py find scenario --limit 1` returned [payment in the verdict](../../.agents/learning/records/scenario-verdict-includes-accounting.json). Use `reconcile` when due, then `summary` for conflicts and pending evidence. Only reviewed records travel with Git. The [local index](../agents/work-learning.md) is replaceable. |
| D · [Issue flow](../../.agents/skills/copperline-issue-flow/SKILL.md) | Primary issue plus later comments, current main, active branches and PR heads | Preserve the branch and SHA, evidence, unresolved checks and next action in a [signed checkpoint](../agents/continuity.md). Keep authorization, implementation, review, merge and deployment separate. [Retired assignments](../agents/antigravity-retirement.md) confer no new authority. |

## What a pull request runs

**D · [#264](https://github.com/zekenaulty/Coppermine/issues/264) and [#275](https://github.com/zekenaulty/Coppermine/issues/275).** Use [copperline-verify](../../.agents/skills/copperline-verify/SKILL.md). Compile locally on JDK 21 in the isolated checkout with the wrapper, Gradle dependencies and mod cache ready.

```sh
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava --console=plain
```

[Gradle](../../build.gradle) adds [test classes](../../coppermine/src/testmod/java), test resources and [test mixins](../../coppermine/src/testmixin/java) to that build. The [PR workflow](../../.github/workflows/copperline-gametest.yml) runs the unfiltered `runGameTestServer` under the same two profile flags. Keep automated suites in Actions by default. State the reason for any local exception, such as an uncovered authoring harness.

1. Match the run to the PR head and record the main baseline. Download `coppermine-gametest-logs` for the captured log, server logs and crash reports. Investigate the first exception before retrying.
2. Require successful Gradle exit and `python3 scripts/check_gametest_log.py gametest-ci.log`. The [parser](../../scripts/check_gametest_log.py) requires one ordered set of matching started, completed and passed counts. Read `All N required tests passed` and the relevant batch lines. An approved focused run filters method or batch names, so a class name can miss the test.
3. Compare counts and batches to the last green main. The floor of 1,254 goes back to #331. A complete-looking run missing hundreds of tests could still clear that floor against [1,713 on fc7c0a37](https://github.com/zekenaulty/Coppermine/actions/runs/51891924760/job/160435118365). Revalidate log markers and [failure fixtures](../../scripts/check_gametest_log_test.py) after a loader change. Add a reviewed batch comparison to catch disappearing registrations.

**V · Static coverage check.** Compared basenames in `scripts/*_test.py` with the workflow text. It names 11 of 74 modules directly. Execution and transitive imports require separate inspection. Separate discovery covers [converter tests](../../art-and-assets/convert_pack_test.py) and four [McBotty](../../tools/mcbotty) test modules at the audit baseline. [#599](https://github.com/zekenaulty/Coppermine/pull/599) subsequently added a fifth.

- PR checks include industrial profiles, refinery meshes, storage finishes, quests, skill validation, learning, pricing, release and benchmark helpers. [Quest prototype validation](../../.github/workflows/quest-281-validation.yml) also runs quest context tests on its named branch or dispatch.
- The seven village modules and [dungeon studio tests](../../scripts/dungeon_studio_test.py) have no direct PR step. Add a cheap job with [authoring dependencies](../../scripts/underworks/requirements.txt), generator checks and a clean-output diff. Include proposed route fixtures for [#606](https://github.com/zekenaulty/Coppermine/issues/606). Keep live controls, resident navigation and appearance as separate evidence.

## Client and server evidence

**L · [#401](https://github.com/zekenaulty/Coppermine/issues/401) and [#447](https://github.com/zekenaulty/Coppermine/issues/447).** Check [launch permissions](../../.agents/skills/copperline-playtest/SKILL.md) and [known pitfalls](../../.agents/skills/copperline-playtest/references/mcbotty-pitfalls.md). Use only authorized disposable instances, local virtual input and loopback. Never commit credentials, raw sessions or played worlds. [McBotty setup](../../tools/mcbotty/README.md) pins MineClient Bridge 1.1.8 at `d825eb5` plus [drag and JEI patches](../../tools/mcbotty/bridge). Build from reviewed source, then recheck patch applicability, widget fields, keys and rendering on every client upgrade.

Commands below name files under [tools/mcbotty](../../tools/mcbotty). Use the [full launch examples](../../tools/mcbotty/README.md#a-run) from the repository root.

1. [`coppermine_client.py build FULL_SHA`](../../tools/mcbotty/coppermine_client.py) stages a digest-addressed JAR. For a comparison supply both full SHAs and `--blind RUN_DIR`. The helper rejects different base or mod locks. For an upgrade use separate matching checkouts and fixtures for each stack. Record both sets of locks and overrides.
2. `prepare NAME --bridge-jar JAR` initializes a disposable client. `launch NAME DIGEST` blocks, so run it in the background. Use distinct users and ports for [two players](../../tools/mcbotty/README.md#two-players). `prepare-server NAME --eula-file FILE --seed SEED` requires prior operator acceptance. `launch-server NAME DIGEST` must use the matching JAR.
3. [`mcbotty.py --game-dir DIR --evidence OUT wait-ready`](../../tools/mcbotty/mcbotty.py) precedes the chosen [scenario](../../tools/mcbotty/scenarios). [UI](../../tools/mcbotty/ui.py) and [JEI](../../tools/mcbotty/jei.py) helpers drive controls. Capture screens at the specified GUI scale and verify server state via [RCON](../../tools/mcbotty/rcon.py). Serialize server reads and check each response identifies the requested target. Release input, close clients and stop the server cleanly.
4. Keep action IDs and tick ranges from `actions.jsonl` and frame sidecars with the local evidence. Compare like views with [`framediff.py A B --overlay PNG`](../../tools/mcbotty/framediff.py). Inspect the frames. The evaluator records a verdict before [`blind.py unseal RUN_DIR --verdict FILE`](../../tools/mcbotty/blind.py). Publish only cited captures, setup, build digest, observations and limits in [evidence](../evidence) and on the issue.

**V · Discovery gap.** Of 66 Python files under `tools/mcbotty/scenarios`, eight basenames were absent from the McBotty README. After the audit baseline, [#600](https://github.com/zekenaulty/Coppermine/pull/600) added [JEI grid overflow](../../tools/mcbotty/scenarios/jei_grid_overflow.py) with [evidence](../evidence/jei-overflow-596/README.md), bringing the count to 67 files and nine absent names at cbe4597e. A fresh worker can still find their invocation in the source. Index scenarios by prerequisites, measured outcomes and issue, with a CI check for omissions. Recount both the workflow references and scenario names after checkout changes.

```sh
python3 - <<'PYTHON'
from pathlib import Path
checks = Path(".github/workflows/copperline-gametest.yml").read_text(encoding="utf-8")
modules = list(Path("scripts").glob("*_test.py"))
print(sum(p.stem in checks for p in modules), "direct mentions among", len(modules))
bot = Path("tools/mcbotty")
readme = (bot / "README.md").read_text(encoding="utf-8")
files = list((bot / "scenarios").glob("*.py"))
print(len(files), "scenario files, absent names", sorted(p.name for p in files if p.name not in readme))
PYTHON
```

| Workstream | Scenario inputs and evidence to collect (L) |
|---|---|
| [#484](https://github.com/zekenaulty/Coppermine/issues/484) | On a flat QA server, use [mixed JEI transfers](../../tools/mcbotty/scenarios/belt_jei_mixed.py) and the [5×5 grid](../../tools/mcbotty/scenarios/refinery_jei_grid.py) with the specified empty stations. With two players try [lower-tab dragging](../../tools/mcbotty/scenarios/belt_lower_drag.py) and [refinery take, carry and kick](../../tools/mcbotty/scenarios/refinery_two_players.py). Compare the [inventory evidence](../evidence/belt-integration-484/README.md) and `report.json`. |
| [#483](https://github.com/zekenaulty/Coppermine/issues/483), [#148](https://github.com/zekenaulty/Coppermine/issues/148), [#232](https://github.com/zekenaulty/Coppermine/issues/232) | [To Belt](../../tools/mcbotty/scenarios/belt_move_inventory.py) exercises inventory and placed menus. [Compact layout](../../tools/mcbotty/scenarios/compact_layout.py) needs the prepared Channels or Explorer screen. Compare scales 2 and 3, widget bounds and readable frames. |
| [#434](https://github.com/zekenaulty/Coppermine/issues/434) | [Live cards](../../tools/mcbotty/scenarios/quest_live.py) starts at title for solo or with two named clients for party play. Match [frames and counts](../evidence/quest-live-434/README.md). The fixture grants advancement inputs, so natural discovery remains open. |
| [#504](https://github.com/zekenaulty/Coppermine/issues/504) | [Pack scene](../../tools/mcbotty/scenarios/pack_scene.py) provides fixed views for the [retexture workflow](../../.agents/skills/copperline-retexture/SKILL.md). Leave current art and independent judgments with the assigned reviewers. |

### Stopped player preview

**D · [#448](https://github.com/zekenaulty/Coppermine/issues/448) follow-up at [3aefbe39](https://github.com/zekenaulty/Coppermine/commit/3aefbe39).** Only for a synthetic Linux QA fixture exclusively controlled since creation. After clean stop, the controller records the [baseline](../../tools/mcbotty/reset_preview.py) once with all declared actors. Under the same lease use `python3 -B tools/mcbotty/reset_preview.py NAME --actor QA_Alpha --target QA_Alpha --expected DIGEST`, repeating the actor flag for all members. [Source reader](../../tools/mcbotty/reset_source.py) and [FTB assumptions](../dependency-integrations.md#offline-player-preview-448) limit what the local JSON report can prove. A successful report performs no reset. Preserve a refusal and check [negative fixtures](../../tools/mcbotty/reset_preview_test.py). Never regenerate the baseline to evade a refusal.

### Match the measurement to the claim

[Work Belt comparison](../evidence/belt-comparison-483/README.md) and [physical restart trial](../evidence/fittings-239/README.md) from [#612](https://github.com/zekenaulty/Coppermine/pull/612) extend the earlier audit. Check the [first-packet lesson](../../.agents/learning/records/freeze-first-world-packet.json) when designing the next restart fixture.

- **L · [#573](https://github.com/zekenaulty/Coppermine/issues/573).** After `save-all flush` or a clean stop, [`world_files.area(region_dir, low, high)`](../../tools/mcbotty/world_files.py) reads region block states and block entities. Recheck 1.21 section packing and palettes on upgrade. Pair [same-seed results](../evidence/fence-joins-573/README.md) with [joined_blocks.py](../../tools/mcbotty/scenarios/joined_blocks.py) spectator views. **?** Neither measures Survival access. Use the [Tide Pump report](../evidence/noticeboard-258/README.md#tide-pump) as an example of recording hit targets and an assisted control.
- **L · [#587](https://github.com/zekenaulty/Coppermine/issues/587).** Calibrate [cursor accounting](../../.agents/learning/records/multiplayer-cursor-accounting.json) after menu changes. Verify hands, bag, grid, drawer quantity, ground and reconnect independently. Use [controlled delay](../../tools/mcbotty/scenarios/click_latency.py) with a zero-delay control. Overlapping input alone cannot establish same-tick execution. Include every recorded payment, refund and XP condition in the pass verdict.
- **L · [#389](https://github.com/zekenaulty/Coppermine/issues/389).** [`server_memory.py`](../../tools/mcbotty/server_memory.py) takes `sample --server-dir DIR --out OUT`, `mark --out OUT PHASE` and `report --out OUT`. Compare `summary.json` by phase against [one-player evidence](../evidence/server-heap-389/README.md). Recheck live heap after mixed collections, pauses and TPS for a changed JVM, terrain load or player count.
- **L · [#414](https://github.com/zekenaulty/Coppermine/issues/414).** [`python3 scripts/recap.py WORLD --player UUID`](../../scripts/recap.py) reads advancement witnesses and play ticks from a stopped QA world. Recheck criterion names, timestamps and stat keys on upgrade. Offline time, commands and idle periods prevent a conclusion about unaided pacing.

## From a lock to a playable pack

**V · Lock inventory.** Parsed [mods.lock.json](../../coppermine/mods.lock.json) and counted 22 mods including four client-only, plus two shader packs. [pack.lock.json](../../pack.lock.json) pins Minecraft 1.21.1, NeoForge 21.1.268 and Java 21. [pack.json](../../coppermine/pack.json) supplies shipping version 0.41.0. Check [Gradle 9.2.0](../../gradle/wrapper/gradle-wrapper.properties), [ModDevGradle 2.0.141](../../build.gradle), [loader metadata](../../coppermine/src/main/resources/META-INF/neoforge.mods.toml), [dependency integrations](../dependency-integrations.md) and [installed mods](../installed-mods.md) together on any port.

| Status and workstream | Operation, consumer and boundary |
|---|---|
| D · [#393](https://github.com/zekenaulty/Coppermine/issues/393) | [`python3 scripts/guidance.py sync --profile coppermine`](../../scripts/guidance.py) populates the hash-checked mod cache. `verify --profile coppermine` checks cached JARs and metadata. Gradle `--offline` alone still permits Python downloads. Use `COPPERMINE_OFFLINE=1` with a complete cache. [Profile wiring](../../gradle/guidance.gradle) extracts Create APIs, stages overrides and separates client renderers from servers. |
| L · [Development](../client.md) | [Play Coppermine](../../Play%20Coppermine.cmd) uses [play_client.py](../../scripts/play_client.py) to verify and stage a fixed JAR for `-PcopperPlay`. A direct `-Pcoppermine runClient` uses mutable outputs. Both reach the ordinary client directory. Adding `-PcopperTests` alone still shares it. Bare Gradle uses the MDK. `-Pguidance` selects the [legacy pilot](../../pilots/guidance), while `-Pdemo` aliases the shipping profile. |
| D · [#374](https://github.com/zekenaulty/Coppermine/issues/374) | After green GameTests on a main push, the [publisher workflow](../../.github/workflows/publish-builds.yml) builds one `-Pcoppermine -PcopperRelease jar` at that SHA. [`python3 scripts/publish_builds.py check JAR`](../../scripts/publish_builds.py) checks runtime identity, required Create and mixins. Workflow staging writes the JAR, digest and metadata under [builds](https://github.com/zekenaulty/Coppermine/tree/builds) by version and commit and advances latest by ancestry. A launcher import still needs the full pack. |
| L · [Export rehearsal](../handoff/engineering.md#build-and-release) | `python3 scripts/guidance.py build --profile coppermine` compiles quests and bundles overrides, the release JAR and manifest references into `dist/create-coppermine-0.41.0.zip`. [`python3 scripts/check_demo_export.py --eula-file FILE`](../../scripts/check_demo_export.py) checks pins, packaged resources, loopback boot, FTB counts and shutdown in a fresh directory. Recheck log patterns on upgrade. |
| L · [Last Siding](../skyblock-trial.md) | [`python3 scripts/skyblock_trial.py build --pack ZIP --world NEW_ZIP --eula-file FILE`](../../scripts/skyblock_trial.py) creates a trial archive. Repeat with `test` on that archive for cargo, cobble, fluid and portal checks. Both server rehearsals require an existing accepted EULA. |
| D · [#382](https://github.com/zekenaulty/Coppermine/issues/382) | Use the [fresh-world and rollback guide](../coppermine-migration.md) for the 0.41.0 registry break. Retain the entire old instance and its matching backup. Test the target with a fresh install and restart. **?** A future upgrade needs its own save-compatibility evidence and decision before any migration. |

**V · Handoff gap.** Compared the [snapshot helper](../../scripts/handoff_snapshot.py) input lists against this checkout. `python3 scripts/handoff_snapshot.py build NEW_ARCHIVE` expects the pack plus `dist/Copperline-The-Last-Siding-Void-Trial.zip`, whereas the runbook example creates `dist/last-siding-0.41.0.zip`. Its lists omit AGENTS.md, CLAUDE.md, .agents, .claude, .github, tools and art-and-assets. `verify ARCHIVE` checks the internal inventory and hashes. It cannot detect those omissions. Use a pinned checkout for continuity. If the archive is retained, accept explicit trial input, restrict contents to reviewed files and test discovery and QA imports from a clean extraction.
