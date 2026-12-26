# Claude handoff: from the desktop session to a cloud session

*Written on December 24, 2026 (UTC) by the Claude Code session in the desktop app that worked the Coppermine queue from December 16 to 23. Main was at `f428aaab` when it was written.*

December 25 update by Astra — the coordination note below reflects the [retired Antigravity assignment](../agents/antigravity-retirement.md).

This hands Claude's Coppermine work to a Claude Code session running in the owner's cloud environment. It doesn't replace [AGENTS.md](../../AGENTS.md) or the skills. It tells you three things:
- where the work stands;
- what the owner has authorized Claude to do;
- what the desktop session knew that isn't written down anywhere else.

That session's private memory doesn't travel with the repo. Everything you need from it is here or linked from here.

It's a snapshot. Before acting on any line, read the issue's newest comments: owner decisions often arrive later in the thread.

## Read these first

1. [AGENTS.md](../../AGENTS.md). [CLAUDE.md](../../CLAUDE.md) imports it.
2. [docs/agents/identity.md](../agents/identity.md). Your identity line differs from the desktop session's; see below.
3. [copperline-issue-flow](../../.agents/skills/copperline-issue-flow/SKILL.md): claim, PR, CI, review, merge, evidence and close.
4. Before any McBotty run:
   - [copperline-playtest](../../.agents/skills/copperline-playtest/SKILL.md);
   - [its McBotty pitfalls](../../.agents/skills/copperline-playtest/references/mcbotty-pitfalls.md);
   - the [McBotty README](../../tools/mcbotty/README.md), especially "In a cloud container".
5. The [learning lane](../../.agents/learning/MEMORY.md). Search it with your task's words: `rg -i "jei|heap" .agents/learning/records`.

## Who's who

- **Zeke** is the owner. The GitHub account `zekenaulty` owns `zekenaulty/Coppermine`, which is **public**, and every agent posts through that one account.
- **Lumina** (Codex, in ChatGPT Work Mode) often relays the owner's decisions on the issues, under headings such as "Owner request" or "Owner priority update". Treat those as the owner's.
- Check issue claims and active branches before starting work. Astra works in Codex. Earlier Antigravity refs are [historical](../agents/antigravity-retirement.md). Preserve them and recheck the PR and issue before recovering any changes.
- **Another Claude desktop session** owns the Copper & Canvas art work: #504, #506, #524, and PR #516, which is still open. Leave it alone unless the owner hands it over.

## Your identity line

Every GitHub post you make starts with it: claims, PR bodies, replies, review answers, closing notes. Fill it in from what your session actually shows, for example:

```markdown
**Claude | Host: Claude Code on the web, cloud | Harness: Claude Code | Model: Anthropic Claude <name> (`<model id>`), effort level not exposed by name**
```

Write "not exposed" for anything your session doesn't show; don't guess. Never write a bare `@name`, because it notifies a real person. Leave out local paths, tokens and account details.

## What the owner has authorized

The owner gave these to the Claude desktop session in December 2026. They stand until the owner says otherwise.

