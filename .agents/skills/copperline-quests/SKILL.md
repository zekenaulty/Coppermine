---
name: copperline-quests
description: Adds or changes Copperline quest cards, journal entries, quest rewards and Ada's Supply Shelf. Covers authoring chapter JSON, compiling it to FTB Quests SNBT and the native journal, and committing only the generated files that really changed. Use when a feature needs a quest card, when a quest check or quest-count GameTest fails, or when reviewing a quest draft.
---

# Author Copperline quests

The source of truth is `coppermine/content/chapters/*.json`. Everything under `coppermine/overrides/config/ftbquests/` and `coppermine/src/main/resources/data/coppermine/copperline/journal.json` is generated. Never edit generated files by hand.

## Read before writing

- Apply the [balancing guidance](../../../AGENTS.md#balance-recipes-and-machines) to rewards, prices and progression gates.

- [Authoring guide](../../../docs/authoring.md): fields, tasks, facts, rewards, stable IDs, the Supply Shelf and integration plans.
- [Chapter schema](../../../coppermine/schema/chapter.schema.json) and [reward catalog](../../../coppermine/schema/rewards.json): what a card may contain.
- [Profile outputs and verification](../../../docs/capabilities/systems.md#from-a-proposed-card-to-a-working-machine) for the four FTB bundles, graph checks, personal lessons and shared claims.
- The chapter you're extending. Copy its coordinate spacing and prerequisite style.

## Rules that protect existing saves and the story

- **Slugs are permanent save identity.** A quest's slug, plus its chapter's slug, makes its saved ID. You can move a card, retitle it, reword it or reorder its tasks. Renaming a slug orphans players' progress unless there's a deliberate migration.
- **Claims need evidence.**
  - Prose may only claim what a task witnesses. An `advancement` task proves a world event.
  - An `item` task proves the team holds something. Item tasks never consume, and a GameTest checks that.
  - A `checkmark` proves only that the player clicked it.
- **The Do line must work alone.** Task titles become the card's first line. Write an action, its input and the quantity, checked against the real advancement or Java, per [Do lines](../../../docs/authoring.md#do-lines). Ada's voice belongs in `text`.
- **Show every separate requirement.** One FTB task can hide several server checks. List each in the task's `needs`, so the card can say which one this player still owes. Don't split the task: that changes saved IDs and progress.
- **Journal facts must be earned.** A journal entry's `facts` must be advancements on the card or its prerequisite chain.
- **Rewards come from the catalog.** Chapter JSON can't carry commands, arbitrary items, currency or advancement grants.
- **New items need recipe advancements.** A new craftable item usually needs its recipe advancement under `coppermine/src/main/resources/data/coppermine/advancement/recipes/`, unlocked by the step before it.

## Procedure

1. Edit the chapter JSON. Use Python 3.11+ with no extra packages.
2. Run `py -3 scripts/quests.py build`. Record the current chapter, profile, journal and output counts.
3. Find the real changes. `build` rewrites every generated file with LF endings. With `core.autocrlf=true`, `git status` can flag all of them even when nothing changed. `git diff --stat` lists only content changes:

   ```bash
   git diff --stat
   git status --short
   ```

   Review the four bundles, journal, glances, shop advancements, reward table and lesson fixture. Stage only intended changes. Preserve unrelated edits.
4. Run `py -3 scripts/quests.py check`. It must pass, because it compares a fresh rendering with the files on disk.
5. Run `py -3 scripts/quests.py preview` if you touched journal text, and read the entry in context.
6. Run the GameTests that cover quests, per [copperline-verify](../copperline-verify/SKILL.md). A new item-task card moves the pinned count in `BeltQuestDetectionGameTests`; update it in the same commit.

## Recipe and compiler changes

Use [the progression checks](../../../docs/audits/progression-checks.md) for a committed revision. Compare both the book graph and the player's production route. A team task does not establish personal fabrication knowledge or identify the collector. When changing compiler reads or writes, update [the Gradle declarations](../../../gradle/guidance.gradle) and compare warm and clean builds with `python3 scripts/audit_quest_generation.py expert rewards lessons mesh` in a prepared checkout. A skipped task alone gives no evidence that the generated files match.

## Supply Shelf and shop prices

`coppermine/src/main/resources/data/coppermine/copperline/shop.json` generates the Supply Shelf chapter and its `coppermine:shop/offer/<id>` advancements. To change prices or offers, edit that file and run `build`. The shelf is always the last chapter.

## Drafts from a writer or model

`py -3 scripts/quests.py review-draft <draft.json>` compiles a candidate next to the approved graph without writing anything. A passing review doesn't mean a real player can perform the task, or that the task is fun. A person still decides.

## Context for a writer

`py -3 scripts/quest_context.py --around <chapter.quest>` prints the accepted card, its neighbours, the facts it can reference and the reward catalog. It reads approved sources only.
