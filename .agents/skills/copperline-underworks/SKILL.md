---
name: copperline-underworks
description: Builds or changes Underworks dungeon content. Covers the dungeon dimension's decks and rooms, survey vault courts and their encounter definitions, room studio drafts, the shared room library, the fight halls and the counterweight gallery, and survey vault ruins in the home worlds. Use when adding or editing a dungeon room or encounter, reviewing a studio draft, picking up the owner's court edits, or changing dungeon generation.
---

# Underworks content

## Names, as the code uses them

| Term | Meaning | Owned by |
| --- | --- | --- |
| **The Underworks** | The dungeon dimension, `coppermine:dungeon`. It has 23 decks, with floors from Y −48 to 304, each a grid of 64 × 64 rooms. | [docs/dungeon-world.md](../../../docs/dungeon-world.md) |
| **Room purpose** | Hold, stairwell, vault court, junction, gallery, cistern, crypt or workhall. | `DungeonLayout`, which owns room selection and compass predictions |
| **Dungeon Hold** | A team's claimed base, reached by Dungeon Gate or Hearthstone. | FTB team claims |
| **Vault court / survey vault** | A room with one `coppermine:survey_vault` seal. Its encounter has logic inputs, finite guardian waves, a gate and a one-time outlet. | The placed structure owns the encounter. The encounter runtime and shared ledger own its state. `DungeonProgress` grants personal advancements. |
| **Encounter definition** | Schema-1 JSON in `coppermine/content/dungeons/`: Boolean logic, latches, delays, sequences, waves, gate and indicators. No commands or scripts. | The validator bounds the graph, geometry and allowed guardians |
| **Room studio draft** | One authored room and encounter from a design JSON. | `scripts/dungeon_studio.py`, [docs/dungeon-studio/README.md](../../../docs/dungeon-studio/README.md) |
| **Room library** | Append-only batches of rooms that new Underworks cells draw from. Cells keep the catalog version they started with. | `scripts/dungeon_library.py` |
| **Fight halls, counterweight gallery** | The two arena courts and the piston puzzle court. | `scripts/dungeon_arenas.py`, `scripts/dungeon_puzzle.py`, both called by `scripts/expedition_templates.py` |
| **Survey vault ruins** | `lost_foundry`, `relay_archive` and `tide_pump` in the `expedition/v1/dungeons` pool, placed in the home worlds. | [docs/expedition-settlements.md](../../../docs/expedition-settlements.md) |
| **Monster arena** | Personal wave arenas. A separate system that shares some protection code. | [docs/monster-arena.md](../../../docs/monster-arena.md) |

See [Tide Pump from geometry to claim](../../../docs/capabilities/encounters.md#walk-tide-pump-from-source-to-reward) for the difference between circuit proof, a reachable interaction and a payout.

## Change a standard court

1. **Edit in the Proving Ground.** Use `/coppermine qa dungeons` to reach the wing, then edit with the Schematic Table and ledger beside the court. Follow [Review an Underworks court](../../../docs/proving-ground.md#review-an-underworks-court).
2. **Port the edit to its generator.** Each export's `owner` names it: `dungeon_arenas.py` or `dungeon_puzzle.py`. Port both the block edits and any moved encounter anchors in `coppermine/content/dungeons/`. Rotating the structure rotates every anchor with it.
3. **Regenerate.** Run `python scripts/expedition_templates.py`, then `python scripts/expedition_templates.py --check`. It rebuilds every expedition template and pool, but writes only the files whose content changed, so only your court should show in `git status`.

## Add a room through the studio

Use Python 3.11+ with [studio requirements](../../../scripts/underworks/requirements.txt) and assertions enabled. Follow the [shared authoring procedure](../../../docs/content-authoring.md) from the repository root. Keep `COPPERMINE_OFFLINE=1` for routine work.

```powershell
python scripts/author_content.py replay room --out .local/rooms/bellworks-01
python scripts/dungeon_library.py check
```

1. **Choose the source.** The default is Terra's [Bellworks draft](../../../docs/dungeon-studio/README.md#try-it-offline). Add `--room maras_dark_seed_363c60eb` to replay a shipped room by exact ID. Use a new output folder. Inspect `provenance.json`, `blueprint.json`, `checks.json`, `encounter.json`, `room.nbt`, `preview.html` and the review ZIP.
2. **Propose a change.** Use `brief room` to export the schema and example. Use `agent room` with the actual author, design and matching brief. Keep the original attempt and pass its directory to `--revise` for a correction. For a reviewed candidate, replay with both `--saved` and the independently recorded `--receipt-sha256`.
3. **Protect spending.** Only use `provider` or the room-specific `generate` commands with separate owner approval covering the model and number of calls, plus `--allow-paid`. Reconcile uncertain responses before any further request. Prefer replay of saved work.
4. **Rehearse the draft.** Follow the [isolated ZIP trial](../../../docs/dungeon-studio/README.md#run-a-native-trial). Require the `studio_draft` batch and a successful summary. Record the reason for the local harness and its log under [copperline-verify](../copperline-verify/SKILL.md).
5. **Protect published rooms.** The [library check](../../../docs/dungeon-studio/README.md#check-the-library-offline) verifies current payloads and the original eight identities separately. Add `--base` with the local target revision to protect later entries and their blueprints. Preserve catalog order, saved identities and historical hashes.
6. **Separate admission and publication.** Only [admit a reviewed batch](../../../docs/dungeon-studio/README.md#admit-a-reviewed-batch) on an isolated branch. It writes to the checkout. Recheck against the base. Use `trial` with the admitted IDs and a fresh log for focused native evidence. Require a pass marker per room and the required-test summary. Publish through [normal PR review and CI](../copperline-issue-flow/SKILL.md).

## Rules

- **One seal per encounter.** Exactly one `coppermine:survey_vault`, with the entry at the floor plane, a walking route to the final room in every rotation, and dry floor for guardians.
- **Inputs must hold state.** Encounter inputs are sampled every five ticks. Use levers and stone buttons, not one-tick pulses.
- **Loot.** Loot containers hold a loot table and no items, so Lootr gives each player their own share. An opened survey vault keeps its loot table.
- **Existing worlds keep their rooms.** Explored courts keep their original layout and claims. Only fresh courts use a changed pool, so a change can't fix rooms that are already generated.

## Verify

- **GameTests:** the `Dungeon*GameTests` classes, `UnderworksCourtGameTests`, `SurveyGameTests` and `ExpeditionGameTests`, through [copperline-verify](../copperline-verify/SKILL.md). The filter matches method and batch names, so check the batch lines.
- **Offline checks.** The [authoring verifier](../../../scripts/verify_authoring.py) includes dungeon and shared authoring regressions alongside the library check. It requires prepared client resources.
- **In the room.** Use [copperline-playtest](../copperline-playtest/SKILL.md) for repeatable client checks such as reaching the exit and seeing the indicators. Ask the owner about remaining judgment calls such as combat feel or how the room reads.
