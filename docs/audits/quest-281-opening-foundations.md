# Issue 281 — Opening foundations (candidate design)

Baseline: e6400fb0ace034bab6522d5d20e1d32bb3105b8e. Authored graph inventory: [quest-281-baseline.json](quest-281-baseline.json). This is research, not approved quest changes.

## Observed
- Homestead wheat is a root requiring 16 wheat; Quarryworks first_hand_sift is an optional root with a long tutorial. Fiber Mesh uses four sticks plus four wheat OR four string. Its cobble recipe guarantees andesite and iron nugget; copper/flint bonus claims in the quest need runtime verification before relying on them.
- Toolmaking omni_tool is a root: two copper ingots, flint, two sticks. Fieldwork project_table is an optional root: copper, two planks, crafting table, barrel. Work Belt recipe: two leather, three copper ingots, string; no dedicated acquisition card in the authored inventory. Leather alternatives exist as recipe files but their full route remains to verify.
- Homestead pots depends on loam; actual recipes collectively require nine terracotta, flower pot and three dirt. Quest prose describes millstone clay dust and firing. The graph does not express those capabilities. Do not blindly require a particular millstone if alternative clay acquisition is legitimate.
- Current first_hand_sift prose combines initial use, skill rewards, future machines, multiple feedstocks and belt behavior. Split instruction by immediate player need while preserving existing quest ID.

## Candidate instructional graph
Starting resources -> first mesh -> first successful sift -> early material acquisition -> parallel Omni-Tool / Project Table / Work Belt / mechanical processing. Food and timber can proceed independently, leading to agriculture. Tool, table, belt and machinery each become a local specialization trunk. This is NOT a hard prerequisite graph: conventional mining and other legitimate material sources should remain valid. Verify start kits, hand-sifting code, actual copper/flint and leather routes, belt linking and recipe unlock semantics before deciding mandatory edges.

## Candidate changes
- Make first mesh and first successful use distinct teaching moments; preserve first_hand_sift identity. Consider a new mesh acquisition card only if useful.
- Add concise Work Belt acquisition/use guidance and link to equipment/portable automation. Verify auto-link behavior first.
- Reduce introductory prose; defer advanced mesh feedstocks, skill details and machinery to their own relevant cards/manuals.
- Show agriculture's clay/firing needs without forcing unrelated specialization. Preserve food and timber as parallel opportunities.
- No lootbox or balance change proposed at this stage.

## Pinned evidence
- [recipe/fiber_mesh.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/fiber_mesh.json)
- [recipe/fiber_mesh_from_straw.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/fiber_mesh_from_straw.json)
- [recipe/sifting/fiber_mesh_from_cobblestone.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/sifting/fiber_mesh_from_cobblestone.json)
- [recipe/omni_tool.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/omni_tool.json)
- [recipe/project_table.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/project_table.json)
- [recipe/work_belt.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/work_belt.json)
- [recipe/crop_pot.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/crop_pot.json)
- [recipe/tree_pot.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/tree_pot.json)
- [00-homestead.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/content/chapters/00-homestead.json)
- [01-fieldwork.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/content/chapters/01-fieldwork.json)
- [07-quarryworks.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/content/chapters/07-quarryworks.json)
- [08-toolmaking.json](https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/content/chapters/08-toolmaking.json)

## Next
Inspect HandSifting, starting world provisioning, belt/tool binding and alternative material recipes. Produce a world-aware acquisition graph and then prototype the opening guidance. Foldstone relationship research remains outstanding. No runtime tests or gameplay edits performed.
