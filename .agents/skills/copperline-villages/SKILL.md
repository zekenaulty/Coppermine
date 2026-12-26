---
name: copperline-villages
description: Builds or changes Copperline village buildings and layouts. Covers survey-village pools, job houses, the industrial district, studio districts and fort towns, WorldEdit templates, and picking up the owner's Proving Ground edits. Use when adding or editing a village building, changing village generation, or deciding which script owns a structure template.
---

# Copperline villages

For a blocked route, identify the placed template and rotation first. See [stairs, landings and resident checks](../../../docs/capabilities/villages.md) and [the offline rebuild order](../../../docs/capabilities/authoring.md), including Pilot Street and revision parent mismatches.

## Find out who owns the template

Find the owning builder and its inputs before editing. An Astra plot can include an entire generated workshop. Port changes to the layer that owns those cells. Regeneration can overwrite hand edits to the output.

| Templates | Source of truth | Rebuild and check |
| --- | --- | --- |
| `structure/village/jobs/*`, pool `expedition/v1/jobs`, job sites and professions | `scripts/village_jobs.py`, plus the `scripts/village_house_*.py` builders | `python scripts/village_jobs.py`, then `--check`. Rules are in [docs/village-jobs.md](../../../docs/village-jobs.md). |
| `structure/village/v1/*` industrial district, plus `copperline/schematic_dictionary.json` | `scripts/village_schematics.py` | The dictionary holds the commission build-check cells, production proofs and Ponder scenes. Never overwrite these templates with a WorldEdit or Proving Ground export unless you migrate the dictionary too. |
| `structure/expedition/v1/*` (squares, fitter shop, dungeon rooms) and the `squares`, `homes`, `workshops`, `dungeons` and `underworks_courts` pools | `scripts/expedition_templates.py`, which also places `scripts/structure_loot.py`'s loot chests | `python scripts/expedition_templates.py`, then `--check`. Add a pool entry in its `pools()`, not in the JSON. |
| Buildings made in the game | WorldEdit `/we template save … --export` and `/we template pool add` | [docs/worldedit.md](../../../docs/worldedit.md#building-for-villages) |
| Studio districts: Pilot Street, Four Ages, Three Wards, fort towns | `scripts/village_studio.py`, `village_landmarks.py`, `village_citadel.py`, `village_towns.py`, and their JSON in `docs/village-studio/` | Each doc's "Rebuild" or "Reproduce" section builds a review ZIP for `gradle/village-pilot.gradle`. Start at [docs/village-studio/README.md](../../../docs/village-studio/README.md). |
| Sky and Ocean starter green, nine cottages, discoveries and their loot | [landfall.py](../../../scripts/landfall.py) | [First landfall](../../../docs/village-studio/islands/README.md#first-landfall-and-expeditions). Rebuild in a disposable tree, then compare decompressed NBT and loot tables. |
| Works quarter | [village_works.py](../../../scripts/village_works.py) | Run `python scripts/village_works.py --check`. Keep the dictionary, preview, pools and professions together. |
| Astra-designed plots, estates and islands | `scripts/village_astra*.py`, with saved editions in `docs/village-studio/astra/` | [docs/village-studio/astra/README.md](../../../docs/village-studio/astra/README.md). Use `village_astra_build.py` for saved designs. Ask before queue `run` or `revise`, studio `generate` or running the island author with missing inputs. [Island script](../../../scripts/village_astra_islands.py) can submit if both saved files are absent. |

**Expedition templates.** Since #273, `expedition_templates.py` owns every entry of the pools it writes and the loot chests in its templates, so a rebuild on a clean checkout changes nothing. `--check` exits with 1 and lists any file that has drifted. The other `expedition/v1` pools (`yards`, `greens`, `decor`, `jobs`, `works`) are not its own: `village_jobs.py` and `village_works.py` write theirs, and the rest are edited by hand.

## Rules a village building keeps

- **Entrance.** A horizontal `minecraft:building_entrance` jigsaw on the street face, at street level. `pool add` refuses a building without one, because the layout can't generate without it.
- **Resident.** A `minecraft:bottom` jigsaw at floor level targeting `minecraft:village/plains/villagers` gives the house a villager. Job houses need exactly one bed, one crafting table, one job site and one resident.
- **Palette.** Build in the base palette so world styles can repaint it. See [world styles](../../../docs/worldedit.md#world-styles-and-palettes).
- **Footprint.** Keep it near the vanilla plains houses. Plots reject a building whose box would cross a road, the industrial district or an earlier building.
- **Fences and panes.** A `coppermine:` template may hold plain, unjoined fences, panes and bars: they are joined when it loads, and the last piece of a site joins them to its neighbours (#573). A builder that places them block by block uses `BlockConnections.inPlace`.
- **Loot.** Loot containers hold a loot table and no items, so Lootr gives each player their own share. Job-site barrels and ports stay non-loot.
- **Tests never export into the source tree.**

## Picking up the owner's edits

The owner edits buildings in the Proving Ground and exports them. Follow "Picking up exports (for agents)" in [docs/proving-ground.md](../../../docs/proving-ground.md) and act on each export's `owner.kind`:

- **`script`:** port the diff into the owning script;
- **`hand`:** replace the shipped file;
- **`new`:** add the file and a pool entry;
- **`vanilla`:** ship an override or a copy.

To hand a fixed template back before a release, write it to `qa/inbox/` and ask the owner to run `/coppermine qa import`.

## Verify

- **Script checks:** Run `python scripts/village_jobs.py --check` with the pinned client-extra resources, `python scripts/village_schematics.py --check`, `python scripts/village_works.py --check` and `python scripts/expedition_templates.py --check` as applicable. If you changed a studio script, run its tests (`python -m unittest discover -s scripts -p 'village_*test.py'`). Use the interpreter with [studio requirements](../../../scripts/underworks/requirements.txt). Check [CI coverage and local exceptions](../copperline-verify/SKILL.md) and compare against [known failures](../../../docs/capabilities/README.md#offline-baseline).
- **GameTests:** `VillageJobGameTests`, `VillageWorksGameTests`, `VillageIndustryGameTests`, `VillageGroundGameTests`, `VillageLegacyLayoutGameTests`, `NearbyVillageGameTests` and `ProvingGroundGameTests`. CI runs them on every pull request; read the result as [copperline-verify](../copperline-verify/SKILL.md) describes.
- **In the client:** the Proving Ground showcase stands every building on its own plot. Use authorized disposable checks for movement and save owner review for judgment calls under [copperline-playtest](../copperline-playtest/SKILL.md).
