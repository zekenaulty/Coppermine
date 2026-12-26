---
name: copperline-villages
description: Builds or changes Copperline village buildings and layouts. Covers survey-village pools, job houses, the industrial district, studio districts and fort towns, WorldEdit templates, and picking up the owner's Proving Ground edits. Use when adding or editing a village building, changing village generation, or deciding which script owns a structure template.
---

# Copperline villages

For a blocked route, identify the placed template and rotation first. See [stairs, landings and resident checks](../../../docs/capabilities/villages.md) and [the rebuild order](../../../docs/capabilities/authoring.md). For a design change, start with the [shared authoring procedure](../../../docs/content-authoring.md).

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
| Astra-designed plots, estates and islands | `scripts/village_astra*.py` and the [saved edition](../../../docs/village-studio/astra/README.md) | Replay the [second pass and island profiles](../../../docs/village-studio/islands/README.md#repeat-the-second-pass-offline) separately. The estate and island builders write to the checkout when run directly. |

## Replay or propose a village design

Use Python 3.11+ with [studio requirements](../../../scripts/underworks/requirements.txt) and assertions enabled. Keep `COPPERMINE_OFFLINE=1` for routine work. From the root, run `python scripts/author_content.py replay pilot --out .local/street` in a new folder. Other tasks are `landmarks`, `citadel`, `towns`, `islands`, `astra` and `revision`.

1. **Check the inputs.** [Pilot Street](../../../docs/village-studio/README.md#authorship-and-construction) binds all three protected workshops to one reviewed edition. [Astra](../../../docs/village-studio/astra/README.md#check-the-original-parents) verifies the source inventory, all eight decisions and receipts. The queue's `run` and `revise` and the [island builder](../../../scripts/village_astra_islands.py) are offline. Recover missing inputs and investigate any changed parent. Preserve original authorship and receipts.
2. **Select the scope.** Only `astra` and `revision` require `--batch` from 1 to 8. A preview replaces one batch and holds all later decisions fixed. Verify their continuity. For a previously reviewed candidate, use `--saved` and the independently recorded `--receipt-sha256`.
3. **Submit a new design.** Export a `brief`, then use `agent` with the author's identity, local design and matching brief. Use `--revise` with the prior directory to keep an audit trail. Only `provider` can make a paid village request. It requires separate owner approval for the call, an explicit model and `--allow-paid`. Reconcile uncertain responses before any further request.
4. **Review the candidate.** Compare compiled cells, access, residents and handoffs. Run the applicable isolated review profile for a candidate ZIP or overlay. Record the local reason and evidence separately from full PR CI.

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

- **Script checks.** The [offline verifier](../../../scripts/verify_authoring.py) checks jobs, works, schematics and expedition templates, runs studio regressions and compares regenerated outputs. It requires exactly one prepared client-extra artifact. For focused checks, use `--check` on the owning generator where supported. Follow [CI coverage and local exceptions](../copperline-verify/SKILL.md).
- **GameTests:** `VillageJobGameTests`, `VillageWorksGameTests`, `VillageIndustryGameTests`, `VillageGroundGameTests`, `VillageLegacyLayoutGameTests`, `NearbyVillageGameTests` and `ProvingGroundGameTests`. CI runs them on every pull request; read the result as [copperline-verify](../copperline-verify/SKILL.md) describes.
- **In the client:** the Proving Ground showcase stands every building on its own plot. Use authorized disposable checks for movement and save owner review for judgment calls under [copperline-playtest](../copperline-playtest/SKILL.md).
