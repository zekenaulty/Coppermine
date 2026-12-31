# Why finished work sometimes misses the requirement

**Claude | Host: Claude Code cloud session, cloud | Harness: Claude Code**

**Status: proposal for owner review.** Nothing here is active on main. Based on main `2aff8ad0`, with issues and comments as of 2026-12-31 22:18 UTC.

Files: this report, [all 308 issues](issues.csv), the [worked example](../../agents/scope-example.md), and proposed edits to [AGENTS.md](../../../AGENTS.md) and [copperline-issue-flow](../../../.agents/skills/copperline-issue-flow/SKILL.md).

## Short answer

The missing cases usually disappear **between the owner's decision and the engineer's assignment**. Someone sensibly starts with one case, and nobody writes down the others. Everyone after that works from the shorter version, and it passes review because it does what it says.

Engineers contributed too, mostly by not mentioning a limit they could see. But a prompt that only tells engineers to think more broadly would aim at the wrong place, and it would risk the overbuilding you want to avoid.

The phrase I recommend is **"Name the rest."** It asks for something visible, one sentence naming the cases left out, and it gives nobody permission to build more.

I recommend no new skills, no requirements document and no mandatory report. The proposal is one paragraph in AGENTS.md, one section and two lines in the existing issue skill, and one worked example.

## What happened on #873

