# Bulk assay with real Create fans

Five NeoForge GameTests checked Create 6.0.10 on Minecraft 1.21.1. Each fixture used two real Encased Fans, driven eastward at 128 RPM by test motors. One blew past a lava source and the other past a water source. An iron-bar grate kept the liquids out of the processing area. The tests verified the airflow type before adding samples. No recipe was called to produce the measured outputs.

| Input and route | Observed output |
|---|---|
| One dry fines pile on a depot in lava air | One matching ingot for each of iron, copper, zinc and gold |
| One dry fines pile on a depot in water air | Two matching washed grain piles for each metal |
| The two washed piles moved to a depot in lava air | Two matching ingots for each metal |
| Two washed piles lifted and re-fed into water air for 335 ticks | The count remained two for every metal, even with the original stack's processing state cleared |
| Nine unpacked iron fines on a depot in lava air | Nine iron nuggets |
| Nine unpacked iron fines as a dropped item stack | Nine iron nuggets in lava air, or eighteen washed iron grains in water air |

The two loose item stacks were kept in their currents by a stone backstop. The tests confirmed that neither touched liquid. With Create's default `fanProcessingTime = 150`, each depot conversion in this fixture was first visible 153 game ticks after insertion. Each loose-stack conversion was first visible after 156 ticks, including the time for the fan to acquire the entity. These measurements apply to the small stacks in this fixture. Create increases the processing interval for larger stacks.

**Keep finished metal out of the intake.** The ingot produced on its depot stayed there through another 335 ticks of hot airflow. A fresh iron ingot offered to the same type of hot airflow disappeared. A working line should route its finished products away from the hot input.

The pinned Create blasting implementation checks ordinary smelting recipes first and falls back to blast-furnace recipes. This explains why the new pile recipes work with an ordinary lava fan. [Pinned Create fan processing source](https://github.com/Creators-of-Create/Create/blob/ac0c444d9828da3453ae8cc65338e8de063286fb/src/main/java/com/simibubi/create/content/kinetics/fan/processing/AllFanProcessingTypes.java).

To repeat the checks as part of the workspace suite, run `.\gradlew.bat runGameTestServer -Pdemo -PcopperTests --project-cache-dir .gradle/copper-tests`. [Five GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/BulkAssayFanGameTests.java) · [Server observations and elapsed ticks](bulk-assay-server-receipt.txt).

## Packing and recipe lookup in survival

A separate Minecraft client ran the packaged Copperline 0.13.0 JAR with SHA-256 `a90086136c185863f7e80196f68195620ee1ff0a1690be6ec2edcd98711ba3b9`. The fixture supplied nine loose Iron Fines and a crafting table in a fresh survival world with commands disabled. The player placed one fine in each of the nine crafting slots and took the resulting Iron Fines Pile. Both sides of the connection reported one pile and zero loose fines. The client saved and closed its disposable world.

JEI showed the nine-to-one [Crafting recipe](bulk-assay-packing.png). Looking up the pile's uses offered smelting, blasting, fan washing and fan blasting among the results. The [Bulk Blasting screen](bulk-assay-heating.png) displayed one matching recipe, with the lava fan above an arrow from the dry pile to one iron ingot. [Connected client observations](bulk-assay-client-receipt.txt).
