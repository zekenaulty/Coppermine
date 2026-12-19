# Equipment and worker specialization — #281
Pinned 19127345513cf3b5c28fdb30c48f3b4f92852bb5; static audit.

## Equipment
Toolmaking combines 28 cards spanning tool practice, investment, functions, materials, weapons, workers and references. Candidate independent branches: Omni-Tool use -> practice/grade -> slots; material investment -> core/traits; equipment bench -> treatments and utility functions; armor -> exploration/defense practice -> fittings; ranged equipment -> ammunition/use -> rank-specific fittings. Keep item identity. EquipmentProgress confirms armor rank max 12, practice threshold 16*r*r, slots 1+rank/3 and 32 investments. Do not equate player skill, item practice and worker practice. Existing reference cards should remain accessible independently. Review bronze->rose gold/steel and invested->treated edges against actual bench gates before removal. Shotgun and pistol are distinct equipment paths; shared ammunition is not a reason to require pistol ownership. No weapon balance changes.

## Workers
Gardener integration requires kiln; inputs crop pot, tree pot, casing, two shafts, cogwheel. Mixer and Press integration require golemwork; Artisan also requires golemwork and physically consumes assembly, mixer, press, crucible and drawer. Mechanical Assembly is ordinary shaped crafting with brass components and no golemwork field. Its quest currently requires gardener fabrication, so candidate remove that instructional coupling after checking inherited facts. Preserve genuine golemwork fabrication gate for mixer/press/artisan. Companion is ordinary shaped crafting and is also provisioned in shared starts; do not require industrial workers first.
Candidate trunk: workshop and first worker operation -> independent agriculture, mixing, pressing, assembly, companion support. Actual gardener discovery unlocks mixer/press; artisan converges on physical workers. Teach deployment, power, target selection, supplies, completed output and stock limits separately from fabrication. GolemSkills awards worker practice on completed units, with separate discipline/tree ranks; no player skill or tool XP transfer. Avoid claiming that possession demonstrates automation. Verify workstation, rationing, mobile docking and deployment receipts before adding witnessed tasks.

## Evidence
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/content/chapters/08-toolmaking.json
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/java/dev/mycraft/copperline/GolemFabrication.java
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/java/dev/mycraft/copperline/GolemSkills.java
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/java/dev/mycraft/copperline/GolemWorkstation.java
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/java/dev/mycraft/copperline/EquipmentProgress.java
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/resources/data/mycraft/recipe/integration/gardener_golem.json
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/resources/data/mycraft/recipe/integration/mixer_golem.json
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/resources/data/mycraft/recipe/integration/press_golem.json
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/resources/data/mycraft/recipe/integration/artisan_golem.json
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/resources/data/mycraft/recipe/mechanical_assembly_golem.json
- https://github.com/zekenaulty/Coppermine/blob/19127345513cf3b5c28fdb30c48f3b4f92852bb5/demo/src/main/resources/data/mycraft/recipe/companion_golem.json
No gameplay changes, compiler or runtime tests. Candidate graph only; remaining equipment fitting recipes and worker operation semantics need detailed verification.

## Continuation verification (e7e6dadea586c815123ed720e9dac9e3afc85b73)

ProjectTableEntity supports four leases, retains unloaded workers, reconciles loaded identity/location. Simulated drawer withdrawal and remainder return, container fluid return and all-output deposits commit only on success. Mixer, Press and Artisan require golemwork; ordinary Assembly recipe does not. Artisan consumes all three workers plus crucible and drawer. GolemDockDriveGameTests, GolemCraftingRegressionGameTests and WorkerProductionGameTests cover drive, persistent preparation, shared deficits, stock targets, paid outputs and idle XP. Fabrication is not operation. Candidate Assembly independence requires inherited-fact and owner review.

Runtime job 155551699534: 2026-12-19T00:10:20.7079648Z [00:10:20] [Server thread/INFO] [minecraft/GameTestServer]: All 1208 required tests passed :); 2026-12-19T00:10:24.5984054Z BUILD SUCCESSFUL in 4m 47s; 2026-12-19T00:10:24.9402093Z [00:10:20] [Server thread/INFO] [minecraft/GameTestServer]: All 1208 required tests passed :). Static findings, not measured pacing.
