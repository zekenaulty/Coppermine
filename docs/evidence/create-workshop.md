# Create in the Copperline workshop

These [dedicated GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/CreateWorkshopGameTests.java) ran with the pack's pinned Create 6.0.10, NeoForge 21.1.268 and Minecraft 1.21.1. The tests placed machines and supplies in disposable worlds. Create's own funnels, depots, chute and bearing did the work.

| Arrangement | Observation |
| --- | --- |
| Andesite funnel above a depot, extracting from a stocked Project Table | The depot received the named log from the very last slot on page nine. The other named log in the real crafting grid and the pinned recipe stayed intact. |
| Inward-facing funnel above a depot, attached to the same table | With the first 242 drawer slots filled, all three copper ingots on the depot arrived in slot 243. No one needed to leave that drawer page open. |
| Barrel → Create chute → Integrated Kiln, with fuel from a side hopper | The kiln cooked two raw copper into two ingots. An andesite funnel already attached to the disabled right face received nothing. Selecting **Output** for that face released both ingots through the same funnel, depot and hopper into page two of the Project Table. No transport was replaced. |
| Mechanical bearing under a Project Table with two packed fittings | The bearing assembled the table into a contraption and disassembled it. Both fittings, 243 slots, named stock in the last slot, real crafting ingredient and pinned sample were restored. No copies spilled into the world. |

The bearing check covers one assembly and disassembly at the original location. It does not establish that a player can use the table while the contraption is moving or that the table’s drawers become train cargo. The stationary tests cover these particular Create blocks. Other transport mods and moving storage interfaces were not part of this run. For the expected placement of a funnel over a depot, see the [Create maintainers’ funnel guide](https://github.com/Creators-of-Create/Create/wiki/Funnel).
