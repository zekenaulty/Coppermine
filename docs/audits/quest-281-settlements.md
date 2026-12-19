# Agriculture and settlements — #281
Reviewed current main 59730725a4fd604627e2219af1bd53c5f54a4cc5; research branch remains isolated. Homestead and Village Industry chapter blobs match branch; Village Works changed (noticeboard card). Preserve concurrent changes.

Homestead: independent wheat, cane, timber and mineral production. Composter recipe guidance uses slabs and renewable greens, not gravel; hammer prerequisite is instructional only. Spring recipe uses four stone bricks, four cobble and water bucket; cane prerequisite is unrelated. Loam converges mineral and organic inputs, with mixer and gardener alternatives. Pots require fired clay, not necessarily completing loam card. Gardener fabrication requires kiln lesson and both pots; timber quest is not a direct recipe gate. Existing companion recovery cards are exceptional recovery, not ordinary progression. Candidate independent food, forestry, water and soil branches, converging on pots and powered gardener. Gardener implementation records actual harvest, planting, watering, compost and tool work; teach retained output and stock management.

Village Works: letter is orientation, noticeboard is new independent witnessed card. Walk, canopy, garden are parallel commissions; depot has actual 180 local reputation gate. Do not require unrelated civic project completion when reputation suffices. Preserve local trust and reputation semantics.

Village Industry: charter is orientation, 14 parallel commission cards. Runtime checks local village/job ranks and reputation; stage counters must advance beyond recorded baseline. This is a strong model for operation-based quests. Keep commission rewards owned by runtime, avoid duplicating them in FTB. Candidate presentation groups: milling/crushing/washing/refinery; worker production (press/mixer/gardener); logistics (dispatch/freight); civic storage; forestry and ore dressing. Do not impose sequential quest gates on independent commissions. Contract declarations:

        new Contract("ore_mill", Role.LINE_FITTER, "Mining", 1, 1, 0, 768, 768, "mycraft:fiber_mesh", 1, ""),
        new Contract("ore_crusher", Role.LINE_FITTER, "Mining", 2, 2, 100, 1536, 1536, "create:chute", 8, ""),
        new Contract("wash_mill", Role.ARMORER, "Mining", 3, 1, 180, 2048, 2048, "create:fluid_pipe", 8, ""),
        new Contract("wash_crusher", Role.ARMORER, "Mining", 5, 3, 500, 4096, 4096, "mycraft:iron_mesh", 1, ""),
        new Contract("quarry_station", Role.LINE_FITTER, "Mining", 2, 2, 100, 1536, 1536, "mycraft:copper_mesh", 1, ""),
        new Contract("refinery_crew", Role.TOOLSMITH, "Building", 4, 2, 350, 3072, 3072, "mycraft:andesite_storage_matrix", 1, ""),
        new Contract("press_shed", Role.ARMORER, "Building", 1, 1, 0, 1024, 1024, "create:iron_sheet", 8, ""),
        new Contract("mixer_shed", Role.TOOLSMITH, "Building", 1, 1, 0, 1024, 1024, "create:basin", 1, ""),
        new Contract("gardener_yard", Role.FARMER, "Harvest", 1, 1, 0, 1024, 1536, "mycraft:crop_pot", 1, ""),
        new Contract("dispatch_post", Role.CARTOGRAPHER, "Building", 1, 1, 0, 1024, 1024, "mycraft:spring_cell", 1, "create:shaft"),
        new Contract("freight_yard", Role.CARTOGRAPHER, "Building", 3, 2, 200, 2048, 2048, "mycraft:copperline_conduit", 8, "minecraft:copper_ingot"),
        new Contract("watch_store", Role.MASON, "Building", 1, 1, 0, 768, 768, "minecraft:lantern", 12, ""),
        new Contract("lumber_mill", Role.SAWYER, "Harvest", 1, 1, 0, 1024, 1024, "mycraft:tree_pot", 1, "minecraft:bone_meal"),
        new Contract("dressing_works", Role.ORE_DRESSER, "Mining", 2, 1, 100, 2048, 2048, "create:millstone", 2, "")

Sources:
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/content/chapters/00-homestead.json
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/content/chapters/09-village-works.json
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/content/chapters/12-village-industry.json
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/src/main/resources/data/mycraft/recipe/spring.json
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/src/main/java/dev/mycraft/copperline/VillageCommissions.java
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/src/main/java/dev/mycraft/copperline/VillageIndustry.java
- https://github.com/zekenaulty/Coppermine/blob/59730725a4fd604627e2219af1bd53c5f54a4cc5/demo/src/main/java/dev/mycraft/copperline/GardenerGolemEntity.java

No gameplay edits or tests. Verify individual contract stage predicates and remaining agriculture recipes before promotion. Next exploration, resonance, postmarks, underworks and End journey.

## Continuation verification (cce02298d067c3f53f292ca6f1a5727cb8421e20)

Fourteen contract advancement cards plus one charter match fourteen runtime contracts. Current VillageSchematics merges 17 ordinary plans and two works plans; legacy v1 is separate. Lumber mill requires sawing at [6,1,12] and declares dropoff [5,1,9]; dressing works requires grinding at [10,2,18] and sluicing at [10,1,12]. Source: works_dictionary.json, generated by scripts/village_works.py. Production receipts bind stage counters to machine position, dimension and UUID; acceptance captures baselines and completion requires fresh work. VillageWorksGameTests checks real output and proof receipts. Authoring run 50413739666 succeeded; GameTests job 155546373055 explicitly passed all 1208 required tests. Earlier run 50412269698 timed out in silentcontestrequiresleverandwitnessbeforeitpaysthecrew; root cause unknown. Remaining: individual receipt producers, delivery predicates, agricultural recipes and worker transactions. No gameplay changes or measured pacing.

## Continuation verification (e7e6dadea586c815123ed720e9dac9e3afc85b73)

Spring: 4 stone bricks, 4 cobble, water bucket; no cane. Hand loam: 2 gravel, 2 sand, bone meal -> 4 dirt; mixing sand, gravel, clay ball -> 2 dirt. Crop pot: flower pot, 3 terracotta, dirt; tree pot: 6 terracotta, 2 dirt. Gardener: both pots, casing, 2 shafts, cogwheel; kiln gate. Homestead cane-to-spring, loam-to-pots and timber-to-gardener are instructional candidate edges, not direct recipe gates. Preserve IDs and facts pending owner review.

Runtime job 155551699534: 2026-12-19T00:10:20.7079648Z [00:10:20] [Server thread/INFO] [minecraft/GameTestServer]: All 1208 required tests passed :); 2026-12-19T00:10:24.5984054Z BUILD SUCCESSFUL in 4m 47s; 2026-12-19T00:10:24.9402093Z [00:10:20] [Server thread/INFO] [minecraft/GameTestServer]: All 1208 required tests passed :). Static findings, not measured pacing.
