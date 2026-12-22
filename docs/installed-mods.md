# Mods in Create: Coppermine 0.41.0

Minecraft Java 1.21.1 with NeoForge 21.1.268. The [download lock](../coppermine/mods.lock.json) records 17 external files, including the required Create dependency. This project builds Coppermine. Create bundles Flywheel and Ponder. Balm bundles KumaAPI.

| Mod | Version | What it provides |
| --- | --- | --- |
| Coppermine | 0.41.0 | The Copperline freight network, Ada’s journal and shop, industrial profiles, workshop machines, skills, companions and starting worlds |
| Controlling | 19.0.7 | Key binding search and conflict display |
| Searchables | 1.0.2 | Search support for Controlling |
| Default Options | 21.1.8 | Initial client settings and controls |
| Balm | 21.0.68 | Shared library for Default Options |
| Lootr | 1.21.1-1.11.38.127 | Per-player loot in treasure containers |
| Curios API | 9.6.1+1.21.1 | Back, Feet and Charm equipment slots alongside Create goggles |
| Create | 6.0.10 | Mechanical power, presses, chutes, funnels and more |
| FTB Quests | 2101.1.39 | The guided quest book and claimable rewards |
| FTB Chunks | 2101.1.24 | The map, chunk claims and chunk loading |
| FTB Ultimine | 2101.1.15 | Multi-block mining with a preview |
| [Jade](https://www.curseforge.com/minecraft/mc-mods/jade/files/8591319) | 15.10.6+neoforge | Names the block or mob under your crosshair and shows which mod added it |
| Just Enough Items (JEI) | 19.76.1.484 | Recipe lookup and transfer |
| Inventory Tweaks ReFoxed | 1.21.1-1.4.0 | Inventory sorting |
| FTB Teams | 2101.1.12 | Team membership used by the quest book and claims |
| FTB Library | 2101.1.40 | Shared FTB UI and utilities |
| Architectury API | 13.0.12 | Shared mod API |
| MezzConfig | 0.7.1 | Configuration support for JEI |
| KumaAPI | 21.0.8 | Input bindings bundled with Balm |
| Flywheel | 1.0.6 | Rendering support bundled with Create |
| Ponder | 1.0.82+mc1.21.1 | Create’s interactive in-game demonstrations |

Ender IO, Powah and the Thermal mods remain outside this release. The kiln’s side configuration is part of Coppermine.

For per-mod integration points, mixins, risks, and verification checks across these dependencies, see [dependency-integrations.md](dependency-integrations.md).
