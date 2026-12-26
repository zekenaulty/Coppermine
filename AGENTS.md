# Create: Coppermine

Build a Create-centered industrial game where players can keep physical machines or compact them without losing their investment. Start with [README](README.md), the [engineering runbook](docs/handoff/engineering.md) and the [project skills](docs/agents/README.md). Read the procedures relevant to the task.

## Start or resume

- Check the working directory, branch, status, nested guidance and current main. Inspect the actual source, tests and build configuration. Use an isolated branch or worktree. Preserve unrelated changes and leave other agents' checkouts alone.
- Use one primary GitHub issue per substantive workstream. Trivial authorized changes can stand alone. Read the issue, comments, owner decisions, reservations, active branches and PRs before claiming work. Coordinate overlapping files. Dependencies are advisory unless a technical prerequisite or owner decision requires waiting.
- On resumption compare the issue, PR head, diff and test revisions with current main. Recover useful commits and check for superseding work before starting over. Respect the owner's scope, including research and review gates.
- For blind work, seal the independent verdict before opening code, earlier results or lesson content. For other work, ask what earlier decision, correction or lesson might change what you do here. Check the issue thread and [work learning](.agents/skills/copperline-work-learning/SKILL.md). Run `python3 scripts/work_learning.py status` and search only for lessons that could change your decision.

## Identify every post

Several agents post through one GitHub account. Start every GitHub post with one bold identity line naming the agent, host, harness and model, with the reasoning or effort level and local or cloud execution where known. This covers issue and PR descriptions, claims, checkpoints, reviews, inline comments, CI reports, merge and closing notes, and handoffs. Repeat it in every post, even in the same thread. Write "unknown" or "not exposed" instead of guessing, and leave out secrets and account details. Keep existing attribution and issue references. The [identity guide](docs/agents/identity.md) has the format and examples.

## Keep work recoverable

The issue holds decisions and acceptance criteria. Git holds implementation. The PR holds review and verification. At meaningful boundaries, before long verification or anticipated interruption, record the issue, branch and SHA, completed work, decisions, evidence, remaining obligations, blockers and next action. Use the [handoff guide](docs/agents/continuity.md). Omit secrets, private transcripts and repetitive updates. Run independent work in isolation and leave the revision under test unchanged.

## Protect the game

- Preserve paid materials, inventories, identity, XP, upgrades, reservations and configuration through crafting, packing, compaction and portable transitions. Test loss, duplication and failure paths.
- Keep transactions, permissions and claims server-authoritative. Respect native placement and break events. Bound work per tick, traversal, entities and updates. Avoid forced chunk loads.
- Let Create own mechanical RPM, direction and stress. Keep transport domains independent. Redstone uses face and channel. Shafts use physical connections. Portable control modules stay inert.
- Reuse storage, installation, crafting, rendering and control infrastructure. Check installed APIs before adding adapters. Preserve meaningful machine use and seek owner decisions on progression changes outside approved scope.
- Separate routine controls from configuration and diagnostics. Verify interaction and appearance in Minecraft when available.

## Verify and deliver

- Follow [copperline-verify](.agents/skills/copperline-verify/SKILL.md). Compile locally. Run GameTests in GitHub Actions on the PR. Record the reason for any exceptional local suite. Check quests, Python tools and release packaging where relevant.
- Use [copperline-playtest](.agents/skills/copperline-playtest/SKILL.md) and [copperline-retexture](.agents/skills/copperline-retexture/SKILL.md). Obtain authorization for paid requests (Claude's limited standing art authorization is in copperline-retexture), launching a client on the owner's desktop, touching played saves or updating the shared installation. See copperline-playtest for disposable McBotty permissions.
- Review the diff against acceptance criteria. Check multiplayer, migration, persistence and conservation where applicable. Record the exact revision, commands, results, baseline failures and unverified behavior. Keep implementation, verification, merge, deployment and release distinct.
- When changing mod dependencies, locked versions, mixins, external integration points, or dependency assumptions, review and update the [dependency integrations reference](docs/dependency-integrations.md) (and [installed mods](docs/installed-mods.md) for lock changes) in the same PR.
- Resolve review findings. Push and merge within authorization and branch protections, following [copperline-issue-flow](.agents/skills/copperline-issue-flow/SKILL.md). Close an issue only when its acceptance conditions are met. Otherwise record what remains, likely failure risks and the next safe action.