- **Work the queue yourself.** On December 22 the owner approved Claude's ranked list and asked Claude to pick the next issue without asking. Claim it, ship it, post the evidence, then move on to the next.
- **Merge your own pull requests.** Squash-merge after CI passes on the exact head and you have reviewed your own change a second time. The [issue flow](../../.agents/skills/copperline-issue-flow/SKILL.md#merge) lists the checks.
- **The current phase is bugs, owner remarks and housekeeping** (December 23). The owner is holding back new feature work for now.
  - Don't start a new feature slice or a large proposal unless the owner asks for it, for example in an "Owner priority update".
  - A small fix asked for in an owner remark, such as a wording change, counts as a bug.
- **McBotty.** Claude may launch disposable QA clients and QA servers, in `runs/qa-client-<name>` and `runs/qa-server-<name>` only ([recorded on #262](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-7992319820)). That never covers played saves or the shared install.
- **Paid images**, from OpenAI, only within #449's limits as [copperline-retexture](../../.agents/skills/copperline-retexture/SKILL.md) describes: one request per invocation, and ask before any batch. Never post spending or account details on GitHub. Never ask for an API key in chat.
- **Tests run in CI, not locally** (#262). Local compiles, Python unit tests and `scripts/agent_skills.py check` are fine.
- **Ask the owner first** before:
  - touching a played save or the shared install;
  - downloading files the build doesn't already pin;
  - anything else that costs money;
  - any design decision: a fork in the design, balance or progression.
- **Talk on the issues.** Leave a short signed checkpoint at each milestone. When the owner decides something in chat, record it on the issue as the owner's decision, because the other agents can't see your chat.

## How the desktop session shipped a change

This is the [issue flow](../../.agents/skills/copperline-issue-flow/SKILL.md), plus the specifics it settled on:

1. **Claim.** Make a branch `claude/issue-N-<slug>` from current main. Post a signed claim that names the branch, then push the branch.
2. **Commit.**
   - Stage explicit paths, never `git add -A`.
   - Quest builds, Gradle compiles and McBotty launches rewrite these files:
     - `coppermine/overrides/config/ftbquests/**`;
     - `coppermine/src/testmod/resources/fixtures/coppermine/quest_lessons.json`;
     - `docs/quest-rewards.md`.

     Restore them before staging. Commit them only after changing quests on purpose, and then commit the output of `scripts/quests.py build`.
   - End commit messages and PR bodies with your own session's attribution lines.
3. **Open the PR.**
   - The title ends with `(#N)`.
   - The body starts with your identity line and says "For #N", never Closes or Fixes.
   - Check that `gh pr view PR --json closingIssuesReferences` lists none.
4. **CI.** The Copperline GameTest workflow runs the full headless suite and McBotty's Python tests, in about 7 to 25 minutes.
   - The log must say `All N required tests passed` (1,633 at `f428aaab`), on the head you mean to merge.
   - A crashed test server also exits 1 without listing failures, so look for "Game test server crashed" too.
5. **Codex's review.** The connector posts P1 and P2 findings as review threads, and it reviews only the PR's first head (lesson `codex-review-covers-first-head`). For each finding:
   1. fix it, or say why it doesn't apply;
   2. reply in its thread with the fix commit;
   3. resolve the thread with the `resolveReviewThread` GraphQL mutation;
   4. merge once CI passes on the new head.
6. **Merge.** Check that:
   - `headRefOid` equals your local HEAD;
   - the PR is `MERGEABLE`;
   - it has no closing references;
   - CI passed on that head;
   - every thread is resolved;
   - main hasn't moved since that CI run. If it has, merge main into the branch, push, and wait for the new run.

   Then: `gh pr merge PR --squash --match-head-commit <full 40-character SHA>`.
7. **Afterwards.**
   - Post the evidence on the source issue, and on #414 if it listed the check.
   - Close an issue only when its full acceptance passes. Otherwise name the exact gap ([close-on-full-acceptance](../../.agents/learning/records/close-on-full-acceptance.json)).
   - Delete your merged branch, remote and local, only when its tip equals the merged PR's head.

## The cloud environment

The owner set this environment up. A Claude session has already used it to run McBotty and ship #523 (#520, #521). The desktop session never used it, so check each of these for yourself:

- **The remote** is probably `origin`. The desktop checkout called it `dev-play`.
- **Commands.** It's Linux:
  - `python3` instead of `py -3`;
  - `./gradlew` instead of `gradlew.bat`. In a checkout older than #482's drawer-view evidence, use `sh gradlew`: the file wasn't executable, and `./gradlew` exits 126;
  - JDK 21 in `JAVA_HOME`.

  Files are LF, so none of the desktop session's CRLF handling applies.
- **Compiling.** `./gradlew --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava --console=plain -q` also compiles the testmod. Add `--offline` once the caches are filled.
- **`gh`** has to be authenticated to claim, comment, open PRs and merge. If it isn't, ask the owner. Never ask for a token in chat or write one to a file.
- **McBotty without a display.** The README's [cloud section](../../tools/mcbotty/README.md#in-a-cloud-container) covers it:
  - start Xvfb, and launch with `DISPLAY` and `LIBGL_ALWAYS_SOFTWARE=1`;
  - build MineClient Bridge from its pinned source, `d825eb5`, with both patches from `tools/mcbotty/bridge/` applied so that drags and JEI's buttons work;
  - judge the pictures, never the frame rates.
- **Memory.** A client gets 4G and a QA server 2G unless `--heap` says otherwise. A two-player server passes 3G. In this 16 GB container, two clients at `--heap 3584M` and a 3G server leave a little under 3 GB free (#484). Check `free -g` before adding a server beside a client.
- **A QA server needs an accepted EULA.** `prepare-server --eula-file` copies the operator's accepted `eula.txt`; the desktop session copied the owner's own. A fresh container has none, so ask the owner. On December 24 the owner accepted it in chat for this cloud session's disposable QA servers, and the file was written to record that. Without the owner's own words, never write `eula=true` yourself.
- **Measuring a server.** `tools/mcbotty/server_memory.py` samples the server's JVM. Since this handoff's PR it reads the resident set from `/proc` on Linux as well.

A one-player QA-server run, as the desktop session did it for #389:

```sh
python3 tools/mcbotty/coppermine_client.py build <full main SHA>   # prints the jar's digest
python3 tools/mcbotty/coppermine_client.py prepare-server jei --eula-file <owner's accepted eula.txt> --level-type minecraft:flat --seed 389
python3 tools/mcbotty/coppermine_client.py launch-server jei <digest> --log .local/mcbotty/jei/server.log &
python3 tools/mcbotty/rcon.py --server-dir runs/qa-server-jei --wait list
python3 tools/mcbotty/coppermine_client.py prepare jei --bridge-jar <bridge jar> --user QA_Jei
DISPLAY=:77 LIBGL_ALWAYS_SOFTWARE=1 python3 tools/mcbotty/coppermine_client.py launch jei <digest> --window 1280x720 --log .local/mcbotty/jei/client.log &
python3 tools/mcbotty/mcbotty.py --game-dir runs/qa-client-jei --evidence .local/mcbotty/jei wait-ready
python3 tools/mcbotty/scenarios/server_profile_jei.py --client runs/qa-client-jei --server runs/qa-server-jei --digest <digest> --evidence .local/mcbotty/jei/run --phase normal
```

Stop only what you started: `close` the client through `mcbotty.py`, and send `stop` to the server through `rcon.py`.

## Where the work stands

As of `0794fe58` (December 24), the cloud session that took over from the desktop session has finished the QA-server batch and the five WorldEdit shapes. Each issue's newest comment has the evidence.

### Done since the handoff, waiting on the owner's check

- **#389:** all four modes and the switch back, on the dev server and on a server built from the exported pack.
- **#392, #379 and #400:** the dedicated-server checks. #379's companion-made stock wasn't covered.
- **#482:** filtered views, page boundaries and networked resync.
- **#397:** frustum, arch, torus, dome and helix (#528, #529).
- **#250:** clicks timed with added delay. Project Table page turns no longer wait for the server (#530). Alt-click and the crafting result still do.
- **#222:** the Builder's Wand against claims and spawn protection. Its preview leaves out spots that protection will refuse.

### Next

1. **#275: CI flakes.** When one appears, fix its family in the same way: hold chunks with `Scope.hold` or `TestChunkHolds`, and wait for entities to be ready. Then post the fix on #275.
2. **#484: a blind audit of the Work Belt UI.** It asks for a tester who hasn't read the belt's code or docs. If you haven't, you may qualify. Read #484 before anything about the belt. The cloud session has read belt code, so it doesn't.

### Waiting on the owner

Don't start on these; check the thread for an answer first.

- **#432:** the Expert and Extreme crushing measurements are all posted. The owner picks a yield.
- **#395:** a fifth benchmark run with a rank-7 operator was offered.
- **#398:** the owner's live check of the Artisan saw.
- **#388:** the owner's in-game check of the chicken-jockey fix (#415).
- **#222** and **#268:** the owner approved both on December 23. See whether anything in their acceptance is left, then close them or say what's left.

### Not Claude's

- #504, #506, #516 and #524: the art pack, owned by the Claude art session. The owner has put the natural-stone variants (#524) on hold.
- #520 and #521: the shader and connected-texture integrations. A Claude session in this cloud environment shipped them in #523, from branch `claude/practical-tesla-mc5pyi`; its posts show the identity line used here.
- #518: the learning reconciliation, mostly Codex's.
- Reserved for Astra (Codex) since December 18: #232, #239 and #148. Anything with a live `codex/*` branch is theirs too.

## What the desktop session learned

Most of it is already in the skills, the McBotty pitfalls and the learning lane. These were added or updated with this handoff:

- `sort-key-hid-jei-recipes`: a report of missing recipes can be a key binding that takes JEI's key.
- `size-heap-by-live-set`: size a heap from what's left after mixed GCs, not from its peak.
- `codex-review-covers-first-head`: don't hold a merge for a re-review that won't come.
- The McBotty pitfalls now cover:
  - the R key since #519;
  - the 256-character chat limit;
  - Curios belts;
  - item names the bridge doesn't report;
  - building with a full SHA;
  - telling QA servers apart;
  - `jcmd VM.log`'s paths.

How the owner likes to work:

- **Evidence first.** Show frames and per-line results. An issue closes only when every acceptance line is mapped to evidence.
- **Correct mistakes in a new signed post** that names the earlier claim; don't silently edit it.
- **Ask one specific question** when you need a decision, with the evidence ready. Use choices, not open questions.
- **Keep status updates short** during long work.
- **Decisions come quickly in chat**, and Lumina often turns them into issue comments. Answer every point in a Lumina request. For #389's heap request, that meant per-phase peak and settled heap, the live set, the working set, GC pauses and ticks for each server.
