# Energy progression — #281
Pinned 819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a; static audit only.

Power Line currently forces solar generation before wire, storage and dynamo lessons. The compact water dynamo recipe is a shapeless mill + electron tube + two wires; no solar witness. Wire is copper + two redstone. Battery is thermal cell + four copper sheets + four redstone. Candidate: independent hydroelectric, transmission and storage branches. Concentrated solar generator requires solar_array and four generators, two quartz, two redstone, lapis block; first_light is an instructional dependency, not recipe gate. Preserve actual solar_array gate. RefineryGenerator accepts compatible solar/glowstone generators, rack limit 16; night_shift is not a universal prerequisite. Candidate optional convergence of any compatible generator and advanced refinery. Preserve IDs and facts; check inherited facts before removing edges.

Thermal: independent panel, hearth and storage compression branches. Lava well integration requires kiln and accepts blaze burner or any of four solar hearth tiers; physical inputs include cobble crucible, tank, pipes and bricks. Refinery works requires quarry_mill and quarry_rolls, uses two cobble crucibles, deepslate core, gearbox, paired crusher and quarry refinery. Advanced refinery requires fan_wash and fan_blast, combines works, exchanger, kiln, washing chamber and table. No solar generator ingredient. Keep optional FE rack separate from industrial convergence. Nuclear alternative not assumed implemented.

Sources:
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/content/chapters/13-power-line.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/content/chapters/07-quarryworks.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/content/chapters/06-fanworks.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/java/dev/mycraft/copperline/PowerQuests.java
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/java/dev/mycraft/copperline/PowerGeneratorEntity.java
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/java/dev/mycraft/copperline/RefineryGenerator.java
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/java/dev/mycraft/copperline/SolarThermalContent.java
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/compact_water_dynamo.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/red_alloy_wire.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/battery.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/solar_generator.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/integration/concentrated_solar_generator.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/integration/lava_well.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/integration/refinery_works.json
- https://github.com/zekenaulty/Coppermine/blob/819fd0e8658aa6826ad9183864dc7fd0fc3bbf9a/demo/src/main/resources/data/mycraft/recipe/integration/advanced_refinery.json

Remaining: verify FE routing, thermal rates, remaining tier recipes and advancement triggers. No gameplay changes. Bulk inventory attempt exceeded tool-call limit; use bounded batches next time.
