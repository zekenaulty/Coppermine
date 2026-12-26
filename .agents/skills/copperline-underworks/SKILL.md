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

Use `python`, or `py -3.13` with `scripts/underworks/requirements.txt` installed. `py -3` lacks `jsonschema` on the owner's workstation.

```powershell
python scripts/dungeon_studio.py build docs/dungeon-studio/last-shift-bellworks.json --out .local/rooms/new-folder
```

- **Offline build.** At the [#605 baseline](../../../docs/capabilities/encounters.md#reproduce-offline), the current namespace produced Bellworks digest `fe45433b`. The earlier `0c506725` predates the rename. The build writes `preview.html`, `room.nbt`, `encounter.json`, `checks.json` and a review ZIP. The output folder must be new.
- **Native trial.** Run `.\gradlew.bat --offline --console=plain -Pcoppermine -PcopperTests -I gradle/dungeon-studio.gradle "-PstudioPack=<zip>" runGameTestServer`, then look for the `studio_draft` batch. CI can't run this harness, so it is a valid reason for a local GameTest run under the [copperline-verify](../copperline-verify/SKILL.md) policy. Say so on the pull request.
- **Human or other-model authors.** Use `dungeon_studio.py prompt` and an offline build of their reply.
- **Paid requests.** `dungeon_studio.py generate` and `dungeon_library.py generate` call the paid Responses API. Ask the owner first, use one request, and read the receipt before retrying.
- **Library.** Run `python scripts/dungeon_library.py check`. If it fails, [compare rebuilt bytes and historical IDs separately](../../../docs/capabilities/encounters.md#library-migration-evidence). Preserve append-only order and saved identities. Keep `admit` and `publish` out of verification. They can change the checkout or attempt a merge.

## Rules

- **One seal per encounter.** Exactly one `coppermine:survey_vault`, with the entry at the floor plane, a walking route to the final room in every rotation, and dry floor for guardians.
- **Inputs must hold state.** Encounter inputs are sampled every five ticks. Use levers and stone buttons, not one-tick pulses.
- **Loot.** Loot containers hold a loot table and no items, so Lootr gives each player their own share. An opened survey vault keeps its loot table.
- **Existing worlds keep their rooms.** Explored courts keep their original layout and claims. Only fresh courts use a changed pool, so a change can't fix rooms that are already generated.

## Verify

- **GameTests:** the `Dungeon*GameTests` classes, `UnderworksCourtGameTests`, `SurveyGameTests` and `ExpeditionGameTests`, through [copperline-verify](../copperline-verify/SKILL.md). The filter matches method and batch names, so check the batch lines.
- **Offline:** `python -m unittest discover -s scripts -p 'dungeon_studio_test.py'` (9 tests) and `python scripts/dungeon_library.py check`.
- **What tests don't measure.** Pathfinding, combat balance, lighting and how a room reads. A studio trial isn't human approval. Ask the owner to walk the room via [copperline-playtest](../copperline-playtest/SKILL.md).