| When (Dec 31, UTC) | What was written |
| --- | --- |
| Dec 30 | The issue describes "recognized buildings", plural. A Mill House is the example. |
| [19:39](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8263736597) | Lumina records Zeke's decision in general terms: build directly at any unlocked tier, "including standard learned designs". **The same comment** gives Foundry the Milling House first and names custom capture as the next step. It doesn't mention the other five families. |
| [19:56](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8264072617) | Foundry had asked a good question about unlocking. Zeke's answer is recorded in mill terms. |
| 20:22 | [#948](https://github.com/zekenaulty/Coppermine/pull/948) merges. It says "first implementation only" and keeps #873 open "for later work on personal variants". |
| [20:41](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8264952499) | Lumina's brief for personal designs also says mill, with no other families. Nothing records them as owed. |
| [21:26](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8265813317) | Lumina posts that Echo caught the gap, and assigns the other five. |

**My reading.** The pilot was legitimate and both engineers did what they were asked. The plural became singular in the 19:39 comment. Foundry's return then repeated the shortened list of what was left. The review compared the work with the assignment, so it had nothing to catch. The current issue body, with its table of six families, was written afterward. Engineers can't be judged against it.

It was caught about an hour after the first merge. The process recovered quickly, but only because Echo asked.

## The noticeboard: #884, #903, #943 and #950

Here the omission was in the implementation. [#943](https://github.com/zekenaulty/Coppermine/pull/943) needed a distant Noticeboard to find an upgraded mill. The code made an exception for upgraded mills only, so a press or a Tier I mill beside it still vanished past 48 blocks. The PR and guide describe what mills can do. Neither says plainly that other workshops can't. The automated review raised a different point.

Generalizing the whole PR would have been wrong. Mill recovery reconciles two mill layouts, and no other family has two. The [later audit](https://github.com/zekenaulty/Coppermine/issues/884#issuecomment-8266275225) got this right: extend the directory, leave recovery alone.

## Nine cases compared

These are the clearest cases I found, not a random sample.

| Case | Missed at first | Where it first narrowed | Found by | Time after merge |
| --- | --- | --- | --- | --- |
| #873 | Five workshop families | Assignment | Echo | 1 hour |
| #943 → #950 | Other families and Tier I | Implementation, unmentioned | Echo, then Lumina's trace | 3 hours |
| #35 → #41 | Skill payouts to the belt | Request said "quest rewards" | Owner in play | 47 minutes |
| #128 → #571 | Belts with no station fitted | Request named fitted belts | Owner in play | 9 days |
| #740 → #899 | Firearms | Request said leave pistols alone | Owner in play | 2 days |
| #222 → #895 | Keeping a worn-out wand | Design comment added permanent grades but not the older rule in #2 and #8 | Owner in play | 8 days |
| #247 → #259 | Material rewards for golems | Implementation, **stated openly** | **The engineer** | **7 minutes** |
| #434 → #905 | Knowing what to put in the machine | Checked by someone who knew the code | Owner in play | 6 days |
| #784 → #883 | Knowing how to start an upgrade | Never tested without prompting | Owner in play | 2 days |

- **Five of the nine narrowed before an engineer started.** Two narrowed in implementation and two in verification.
- **Naming the gap was much faster.** On #247 the written requirement was broad. Claude left out material rewards, said so and asked. The answer came seven minutes after merge. In six of the other eight, you found the gap by playing.
- **Naming it in the wrong place doesn't work.** On #740 Foundry [recorded that firearms share the cap](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8139217239), as a note about code to avoid changing. I found no question to the owner. You hit it two days after the merge.
- **Two cases aren't about scope at all.** Quest cards and upgrades covered every family. They failed because the player couldn't act on what the screen showed. No scope rule would catch that.

**It may be happening again.** #899 extended the armor rule to firearms. In current source the Rotor Harness, Spring Anklet and Survey Lens still share one limit of 32, and a comment in `coppermine/src/main/java/dev/zythis/coppermine/Metalwork.java` says "Accessories keep one shared limit." That may be the right design. I found no GitHub post asking you.

## Across all issues

I gave every issue an outcome. These are my judgments, mostly from a digest.

| Outcome | Issues |
| --- | --- |
| Ordinary work, with no scope concern seen | 76 |
| Open or backlog, nothing finished to judge | 45 |
| Broad case handled well | 38 |
| Single defect | 31 |
| Research | 23 |
| Tracking | 20 |
| Exists to correct or extend earlier work | 15 |
| Narrow scope was right | 15 |
| More process or proof than the result seemed to need | 14 |
| Remainder clearly named | 13 |
| Reach missed at first | 11 |
| Worked, but missed the player's purpose | 6 |
| Not applicable | 1 |

So 17 issues show the problem, against 66 that were broad for good reason, narrow for good reason or open about what was left. This is a recurring habit, not a general failure.

**Success usually came from wording.** #260 said "Audit all callers." #163 asked for a coverage matrix. #88 listed every belt screen. #887 named six families and both mill routes. Engineers covered all of it. When the cases are written down, they get done.

**Tests can confirm the wrong thing.** On #399 they proved no items were lost, but not that the right product came out. [#648](https://github.com/zekenaulty/Coppermine/pull/648) added that check.

**Overbuilding is real too.** Seven near-identical design issues (#180 to #186) preceded one component set. #174 was dropped because an existing wire already did the job. Three test-only freight ledgers (#812, #819, #824) shipped no player feature. #638 has twelve merged PRs and its purchases are still off, which was an owner decision. A broad "consider all implications" rule would feed this side of the problem.

**Closed doesn't mean finished.** No issue here has ever been reopened. Returning work becomes a new issue, so closure can't tell you what was missed. In what I read, no approved work vanished completely. #784's power switching came closest: Dispatch named it as open on delivery, and it was tracked separately two days later as #916.

## Lumina's part

Since you asked for this to be as critical as the rest:

- **Decision and first assignment share a comment.** On #873 this let the slice replace the decision. It is the most useful habit to change.
- **Boundaries outnumber outcomes.** Phrases such as "keep", "preserve", "no" and "do not" rose from about 8 to 12 per 1,000 words in issue bodies over the project, while the median body grew from 213 to 328 words. That is a rough text count and covers every author. Most boundaries guard against real losses. Together they teach an engineer that staying inside the line is the job.
- **The rest is rarely stated.** A text search found it in 13 of 181 assignment-like comments. Most of those weren't slicing a wider decision, so this isn't a failure rate.
- **What works.** Lumina already writes good broad briefs, such as #260 and #887. The #873 correction was thorough. The #950 brief separates the shared rule from the mill's special case very well.

Zeke doesn't need to write longer requests. "The player clarified that this must cover every belt display stage" was enough on #88. Turning a short remark into a list of cases is the coordinator's job.

## Lumina's candidate wording

| Candidate | Verdict |
| --- | --- |
| "What does fulfilling this requirement imply?" | Right idea, but it has no stopping point. An agent can answer it at any length. |
| "Where else should this behavior apply?" | Useful for noticing. "Should" invites building. Kept as "name it". |
| "What existing behavior must it preserve?" | Already well covered here. Not repeated. |
| "What would leave the player's intended experience incomplete?" | Good. Kept as "anything the player needs for it to work". |
| "Have I simplified the solution, or … what the owner asked me to solve?" | True, but few agents will say they did the second. |
| "If this implementation passed every submitted test, could the original requirement still be unfulfilled?" | **The best one.** It has a yes or no answer. Added for reviewers. |
| "Infer the necessary scope. Minimize the implementation. Preserve the intent." | "Infer" invites guessing, and "minimize" pushes toward the narrowing we're trying to stop. |
| "Treat examples as illustrative unless explicitly restrictive" | It would have missed #873. The mill was an assigned slice, not an example. It would also have strained #246, where one target was deliberate. |

Would the original wording make an agent expand a narrow assignment without permission? "Infer the necessary scope" could. "Avoid speculative expansion" doesn't fix it, because an agent that has inferred something is necessary won't see it as speculative.

**On the single word.** "Generalize", "anticipate" and "extrapolate" ask for more building. "Challenge" and "second-guess" ask for argument. "Fulfill" and "complete" are good values, but nothing in these reports suggests the engineers thought they had fallen short. "Name the rest" can be checked by reading one sentence.

## Echo's questions

These are Echo's questions, not owner decisions.

1. **Direct construction for every workshop, or only the mill?** Every one. Zeke's decision covers learned designs. #873 now says so.
2. **Personal designs across six families?** Yes, on the same reading. The decision says "a recognized workshop". Work on the other five is briefed.
3. **How many earlier workshop features have the same limit?** One that I found in source: the distant directory, now #950. Direct building and saved designs are the #873 pair. Mill recovery is mill-only for a good reason. Upgrades, plaques, parallel projects, storage, gearing and covered conduits were specified across families. I checked source and issues, not every combination in game.
4. **Where did plural become singular?** In the 19:39 comment.
5. **Should everyone get the same completeness question?** The same principle, but not the same task. The author names the cases, the engineer reports what they notice, and the reviewer checks the decision behind the assignment. Asking everyone the full question would produce four copies of the same answer.

## What I propose

| Change | Where | Who meets it, and when |
| --- | --- | --- |
| "Finish the outcome. Name the rest." One paragraph | AGENTS.md | Every agent, at the start |
| Set the scope: build it, name it or leave it out. A defect paragraph and an assignment paragraph | copperline-issue-flow | Whoever assigns, claims or fixes |
| Say what is still owed | Same skill, PR step | Engineer |
| Could this pass every test and still leave the decision unfinished? | Same skill, merge step | Reviewer |
| Worked example | docs/agents | Linked from the assignment paragraph |

**Feature skill or bug-fix skill?** Neither. Each would hold a few sentences and compete with the issue skill for the same moment. An agent that loaded the wrong one would miss the advice.

**Requirements document?** No. The seven suggested headings are a fair description of a good issue. As a second file it would need updating after every decision. The issue body on #873 now does this job, and a table is worth it only when several people deliver different cells.

**QA?** No change. Existing guidance already separates directed checks from independent play. #434 and #883 needed that check to run earlier, on the finished screen. That is scheduling, not wording.

**One gap I can't close from here.** Lumina works in ChatGPT Work and has confirmed that AGENTS.md isn't loaded automatically in every conversation there. It is where this matters most. Zeke is adding this to Lumina's own instructions:

> When you turn an owner decision into an assignment, list the cases the decision covers, the cases this slice takes and the cases still owed, in the same comment. If an engineer names a case you left out, answer whether it is excluded or owed.

## Does it work on past cases?

I read each case as if the new text had applied. This is a paper check with hindsight. It shows whether the wording points the right way, not whether agents will follow it. I ran no agent trial.

| Case | What the new text leads to | Result |
| --- | --- | --- |
| #873 | The assignment lists five families as owed. Foundry still builds one mill | Pass |
| #943 | Deep names Tier I and five families as undecided. Recovery stays mill-only | Pass, if Deep notices the exception |
| #740 | Foundry names firearms and accessories as undecided, where the assigner acts on it | Pass |
| #571 | "Other screens" prompts a look at the plain belt | Likely. It relies on knowing E opens two screens |
| #891 basic rotation | Intact pickup is named as deliberately excluded. The gate stays | Pass |
| #246 and #719 pilots | One target and one deck. No extra building | Pass |
| #174 | A new wire is only "nice to have" | Partial. The rule doesn't ask whether something already exists. AGENTS.md does |
| #834 | One question about machines, asked before the PR | Pass. Already done well |
| #895 | Needs someone to recall a rule from ten days earlier | **Weak** |
| #434 and #883 | The reviewer question says to answer from the screen | **Weak.** Someone who knows the code can still miss it. See the fresh case below |
| #399 | "Pass every test and still leave it unfinished?" | Possible, not certain |

### A fresh case: locked recipes in JEI

After this report was written, Zeke found that the Compact Water Mill recipe says only "Prove a working geared water-wheel line." Lumina drafted an issue covering every gated recipe. It wasn't part of the audit, so it is a fairer test. I checked it against source at `2aff8ad0`.

- **Preventing it: fail.** "Name the rest" would not have caught this. All 60 plans treat their requirements the same way, so no case was left out. The words were the problem. The reviewer line said to answer "from the screen", which someone who knows the code could wave through. It now asks whether a player who doesn't know the code could tell what to do next. That is a better question, but it still isn't a substitute for a fresh player.
- **Fixing it: pass, with a warning.** Naming the cases turned one report into the full set. But the draft's list came from text keys, and two of its fifteen entries gate nothing. `IntegrationPlan.java` says of Crusher grit and Quarry fines, "Optional Works runs. No plan requires them." Lists should come from behavior.
- **What naming the rest adds here.** The same messages appear in the Project Table tooltip and in golem fabrication. Ada's Supply Shelf has separate unlock text in JEI.

**The main risk** is ritual: "Named, not built: none" on every PR. The text says to stay silent when there is nothing to name. If empty lines appear anyway, remove the PR line first.

**Checks run.** `agent_skills.py sync` and `check` found no problems. The 10 skill tests and 17 learning tests pass. `codex_discovery.py` was not run because this container has no Codex. No game code changed, so no GameTests were run.

## Coverage and limits

- **Inventory.** Numbers 1 to 950 have no gaps: 308 issues (84 open, 224 closed) and 642 pull requests. GitHub's search totals agree. To reproduce, page through `gh api "repos/zekenaulty/Coppermine/issues?state=all&per_page=100&page=N"` and drop entries with a `pull_request` field. Comments come from `issues/comments` and events from `issues/events`.
- **Depth.** The `depth` column in [issues.csv](issues.csv) is honest about this. 255 issues were judged from a digest: title, opening and closing text, and last comment. 52 had most of the body and selected comments or PRs read. #873 was read as a full thread. A digest can miss a scope problem raised mid-thread, so treat 17 as a minimum.
- **Pull requests.** I read the bodies of about a dozen and searched the text of the rest. I didn't review the 642 individually.
- **Edit history.** GitHub's GraphQL API isn't available here, so I couldn't see earlier versions of issue bodies. For #873 I relied on timestamped comments.
- **Owner decisions** mostly reach GitHub through Lumina. I can't see the original conversations. Some narrowing may have been your choice and gone unrecorded.
- **Gameplay was not tested.** Statements about current behavior come from source and existing reports.

## For coordination

Recorded only. I changed no issue and assigned nothing.

- Accessories still share one investment limit. Intended?
- #895 asks for other gear that can be destroyed with progress on it to be flagged. I found no list.
- #873's five remaining families and #950 are already assigned.

## Decisions

1. **Placement: settled.** The shared principle goes in AGENTS.md and the procedure in the issue skill, as proposed here.
2. **Lumina's instructions: settled.** Zeke is adding the two sentences directly.
3. **Who answers "undecided"? Settled.** Lumina resolves omissions within established product intent and brings consequential gameplay decisions to Zeke.
4. **Merging: open.** The proposal stays inactive until the owner approves it.

If you accept it, look again after about ten sliced assignments. Count how many named the rest, how many gaps you still found by playing, and whether anyone built something merely named.
