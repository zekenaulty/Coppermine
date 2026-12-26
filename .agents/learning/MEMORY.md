# Coppermine learning lane

Small, dated lessons that would save the next agent real time, with the evidence behind each and what would make it stale. Every agent working on Coppermine can read and add to it. Skills hold procedures; a lesson here holds the reason a procedure exists, or a finding that has no procedure yet.

## Use a lesson

- Use [work learning](../skills/copperline-work-learning/SKILL.md) and `python3 scripts/work_learning.py find wand reserve`. Fall back to `rg -i "wand|reserve" .agents/learning/records` and check supersessions if the helper is unavailable.
- Before relying on a lesson, read its `recheck` and check the source it cites. Current source, a newer owner decision or a later record can make it stale.
- A `candidate` is a lead, not an instruction. Only `accepted` lessons guide work, and only at their stated evidence level.

## Add a lesson

Add one when something cost real time and the next agent would hit it again:

- a correction from the owner;
- a failure that took a while to diagnose;
- a technique that worked and isn't written down anywhere else.

Don't record routine progress, a whole conversation, or what a skill or doc already says. If the lesson is really a step in a procedure, add it to that skill instead.

Write one JSON file per lesson in `records/`, named after its `id`. Never rewrite an earlier lesson: add a new one that names the old `id` in `supersedes`. Leave out secrets, local user paths, private chat text and raw logs; cite issues, PRs, commits and evidence folders instead.

## Record format

The fields follow version 1 of the lesson record that Codex's work-learning store uses, so a lesson can move between stores unchanged. The repository helper reads the scope marker directly, including in a fresh cloud checkout. The separate desktop helper may still need its own scope and locator update.

| Field | Meaning |
| --- | --- |
| `schema_version` | `1` |
| `id` | Lowercase and hyphenated; the same as the file name |
| `scope` | `coppermine`, as in [scope.json](scope.json) |
| `kind` | `preference` (how the owner wants work done), `practice` (a method) or `technical` (a fact about the code or tools) |
| `status` | `candidate`, `accepted` or `retracted` |
| `title` | The lesson in one short line |
| `trigger` | When it applies, with words someone would search for |
| `guidance` | What to do differently, and why |
| `evidence` | One to six objects with `kind` and `reference`, plus an optional `revision` and `note` |
| `recheck` | What would make it stale, or what to check before relying on it |
| `tags` | Up to twelve search words |
| `recorded_on` | The date, `YYYY-MM-DD` |
| `supersedes` | Optional list of earlier `id`s this replaces |

Evidence kinds are `user_instruction`, `source_review`, `offline_test`, `live_test`, `report` and `hypothesis`:

- An accepted `preference` needs a `user_instruction`.
- An accepted `practice` or `technical` lesson needs a `user_instruction`, a `source_review` or a test.
- A `report` or `hypothesis` on its own keeps a lesson a `candidate`.

`py -3 scripts/agent_skills.py check` validates every record against these rules.
