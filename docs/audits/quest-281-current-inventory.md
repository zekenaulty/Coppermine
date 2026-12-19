# Current quest inventory — #281

Source revision: 046ce2569165bbf38c346818daddc8656852388d. Historical comparison: e6400fb0ace034bab6522d5d20e1d32bb3105b8e.

| Chapter | Cards |
|---|---:|
| homestead | 12 |
| fieldwork | 16 |
| resonance | 14 |
| postmarks | 4 |
| assay | 7 |
| hydraulics | 10 |
| fanworks | 4 |
| quarryworks | 28 |
| toolmaking | 30 |
| end_journey | 7 |
| underworks | 6 |
| village_works | 5 |
| village_industry | 15 |
| power_line | 10 |
| supply_shelf | 107 |

168 authored nodes, 156 edges, 31 roots, 84 leaves, maximum depth 8, 137 optional. No missing references, cycles or exact within-chapter coordinate collisions. Shelf: 99 offers, 8 headers, 107 unique cards and 107 tasks, 90 invisible, no explicit quest dependencies. Total 275 cards.

## Reproduce

At the pinned revision, parse demo/content/chapters/*.json; key each quest by chapter.id + "." + quest.id. Edges are requires entries. Count roots with no requires, leaves never referenced, and depth recursively as max(parent depth + 1), roots zero; reject cycles and missing references. Group coordinates by chapter,x,y. Parse generated demo/overrides/config/ftbquests/quests/chapters/*.snbt as JSON (the inspected serialization is JSON-compatible). Compare chapter IDs and map quests by generated id at both revisions; compare tasks, rewards, dependencies and dependency_requirement fields. Compare authored tasks, facts, rewards, requires and journal against quest-281-baseline.json. This is a read-only audit, not a replacement generator.

## Compatibility

All 165 historical authored identifiers and inspected semantic fields retained. Added quarryworks.fiber_mesh, toolmaking.work_belt, toolmaking.belt_drawer. All 15 generated chapter IDs and 272 historical card IDs retain inspected task, reward and dependency definitions. Nine cross-chapter edges unchanged. Compiler scripts/quests.py lines 349–353 emits stable dependency IDs and both hide_until_deps_complete and hide_details_until_startable. Native dependency defaults and saved-world migration remain unverified. Exact coordinate uniqueness is not a client visual review.

## Validation

[Authoring](https://github.com/zekenaulty/Coppermine/actions/runs/50418730280) succeeded. [GameTests](https://github.com/zekenaulty/Coppermine/actions/runs/50418730561/job/155563347477) all 1208 required passed, build 3m40s. Actual earned-start pacing, two-client shelf visibility and owner approval for structural redesign remain outstanding.
